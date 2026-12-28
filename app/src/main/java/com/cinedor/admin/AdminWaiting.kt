package com.cinedor.admin

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.data.model.ContentSource
import com.example.data.model.MediaCategoryType
import com.example.data.model.MediaItem
import com.example.data.model.isSeriesLike
import com.example.data.remote.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** What one server has for a title: its languages, qualities and whether it plays. */
class ServerInfo(
    val server: Int, val languages: List<String>, val qualities: List<String>, val plays: Boolean, val saves: Boolean,
    /** 2160 or 1440 when it has a 2K or 4K video that plays or saves in the app, else 0. */
    val sharp: Int = 0
)
class TitleInfo(val servers: List<ServerInfo>, val episodes: Int, val genres: List<String>, val story: String, val rating: String) {
    val plays: Boolean get() = servers.any { it.plays }
    val languages: List<String> get() = servers.flatMap { it.languages }.distinct()
    val sharp: Int get() = servers.maxOfOrNull { it.sharp } ?: 0
}

/** One server's copy of a new title. [seen] = when this phone first noticed it (0 = it was there from the start). */
class WaitCopy(val item: MediaItem, val seen: Long, val state: Waiting.State) {
    val server: Int get() = TitleVersions.serverOf(item)
    val language: String get() = TitleVersions.languageOf(item)
    val key: String get() = Waiting.copyKey(item)
    val came: Long get() = Waiting.cameAt(item).takeIf { it > 0 } ?: seen
}

/** One card: every new copy of one film or one season. */
class WaitCard(val copies: List<WaitCopy>, /** The app already has this title: only a new Dub or server came. */ val extra: Boolean) {
    private val face = copies.firstOrNull { it.item.posterUrl.isNotBlank() && it.language == "Original" } ?: copies.firstOrNull { it.item.posterUrl.isNotBlank() } ?: copies.first()
    val item: MediaItem get() = face.item
    val key: String = Waiting.key(item)
    val name: String get() = TitleVersions.displayTitle(item.title).let { if (copies.size > 1) TitleVersions.searchName(item.title) + it.substringAfter(" · ", "").let { s -> if (s.isBlank()) "" else " · $s" } else it }
    val adult: Boolean get() = copies.any { Waiting.isAdult(it.item) }
    val series: Boolean get() = item.isSeriesLike
    val year: String get() = copies.firstNotNullOfOrNull { it.item.year.take(4).takeIf { y -> y.length == 4 } }.orEmpty()
    val servers: List<Int> get() = copies.map { it.server }.distinct().sorted()
    val dubs: List<String> get() = copies.map { it.language }.filter { it != "Original" }.distinct()
    val came: Long get() = copies.maxOf { it.came }
    val waits: Boolean get() = copies.any { !it.state.shows && it.state.why != Waiting.Why.LEFT_OUT }
    val out: Boolean get() = copies.all { it.state.why == Waiting.Why.LEFT_OUT }
    /** When the first of it goes in by itself. */
    val at: Long get() = copies.filter { !it.state.shows && it.state.at > 0 }.minOfOrNull { it.state.at } ?: 0L
    val why: Waiting.Why get() = copies.firstOrNull { !it.state.shows }?.state?.why ?: copies.first().state.why
    fun poster(): PosterItem = PosterItem(
        id = item.id.hashCode().toLong(), title = item.title, year = year, type = if (series) "Series" else "Movie", poster = item.posterUrl,
        backdrop = item.backdropUrl.ifBlank { item.posterUrl }, overview = item.description, rating = item.rating.toDoubleOrNull() ?: 0.0,
        cid = item.id, src = item.source, path = item.detailPath
    )
}

/** Something that was done, for the history and its Undo. */
class WaitDone(val title: String, val poster: String, val what: String, val who: String, val at: Long, val keys: List<String>, val copies: List<String>) {
    fun json(): JSONObject = JSONObject().put("t", title).put("p", poster).put("a", what).put("w", who).put("at", at).put("k", JSONArray(keys)).put("c", JSONArray(copies))
    companion object {
        fun of(o: JSONObject): WaitDone {
            fun l(n: String) = o.optJSONArray(n)?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty()
            return WaitDone(o.optString("t"), o.optString("p"), o.optString("a"), o.optString("w"), o.optLong("at"), l("k"), l("c"))
        }
    }
}

/** What goes with an approval. */
class Promo(val notify: Boolean = false, val slider: Boolean = false, val pin: Boolean = false, val popup: Boolean = false, val first: Boolean = false)

/** The servers' newest titles and what they hold. Replaced in tests. */
interface WaitSource {
    /** Server → its newest titles (18+ too); a server that didn't answer is missing. */
    suspend fun newest(config: JSONObject?): Map<Int, List<MediaItem>>
    suspend fun look(items: List<MediaItem>): TitleInfo
    /** One page of a server's older titles; empty = the end, null = no answer. */
    suspend fun page(config: JSONObject?, server: Int, page: Int): List<MediaItem>? = emptyList()

    companion object { @Volatile var now: WaitSource = LiveWait }
}

internal object LiveWait : WaitSource {
    private val api by lazy { CinePulseApiClient() }

    override suspend fun newest(config: JSONObject?): Map<Int, List<MediaItem>> = newest(config, adult = true)

    /** [adult] = the servers' 18+ lists too. */
    suspend fun newest(config: JSONObject?, adult: Boolean): Map<Int, List<MediaItem>> = withContext(Dispatchers.IO) {
        QualitySource.setUp(config)
        fun on(n: Int) = QualityPlans.serverOn(config, n)
        suspend fun ask(block: suspend () -> List<MediaItem>) = withTimeoutOrNull(20_000L) { runCatching { block() }.getOrNull() }.orEmpty()
        suspend fun adults(block: suspend () -> List<MediaItem>) = if (adult) ask { AdultRules.filter(block()) } else emptyList()
        coroutineScope {
            val jobs = ArrayList<Pair<Int, suspend () -> List<MediaItem>>>()
            for (c in listOf("movies", "tv")) jobs += 1 to suspend { ask { api.filterCatalog(ContentSource.MOVIEBOX, c, "", "", 1, false) } }
            jobs += 2 to suspend { ask { Server2Client.list(1) } }
            if (on(3)) { jobs += 3 to suspend { ask { Server3Client.home(1) } }; jobs += 3 to suspend { adults { Server3Client.adult(1) } } }
            if (on(4)) { jobs += 4 to suspend { ask { Server4Client.home(1) } }; jobs += 4 to suspend { adults { Server4Client.adult(1) } } }
            if (on(5)) { jobs += 5 to suspend { ask { Server5Client.home(1) } }; jobs += 5 to suspend { adults { Server5Client.adult(1) } } }
            if (on(6)) { jobs += 6 to suspend { ask { Server6Client.home(1) } }; jobs += 6 to suspend { adults { Server6Client.adult(1) } } }
            if (on(7)) { jobs += 7 to suspend { ask { Server7Client.home(1) } }; jobs += 7 to suspend { adults { Server7Client.adult(1) } } }
            ApiServers.all.filter { it.works && it.news.isNotBlank() }.forEach { s -> jobs += s.n to suspend { ask { ApiServers.newest(s) } } }
            jobs.map { (n, f) -> async { n to f() } }.awaitAll().groupBy({ it.first }, { it.second }).mapValues { (_, l) -> l.flatten() }.filterValues { it.isNotEmpty() }
        }
    }

    override suspend fun page(config: JSONObject?, server: Int, page: Int): List<MediaItem>? = withContext(Dispatchers.IO) {
        QualitySource.setUp(config)
        withTimeoutOrNull(25_000L) {
            when (server) {
                1 -> listOf("movies", "tv").flatMap { api.filterCatalog(ContentSource.MOVIEBOX, it, "", "", page, false) }
                2 -> Server2Client.list(page)
                3 -> Server3Client.home(page)
                4 -> Server4Client.home(page)
                5 -> Server5Client.home(page)
                6 -> Server6Client.home(page)
                7 -> Server7Client.home(page)
                else -> emptyList()
            }
        }
    }

    override suspend fun look(items: List<MediaItem>): TitleInfo = withContext(Dispatchers.IO) {
        val detail = withTimeoutOrNull(15_000L) { runCatching { api.getDetails(items.first(), safeMode = false) }.getOrNull() }
        val seasons = detail?.seasons.orEmpty().filter { it.episodes.isNotEmpty() }
        val movie = !items.first().isSeriesLike
        val first = seasons.firstOrNull()
        val links = coroutineScope {
            items.distinctBy { TitleVersions.languageOf(it) }.take(3).map { m ->
                async { withTimeoutOrNull(25_000L) { runCatching { api.getStreams(m, movie, if (movie) 0 else first?.seasonNumber ?: 1, if (movie) 0 else first?.episodes?.first()?.episode ?: 1).first.map { m to it } }.getOrNull() }.orEmpty() }
            }.awaitAll().flatten()
        }
        val byServer = links.groupBy { QualityPlan.serverOf(it.second) }
        val dubs = detail?.dubs.orEmpty().map { if (it.original) "Original" else it.language }
        val rows = (byServer.keys + items.map { TitleVersions.serverOf(it) }).distinct().sorted().map { n ->
            val own = byServer[n].orEmpty()
            val said = own.map { (m, o) -> QualityPlan.languageOf(o).let { l -> if (l == "Original") TitleVersions.languageOf(m).takeIf { TitleVersions.serverOf(m) == n } ?: l else l } }
            val copies = items.filter { TitleVersions.serverOf(it) == n }
            ServerInfo(
                n, (copies.map { TitleVersions.languageOf(it) } + said + if (n == 1) dubs else emptyList()).distinct().sortedBy { if (it == "Original") 0 else 1 },
                own.map { QualityPlan.qualityName(it.second) }.distinct().sortedByDescending { QualityPlan.valueOf(it) }.take(5),
                own.any { QualityPlan.watch(it.second) != QualityPlan.Watch.NO }, own.any { QualityPlan.save(it.second) != QualityPlan.Save.NO },
                Ultra.best(own.map { it.second })
            )
        }
        TitleInfo(rows, seasons.sumOf { it.episodes.size }, detail?.item?.genres.orEmpty().ifEmpty { items.first().genres }, detail?.synopsis.orEmpty(), detail?.item?.rating.orEmpty())
    }
}

/**
 * New titles that wait for the admin. The phones decide by themselves from "waiting" in the settings
 * (see [Waiting] in the servers' code); this collects the titles and writes what the admin decided.
 */
internal class WaitAdmin(
    private val context: Context, private val store: AdminStore,
    private val load: suspend () -> Pair<String, String>, private val save: suspend (String) -> Unit,
    private val loadLog: suspend () -> String?, private val saveLog: suspend (String) -> Unit,
    private val now: () -> Long = System::currentTimeMillis
) {
    constructor(context: Context, store: AdminStore, repo: ConfigRepo) : this(context, store, { repo.load() }, { repo.save(it) }, { repo.loadExtra(LOG) }, { repo.saveExtra(LOG, it) })

    // ---------- Seen ----------

    private val prefs get() = context.getSharedPreferences("cinedor_admin_waiting", Context.MODE_PRIVATE)

    /**
     * Servers 1, 3 and 7 list what is popular, not what is new, so an old film can turn up there any day.
     * Only a film or series that came out in the last two months counts as new on them; an old one stays in the app.
     */
    private fun isNew(m: MediaItem): Boolean {
        if (TitleVersions.serverOf(m) !in setOf(1, 3, 7) || m.addedAt > 0) return true
        val day = AddedTime.parseDay(m.releaseDate)
        if (day > 0) return day in now() - 60 * DAY_MS..now()
        return (m.year.take(4).toIntOrNull() ?: 0) >= java.util.Calendar.getInstance().apply { timeInMillis = now() - 30 * DAY_MS }.get(java.util.Calendar.YEAR)
    }

    /**
     * When each copy was first noticed. What a server had the first time it was read counts as old,
     * so switching this on, or adding a server, never fills the page with old titles.
     */
    private fun notice(all: Map<Int, List<MediaItem>>): Map<String, Long> = synchronized(LOCK) {
        val seen = runCatching { JSONObject(prefs.getString("seen", "{}") ?: "{}") }.getOrDefault(JSONObject())
        val known = prefs.getStringSet("servers", emptySet()).orEmpty()
        val out = HashMap<String, Long>()
        all.forEach { (n, list) ->
            // An 18+ list may answer later than the others: it has its own "first time".
            list.groupBy { Waiting.isAdult(it) }.forEach { (adult, part) ->
                val first = "$n${if (adult) "a" else ""}" !in known
                part.forEach { m -> val k = Waiting.copyKey(m); if (!seen.has(k)) seen.put(k, if (first || !isNew(m)) 0L else now()); out[k] = seen.optLong(k) }
            }
        }
        if (seen.length() > 8000) seen.keys().asSequence().toList().sortedBy { seen.optLong(it) }.filter { it !in out }.take(seen.length() - 8000).forEach { seen.remove(it) }
        prefs.edit().putString("seen", seen.toString())
            .putStringSet("servers", known + all.flatMap { (n, l) -> l.map { "$n${if (Waiting.isAdult(it)) "a" else ""}" }.distinct() }).apply()
        out
    }

    // ---------- Cards ----------

    class Found(val cards: List<WaitCard>, val servers: Set<Int>)

    /** [had] = the servers' newest titles when they were just read. */
    suspend fun find(config: JSONObject?, had: Map<Int, List<MediaItem>>? = null): Found {
        val all = had ?: WaitSource.now.newest(config)
        val seen = notice(all)
        return Found(cards(all.values.flatten(), seen, rules(config)), all.keys)
    }

    /** The same titles after a change of the settings, without asking the servers again. */
    fun again(cards: List<WaitCard>, config: JSONObject?): List<WaitCard> {
        val r = rules(config)
        return cards.map { c -> WaitCard(c.copies.map { WaitCopy(it.item, it.seen, Waiting.state(it.item, r, it.seen)) }, c.extra) }
    }

    private fun cards(items: List<MediaItem>, seen: Map<String, Long>, r: Waiting.Rules): List<WaitCard> =
        items.distinctBy { it.source + it.id }.groupBy { Waiting.key(it) }.mapNotNull { (_, same) ->
            val copies = same.map { m -> val s = seen[Waiting.copyKey(m)] ?: 0L; WaitCopy(m, s, Waiting.state(m, r, s)) }.distinctBy { it.key }
            val fresh = copies.filter { it.came >= r.since && it.came > 0 }
            if (fresh.isEmpty()) null else WaitCard(fresh, fresh.size < copies.size)
        }.sortedByDescending { it.came }

    // ---------- Changes ----------

    /** Changes the newest settings only where [edit] does, so nothing another moderator saved is lost. */
    suspend fun change(cs: ConfigState?, edit: (JSONObject) -> Unit) = gate.withLock {
        val (from, text) = load()
        if (from != "Firebase" && from != "new") throw AdminException("Couldn't read the newest settings. Nothing was saved. Try again.")
        val fresh = JSONObject(text)
        edit(fresh); tidy(fresh)
        save(fresh.toString(2))
        // Unsaved changes of other pages stay as they are.
        if (cs != null) { cs.config?.let { edit(it); tidy(it) }; cs.tick++ }
    }

    private fun box(c: JSONObject): JSONObject = c.optJSONObject("waiting") ?: JSONObject().also { c.put("waiting", it) }
    private fun JSONObject.part(n: String): JSONObject = optJSONObject(n) ?: JSONObject().also { put(n, it) }

    /** Decisions that no longer change anything are dropped, so the settings stay small. */
    private fun tidy(c: JSONObject) {
        val w = c.optJSONObject("waiting") ?: return
        val old = (now() - Waiting.LONGEST - DAY_MS) / 1000
        for (n in listOf("ok", "held", "at")) w.optJSONObject(n)?.let { m -> m.keys().asSequence().toList().filter { m.optLong(it) < old }.forEach(m::remove) }
        w.optJSONObject("no")?.let { m -> if (m.length() > 1500) m.keys().asSequence().toList().sortedBy { m.optLong(it) }.take(m.length() - 1500).forEach(m::remove) }
    }

    fun turnOn(c: JSONObject) { box(c).apply { put("on", true); put("since", now()); if (!has("auto")) put("auto", true); if (!has("minutes")) put("minutes", 5); if (!has("day")) put("day", true) } }
    fun set(c: JSONObject, name: String, value: Any) { box(c).put(name, value) }
    fun setServer(c: JSONObject, id: String, auto: Boolean) { box(c).part("servers").put(id, if (auto) "auto" else "hand") }

    private fun names(card: WaitCard): List<String> = card.copies.map { Waiting.key(it.item) }.distinct()
    private fun clear(w: JSONObject, card: WaitCard) = (names(card) + card.copies.map { it.key }).forEach { k -> listOf("ok", "at", "no", "held").forEach { w.optJSONObject(it)?.remove(k) } }

    /** Lets a title in now, or at [at]. Only the new copies when the app already has the title. */
    fun approve(c: JSONObject, card: WaitCard, at: Long = 0L) {
        val w = box(c); clear(w, card)
        // These sites date a series again with every episode: that copy itself is approved.
        val own = card.copies.filter { card.extra || card.series && it.server in setOf(2, 6) }.map { it.key }
        val all = if (card.extra) own else names(card) + own
        if (at > 0) all.filter { card.extra || it !in own }.forEach { w.part("at").put(it, at / 1000) }
        else all.forEach { w.part("ok").put(it, now() / 1000 + 1) }
    }

    fun leaveOut(c: JSONObject, card: WaitCard, only: List<String> = emptyList()) {
        val w = box(c); if (only.isEmpty()) clear(w, card)
        only.ifEmpty { if (card.extra) card.copies.map { it.key } else names(card) }.forEach { w.part("no").put(it, now() / 1000) }
        if (only.isEmpty() && !card.extra) for (l in listOf("pinned", "carousel")) TitleEdits.setListed(c, l, card.poster(), card.poster(), "", false)
    }

    fun bringBack(c: JSONObject, keys: List<String>) { val w = box(c); keys.forEach { w.optJSONObject("no")?.remove(it) } }

    /** Back to the Waiting page, whatever was decided. */
    fun undo(c: JSONObject, d: WaitDone) {
        val w = box(c)
        (d.keys + d.copies).forEach { k -> listOf("ok", "at", "no").forEach { w.optJSONObject(it)?.remove(k) } }
        d.copies.forEach { w.part("held").put(it, now() / 1000) }
    }

    fun hold(c: JSONObject, copies: List<String>, noVideo: Boolean) {
        val w = box(c); copies.forEach { w.part("held").put(it, now() / 1000) }
        if (noVideo) { val a = w.optJSONArray("noVideoFor") ?: JSONArray(); val old = (0 until a.length()).map { a.optString(it) }; w.put("noVideoFor", JSONArray((copies + old).distinct().take(300))) }
    }
    fun release(c: JSONObject, copies: List<String>) {
        val w = box(c); copies.forEach { w.optJSONObject("held")?.remove(it) }
        w.optJSONArray("noVideoFor")?.let { a -> w.put("noVideoFor", JSONArray((0 until a.length()).map { a.optString(it) }.filter { it !in copies })) }
    }

    fun edit(c: JSONObject, title: String, e: JSONObject?) {
        val all = c.optJSONObject("titleEdits") ?: JSONObject().also { c.put("titleEdits", it) }
        val k = TitleEdits.key(title)
        if (e == null) all.remove(k) else all.put(k, e)
    }

    /** The slider, Cinedor Picks (3 days), the popup and the first place in Recently Added. Never for 18+. */
    fun promote(c: JSONObject, card: WaitCard, p: Promo, at: Long = 0L) {
        if (card.adult) return
        val raw = card.poster(); val shown = TitleEdits.apply(c, raw)
        val caption = TitleEdits.of(c, raw.title)?.optString("caption").orEmpty()
        val from = if (at > 0) at else now()
        fun list(l: String, until: Long) {
            TitleEdits.setListed(c, l, raw, shown, caption, true)
            c.optJSONArray(l)?.optJSONObject(0)?.apply { if (at > 0) put("from", at); if (until > 0) put("until", until) }
        }
        if (p.slider) list("carousel", 0)
        if (p.pin) list("pinned", from + 3 * DAY_MS)
        if (p.first) box(c).let { w -> val a = w.optJSONArray("first") ?: JSONArray(); w.put("first", JSONArray((names(card) + (0 until a.length()).map { a.optString(it) }).distinct().take(12))) }
        if (p.popup) {
            val sp = c.optJSONObject("spotlight") ?: JSONObject().also { c.put("spotlight", it) }
            sp.put("enabled", true).put("id", "spot-" + now()).put("title", shown.title).put("message", caption.ifBlank { shown.overview.take(140) }.ifBlank { "New on Cinedor" })
                .put("image", shown.poster).put("backdrop", shown.backdrop).put("buttonText", "Watch now").put("buttonUrl", raw.appLink()).put("from", at)
        }
    }

    // ---------- History ----------

    suspend fun history(): List<WaitDone> = runCatching { read(loadLog()) }.getOrDefault(emptyList())
    private fun read(text: String?): List<WaitDone> = JSONArray(text?.ifBlank { null } ?: "[]").let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(WaitDone::of) } }

    fun done(card: WaitCard, what: String, only: List<String> = emptyList()) = WaitDone(
        card.name, card.item.posterUrl, what, store.displayName.ifBlank { if (store.isAdmin) "Admin" else "Moderator" }, now(),
        if (only.isEmpty() && !card.extra) names(card) else emptyList(), only.ifEmpty { card.copies.map { it.key } }
    )

    suspend fun note(list: List<WaitDone>) {
        // The history is only for looking back: a change that was saved never fails because of it.
        runCatching { val old = read(loadLog()); saveLog(JSONArray((list + old).take(60).map { it.json() }).toString()) }
    }
    suspend fun forget(d: WaitDone) { runCatching { saveLog(JSONArray(read(loadLog()).filter { it.at != d.at || it.title != d.title }.map { it.json() }).toString()) } }

    // ---------- In the background ----------

    /**
     * Titles of servers that don't say when they came can only be kept back once this app has noticed
     * them: where the admin decides by hand, they are put on hold here. Gives back how many wait.
     */
    suspend fun keepBack(config: JSONObject, cards: List<WaitCard>, cs: ConfigState? = null): Int {
        val r = rules(config)
        val hold = cards.flatMap { it.copies }.filter { it.state.why == Waiting.Why.FREE && !r.autoFor(it.server, Waiting.isAdult(it.item)) && now() - it.came < r.limit }.map { it.key }
        if (hold.isNotEmpty()) change(cs) { hold(it, hold, false) }
        return again(cards, if (hold.isEmpty()) config else JSONObject(config.toString()).also { hold(it, hold, false) }).count { it.waits }
    }

    companion object {
        const val LOG = "waitingLog"
        private val LOCK = Any()
        private val gate = Mutex()
        fun rules(config: JSONObject?): Waiting.Rules = config?.optJSONObject("waiting")?.let { runCatching { Waiting.parse(it) }.getOrNull() } ?: Waiting.Rules()

        /** Sends the notification at [at] from this phone. */
        fun notifyLater(context: Context, at: Long, title: String, body: String, image: String, link: String) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "notify_$link".take(200), ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<NotifyLater>().setInitialDelay((at - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInputData(workDataOf("title" to title.take(200), "body" to body.take(400), "image" to image, "link" to link)).build()
            )
        }
    }
}

class NotifyLater(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val store = AdminStore(applicationContext)
        fun d(n: String) = inputData.getString(n).orEmpty()
        return runCatching { WorkerApi(store, AdminAuth(store)).send(d("title"), d("body"), d("image"), d("link")) }
            .fold({ Result.success() }, { if (runAttemptCount < 3) Result.retry() else Result.failure() })
    }
}
