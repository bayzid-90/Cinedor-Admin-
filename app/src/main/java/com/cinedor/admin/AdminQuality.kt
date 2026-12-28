package com.cinedor.admin

import com.example.data.model.MediaCategoryType
import com.example.data.model.MediaItem
import com.example.data.model.SeasonInfo
import com.example.data.model.StreamOption
import com.example.data.remote.CinePulseApiClient
import com.example.data.remote.ConsoleSource
import com.example.data.remote.MovieBoxDirectClient
import com.example.data.remote.QualityPlan
import com.example.data.remote.Server3Client
import com.example.data.remote.Server4Client
import com.example.data.remote.Server5Client
import com.example.data.remote.Server6Client
import com.example.data.remote.Server7Client
import com.example.data.remote.StreamHttp
import com.example.data.remote.TitleVersions
import com.example.data.remote.TrueSound
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

/** One quality of one server: every link the server gives for it is behind this row. */
data class QualityRow(
    val key: String,
    val server: Int,
    val quality: String,
    val language: String,
    val size: String,
    val watch: QualityPlan.Watch,
    val save: QualityPlan.Save,
    val links: List<StreamOption>
) {
    val canWatch get() = watch != QualityPlan.Watch.NO
    val canSave get() = save != QualityPlan.Save.NO
}

/** What the admin arranged for a movie, a whole series ("all") or one episode ("s1e2"). */
data class QualityOrder(
    val play: List<String> = emptyList(),
    val playOff: Set<String> = emptySet(),
    val save: List<String> = emptyList(),
    val saveOff: Set<String> = emptySet()
) {
    fun json(): JSONObject = JSONObject().put("play", JSONArray(play)).put("playOff", JSONArray(play.filter { it in playOff }))
        .put("save", JSONArray(save)).put("saveOff", JSONArray(save.filter { it in saveOff }))
}

/** Reads and writes the "quality" part of the settings, and turns links into rows. */
object QualityPlans {

    fun rows(links: List<StreamOption>): List<QualityRow> = links.groupBy { QualityPlan.key(it) }.map { (key, same) ->
        QualityRow(
            key = key,
            server = QualityPlan.serverOf(same.first()),
            quality = QualityPlan.qualityName(same.first()),
            language = QualityPlan.languageOf(same.first()),
            size = same.firstNotNullOfOrNull { l -> sizeText(l.sizeText).takeIf { it.isNotBlank() } }.orEmpty(),
            // The best of its links: one that plays in our player wins over a web page.
            watch = same.minOf { QualityPlan.watch(it) },
            save = same.minOf { QualityPlan.save(it) },
            links = same
        )
    }.filter { it.canWatch || it.canSave }

    /** "1395864371" → "1.3 GB"; text that already says it stays. */
    fun sizeText(raw: String): String {
        val b = raw.trim().toLongOrNull() ?: return raw.trim()
        return when {
            b <= 0 -> ""
            b >= 1L shl 30 -> String.format(java.util.Locale.US, "%.1f GB", b / (1L shl 30).toDouble())
            else -> "${(b shr 20).coerceAtLeast(1)} MB"
        }
    }

    /** The saved order with today's rows: rows the admin hasn't seen yet come last. */
    fun start(rows: List<QualityRow>, saved: QualityOrder?): QualityOrder {
        val play = rows.filter { it.canWatch }.map { it.key }
        val save = rows.filter { it.canSave }
            .sortedWith(compareByDescending<QualityRow> { QualityPlan.valueOf(it.quality) }.thenBy { it.server }).map { it.key }
        if (saved == null) return QualityOrder(play, emptySet(), save, emptySet())
        return QualityOrder((saved.play + play).distinct(), saved.playOff, (saved.save + save).distinct(), saved.saveOff)
    }

    private fun key(title: String) = QualityPlan.titleKey(title)

    fun entry(config: JSONObject?, title: String): JSONObject? = config?.optJSONObject("quality")?.optJSONObject(key(title))

    fun saved(config: JSONObject?, title: String, part: String): QualityOrder? =
        entry(config, title)?.optJSONObject(part)?.let { r ->
            QualityPlan.ruleOf(r).let { QualityOrder(it.play, it.playOff, it.save, it.saveOff) }
        }

    /** Puts (or with null removes) one part of a title's plan. */
    fun put(config: JSONObject, item: MediaItem, series: Boolean, part: String, order: QualityOrder?) {
        val all = config.optJSONObject("quality") ?: JSONObject().also { config.put("quality", it) }
        val k = key(item.title)
        val t = all.optJSONObject(k) ?: JSONObject()
        if (order == null) t.remove(part) else {
            about(t, item, series)
            t.put(part, order.json())
        }
        if (parts(t).isEmpty()) all.remove(k) else all.put(k, t)
        if (all.length() == 0) config.remove("quality")
    }

    fun parts(t: JSONObject): List<String> = t.keys().asSequence().filter { it != "set" && t.optJSONObject(it) != null }.sorted().toList()

    // ---- Languages set by hand: "sounds", see [TrueSound] ----

    fun sounds(config: JSONObject?, title: String): Map<String, List<String>> =
        config?.optJSONObject("sounds")?.optJSONObject(key(title))?.optJSONObject("set")?.let { s -> s.keys().asSequence().associateWith { TrueSound.names(s.optString(it)) } }.orEmpty()

    /** The languages of one row, for the whole title; none = back to what the video and the server say. */
    fun putSound(config: JSONObject, item: MediaItem, series: Boolean, row: String, languages: List<String>) {
        val all = config.optJSONObject("sounds") ?: JSONObject().also { config.put("sounds", it) }
        val k = key(item.title)
        val t = all.optJSONObject(k) ?: JSONObject()
        val set = t.optJSONObject("set") ?: JSONObject()
        if (languages.isEmpty()) set.remove(row) else set.put(row, languages.joinToString(" + "))
        if (set.length() == 0) all.remove(k) else all.put(k, about(t, item, series).put("set", set))
        if (all.length() == 0) config.remove("sounds")
    }

    private fun about(t: JSONObject, item: MediaItem, series: Boolean) =
        t.put("title", TitleVersions.searchName(item.title).ifBlank { item.title }).put("year", item.year).put("series", series)
            .put("poster", item.posterUrl).put("id", item.id).put("src", item.source).put("path", item.detailPath)

    /** Every title the admin changed, to open again. */
    fun changed(config: JSONObject?): List<Pair<MediaItem, JSONObject>> {
        val all = JSONObject()
        for (name in listOf("sounds", "quality")) config?.optJSONObject(name)?.let { o -> o.keys().forEach { all.put(it, o.optJSONObject(it)) } }
        return all.keys().asSequence().mapNotNull { k ->
            val t = all.optJSONObject(k) ?: return@mapNotNull null
            MediaItem(
                id = t.optString("id"), title = t.optString("title").ifBlank { k }, posterUrl = t.optString("poster"),
                mediaType = if (t.optBoolean("series")) MediaCategoryType.SERIES else MediaCategoryType.MOVIE,
                source = t.optString("src").ifBlank { "moviebox" }, year = t.optString("year"), detailPath = t.optString("path")
            ) to t
        }.sortedBy { it.first.title }.toList()
    }

    /** False when the Servers page has this one switched off (users don't get its links). */
    fun serverOn(config: JSONObject?, server: Int): Boolean {
        val on = config?.optJSONObject("serversOn")
        return when (server) {
            3 -> on?.optBoolean("server3", true) ?: true
            4 -> on?.optBoolean("server4", false) ?: false
            5 -> on?.optBoolean("server5", false) ?: false
            6 -> on?.optBoolean("server6", true) ?: true
            7 -> on?.optBoolean("server7", true) ?: true
            else -> true
        }
    }
}

/** The servers themselves, asked with the phone app's own code from this phone. Tests replace [now]. */
interface QualitySource {
    suspend fun search(text: String): List<MediaItem>
    suspend fun seasons(item: MediaItem): List<SeasonInfo>
    suspend fun links(item: MediaItem, movie: Boolean, season: Int, episode: Int): List<StreamOption>
    suspend fun check(link: StreamOption): Checked

    /** The languages the phones show for each row, worked out the way they do; missing = nobody knows. */
    suspend fun languages(item: MediaItem, rows: List<QualityRow>): Map<String, List<String>> {
        TrueSound.open(item)
        TrueSound.askFilm(item)
        TrueSound.look(rows.mapNotNull { it.links.firstOrNull() }, most = 30)
        return rows.associate { it.key to TrueSound.of(it.links.first()) }.filterValues { it.isNotEmpty() }
    }

    /** [ok] null = can't be told from here. */
    data class Checked(val ok: Boolean?, val note: String, val size: String = "")

    companion object {
        @Volatile var now: QualitySource = Servers

        /** Points the servers' code at the addresses of the Admin settings, with every server on (also the ones users don't get). */
        fun setUp(config: JSONObject?) {
            val c = JSONObject((config ?: JSONObject()).toString())
            // Titles keep the names the servers give, and links their own order.
            c.remove("titleEdits"); c.remove("quality"); c.remove("waiting"); c.remove("sounds")
            ConsoleSource.parse(c.toString())
            Server3Client.allowed = true
            Server4Client.allowed = true
            Server5Client.allowed = true
            Server6Client.allowed = true
            Server7Client.allowed = true
        }
    }
}

internal object Servers : QualitySource {
    private val api by lazy { CinePulseApiClient() }

    override suspend fun search(text: String) = withContext(Dispatchers.IO) {
        api.search(text, 1, com.example.data.model.ContentSource.ALL, safeMode = false).filter { it.title.isNotBlank() }
    }

    override suspend fun seasons(item: MediaItem) = withContext(Dispatchers.IO) {
        api.getDetails(item, safeMode = false).seasons.filter { it.episodes.isNotEmpty() }.sortedBy { it.seasonNumber }
    }

    override suspend fun links(item: MediaItem, movie: Boolean, season: Int, episode: Int) = withContext(Dispatchers.IO) {
        api.getStreams(item, movie, season, episode, forceRefresh = true).first
    }

    /** Asks for the first bytes only, the way the app would. */
    override suspend fun check(link: StreamOption): QualitySource.Checked = withContext(Dispatchers.IO) {
        val page = QualityPlan.watch(link) == QualityPlan.Watch.WEB_PAGE || (link.url.isBlank() || QualityPlan.save(link) == QualityPlan.Save.SITE_PAGE)
        try {
            val r = Request.Builder().url(if (page) link.downloadPage.ifBlank { link.url } else link.url)
                .header("User-Agent", MovieBoxDirectClient.CHROME_USER_AGENT)
            if (!page) {
                StreamHttp.requestHeaders(link).forEach { (k, v) -> r.header(k, v) }
                r.header("User-Agent", StreamHttp.userAgent(link))
                if (QualityPlan.isFile(link)) r.header("Range", "bytes=0-1")
            }
            StreamHttp.client.newCall(r.build()).execute().use { a ->
                val type = a.header("Content-Type").orEmpty().lowercase()
                when {
                    // The page's own guard stops programs; a real browser page may still open.
                    page && a.code in setOf(403, 429, 503) -> QualitySource.Checked(null, "Can't tell from here (${a.code})")
                    !a.isSuccessful -> QualitySource.Checked(false, "Doesn't open (${a.code})")
                    page -> QualitySource.Checked(true, "Opens")
                    "text/html" in type -> QualitySource.Checked(false, "Not a video")
                    else -> QualitySource.Checked(true, "Works", a.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()?.toString().orEmpty())
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            QualitySource.Checked(false, "No answer")
        }
    }
}
