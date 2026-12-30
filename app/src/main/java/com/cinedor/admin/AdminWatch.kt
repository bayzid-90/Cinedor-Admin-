package com.cinedor.admin

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Runs [AdminWatch.check] in the background about every 15 minutes. */
class AdminWatchWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        runCatching { AdminWatch.check(applicationContext) }
        return Result.success()
    }
}

/**
 * Tells the admin when something new arrives, with a phone notification:
 *  - new feedback and new crash reports from the app
 *  - Premium codes being used
 *  - new users (new phones)
 *  - new titles uploaded on Server 2
 * The first check only remembers what is there now, so old items never cause a flood.
 */
object AdminWatch {
    private const val PREFS = "cinedor_admin_watch"
    private const val CHANNEL = "admin_alerts"
    private const val CHANNEL_NEW = "admin_new_titles"
    private const val DOCS = "https://firestore.googleapis.com/v1/projects/cinedor-60aac/databases/(default)/documents"

    fun schedule(context: Context) {
        val req = PeriodicWorkRequestBuilder<AdminWatchWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("cinedor-admin-watch", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork("cinedor-admin-watch")
    }

    suspend fun check(context: Context) = withContext(Dispatchers.IO) {
        val store = AdminStore(context)
        if (store.refreshToken.isBlank()) return@withContext
        val auth = AdminAuth(store)
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        // title, text, tab the tap opens
        val messages = mutableListOf<Triple<String, String, String>>()
        var later: (suspend () -> Unit)? = null

        // 1. Feedback and crash reports (newest first).
        if (store.can("feedback")) runCatching {
            val seen = p.getString("feedback_at", null)
            // Only what is new: this runs every 15 minutes, and each message read counts for Firebase's free limit.
            val list = CloudAdmin(auth).newFeedback(seen)
            val newest = list.firstOrNull()?.createdAt.orEmpty()
            if (seen != null) {
                val fresh = list.filter { it.createdAt > seen }
                val crashes = fresh.filter { it.category.equals("Crash report", true) }
                val others = fresh - crashes.toSet()
                if (crashes.isNotEmpty()) {
                    messages += Triple(
                        "${crashes.size} new crash report" + (if (crashes.size > 1) "s" else ""),
                        crashes.first().message.lineSequence().firstOrNull().orEmpty().take(120),
                        "feedback"
                    )
                }
                if (others.isNotEmpty()) {
                    messages += Triple(
                        "${others.size} new feedback",
                        "${others.first().category}: ${others.first().message.take(120)}",
                        "feedback"
                    )
                }
            }
            if (newest.isNotBlank()) p.edit().putString("feedback_at", newest).apply()
        }

        // The app's inbox list stays short, whoever sent something.
        if (store.can("notify") && System.currentTimeMillis() - p.getLong("notices_tidy_at", 0L) !in 0 until 6 * 3600_000L) runCatching {
            CloudAdmin(auth).tidyNotices()
            p.edit().putLong("notices_tidy_at", System.currentTimeMillis()).apply()
        }

        // 2. Premium codes used.
        if (store.can("premium")) runCatching {
            val used = count(auth, "codes", JSONObject().put("fieldFilter", JSONObject()
                .put("field", JSONObject().put("fieldPath", "used"))
                .put("op", "EQUAL")
                .put("value", JSONObject().put("booleanValue", true))))
            val seen = p.getLong("codes_used", -1L)
            if (seen >= 0 && used > seen) messages += Triple("Premium code used", "${used - seen} code(s) activated. Total used: $used", "")
            p.edit().putLong("codes_used", used).apply()
        }

        // 3. New users (phones that opened the app).
        if (store.can("users")) runCatching {
            val n = count(auth, "devices", RealPhones.only)
            val seen = p.getLong("devices", -1L)
            if (seen >= 0 && n > seen) messages += Triple("${n - seen} new user" + (if (n - seen > 1) "s" else ""), "Total users: $n", "")
            p.edit().putLong("devices", n).apply()
        }

        // 4 + 5. New movies / series on Server 2 (newest uploads) and Server 1 (last 24 hours).
        //        A title is known by its cleaned-up name, so a new web address or the same title
        //        on both servers never counts twice. Each new title gets ONE notification.
        val newTitles = mutableListOf<Pair<PosterItem, Int>>()
        runCatching {
            val base = server2Url()
            val s2 = if (base.startsWith("https://")) runCatching { Server2Posters.newest(base) }.getOrDefault(emptyList()) else emptyList()
            val s1 = runCatching { CinedorCatalog.latest() }.getOrDefault(emptyList())
            val all = (s2.map { it to 2 } + s1.map { it to 1 }).filter { titleKey(it.first.title).isNotBlank() }
            if (all.isNotEmpty()) {
                // Server 1's list changed from Trending to the real newest titles: the first time, its titles
                // are only remembered (no burst of alerts for titles that are not new).
                val firstNewest = !p.getBoolean("s1_newest_seeded", false) && s1.isNotEmpty()
                // Server 2 had no link before (nothing came from it): its titles now are only remembered.
                val firstS2 = !p.getBoolean("s2_seeded", false) && s2.isNotEmpty()
                val seen = p.getStringSet("title_keys", null)?.let { keys ->
                    keys + (if (firstNewest) s1.map { titleKey(it.title) } else emptyList()) + (if (firstS2) s2.map { titleKey(it.title) } else emptyList())
                }
                if (firstNewest) p.edit().putBoolean("s1_newest_seeded", true).apply()
                if (firstS2) p.edit().putBoolean("s2_seeded", true).apply()
                if (seen != null) {
                    newTitles += all.filter { titleKey(it.first.title) !in seen }.distinctBy { titleKey(it.first.title) }
                }
                val keep = ((seen ?: emptySet()) + all.map { titleKey(it.first.title) }).toList().takeLast(4000).toSet()
                p.edit().putStringSet("title_keys", keep).apply()
            }
        }
        // Download counter for "Downloads today" on the admin Home screen.
        runCatching { DownloadCounter.stats(context) }
        rememberFirstSeen(context, keysOf(newTitles))

        // 6. Titles that wait for a hand ("Waiting" page).
        if (store.can("popups")) runCatching {
            val repo = ConfigRepo(store, WorkerApi(store, auth), auth)
            val (from, text) = repo.load()
            val config = JSONObject(text)
            val desk = WaitAdmin(context, store, repo)
            // Cinedor Ultra is looked after by the owner's phone only, so the servers aren't asked by every moderator.
            val ultra = from == "Firebase" && store.isAdmin && UltraAdmin.on(config)
            val newest = if (ultra || from == "Firebase" && WaitAdmin.rules(config).on) WaitSource.now.newest(config) else emptyMap()
            if (from == "Firebase" && WaitAdmin.rules(config).on) {
                val cards = desk.find(config, newest).cards
                val local = ConfigState().also { it.config = config }
                desk.keepBack(config, cards, local)
                val hand = desk.again(cards, local.config).filter { it.waits && it.why != com.example.data.remote.Waiting.Why.SET_TIME }
                    .filter { c -> c.copies.any { !WaitAdmin.rules(config).autoFor(it.server, c.adult) } }
                val told = p.getStringSet("waiting_told", emptySet()).orEmpty()
                val fresh = hand.filter { it.key !in told }
                if (fresh.isNotEmpty()) messages += Triple("${hand.size} waiting for you", fresh.filter { !it.adult }.take(3).joinToString(", ") { it.name }.ifBlank { "Open Waiting to look at them" }, "waiting")
                p.edit().putStringSet("waiting_told", hand.map { it.key }.toSet()).apply()
            }
            // 7. 2K and 4K videos for Cinedor Ultra, after the messages are out.
            if (ultra) later = { UltraAdmin(context, desk, repo).round(config, newest, 30, 6 * 60_000L) }
        }

        messages.forEachIndexed { i, (title, text, tab) ->
            AdminInbox.addAlert(context, title, text)
            notify(context, 4100 + i, title, text, tab)
        }
        newTitles.forEach { (item, server) -> AdminInbox.addTitle(context, item, server) }
        notifyDaily(context, newTitles)
        runCatching { later?.invoke() }
    }

    /**
     * A title's name without brackets ("[Ep 1-6]", "(Hindi)"), year and punctuation: the same
     * title gets the same key on both servers and after a new web address.
     */
    fun titleKey(title: String): String = title.lowercase()
        .replace(Regex("\\[[^\\]]*\\]|\\([^)]*\\)"), " ")
        .replace(Regex("\\b(19|20)\\d{2}\\b"), " ")
        .replace(Regex("[^a-z0-9\\u0980-\\u09ff]+"), " ")
        .trim()

    /** Same key the New tab uses for a title (one per title, whatever server or address). */
    @Suppress("UNUSED_PARAMETER")
    fun newKey(item: PosterItem, server: Int): String = "t:" + titleKey(item.title)

    private fun keysOf(list: List<Pair<PosterItem, Int>>): List<String> = list.map { newKey(it.first, it.second) }

    /** When each title was first noticed ("added 12 min ago" in the New tab). */
    fun rememberFirstSeen(context: Context, keys: List<String>) {
        if (keys.isEmpty()) return
        val prefs = context.getSharedPreferences("cinedor_admin_new", Context.MODE_PRIVATE)
        val map = runCatching { JSONObject(prefs.getString("first_seen", "{}") ?: "{}") }.getOrDefault(JSONObject())
        val now = System.currentTimeMillis()
        keys.forEach { if (!map.has(it)) map.put(it, now) }
        // Keep the newest 3000 entries.
        if (map.length() > 3000) {
            val sorted = map.keys().asSequence().toList().sortedBy { map.optLong(it) }
            sorted.take(map.length() - 3000).forEach { map.remove(it) }
        }
        prefs.edit().putString("first_seen", map.toString()).apply()
    }

    fun firstSeen(context: Context): Map<String, Long> {
        val prefs = context.getSharedPreferences("cinedor_admin_new", Context.MODE_PRIVATE)
        val map = runCatching { JSONObject(prefs.getString("first_seen", "{}") ?: "{}") }.getOrDefault(JSONObject())
        return map.keys().asSequence().associateWith { map.optLong(it) }
    }

    /**
     * ONE notification for the whole day: how many new movies and series came on each server
     * today ("Today 200 new titles"). It is the same notification, updated quietly as more come;
     * no posters. A new day starts the count again.
     */
    private fun notifyDaily(context: Context, titles: List<Pair<PosterItem, Int>>) {
        if (titles.isEmpty()) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val fresh = p.getString("day", null) != today
        val day = if (fresh) JSONObject() else runCatching { JSONObject(p.getString("day_counts", "{}") ?: "{}") }.getOrDefault(JSONObject())
        fun add(k: String, n: Int) { day.put(k, day.optInt(k) + n) }
        titles.forEach { (item, server) ->
            val series = item.type == "Series" || item.type.contains("tv", true)
            add("total", 1); add(if (series) "series" else "movies", 1); add("s$server", 1)
        }
        val names = (titles.map { it.first.title } + (day.optJSONArray("last")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList())).take(5)
        day.put("last", JSONArray(names))
        p.edit().putString("day", today).putString("day_counts", day.toString()).apply()

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_NEW, "New movies & series", NotificationManager.IMPORTANCE_DEFAULT))
        }
        // The old one-per-title notifications are cleared, so only the day's summary stays.
        runCatching { nm.activeNotifications.filter { it.id >= 5000 || it.id == 4999 }.forEach { nm.cancel(it.id) } }
        val total = day.optInt("total")
        val title = "আজ নতুন $total টা মুভি ও সিরিজ এসেছে"
        val parts = listOf(
            "মুভি ${day.optInt("movies")} · সিরিজ ${day.optInt("series")}",
            listOf(1, 2).filter { day.optInt("s$it") > 0 }.joinToString(" · ") { "Server $it: ${day.optInt("s$it")}" }
        ).filter { it.isNotBlank() }
        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        parts.forEach { style.addLine(it) }
        if (names.isNotEmpty()) style.addLine("সর্বশেষ: " + names.joinToString(", ").take(120))
        val n = NotificationCompat.Builder(context, CHANNEL_NEW)
            .setSmallIcon(R.drawable.ic_launcher_logo_mono)
            .setContentTitle(title)
            .setContentText(parts.joinToString(" | "))
            .setStyle(style)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setContentIntent(openTab(context, 4998, "new"))
            .build()
        runCatching { nm.notify(4998, n) }
    }

    /**
     * (No longer used: replaced by [notifyDaily].) One notification per new title, with its poster, stacked in one group: the admin can open
     * the group and see every title one by one. At most 10 at a time; the rest are counted in the
     * group summary and listed in the New tab.
     */
    private fun notifyTitles(context: Context, titles: List<Pair<PosterItem, Int>>) {
        if (titles.isEmpty()) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_NEW, "New movies & series", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val group = "cinedor_new_titles"
        titles.take(10).forEach { (item, server) ->
            val series = item.type == "Series" || item.type.contains("tv", true)
            val title = item.title
            val text = (if (series) "New series" else "New movie") + " · Server $server" + (if (item.year.isNotBlank() && item.year !in item.title) " · ${item.year}" else "") +
                " · tap to send it to users"
            val poster = runCatching { smallBitmap(item.poster.ifBlank { item.backdrop }) }.getOrNull()
            val id = 5000 + (newKey(item, server).hashCode() and 0x3FFFFFF)
            val b = NotificationCompat.Builder(context, CHANNEL_NEW)
                .setSmallIcon(R.drawable.ic_launcher_logo_mono)
                .setContentTitle(title)
                .setContentText(text)
                .setGroup(group)
                .setAutoCancel(true)
                .setContentIntent(openTitle(context, id, item, server))
            if (poster != null) {
                b.setLargeIcon(poster)
                b.setStyle(NotificationCompat.BigPictureStyle().bigPicture(poster).bigLargeIcon(null as android.graphics.Bitmap?).setSummaryText(text))
            }
            runCatching { nm.notify(id, b.build()) }
        }
        val more = titles.size - minOf(titles.size, 10)
        val summary = NotificationCompat.Builder(context, CHANNEL_NEW)
            .setSmallIcon(R.drawable.ic_launcher_logo_mono)
            .setContentTitle("${titles.size} new title" + (if (titles.size > 1) "s" else "") + " on Cinedor")
            .setContentText(if (more > 0) "+$more more in the New tab" else "Open to see them one by one")
            .setStyle(NotificationCompat.InboxStyle().also { st -> titles.take(6).forEach { st.addLine(it.first.title) } })
            .setGroup(group)
            .setGroupSummary(true)
            .setAutoCancel(true)
            .setContentIntent(openTab(context, 4999, "new"))
            .build()
        runCatching { nm.notify(4999, summary) }
    }

    /** Tapping a new-title alert opens THAT title (its card in the New tab, ready to send). */
    private fun openTitle(context: Context, code: Int, item: PosterItem, server: Int): PendingIntent = PendingIntent.getActivity(
        context, code,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("open_tab", "new")
            .putExtra("open_server", server)
            .putExtra("open_title", item.title)
            .putExtra("open_year", item.year)
            .putExtra("open_type", item.type)
            .putExtra("open_poster", item.poster)
            .putExtra("open_backdrop", item.backdrop)
            .putExtra("open_overview", item.overview)
            .putExtra("open_cid", item.cid)
            .putExtra("open_src", item.src)
            .putExtra("open_path", item.path),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun openTab(context: Context, code: Int, tab: String): PendingIntent = PendingIntent.getActivity(
        context, code,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("open_tab", tab),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** Poster for a notification, decoded small (notifications can't carry big pictures). */
    private fun smallBitmap(url: String): android.graphics.Bitmap? {
        if (!url.startsWith("http")) return null
        val r = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 10000
        }
        val bytes = try {
            if (r.responseCode !in 200..299) return null
            r.inputStream.use { it.readBytes() }
        } finally {
            r.disconnect()
        }
        if (bytes.size > 6 * 1024 * 1024) return null
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= 600 || bounds.outHeight / (sample * 2) >= 600) sample *= 2
        return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Number of documents in a collection (optionally filtered), using Firestore's count query. */
    private fun count(auth: AdminAuth, collection: String, where: JSONObject?): Long {
        val sq = JSONObject().put("from", JSONArray().put(JSONObject().put("collectionId", collection)))
        if (where != null) sq.put("where", where)
        val body = JSONObject().put(
            "structuredAggregationQuery",
            JSONObject().put("structuredQuery", sq)
                .put("aggregations", JSONArray().put(JSONObject().put("alias", "n").put("count", JSONObject())))
        )
        val r = http("$DOCS:runAggregationQuery", "POST", body.toString(), headers = mapOf("Authorization" to "Bearer " + auth.token()))
        if (r.code !in 200..299) throw AdminException("count failed ${r.code}")
        val res = JSONArray(r.body).optJSONObject(0)?.optJSONObject("result")
        return res?.optJSONObject("aggregateFields")?.optJSONObject("n")?.optString("integerValue")?.toLongOrNull() ?: 0L
    }

    /** Server 2 link from the app settings (Firestore config/app, readable by everyone). */
    private fun server2Url(): String {
        val r = http("$DOCS/config/app")
        if (r.code !in 200..299) return Server2Posters.DEFAULT
        val json = JSONObject(r.body).optJSONObject("fields")?.optJSONObject("json")?.optString("stringValue").orEmpty()
        val saved = runCatching { JSONObject(json).optString("server2Url").split(',').first().trim().trimEnd('/') }.getOrDefault("")
        return saved.ifBlank { Server2Posters.DEFAULT }
    }

    private fun notify(context: Context, id: Int, title: String, text: String, tab: String = "") {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Admin alerts", NotificationManager.IMPORTANCE_HIGH))
        }
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                // New movies/series open the "New" tab; feedback and crashes open Feedback.
                .putExtra("open_tab", tab),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_logo_mono)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        nm.notify(id, n)
    }
}
