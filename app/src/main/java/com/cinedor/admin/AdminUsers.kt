package com.cinedor.admin

import android.content.Context
import com.example.data.remote.UserControls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

const val DAY_MS = 86_400_000L

data class UserPhone(val key: String, val name: String, val seenAt: Long)

/** Somebody with a Cinedor account; [account] false = a phone that only used a Premium code. */
data class AppUser(
    val uid: String, val name: String, val email: String = "", val provider: String = "", val number: String = "", val photo: String = "",
    val createdAt: Long = 0L, val seenAt: Long = 0L, val phones: List<UserPhone> = emptyList(),
    val blocked: Boolean = false, val blockedUntil: Long = 0L, val account: Boolean = true
) {
    val cd get() = if (number.length == 6) "CD ${number.take(3)} ${number.drop(3)}" else if (account) "" else "Phone with a code"
    fun isBlocked(now: Long = System.currentTimeMillis()) = blocked && (blockedUntil == 0L || blockedUntil > now)
}

data class UserPlan(val plan: String, val startAt: Long, val start: String, val days: Int, val code: String) {
    val until get() = startAt + days * DAY_MS
    val active get() = until > System.currentTimeMillis()
    val left get() = ((until - System.currentTimeMillis() + DAY_MS - 1) / DAY_MS).toInt().coerceAtLeast(0)
}

data class UserStats(val total: Int, val today: Int, val week: Int, val month: Int, val usedToday: Int, val google: Int, val perDay: List<Int>)
data class UserPage(val user: AppUser, val controls: JSONObject, val plan: UserPlan?, val country: String, val model: String, val android: String, val app: String, val invited: Int, val codes: List<PremiumCode>, val note: String = "")
data class LogEntry(val id: String, val text: String, val icon: String, val at: Long, val who: String, val undo: String, val undone: Boolean)

/** One Firestore write. [fields] null = delete the document; [mask] null = the whole document. */
class UserWrite(val path: String, val fields: JSONObject?, val mask: List<String>? = null, val mustBeNew: Boolean = false)

/**
 * The app's users, for the Users page. Firebase's free plan counts every document read (50,000 a day), so lists come in
 * small pages, totals use count queries and the plans are kept for a while.
 */
class UserAdmin(private val token: () -> String, private val who: () -> String, private val host: String = "https://firestore.googleapis.com/v1/") {
    constructor(store: AdminStore, auth: AdminAuth) : this({ auth.token() }, { store.email })

    private val root = "projects/cinedor-60aac/databases/(default)/documents"
    private val docs = host + root
    private fun bearer() = mapOf("Authorization" to "Bearer " + token())

    // ------------------------------------------------------------------ small tools

    private fun ok(r: HttpResult): HttpResult {
        if (r.code in 200..299) return r
        val msg = runCatching { (if (r.body.trimStart().startsWith("[")) JSONArray(r.body).getJSONObject(0) else JSONObject(r.body)).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty()
        throw AdminException(when (r.code) {
            403 -> "Firebase blocked this. Publish the new Cinedor rules."
            429 -> "Firebase's free limit for today is used up. Try again tomorrow."
            else -> msg.ifBlank { "Error ${r.code}" }
        })
    }
    private fun post(what: String, body: JSONObject) = ok(http("$docs:$what", "POST", body.toString(), headers = bearer())).body
    fun s(v: String) = JSONObject().put("stringValue", v)
    fun n(v: Long) = JSONObject().put("integerValue", v.toString())
    fun b(v: Boolean) = JSONObject().put("booleanValue", v)
    private fun JSONObject?.text(k: String) = this?.optJSONObject(k)?.optString("stringValue").orEmpty()
    private fun JSONObject?.num(k: String) = this?.optJSONObject(k)?.optString("integerValue")?.toLongOrNull() ?: 0L
    private fun JSONObject?.yes(k: String) = this?.optJSONObject(k)?.optBoolean("booleanValue") == true
    private fun JSONObject?.time(k: String) = this?.optJSONObject(k)?.optString("timestampValue").orEmpty()
    private fun iso() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    private fun millis(t: String) = runCatching { iso().parse(t.take(19))?.time }.getOrNull() ?: 0L
    private fun idOf(d: JSONObject) = d.optString("name").substringAfterLast('/')

    private fun where(field: String, op: String, value: JSONObject) =
        JSONObject().put("fieldFilter", JSONObject().put("field", JSONObject().put("fieldPath", field)).put("op", op).put("value", value))

    private fun query(collection: String, where: JSONObject? = null, order: String? = null, limit: Int = 40, after: JSONObject? = null, only: List<String>? = null): List<JSONObject> {
        val q = JSONObject().put("from", JSONArray().put(JSONObject().put("collectionId", collection))).put("limit", limit)
        if (where != null) q.put("where", where)
        if (order != null) q.put("orderBy", JSONArray().put(JSONObject().put("field", JSONObject().put("fieldPath", order.removePrefix("-"))).put("direction", if (order.startsWith("-")) "DESCENDING" else "ASCENDING")))
        if (after != null) q.put("startAt", JSONObject().put("values", JSONArray().put(after)).put("before", false))
        if (only != null) q.put("select", JSONObject().put("fields", JSONArray(only.map { JSONObject().put("fieldPath", it) })))
        val a = JSONArray(post("runQuery", JSONObject().put("structuredQuery", q)))
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("document") }
    }

    private fun count(collection: String, where: JSONObject? = null): Int {
        val q = JSONObject().put("from", JSONArray().put(JSONObject().put("collectionId", collection)))
        if (where != null) q.put("where", where)
        val a = JSONArray(post("runAggregationQuery", JSONObject().put("structuredAggregationQuery", JSONObject().put("structuredQuery", q)
            .put("aggregations", JSONArray().put(JSONObject().put("alias", "n").put("count", JSONObject()))))))
        return a.optJSONObject(0)?.optJSONObject("result")?.optJSONObject("aggregateFields").num("n").toInt()
    }

    private fun one(path: String): JSONObject? {
        val r = http("$docs/$path", headers = bearer())
        return if (r.code == 404) null else JSONObject(ok(r).body)
    }

    /** Documents by path ("users/abc"); a missing one is not in the answer. */
    private fun many(paths: List<String>): Map<String, JSONObject> = paths.distinct().chunked(300).flatMap { part ->
        val a = JSONArray(post("batchGet", JSONObject().put("documents", JSONArray(part.map { "$root/$it" }))))
        (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("found") }.map { it.optString("name").removePrefix("$root/") to it }
    }.toMap()

    private fun userOf(d: JSONObject): AppUser {
        val f = d.optJSONObject("fields")
        val devices = f?.optJSONObject("devices")?.optJSONObject("mapValue")?.optJSONObject("fields")
        return AppUser(
            uid = idOf(d), name = f.text("name"), email = f.text("email"), provider = f.text("provider"), number = f.text("number"),
            photo = f.text("googlePhoto").takeIf { f.text("photo") == "google" }.orEmpty(),
            createdAt = f.num("createdAt"), seenAt = f.num("seenAt"), blocked = f.yes("blocked"), blockedUntil = f.num("blockedUntil"),
            phones = devices?.keys()?.asSequence()?.map { k ->
                val v = devices.optJSONObject(k)?.optJSONObject("mapValue")?.optJSONObject("fields")
                UserPhone(k, v.text("n").ifBlank { "Phone" }, v.num("t"))
            }?.sortedByDescending { it.seenAt }?.toList().orEmpty()
        )
    }

    private fun planOf(d: JSONObject): UserPlan {
        val f = d.optJSONObject("fields")
        return UserPlan(f.text("plan").ifBlank { "pro" }, millis(f.time("start")), f.time("start"), f.num("days").toInt(), f.text("code"))
    }

    // ------------------------------------------------------------------ totals and lists

    private fun dayStart(back: Int): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.DAY_OF_YEAR, -back)
    }.timeInMillis

    /** [context] keeps the finished days, so only today is counted again. */
    suspend fun stats(context: Context): UserStats = withContext(Dispatchers.IO) {
        val p = context.getSharedPreferences("cinedor_users", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        fun since(t: Long, field: String = "createdAt") = where(field, "GREATER_THAN_OR_EQUAL", n(t))
        coroutineScope {
            val days = (19 downTo 0).map { back ->
                async {
                    val from = dayStart(back)
                    if (back > 0 && p.contains("d$from")) return@async p.getInt("d$from", 0)
                    // Whoever deletes the account later stays in the picture of that day.
                    val c = count("users", JSONObject().put("compositeFilter", JSONObject().put("op", "AND").put("filters", JSONArray().put(since(from)).put(where("createdAt", "LESS_THAN", n(dayStart(back - 1)))))))
                    if (back > 0) p.edit().putInt("d$from", c).apply()
                    c
                }
            }
            val total = async { count("users") }
            val week = async { count("users", since(now - 7 * DAY_MS)) }
            val month = async { count("users", since(now - 30 * DAY_MS)) }
            val used = async { count("users", since(dayStart(0), "seenAt")) }
            val google = async { count("users", where("provider", "EQUAL", s("google"))) }
            val perDay = days.awaitAll()
            UserStats(total.await(), perDay.last(), week.await(), month.await(), used.await(), google.await(), perDay)
        }
    }

    /** The newest accounts, 40 at a time. */
    suspend fun newest(after: AppUser? = null): List<AppUser> = withContext(Dispatchers.IO) {
        query("users", order = "-createdAt", after = after?.let { n(it.createdAt) }).map { userOf(it) }
    }

    suspend fun blocked(): List<AppUser> = withContext(Dispatchers.IO) { query("users", where("blocked", "EQUAL", b(true)), limit = 200).map { userOf(it) }.filter { it.isBlocked() } }

    @Volatile private var plansKept: Pair<Long, Map<String, UserPlan>>? = null

    /** Every plan that counts now, by user. Kept for 30 minutes. */
    suspend fun plans(force: Boolean = false): Map<String, UserPlan> = withContext(Dispatchers.IO) {
        plansKept?.takeIf { !force && System.currentTimeMillis() - it.first < 30 * 60_000L }?.let { return@withContext it.second }
        val out = LinkedHashMap<String, UserPlan>()
        var next = ""
        do {
            val j = JSONObject(ok(http("$docs/premium?pageSize=300" + if (next.isBlank()) "" else "&pageToken=" + java.net.URLEncoder.encode(next, "UTF-8"), headers = bearer())).body)
            j.optJSONArray("documents")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { d -> planOf(d).takeIf { it.active }?.let { out[idOf(d)] = it } } }
            next = j.optString("nextPageToken")
        } while (next.isNotBlank() && out.size < 10_000)
        plansKept = System.currentTimeMillis() to out
        out
    }

    /** The plans of these users, also ended ones. */
    suspend fun plansOf(ids: List<String>): Map<String, UserPlan> = withContext(Dispatchers.IO) { many(ids.map { "premium/$it" }).map { (k, d) -> k.removePrefix("premium/") to planOf(d) }.toMap() }

    /** Users by id; an id without an account is a phone that used a code. */
    suspend fun byIds(ids: List<String>): List<AppUser> = withContext(Dispatchers.IO) {
        val got = many(ids.map { "users/$it" })
        ids.map { id -> got["users/$id"]?.let { userOf(it) } ?: AppUser(id, "No account", account = false) }
    }

    /** A CD number, a Premium code, an email or the start of a name. */
    suspend fun search(typed: String): List<AppUser> = withContext(Dispatchers.IO) {
        val q = typed.trim()
        val number = q.uppercase(Locale.US).removePrefix("CD").replace(Regex("[\\s-]"), "")
        val code = q.uppercase(Locale.US).replace(Regex("[^A-Z0-9-]"), "")
        when {
            q.length < 2 -> emptyList()
            number.matches(Regex("\\d{6}")) -> one("userIds/$number")?.optJSONObject("fields").text("uid").takeIf { it.isNotBlank() }?.let { byIds(listOf(it)) }.orEmpty()
            code.matches(Regex("CINE-[A-Z0-9]{4}-[A-Z0-9]{4}")) -> one("codes/$code")?.optJSONObject("fields").text("usedBy").takeIf { it.isNotBlank() }?.let { byIds(listOf(it)) }.orEmpty()
            "@" in q -> query("users", where("email", "EQUAL", s(q.lowercase(Locale.US)))).ifEmpty { query("users", where("email", "EQUAL", s(q))) }.map { userOf(it) }
            else -> listOf(q, q.lowercase(), q.lowercase().replaceFirstChar { it.uppercase() }).distinct().flatMap { t ->
                query("users", JSONObject().put("compositeFilter", JSONObject().put("op", "AND").put("filters", JSONArray()
                    .put(where("name", "GREATER_THAN_OR_EQUAL", s(t))).put(where("name", "LESS_THAN", s(t + "\uf8ff"))))), limit = 30)
            }.map { userOf(it) }.distinctBy { it.uid }
        }
    }

    // ------------------------------------------------------------------ one user

    suspend fun page(u: AppUser): UserPage = withContext(Dispatchers.IO) {
        coroutineScope {
            val base = async { many(listOf("users/${u.uid}", "userControls/${u.uid}", "premium/${u.uid}", "devices/${u.uid}", "adminNotes/${u.uid}")) }
            // Which phones belong to an account is written by the new app only.
            val phones = async { if (u.account) runCatching { query("devices", where("account", "EQUAL", s(u.uid)), limit = 12) }.getOrDefault(emptyList()) else emptyList() }
            val codes = async {
                runCatching { query("codes", where("usedBy", "EQUAL", s(u.uid)), limit = 30) }.getOrDefault(emptyList()).map { d ->
                    val f = d.optJSONObject("fields")
                    PremiumCode(idOf(d), f.num("days").toInt(), true, u.uid, f.text("note"), f.time("usedAt"), f.text("plan").ifBlank { "pro" })
                }.sortedByDescending { it.createdAt }
            }
            val got = base.await()
            val mine = phones.await() + listOfNotNull(got["devices/${u.uid}"])
            val last = mine.maxByOrNull { it.optJSONObject("fields").time("lastSeen") }?.optJSONObject("fields")
            val invited = mine.take(4).map { d ->
                async { runCatching { query("referrals", where("owner", "EQUAL", s(idOf(d))), limit = 3).sumOf { it.optJSONObject("fields").num("count") } }.getOrDefault(0L) }
            }.awaitAll().sum().toInt()
            UserPage(
                got["users/${u.uid}"]?.let { userOf(it) } ?: u.copy(seenAt = millis(last.time("lastSeen"))), controlsOf(got["userControls/${u.uid}"]),
                got["premium/${u.uid}"]?.let { planOf(it) }, last.text("countryName"), (last.text("brand") + " " + last.text("model")).trim(), last.text("android"), last.text("appVersion"), invited, codes.await(),
                got["adminNotes/${u.uid}"]?.optJSONObject("fields").text("t")
            )
        }
    }

    private fun controlsOf(d: JSONObject?) = runCatching { JSONObject(d?.optJSONObject("fields").text("j")) }.getOrDefault(JSONObject())

    // ------------------------------------------------------------------ changing things, always with a way back

    /**
     * Writes [writes] and remembers what was there before in the history, so [undo] can bring it back.
     * [before] = the documents when they were read already.
     */
    suspend fun apply(text: String, icon: String, writes: List<UserWrite>, before: Map<String, JSONObject>? = null) = withContext(Dispatchers.IO) {
        if (writes.isEmpty()) return@withContext
        val old = before ?: many(writes.map { it.path })
        val back = JSONArray()
        writes.forEach { w ->
            val was = old[w.path]?.optJSONObject("fields")
            val o = JSONObject().put("p", w.path)
            if (w.mask != null) o.put("m", JSONArray(w.mask))
            if (was != null) o.put("f", if (w.mask == null) was else JSONObject().apply { w.mask.forEach { k -> was.optJSONObject(k)?.let { put(k, it) } } })
            back.put(o)
        }
        // One Firebase document holds 1 MB.
        if (back.toString().toByteArray().size > 900_000) throw AdminException("Too many users at once. Choose a smaller group.")
        val now = System.currentTimeMillis()
        val log = UserWrite("adminLog/${now}_${(1000..9999).random()}", JSONObject().put("text", s(text)).put("icon", s(icon)).put("at", n(now)).put("who", s(who())).put("undo", s(back.toString())).put("undone", b(false)))
        // The way back is saved with the first part, so a big change that stops half way can still be undone.
        (listOf(log) + writes).chunked(400).forEach { commit(it) }
        plansKept = null
    }

    private fun commit(writes: List<UserWrite>) {
        post("commit", JSONObject().put("writes", JSONArray(writes.map { w ->
            if (w.fields == null) JSONObject().put("delete", "$root/${w.path}")
            else JSONObject().put("update", JSONObject().put("name", "$root/${w.path}").put("fields", w.fields)).apply {
                if (w.mask != null) put("updateMask", JSONObject().put("fieldPaths", JSONArray(w.mask)))
                if (w.mustBeNew) put("currentDocument", JSONObject().put("exists", false))
            }
        })))
    }

    suspend fun history(): List<LogEntry> = withContext(Dispatchers.IO) {
        query("adminLog", order = "-at", limit = 30).map { d ->
            val f = d.optJSONObject("fields")
            LogEntry(idOf(d), f.text("text"), f.text("icon"), f.num("at"), f.text("who"), f.text("undo"), f.yes("undone"))
        }
    }

    /** Puts back what [e] changed. [newer] = the later history: a later change of the same thing has to go first. */
    suspend fun undo(e: LogEntry, newer: List<LogEntry>) = withContext(Dispatchers.IO) {
        fun rows(x: LogEntry) = JSONArray(x.undo).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        val back = rows(e)
        val paths = back.map { it.getString("p") }.toSet()
        newer.firstOrNull { !it.undone && it.at > e.at && rows(it).any { r -> r.getString("p") in paths } }?.let { throw AdminException("Undo this first: ${it.text}") }
        val writes = back.map { o ->
            val f = o.optJSONObject("f")
            UserWrite(o.getString("p"), f, if (f == null) null else o.optJSONArray("m")?.let { m -> (0 until m.length()).map { m.getString(it) } })
        }
        writes.chunked(400).forEach { commit(it) }
        commit(listOf(UserWrite("adminLog/${e.id}", JSONObject().put("undone", b(true)), listOf("undone"))))
        plansKept = null
    }

    /** Changes the controls of these users; [edit] gets each one's own. */
    suspend fun controls(uids: List<String>, text: String, icon: String, more: List<UserWrite> = emptyList(), edit: (JSONObject) -> Unit) = withContext(Dispatchers.IO) {
        val old = many(uids.map { "userControls/$it" } + more.map { it.path })
        val now = System.currentTimeMillis()
        apply(text, icon, uids.map { id ->
            val j = controlsOf(old["userControls/$id"]).also(edit)
            UserWrite("userControls/$id", if (j.length() == 0) null else JSONObject().put("j", s(j.toString())).put("at", n(now)))
        }.filter { it.fields != null || it.path in old } + more, old)
    }

    // ------------------------------------------------------------------ plans

    private fun today() = JSONObject().put("timestampValue", iso().format(Date()) + "Z")

    /** What to write so that [uid] has [plan] with [left] days from now; [left] 0 = stop it. */
    fun planWrites(uid: String, now: UserPlan?, plan: String, left: Int, account: Boolean = true): List<UserWrite> {
        val path = "premium/$uid"
        if (left <= 0) return if (now == null) emptyList() else listOf(UserWrite(path, JSONObject().put("days", n(0)).put("start", today()), listOf("days", "start"))) +
            // Otherwise the same phone could simply enter its code again.
            if (now.code.startsWith("CINE-")) listOf(UserWrite("codes/${now.code}", JSONObject().put("days", n(0)), listOf("days"))) else emptyList()
        val days = if (plan == "lifetime") LIFETIME_DAYS else left
        val f = JSONObject().put("plan", s(plan))
        // Going on with the same plan keeps its first day.
        // (Days added by a second code start in the future: then it is counted from today.)
        if (now != null && now.active && now.plan == plan && now.startAt < System.currentTimeMillis()) f.put("days", n((now.days + days - now.left).toLong()))
        else f.put("days", n(days.toLong())).put("start", today())
        val mask = f.keys().asSequence().toList()
        // A phone with only a code keeps its code and phone in the document.
        return if (now != null) listOf(UserWrite(path, f, mask))
        else listOf(UserWrite(path, f.put("code", s("ADMIN")).put("device", s("")).put("account", b(account))))
    }

    /** [days] more of what the user has, or [days] of Pro when there is no plan. Lifetime needs nothing. */
    fun addDays(uid: String, now: UserPlan?, days: Int, account: Boolean = true): List<UserWrite> = when {
        now?.active == true && now.plan == "lifetime" -> emptyList()
        now?.active == true -> planWrites(uid, now, now.plan, now.left + days, account)
        else -> planWrites(uid, now, "pro", days, account)
    }

    // ------------------------------------------------------------------ the account

    suspend fun block(u: AppUser, days: Int?, why: String) = apply(
        if (days == null) "Blocked · ${u.name}" else "Blocked $days days · ${u.name}", "block",
        listOf(UserWrite("users/${u.uid}", JSONObject().put("blocked", b(true)).put("blockedUntil", n(days?.let { System.currentTimeMillis() + it * DAY_MS } ?: 0L)).put("blockedWhy", s(why.trim().take(80))), listOf("blocked", "blockedUntil", "blockedWhy")))
    )
    suspend fun unblock(u: AppUser) = apply("Unblocked · ${u.name}", "block", listOf(UserWrite("users/${u.uid}", JSONObject().put("blocked", b(false)).put("blockedUntil", n(0)).put("blockedWhy", s("")), listOf("blocked", "blockedUntil", "blockedWhy"))))

    /** [phone] null = every phone. The phone notices it the next time it saves. */
    suspend fun signOut(u: AppUser, phone: UserPhone?) = withContext(Dispatchers.IO) {
        val d = one("users/${u.uid}")?.optJSONObject("fields")?.optJSONObject("devices")?.optJSONObject("mapValue")?.optJSONObject("fields") ?: JSONObject()
        if (phone != null) d.remove(phone.key)
        val left = if (phone == null) JSONObject() else d
        apply("Signed out ${phone?.name ?: "all phones"} · ${u.name}", "phone", listOf(UserWrite("users/${u.uid}", JSONObject().put("devices", JSONObject().put("mapValue", JSONObject().put("fields", left))), listOf("devices"))))
    }

    suspend fun rename(u: AppUser, name: String) = apply("Name changed · ${u.name}", "person", listOf(UserWrite("users/${u.uid}", JSONObject().put("name", s(name.trim().take(24))), listOf("name"))))
    suspend fun removePhoto(u: AppUser) = apply("Photo removed · ${u.name}", "person", listOf(UserWrite("users/${u.uid}", JSONObject().put("photo", s("none")), listOf("photo"))))

    suspend fun note(u: AppUser, text: String) = withContext(Dispatchers.IO) { commit(listOf(UserWrite("adminNotes/${u.uid}", if (text.isBlank()) null else JSONObject().put("t", s(text.trim().take(300)))))) }

    /** A chosen CD number. Refused when somebody has it. */
    suspend fun number(u: AppUser, wanted: String) = withContext(Dispatchers.IO) {
        val no = wanted.filter { it.isDigit() }
        if (no.length != 6) throw AdminException("A CD number has 6 digits")
        if (no == u.number) throw AdminException("This is the number already")
        if (one("userIds/$no") != null) throw AdminException("Somebody already has CD ${no.take(3)} ${no.drop(3)}")
        apply("CD ${no.take(3)} ${no.drop(3)} · ${u.name}", "number", listOfNotNull(
            UserWrite("userIds/$no", JSONObject().put("uid", s(u.uid)), mustBeNew = true),
            if (u.number.length == 6) UserWrite("userIds/${u.number}", null) else null,
            UserWrite("users/${u.uid}", JSONObject().put("number", s(no)), listOf("number"))
        ))
    }

    // ------------------------------------------------------------------ many users

    enum class Crowd { FREE, PREMIUM, NEW, PICKED }

    /** Who belongs to a group. Free reads every account once (one Firebase read each). */
    suspend fun crowd(c: Crowd, picked: Collection<AppUser>): List<AppUser> = withContext(Dispatchers.IO) {
        val plans = plans()
        when (c) {
            Crowd.PICKED -> picked.toList()
            Crowd.PREMIUM -> plans.keys.map { AppUser(it, "") }
            Crowd.NEW -> all(System.currentTimeMillis() - 7 * DAY_MS)
            Crowd.FREE -> all(0L).filter { it.uid !in plans }
        }
    }

    private fun all(since: Long): List<AppUser> {
        val out = mutableListOf<AppUser>()
        var last: AppUser? = null
        while (out.size < 5000) {
            val part = query("users", where("createdAt", "GREATER_THAN_OR_EQUAL", n(since)), "-createdAt", 500, last?.let { n(it.createdAt) }, listOf("name", "number", "createdAt")).map { userOf(it) }
            out += part; last = part.lastOrNull()
            if (part.size < 500) break
        }
        return out.distinctBy { it.uid }
    }

    companion object {
        val BADGES = listOf("vip" to "VIP", "verified" to "Verified", "early" to "Early fan", "supporter" to "Top supporter")
        val LOOKS = listOf("gold" to "Gold", "diamond" to "Diamond", "rose" to "Rose", "night" to "Night")

        fun special(j: JSONObject): JSONObject = j.optJSONObject("sp") ?: JSONObject()
        fun badges(j: JSONObject): List<String> = special(j).optJSONArray("badges")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
        /** Changes one special thing; null takes it away. */
        fun setSpecial(j: JSONObject, key: String, value: Any?) {
            val sp = j.optJSONObject("sp") ?: JSONObject().also { j.put("sp", it) }
            if (value == null || value == "" || (value as? JSONArray)?.length() == 0) sp.remove(key) else sp.put(key, value)
            if (sp.length() == 0) j.remove("sp")
        }
        /** Switches set to end later that have ended are cleaned away. */
        fun tidy(j: JSONObject, now: Long = System.currentTimeMillis()) = listOf("on", "num").forEach { part ->
            j.optJSONObject(part)?.let { o -> o.keys().asSequence().toList().forEach { k -> val u = o.optJSONObject(k)?.optLong("u") ?: 0L; if (u in 1..now) o.remove(k) }; if (o.length() == 0) j.remove(part) }
        }
        fun state(j: JSONObject, id: String): Int = when (UserControls.on(j, id)) { null -> 0; true -> 1; false -> 2 }
    }
}
