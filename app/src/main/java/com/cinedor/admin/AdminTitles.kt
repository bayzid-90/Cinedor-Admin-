package com.cinedor.admin

import com.example.data.model.ContentSource
import com.example.data.model.MediaItem
import com.example.data.model.isSeriesLike
import com.example.data.remote.ApiServers
import com.example.data.remote.CinePulseApiClient
import com.example.data.remote.TitleVersions
import com.example.data.remote.Waiting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** One title as the pages of the admin app show it. */
internal fun MediaItem.toPosterItem(): PosterItem = PosterItem(
    id = (source + id).hashCode().toLong(), title = title,
    year = year.take(4).ifBlank { Regex("(19|20)\\d{2}").find(title)?.value.orEmpty() },
    type = if (isSeriesLike) "Series" else "Movie", poster = posterUrl,
    backdrop = backdropUrl.ifBlank { posterUrl }, overview = description, rating = rating.toDoubleOrNull() ?: 0.0,
    cid = id, src = source, path = detailPath
)

/** The server a saved title (pinned, carousel) came from. */
internal fun PosterItem.serverNumber(): Int = TitleVersions.serverOf(MediaItem(id = cid, title = title, source = src.ifBlank { "moviebox" }))

/** The servers users get their titles from: 1 to 7 and the API servers, only the ones that are on. */
internal class TitleServer(val n: Int, val name: String)

internal object TitleServers {
    fun on(config: JSONObject?): List<TitleServer> =
        (1..7).filter { QualityPlans.serverOn(config, it) }.map { TitleServer(it, "Server $it") } +
            apis(config).filter { it.optBoolean("on") && it.optString("link").isNotBlank() }.map { TitleServer(it.optInt("n"), named(it)) }

    fun name(config: JSONObject?, n: Int): String =
        if (n < ApiServers.FIRST) "Server $n" else apis(config).firstOrNull { it.optInt("n") == n }?.let { named(it) } ?: "API $n"

    /** An API without a "new list" link can't say which titles it has. */
    fun canList(config: JSONObject?, n: Int): Boolean =
        n < ApiServers.FIRST || apis(config).any { it.optInt("n") == n && it.optString("news").isNotBlank() }

    private fun named(o: JSONObject) = o.optString("name").trim().ifBlank { "API ${o.optInt("n")}" }
    private fun apis(config: JSONObject?): List<JSONObject> =
        config?.optJSONArray("apiServers")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
            .filter { it.optInt("n") in ApiServers.FIRST..ApiServers.LAST }
}

/** The settings as they are now, for pickers deep inside a page. */
internal val LocalSettings = androidx.compose.runtime.compositionLocalOf<JSONObject?> { null }

/** The titles of every server that is on, without 18+ ones. Replaced in tests. */
internal interface TitleSource {
    /** Server → its newest titles; one that didn't answer is missing. */
    suspend fun newest(config: JSONObject?): Map<Int, List<PosterItem>>
    /** A server's older titles; empty = no more. */
    suspend fun page(config: JSONObject?, server: Int, page: Int): List<PosterItem>
    suspend fun search(config: JSONObject?, text: String): Map<Int, List<PosterItem>>

    /** What Server 1 and 2 have, to show while the others are still searching. */
    suspend fun quick(config: JSONObject?, text: String): Map<Int, List<PosterItem>> = emptyMap()

    companion object { @Volatile var now: TitleSource = EveryServer }
}

internal object EveryServer : TitleSource {
    private val api by lazy { CinePulseApiClient() }

    private fun clean(l: List<MediaItem>) = l.filter { it.title.isNotBlank() && !Waiting.isAdult(it) }.map { it.toPosterItem() }

    override suspend fun newest(config: JSONObject?): Map<Int, List<PosterItem>> = coroutineScope {
        // Server 1's own list is what is popular; its really newest titles come from another one.
        val first = async { withTimeoutOrNull(20_000L) { runCatching { CinedorCatalog.latest() }.getOrNull() }.orEmpty() }
        val all = LiveWait.newest(config, adult = false).mapValues { clean(it.value) }
        val one = first.await().ifEmpty { all[1].orEmpty() }
        (all + (1 to one)).filterValues { it.isNotEmpty() }.toSortedMap()
    }

    override suspend fun page(config: JSONObject?, server: Int, page: Int): List<PosterItem> = withContext(Dispatchers.IO) {
        if (server < ApiServers.FIRST) return@withContext clean(runCatching { LiveWait.page(config, server, page) }.getOrNull().orEmpty())
        if (page > 1) return@withContext emptyList()
        QualitySource.setUp(config)
        clean(ApiServers.all.firstOrNull { it.n == server }?.let { s -> withTimeoutOrNull(15_000L) { runCatching { ApiServers.newest(s) }.getOrNull() } }.orEmpty())
    }

    override suspend fun quick(config: JSONObject?, text: String): Map<Int, List<PosterItem>> = coroutineScope {
        val base = config?.optString("server2Url").orEmpty().split(',').first().trim().ifBlank { Server2Posters.DEFAULT }
        val one = async { runCatching { CinedorCatalog.search(text) }.getOrDefault(emptyList()) }
        val two = async { runCatching { Server2Posters.load(base, text) }.getOrDefault(emptyList()) }
        mapOf(1 to one.await(), 2 to two.await())
    }

    override suspend fun search(config: JSONObject?, text: String): Map<Int, List<PosterItem>> = withContext(Dispatchers.IO) {
        QualitySource.setUp(config)
        val on = TitleServers.on(config).map { it.n }.toSet()
        val found = coroutineScope {
            val servers = async { withTimeoutOrNull(25_000L) { runCatching { api.searchAllCopies(text, 1, ContentSource.ALL, safeMode = false) }.getOrNull() }.orEmpty() }
            // API servers have no search: their new list is looked through.
            val apis = async { withTimeoutOrNull(12_000L) { runCatching { ApiServers.newest() }.getOrNull() }.orEmpty().filter { text.trim().lowercase() in it.title.lowercase() } }
            servers.await() + apis.await()
        }
        found.filterNot { Waiting.isAdult(it) }.groupBy { TitleVersions.serverOf(it) }.filterKeys { it in on }.mapValues { clean(it.value) }
    }
}

/** Takes turns through the servers, so each one is seen near the top. */
internal fun <T> inTurns(lists: Collection<List<T>>): List<T> = buildList {
    for (i in 0 until (lists.maxOfOrNull { it.size } ?: 0)) lists.forEach { l -> l.getOrNull(i)?.let { add(it) } }
}
