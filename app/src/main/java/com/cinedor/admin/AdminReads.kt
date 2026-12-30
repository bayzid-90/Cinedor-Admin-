package com.cinedor.admin

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** "2026-12-29T16:00:00Z", as Firestore wants a time (java.time isn't there on Android 7). */
internal fun isoTime(ms: Long): String = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
    .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(ms))

/**
 * Firebase's free plan allows 50,000 document reads a day, for the phones of all users and this app together.
 * What was read once is kept on this phone; afterwards only what is new since then is asked for.
 */
internal object Kept {
    private const val PHONES = "kept_phones.json"
    private const val FEEDBACK = "kept_feedback.json"

    fun phones(dir: File?): Pair<Long, List<DeviceInfo>>? = read(dir, PHONES) { a ->
        DeviceInfo(a.getString(0), a.getString(1), a.getString(2), a.getString(3), a.getString(4), a.getString(5), a.getString(6), a.getString(7), a.getString(8))
    }

    fun keepPhones(dir: File?, at: Long, l: List<DeviceInfo>) = write(dir, PHONES, at, l) {
        listOf(it.uid, it.country, it.countryName, it.brand, it.model, it.android, it.appVersion, it.lastSeen, it.firstSeen)
    }

    fun feedback(dir: File?): Pair<Long, List<FeedbackEntry>>? = read(dir, FEEDBACK) { a ->
        FeedbackEntry(a.getString(0), a.getString(1), a.getString(2), a.getString(3), a.getString(4), a.getString(5), a.getString(6), a.getString(7), a.getString(8), a.getString(9), a.getString(10))
    }

    fun keepFeedback(dir: File?, at: Long, l: List<FeedbackEntry>) = write(dir, FEEDBACK, at, l) {
        listOf(it.id, it.uid, it.category, it.message, it.contact, it.status, it.reply, it.device, it.country, it.appVersion, it.createdAt)
    }

    /** On logging out: the next person who logs in here may not be allowed to see them. */
    fun forget(dir: File?) { if (dir != null) listOf(PHONES, FEEDBACK).forEach { File(dir, it).delete() } }

    private fun <T> read(dir: File?, name: String, one: (JSONArray) -> T): Pair<Long, List<T>>? = runCatching {
        val f = File(dir ?: return null, name)
        if (!f.exists()) return null
        val o = JSONObject(f.readText()); val a = o.getJSONArray("l")
        o.getLong("at") to (0 until a.length()).map { one(a.getJSONArray(it)) }
    }.getOrNull()

    private fun <T> write(dir: File?, name: String, at: Long, l: List<T>, fields: (T) -> List<String>) {
        if (dir == null) return
        runCatching {
            // Written beside it first, so a stopped app never leaves half a list.
            val f = File(dir, "$name.new")
            f.writeText(JSONObject().put("at", at).put("l", JSONArray().apply { l.forEach { put(JSONArray(fields(it))) } }).toString())
            f.renameTo(File(dir, name))
        }
    }
}

/** The app's inbox list in Firebase. Older versions of the app read all of it on every phone, so it stays short. */
internal object NoticeList {
    const val KEEP = 3

    /** Deletes all but the newest [KEEP]; gives how many went. */
    suspend fun tidy(docs: String, headers: () -> Map<String, String>): Int = withContext(Dispatchers.IO) {
        var gone = 0
        while (true) {
            val q = JSONObject().put("from", JSONArray().put(JSONObject().put("collectionId", "notifications")))
                .put("select", JSONObject().put("fields", JSONArray().put(JSONObject().put("fieldPath", "__name__"))))
                .put("orderBy", JSONArray().put(JSONObject().put("field", JSONObject().put("fieldPath", "at")).put("direction", "DESCENDING")))
                .put("offset", KEEP).put("limit", 300)
            val r = http("$docs:runQuery", "POST", JSONObject().put("structuredQuery", q).toString(), headers = headers())
            if (r.code !in 200..299) break
            val old = JSONArray(r.body).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("document")?.optString("name") } }
            if (old.isEmpty()) break
            val w = JSONArray().apply { old.forEach { put(JSONObject().put("delete", it)) } }
            if (http("$docs:commit", "POST", JSONObject().put("writes", w).toString(), headers = headers()).code !in 200..299) break
            gone += old.size
            if (old.size < 300) break
        }
        gone
    }
}

/** Reads phone stats and feedback from Firestore as the admin (rules allow only the admin and who may see them). */
class CloudAdmin(private val token: () -> String, private val dir: File? = null, private val docs: String = DOCS) {
    constructor(auth: AdminAuth, dir: File? = null) : this({ auth.token() }, dir)

    companion object {
        private const val DOCS = "https://firestore.googleapis.com/v1/projects/cinedor-60aac/databases/(default)/documents"
        /** How old the lists may get before they are looked at again by themselves (the Reload button does it at once). */
        const val PHONES_MS = 12 * 3600_000L
        private const val HOUR = 3600_000L
        /** Now and then everything is read anew: phones that were deleted, clocks that were wrong, other moderators' answers. */
        const val PHONES_WHOLE_MS = 30 * 24 * HOUR
        const val FEEDBACK_WHOLE_MS = 6 * HOUR
        const val FEEDBACK_MAX = 300

        /** When the phones were read last, and what came. */
        @Volatile private var devicesCache: Pair<Long, List<DeviceInfo>>? = null
        private val phonesLock = Mutex()
        private val feedbackLock = Mutex()

        fun forget(dir: File?) { devicesCache = null; Kept.forget(dir) }
    }

    private fun bearer() = mapOf("Authorization" to "Bearer " + token())

    private fun v(f: JSONObject?, name: String): String {
        val o = f?.optJSONObject(name) ?: return ""
        return o.optString("stringValue").ifBlank { o.optString("timestampValue") }
    }

    private fun check(r: HttpResult) {
        if (r.code in 200..299) return
        val msg = runCatching { JSONObject(r.body).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty()
        throw AdminException(
            when {
                r.code == 429 -> "Firebase's free limit for today is used up."
                r.code == 403 -> "Firestore blocked the request. Publish the Cinedor Firestore rules."
                r.code == 404 || "does not exist" in msg -> "Firestore database isn't created yet."
                else -> msg.ifBlank { "Firestore error ${r.code}" }
            }
        )
    }

    // ---------------------------------------------------------------- phones

    /** When [devices] was read from Firebase (0 = not yet). */
    val devicesAt: Long get() = devicesCache?.first ?: 0L

    /**
     * Every phone is one Firestore read. The whole list is read once and kept on this phone; after that only the
     * phones that opened the app since the last time. [force] = the Reload button.
     */
    suspend fun devices(force: Boolean = false): List<DeviceInfo> = withContext(Dispatchers.IO) {
        phonesLock.withLock {
            val now = System.currentTimeMillis()
            val old = devicesCache ?: Kept.phones(dir)?.also { devicesCache = it }
            if (old != null && !force && now - old.first in 0 until PHONES_MS) return@withLock old.second
            val whole = old == null || wholeAt() !in (now - PHONES_WHOLE_MS)..now || old.first > now
            val list = try {
                if (whole) RealPhones.all(docs, ::bearer) { check(it) }
                else RealPhones.since(docs, ::bearer, old!!.first - 10 * 60_000L) { check(it) }.let { fresh ->
                    val seen = LinkedHashMap<String, DeviceInfo>()
                    old.second.forEach { seen[it.uid] = it }; fresh.forEach { seen[it.uid] = it }
                    seen.values.toList()
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                // No connection, or the free limit is used up: the last list is better than none.
                if (old != null) return@withLock old.second else throw e
            }
            devicesCache = now to list
            Kept.keepPhones(dir, now, list)
            if (whole) runCatching { wholeFile?.writeText(now.toString()) }
            list
        }
    }

    private val wholeFile get() = dir?.let { File(it, "kept_phones_whole") }
    private fun wholeAt(): Long = wholeFile.let { f -> if (f == null) devicesAt else runCatching { f.readText().trim().toLong() }.getOrDefault(0L) }

    // ---------------------------------------------------------------- feedback

    private fun ask(limit: Int, after: String?): List<FeedbackEntry> {
        val by = JSONObject().put("fieldPath", "createdAt")
        val q = JSONObject()
            .put("from", JSONArray().put(JSONObject().put("collectionId", "feedback")))
            .put("orderBy", JSONArray().put(JSONObject().put("field", by).put("direction", "DESCENDING")))
            .put("limit", limit)
        if (!after.isNullOrBlank()) q.put("where", JSONObject().put("fieldFilter", JSONObject().put("field", by)
            .put("op", "GREATER_THAN").put("value", JSONObject().put("timestampValue", after))))
        val r = http("$docs:runQuery", "POST", JSONObject().put("structuredQuery", q).toString(), headers = bearer())
        check(r)
        val arr = JSONArray(r.body)
        return (0 until arr.length()).mapNotNull { i ->
            val d = arr.optJSONObject(i)?.optJSONObject("document") ?: return@mapNotNull null
            val f = d.optJSONObject("fields")
            FeedbackEntry(
                id = d.optString("name").substringAfterLast('/'),
                uid = v(f, "uid"), category = v(f, "category"), message = v(f, "message"), contact = v(f, "contact"),
                status = v(f, "status").ifBlank { "open" }, reply = v(f, "reply"), device = v(f, "device"),
                country = v(f, "country"), appVersion = v(f, "appVersion"), createdAt = v(f, "createdAt")
            )
        }
    }

    /** For the check in the background: only what came after [seen] (null = the newest one, to begin with). */
    suspend fun newFeedback(seen: String?): List<FeedbackEntry> = withContext(Dispatchers.IO) { if (seen.isNullOrBlank()) ask(1, null) else ask(100, seen) }

    /** The newest [FEEDBACK_MAX]: what this phone kept, and what is new since then. */
    suspend fun feedback(): List<FeedbackEntry> = withContext(Dispatchers.IO) {
        feedbackLock.withLock {
            val now = System.currentTimeMillis()
            val old = Kept.feedback(dir)
            if (old == null || old.second.isEmpty() || now - old.first !in 0 until FEEDBACK_WHOLE_MS)
                return@withLock ask(FEEDBACK_MAX, null).also { Kept.keepFeedback(dir, now, it) }
            val fresh = ask(FEEDBACK_MAX, old.second.first().createdAt)
            if (fresh.isEmpty()) return@withLock old.second
            (fresh + old.second).distinctBy { it.id }.take(FEEDBACK_MAX).also { Kept.keepFeedback(dir, old.first, it) }
        }
    }

    private suspend fun changeKept(edit: (List<FeedbackEntry>) -> List<FeedbackEntry>) =
        feedbackLock.withLock { Kept.feedback(dir)?.let { (at, l) -> Kept.keepFeedback(dir, at, edit(l)) } }

    suspend fun setStatus(id: String, fixed: Boolean, reply: String) = withContext(Dispatchers.IO) {
        val status = if (fixed) "fixed" else "open"
        val fields = JSONObject()
            .put("status", JSONObject().put("stringValue", status))
            .put("reply", JSONObject().put("stringValue", reply))
            .put("fixedAt", JSONObject().put("timestampValue", isoTime(System.currentTimeMillis())))
        val mask = "updateMask.fieldPaths=status&updateMask.fieldPaths=reply&updateMask.fieldPaths=fixedAt"
        check(http("$docs/feedback/$id?$mask", "POST", JSONObject().put("fields", fields).toString(), headers = bearer() + ("X-HTTP-Method-Override" to "PATCH")))
        changeKept { l -> l.map { if (it.id == id) it.copy(status = status, reply = reply) else it } }
        Unit
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        check(http("$docs/feedback/$id", "DELETE", headers = bearer()))
        changeKept { l -> l.filter { it.id != id } }
        Unit
    }

    /** Keeps the app's inbox list in Firebase short (see [NoticeList]). */
    suspend fun tidyNotices(): Int = NoticeList.tidy(docs, ::bearer)
}
