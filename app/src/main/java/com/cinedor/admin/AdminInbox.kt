package com.cinedor.admin

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** One saved alert: a new title (with poster) or a text alert (feedback, crash, users…). */
data class InboxEntry(
    val at: Long,
    val kind: String,            // "title" or "alert"
    val title: String,
    val text: String,
    val server: Int = 0,
    val type: String = "",
    val year: String = "",
    val poster: String = "",
    val backdrop: String = "",
    val overview: String = "",
    val cid: String = "",
    val src: String = "",
    val path: String = ""
) {
    fun toPoster(): PosterItem = PosterItem(
        id = (path + title).hashCode().toLong(), title = title, year = year, type = type,
        poster = poster, backdrop = backdrop, overview = overview, rating = 0.0,
        cid = cid, src = src, path = path
    )
}

/**
 * The admin app's notification box: every alert the background check sends is also kept here
 * (newest first, up to 300), so nothing is lost when a phone notification is swiped away.
 */
object AdminInbox {
    private const val PREFS = "cinedor_admin_inbox"

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun all(c: Context): List<InboxEntry> = runCatching {
        val arr = JSONArray(prefs(c).getString("items", "[]"))
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            InboxEntry(
                at = o.optLong("at"), kind = o.optString("kind", "alert"), title = o.optString("title"),
                text = o.optString("text"), server = o.optInt("server"), type = o.optString("type"),
                year = o.optString("year"), poster = o.optString("poster"), backdrop = o.optString("backdrop"),
                overview = o.optString("overview"), cid = o.optString("cid"), src = o.optString("src"), path = o.optString("path")
            )
        }
    }.getOrDefault(emptyList())

    @Synchronized
    private fun save(c: Context, list: List<InboxEntry>) {
        val arr = JSONArray()
        list.take(300).forEach { e ->
            arr.put(
                JSONObject().put("at", e.at).put("kind", e.kind).put("title", e.title).put("text", e.text)
                    .put("server", e.server).put("type", e.type).put("year", e.year).put("poster", e.poster)
                    .put("backdrop", e.backdrop).put("overview", e.overview).put("cid", e.cid).put("src", e.src).put("path", e.path)
            )
        }
        prefs(c).edit().putString("items", arr.toString()).apply()
    }

    fun addTitle(c: Context, item: PosterItem, server: Int) {
        val e = InboxEntry(
            at = System.currentTimeMillis(), kind = "title", title = item.title,
            text = (if (item.type == "Series" || item.type.contains("tv", true)) "New series" else "New movie") + " · Server $server",
            server = server, type = item.type, year = item.year, poster = item.poster, backdrop = item.backdrop,
            overview = item.overview, cid = item.cid, src = item.src, path = item.path
        )
        save(c, listOf(e) + all(c).filterNot { it.kind == "title" && AdminWatch.titleKey(it.title) == AdminWatch.titleKey(item.title) })
    }

    fun addAlert(c: Context, title: String, text: String) {
        save(c, listOf(InboxEntry(System.currentTimeMillis(), "alert", title, text)) + all(c))
    }

    fun remove(c: Context, e: InboxEntry) = save(c, all(c).filterNot { it.at == e.at && it.title == e.title })

    fun clear(c: Context) = save(c, emptyList())

    /** Entries newer than the last time the box was opened (the bell's number). */
    fun unread(c: Context): Int {
        val seen = prefs(c).getLong("seen_at", 0L)
        return all(c).count { it.at > seen }
    }

    fun markRead(c: Context) = prefs(c).edit().putLong("seen_at", System.currentTimeMillis()).apply()

    /** Downloads a poster and saves it in the phone's Gallery (Pictures/Cinedor). */
    suspend fun savePoster(c: Context, url: String, name: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            if (!url.startsWith("http")) return@runCatching false
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 20000
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            val bytes = try {
                if (conn.responseCode !in 200..299) return@runCatching false
                conn.inputStream.use { it.readBytes() }
            } finally {
                conn.disconnect()
            }
            val png = bytes.size > 4 && bytes[1] == 'P'.code.toByte() && bytes[2] == 'N'.code.toByte()
            val webp = bytes.size > 12 && String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP"
            val ext = when { png -> "png"; webp -> "webp"; else -> "jpg" }
            val mime = when { png -> "image/png"; webp -> "image/webp"; else -> "image/jpeg" }
            val file = name.replace(Regex("[^A-Za-z0-9\\u0980-\\u09ff _-]"), "").trim().ifBlank { "poster" }.take(60) +
                "_" + System.currentTimeMillis() % 100000 + "." + ext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, file)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Cinedor")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = c.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
                c.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@runCatching false
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                c.contentResolver.update(uri, values, null, null)
            } else {
                // Older Android: the app's own Pictures folder (visible to the gallery after a scan).
                val dir = java.io.File(c.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Cinedor").apply { mkdirs() }
                val f = java.io.File(dir, file).apply { writeBytes(bytes) }
                android.media.MediaScannerConnection.scanFile(c, arrayOf(f.absolutePath), arrayOf(mime), null)
            }
            true
        }.getOrDefault(false)
    }
}
