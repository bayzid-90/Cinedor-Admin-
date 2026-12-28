package com.cinedor.admin

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

const val ADMIN_UID = "xCbK5jp6PNf8UvTIE4mZYYLhpBj2"
const val DEFAULT_FIREBASE_KEY = "AIzaSyCddEpMsakf5vHeLlHuJLMPUCC50uTYOpY"
/** Cinedor notification / settings worker (Cloudflare). Used when nothing is set in Menu › Settings. */
const val DEFAULT_WORKER = "https://fragrant-dust-19c9.khanbhai19u.workers.dev"

class AdminException(message: String) : Exception(message)

/** Encrypted storage (Android Keystore) for the login session and connection settings. */
class AdminStore(context: Context) {
    private val prefs: SharedPreferences = sharedPrefs(context.applicationContext)

    companion object {
        @Volatile private var cached: SharedPreferences? = null

        /**
         * ONE encrypted settings file for the whole app. The screen and the background check used
         * to open it at the same time, which can break the encryption keys; the app then fell back
         * to an empty file and looked logged out ("kicked out of the admin panel").
         */
        fun sharedPrefs(context: Context): SharedPreferences {
            cached?.let { return it }
            synchronized(this) {
                cached?.let { return it }
                val p = runCatching {
                    val alias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
                    EncryptedSharedPreferences.create(
                        "cinedor_admin_secure", alias, context,
                        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                    )
                }.getOrElse { context.getSharedPreferences("cinedor_admin_plain", Context.MODE_PRIVATE) }
                cached = p
                return p
            }
        }
    }

    var refreshToken: String
        get() = prefs.getString("refresh", "").orEmpty()
        set(v) = prefs.edit().putString("refresh", v).apply()
    var email: String
        get() = prefs.getString("email", "").orEmpty()
        set(v) = prefs.edit().putString("email", v).apply()
    var workerUrl: String
        get() = prefs.getString("worker", "").orEmpty().trimEnd('/').ifBlank { DEFAULT_WORKER }
        set(v) = prefs.edit().putString("worker", v.trim().trimEnd('/')).apply()
    var apiKey: String
        get() = prefs.getString("apikey", "").orEmpty().ifBlank { DEFAULT_FIREBASE_KEY }
        set(v) = prefs.edit().putString("apikey", v.trim()).apply()

    var githubToken: String
        get() = prefs.getString("gh_token", "").orEmpty()
        set(v) = prefs.edit().putString("gh_token", v.trim()).apply()

    /** "admin" or "moderator", and what a moderator may do. */
    var role: String
        get() = prefs.getString("role", "admin").orEmpty()
        set(v) = prefs.edit().putString("role", v).apply()
    var perms: Set<String>
        get() = StaffPerms.expand(prefs.getStringSet("perms", emptySet()).orEmpty())
        set(v) = prefs.edit().putStringSet("perms", v).apply()
    var displayName: String
        get() = prefs.getString("display_name", "").orEmpty()
        set(v) = prefs.edit().putString("display_name", v).apply()
    val isAdmin: Boolean get() = role == "admin"
    fun can(perm: String): Boolean = isAdmin || perm in perms

    fun historyJson(): String = prefs.getString("history", "[]").orEmpty()
    fun saveHistory(json: String) = prefs.edit().putString("history", json).apply()
}

internal data class HttpResult(val code: Int, val body: String)

internal fun http(
    url: String,
    method: String = "GET",
    body: String? = null,
    contentType: String = "application/json",
    headers: Map<String, String> = emptyMap()
): HttpResult {
    val c = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 15000
        readTimeout = 30000
        headers.forEach { (k, v) -> setRequestProperty(k, v) }
        if (body != null) {
            doOutput = true
            setRequestProperty("Content-Type", contentType)
        }
    }
    try {
        if (body != null) c.outputStream.use { it.write(body.toByteArray()) }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        return HttpResult(code, text)
    } finally {
        c.disconnect()
    }
}

/** Firebase Authentication (email + password) through the REST API. Only the admin UID is accepted. */
class AdminAuth(private val store: AdminStore) {
    private var idToken: String? = null
    private var expiresAt = 0L

    val isLoggedIn: Boolean get() = store.refreshToken.isNotBlank()

    suspend fun login(email: String, password: String) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("email", email).put("password", password).put("returnSecureToken", true)
        val r = http(
            "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=${store.apiKey}",
            "POST", body.toString()
        )
        val json = runCatching { JSONObject(r.body) }.getOrDefault(JSONObject())
        if (r.code !in 200..299) {
            throw AdminException(friendlyError(json.optJSONObject("error")?.optString("message").orEmpty()))
        }
        val uid = json.optString("localId")
        idToken = json.optString("idToken")
        expiresAt = System.currentTimeMillis() + (json.optString("expiresIn").toLongOrNull() ?: 3600L) * 1000L - 60_000L
        loadRole(uid)
        store.refreshToken = json.optString("refreshToken")
        store.email = json.optString("email")
    }

    /** The owner is admin; anyone else must be an active moderator in staff/{uid}. */
    private fun loadRole(uid: String) {
        if (uid == ADMIN_UID) {
            store.role = "admin"; store.perms = emptySet(); return
        }
        val r = http(
            "https://firestore.googleapis.com/v1/projects/cinedor-60aac/databases/(default)/documents/staff/$uid",
            headers = mapOf("Authorization" to "Bearer " + (idToken ?: ""))
        )
        // A network problem is not "no access": only a real answer (found / not found) decides.
        if (r.code !in 200..299 && r.code != 403 && r.code != 404) {
            throw java.io.IOException("Couldn't check your account (${r.code}). Try again.")
        }
        val f = if (r.code in 200..299) JSONObject(r.body).optJSONObject("fields") else null
        val active = f?.optJSONObject("active")?.optBoolean("booleanValue") == true
        if (f == null || !active) {
            idToken = null
            throw AdminException("This account doesn't have access to Cinedor Admin.")
        }
        val arr = f.optJSONObject("perms")?.optJSONObject("arrayValue")?.optJSONArray("values")
        val perms = if (arr == null) emptySet() else (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("stringValue") }.toSet()
        store.role = "moderator"
        store.perms = perms
        store.displayName = f.optJSONObject("name")?.optString("stringValue").orEmpty()
    }

    private fun refresh() {
        val rt = store.refreshToken
        if (rt.isBlank()) throw AdminException("Please log in")
        val r = http(
            "https://securetoken.googleapis.com/v1/token?key=${store.apiKey}",
            "POST", "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(rt, "UTF-8"),
            contentType = "application/x-www-form-urlencoded"
        )
        val json = runCatching { JSONObject(r.body) }.getOrDefault(JSONObject())
        if (r.code !in 200..299) {
            // Only a really dead session logs you out. A slow / failed internet answer (5xx, 429,
            // timeouts, captive portals) is just "try again" and keeps you logged in.
            val msg = json.optJSONObject("error")?.optString("message").orEmpty().uppercase()
            val dead = listOf("TOKEN_EXPIRED", "INVALID_REFRESH_TOKEN", "USER_DISABLED", "USER_NOT_FOUND", "INVALID_GRANT_TYPE", "PROJECT_NUMBER_MISMATCH")
                .any { it in msg }
            if (dead) throw AdminException("Session expired. Please log in again.")
            throw java.io.IOException("Couldn't reach the login server (${r.code}). Check the internet and try again.")
        }
        idToken = json.optString("id_token")
        expiresAt = System.currentTimeMillis() + (json.optString("expires_in").toLongOrNull() ?: 3600L) * 1000L - 60_000L
        json.optString("refresh_token").takeIf { it.isNotBlank() }?.let { store.refreshToken = it }
        loadRole(json.optString("user_id"))
    }

    fun token(): String {
        if (idToken == null || System.currentTimeMillis() > expiresAt) refresh()
        return idToken ?: throw AdminException("Please log in")
    }

    suspend fun checkSession() = withContext(Dispatchers.IO) { token() }

    fun logout() {
        idToken = null
        store.refreshToken = ""
    }

    private fun friendlyError(code: String): String = when {
        "INVALID_LOGIN_CREDENTIALS" in code || "INVALID_PASSWORD" in code || "EMAIL_NOT_FOUND" in code ->
            "Wrong email or password."
        "TOO_MANY_ATTEMPTS" in code -> "Too many tries. Wait a few minutes."
        "API_KEY" in code || "BLOCKED" in code.uppercase() ->
            "This Firebase key blocks the login. Add a Web app in Firebase and paste its API key in Connection."
        "PASSWORD_LOGIN_DISABLED" in code || "OPERATION_NOT_ALLOWED" in code ->
            "Turn on Email/Password sign-in in Firebase → Authentication."
        code.isBlank() -> "Login failed. Check the internet."
        else -> code
    }
}

/** Calls the Cinedor admin Worker (it holds the Firebase private key and GitHub token). */
class WorkerApi(private val store: AdminStore, private val auth: AdminAuth) {
    private fun call(path: String, method: String = "GET", body: JSONObject? = null): JSONObject {
        val base = store.workerUrl
        if (base.isBlank()) throw AdminException("Set the Worker address in Connection first.")
        val r = http(base + path, method, body?.toString(), headers = mapOf("Authorization" to "Bearer " + auth.token()))
        val json = runCatching { JSONObject(r.body) }.getOrElse { JSONObject().put("ok", false).put("error", "Worker answered ${r.code}") }
        if (r.code !in 200..299 || !json.optBoolean("ok")) throw AdminException(json.optString("error", "Request failed"))
        return json
    }

    suspend fun send(title: String, body: String, image: String, link: String, topic: String = "all", images: List<String> = emptyList()): String = withContext(Dispatchers.IO) {
        call(
            "/send", "POST",
            JSONObject().put("title", title).put("body", body).put("image", image).put("link", link).put("topic", topic)
                .put("images", JSONArray(images))
        ).optString("id")
    }

    /** A silent message to the phones: "the settings changed, read them again". */
    suspend fun settingsChanged() = withContext(Dispatchers.IO) {
        if (store.workerUrl.isNotBlank()) call("/refresh", "POST", JSONObject())
    }

    suspend fun loadConfig(): Pair<String, String> = withContext(Dispatchers.IO) {
        val j = call("/config")
        j.optString("ref") to j.optString("config")
    }

    suspend fun saveConfig(text: String): String = withContext(Dispatchers.IO) {
        JSONObject(text) // must be valid JSON
        call("/config", "POST", JSONObject().put("config", text)).optString("ref")
    }

    suspend fun health(): Boolean = withContext(Dispatchers.IO) {
        val base = store.workerUrl
        if (base.isBlank()) return@withContext false
        runCatching { http("$base/health").code in 200..299 }.getOrDefault(false)
    }
}


/**
 * App settings file (console/app-config.json in the Cinedor repo).
 * Reads work without any setup (public repo). Saving uses the Worker if set, otherwise a GitHub token.
 */
class ConfigRepo(private val store: AdminStore, private val worker: WorkerApi, private val auth: AdminAuth) {
    companion object {
        const val REPO = "bayzid-90/Cinedor"
        const val PATH = "console/app-config.json"
        val REFS = listOf("main", "ccr-c4b9015d-7d590g")
    }

    private fun ghHeaders(): Map<String, String> = buildMap {
        put("Accept", "application/vnd.github+json")
        put("User-Agent", "Cinedor-Admin")
        if (store.githubToken.isNotBlank()) put("Authorization", "Bearer " + store.githubToken)
    }

    private data class Found(val ref: String, val sha: String, val text: String)

    private fun find(): Found {
        for (ref in REFS) {
            var r = http("https://api.github.com/repos/$REPO/contents/$PATH?ref=$ref", headers = ghHeaders())
            if (r.code == 401 || r.code == 403) {
                r = http(
                    "https://api.github.com/repos/$REPO/contents/$PATH?ref=$ref",
                    headers = mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "Cinedor-Admin")
                )
            }
            if (r.code in 200..299) {
                val j = JSONObject(r.body)
                val bytes = android.util.Base64.decode(j.optString("content").replace("\n", ""), android.util.Base64.DEFAULT)
                return Found(ref, j.optString("sha"), String(bytes, Charsets.UTF_8))
            }
        }
        throw AdminException("Settings file not found")
    }

    private val fsDoc = "https://firestore.googleapis.com/v1/projects/cinedor-60aac/databases/(default)/documents/config/app"

    /** Settings stored in Firebase (config/app) — no token or server needed. */
    /** HTTP code of the last Firebase read of the settings (200 ok, 404 none yet, 429 daily limit…). */
    @Volatile private var lastFirebaseCode = 0

    private fun loadFirestore(): String? {
        val r = http(fsDoc, headers = mapOf("Authorization" to "Bearer " + auth.token()))
        lastFirebaseCode = r.code
        if (r.code !in 200..299) return null
        return JSONObject(r.body).optJSONObject("fields")?.optJSONObject("json")?.optString("stringValue")
            ?.takeIf { it.isNotBlank() }
    }

    private fun saveFirestore(text: String) {
        val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
        val fields = JSONObject()
            .put("json", JSONObject().put("stringValue", text))
            .put("updatedAt", JSONObject().put("timestampValue", now))
        val r = http(
            "$fsDoc?updateMask.fieldPaths=json&updateMask.fieldPaths=updatedAt", "POST",
            JSONObject().put("fields", fields).toString(),
            headers = mapOf("Authorization" to "Bearer " + auth.token(), "X-HTTP-Method-Override" to "PATCH")
        )
        if (r.code !in 200..299) throw AdminException(
            if (r.code == 403) "Firebase blocked saving. Publish the Cinedor Firestore rules."
            else if (r.code == 404) "Create the Firestore database in Firebase first."
            else "Firebase save failed (${r.code})"
        )
    }

    /** A small document of its own beside the settings (config/<name>); null when there is none yet. */
    suspend fun loadExtra(name: String): String? = withContext(Dispatchers.IO) {
        val r = http(fsDoc.substringBeforeLast('/') + "/" + name, headers = mapOf("Authorization" to "Bearer " + auth.token()))
        if (r.code == 404) return@withContext null
        if (r.code !in 200..299) throw AdminException("Firebase couldn't be read (${r.code})")
        JSONObject(r.body).optJSONObject("fields")?.optJSONObject("json")?.optString("stringValue")
    }

    suspend fun saveExtra(name: String, text: String) = withContext(Dispatchers.IO) {
        val r = http(
            fsDoc.substringBeforeLast('/') + "/$name?updateMask.fieldPaths=json", "POST",
            JSONObject().put("fields", JSONObject().put("json", JSONObject().put("stringValue", text))).toString(),
            headers = mapOf("Authorization" to "Bearer " + auth.token(), "X-HTTP-Method-Override" to "PATCH")
        )
        if (r.code !in 200..299) throw AdminException("Firebase save failed (${r.code})")
    }

    /** Built-in starting settings, used when nothing has been published yet. */
    private val defaultConfig = "{\"premium\": {\"enabled\": false, \"id\": \"premium-1\", \"title\": \"Go Premium\", \"message\": \"Ad-free streaming, faster downloads and early access to new features.\", \"perks\": [\"No ads\", \"Super fast downloads\", \"4K & 1080p\", \"Early access\"], \"price\": \"\", \"buttonText\": \"Get Premium\", \"buttonUrl\": \"\", \"showEveryHours\": 24}, \"announcement\": {\"enabled\": false, \"id\": \"notice-1\", \"title\": \"Welcome to Cinedor\", \"message\": \"New movies and series are added every day.\", \"buttonText\": \"OK\", \"buttonUrl\": \"\"}, \"maintenance\": {\"enabled\": false, \"message\": \"Cinedor is under maintenance. Please come back in a little while.\"}, \"community\": {\"enabled\": false, \"id\": \"community-1\", \"title\": \"Join the Cinedor family\", \"message\": \"Get new movies, updates and requests first on our channels.\", \"buttonText\": \"Join our Telegram channel\", \"buttonUrl\": \"\", \"secondaryText\": \"Visit our Facebook page\", \"secondaryUrl\": \"\", \"showEveryHours\": 24}, \"sharePrompt\": {\"enabled\": false, \"id\": \"share-1\", \"title\": \"Enjoying the movie?\", \"message\": \"\", \"afterMinutes\": 20, \"perks\": [\"Full HD\", \"Buffer free\", \"100% free\"], \"shareMessage\": \"\", \"buttonUrl\": \"\", \"showEveryHours\": 24}, \"audioDubs\": {\"enabled\": true, \"title\": \"Audio & Dubs\"}, \"minVersionCode\": 0, \"spotlight\": {\"enabled\": false, \"id\": \"spot-1\", \"title\": \"\", \"message\": \"\", \"image\": \"\", \"buttonText\": \"Watch now\", \"buttonUrl\": \"\", \"showEveryHours\": 24}}"

    /** Public copy of the GitHub file (no API limits, no token). */
    private fun loadRaw(): String? {
        for (ref in REFS) {
            val r = http("https://raw.githubusercontent.com/$REPO/$ref/$PATH?t=" + System.currentTimeMillis() / 60000)
            if (r.code in 200..299 && runCatching { JSONObject(r.body) }.isSuccess) return r.body
        }
        return null
    }

    suspend fun load(): Pair<String, String> = withContext(Dispatchers.IO) {
        runCatching { loadFirestore() }.getOrNull()?.let { return@withContext "Firebase" to it }
        runCatching { find() }.getOrNull()?.let { return@withContext it.ref to it.text }
        runCatching { loadRaw() }.getOrNull()?.let { return@withContext "GitHub" to it }
        // Nothing published yet: start from the default settings; Publish saves them to Firebase.
        "new" to JSONObject(defaultConfig).toString(2)
    }

    val canSave: Boolean get() = true

    /**
     * Stores a poster made by the admin (JPEG bytes) in Firestore posters/<id> and returns the
     * public link the phones load it from: <notification server>/p/<id>.jpg.
     */
    suspend fun uploadPoster(jpeg: ByteArray): String = withContext(Dispatchers.IO) {
        val base = store.workerUrl.trim().trimEnd('/')
        if (!base.startsWith("http")) throw AdminException("Set the notification server in Menu › Settings first")
        val id = "p" + System.currentTimeMillis().toString(36) + (1000..9999).random()
        val fields = JSONObject()
            .put("data", JSONObject().put("stringValue", android.util.Base64.encodeToString(jpeg, android.util.Base64.NO_WRAP)))
            .put("type", JSONObject().put("stringValue", "image/jpeg"))
            .put("at", JSONObject().put("integerValue", System.currentTimeMillis().toString()))
        val r = http(
            "https://firestore.googleapis.com/v1/projects/cinedor-60aac/databases/(default)/documents/posters?documentId=$id",
            "POST",
            JSONObject().put("fields", fields).toString(),
            headers = mapOf("Authorization" to "Bearer " + auth.token())
        )
        if (r.code !in 200..299) throw java.io.IOException(
            if (r.code == 403) "Firebase blocked the upload. Publish the new Cinedor Firestore rules."
            else "Poster upload failed (${r.code})"
        )
        "$base/p/$id.jpg"
    }

    suspend fun save(text: String): String = withContext(Dispatchers.IO) {
        JSONObject(text)
        // When Firebase couldn't be read, the settings on screen are an old copy (GitHub). Saving them
        // would wipe everything set since (pins, YouTube key, sections…), so wait until it can be read.
        if (lastFirebaseCode != 0 && lastFirebaseCode !in 200..299 && lastFirebaseCode != 404) {
            val again = runCatching { loadFirestore() }.getOrNull()
            if (again == null && lastFirebaseCode != 404) throw AdminException(
                if (lastFirebaseCode == 429) "Firebase's free daily limit is used up, so the newest settings can't be read. Nothing was saved (saving now would bring back old settings). Try again after about 2 PM Bangladesh time."
                else "Couldn't read the newest settings from Firebase (${lastFirebaseCode}). Nothing was saved. Tap Reload and try again."
            )
        }
        saveFirestore(text)
        // Phones that have the app open read the new settings at once. Saving never waits for it.
        tellPhones()
        // Older app versions read the GitHub file: update it too when a token is set (optional).
        if (store.githubToken.isNotBlank()) runCatching { saveGithub(text) }
        "Firebase"
    }

    @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
    private fun tellPhones() {
        kotlinx.coroutines.GlobalScope.launch(Dispatchers.IO) { runCatching { worker.settingsChanged() } }
    }

    private fun saveGithub(text: String): String {
        val f = find()
        val body = JSONObject()
            .put("message", "Update Cinedor settings from Cinedor Admin")
            .put("content", android.util.Base64.encodeToString(text.toByteArray(Charsets.UTF_8), android.util.Base64.NO_WRAP))
            .put("sha", f.sha)
            .put("branch", f.ref)
        val r = http("https://api.github.com/repos/$REPO/contents/$PATH", "PUT", body.toString(), headers = ghHeaders())
        if (r.code !in 200..299) throw AdminException("GitHub save failed (${r.code})")
        return f.ref
    }
}

/** A movie / series poster to attach to a notification. */
data class PosterItem(
    val id: Long,
    val title: String,
    val year: String,
    val type: String,
    val poster: String,
    val backdrop: String,
    val overview: String,
    val rating: Double,
    /** Cinedor catalog identity (empty for TMDB items): used to open the exact page in the app. */
    val cid: String = "",
    val src: String = "",
    val path: String = ""
) {
    val inCinedor: Boolean get() = cid.isNotBlank()

    /** Link the Cinedor app understands: opens this exact title (or searches the name for TMDB items). */
    fun appLink(): String {
        if (!inCinedor) return title
        fun e(v: String) = URLEncoder.encode(v, "UTF-8")
        return "cinedor://item?id=${e(cid)}&src=${e(src)}&path=${e(path)}&type=${e(type)}&t=${e(title)}&p=${e(poster)}"
    }
}

/** Posters from TMDB (trending + search), so the admin can pick one instead of pasting a link. */
object PosterSource {
    private const val KEY = "17509a46d9802f1f5b73bf7b9d8bad7c"

    private fun parse(body: String): List<PosterItem> {
        val arr = JSONObject(body).optJSONArray("results") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val type = o.optString("media_type", if (o.has("first_air_date")) "tv" else "movie")
            if (type != "movie" && type != "tv") return@mapNotNull null
            val posterPath = o.optString("poster_path").takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
            val backdropPath = o.optString("backdrop_path").takeIf { it.isNotBlank() && it != "null" }
            PosterItem(
                id = o.optLong("id"),
                title = o.optString("title").ifBlank { o.optString("name") },
                year = (o.optString("release_date").ifBlank { o.optString("first_air_date") }).take(4),
                type = if (type == "tv") "Series" else "Movie",
                poster = "https://image.tmdb.org/t/p/w500$posterPath",
                backdrop = backdropPath?.let { "https://image.tmdb.org/t/p/w780$it" } ?: "https://image.tmdb.org/t/p/w780$posterPath",
                overview = o.optString("overview"),
                rating = o.optDouble("vote_average", 0.0)
            )
        }
    }

    suspend fun trending(): List<PosterItem> = withContext(Dispatchers.IO) {
        runCatching { parse(http("https://api.themoviedb.org/3/trending/all/day?api_key=$KEY").body) }.getOrDefault(emptyList())
    }

    suspend fun search(query: String): List<PosterItem> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        runCatching {
            parse(http("https://api.themoviedb.org/3/search/multi?api_key=$KEY&query=" + URLEncoder.encode(query, "UTF-8")).body)
        }.getOrDefault(emptyList())
    }
}

/** Latest public Cinedor release (shown on the dashboard). */
data class ReleaseInfo(val name: String, val tag: String, val downloads: Int, val publishedAt: String)

/** APK downloads of the phone app (all builds), the TV app, and how many came today. */
data class DownloadStats(val phoneTotal: Int, val tvTotal: Int, val today: Int?)

object DownloadCounter {
    private fun dayKey(ms: Long = System.currentTimeMillis()): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(ms))

    /** Sum of download counts of every phone build ("build-N") and the TV app ("tv-…"). */
    suspend fun totals(): Pair<Int, Int>? = withContext(Dispatchers.IO) {
        runCatching {
            var phone = 0
            var tv = 0
            for (page in 1..5) {
                val r = http(
                    "https://api.github.com/repos/${ConfigRepo.REPO}/releases?per_page=100&page=$page",
                    headers = mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "Cinedor-Admin")
                )
                if (r.code !in 200..299) return@runCatching null
                val arr = JSONArray(r.body)
                for (i in 0 until arr.length()) {
                    val rel = arr.optJSONObject(i) ?: continue
                    val tag = rel.optString("tag_name")
                    val assets = rel.optJSONArray("assets") ?: continue
                    var n = 0
                    for (k in 0 until assets.length()) {
                        val a = assets.optJSONObject(k) ?: continue
                        if (a.optString("name").endsWith(".apk", true)) n += a.optInt("download_count")
                    }
                    when {
                        tag.startsWith("tv") -> tv += n
                        tag.startsWith("build-") -> phone += n
                    }
                }
                if (arr.length() < 100) break
            }
            phone to tv
        }.getOrNull()
    }

    /**
     * Saves today's count (called every 15 minutes in the background and when Home opens), so
     * "today" = now minus the last count saved before today began.
     */
    fun record(context: android.content.Context, phoneTotal: Int): Int? {
        val p = context.getSharedPreferences("cinedor_admin_dl", android.content.Context.MODE_PRIVATE)
        val today = dayKey()
        val lastDay = p.getString("last_day", null)
        if (lastDay != today) {
            // A new day: the newest count saved so far is the start of today.
            p.edit().putInt("start_$today", p.getInt("last_count", phoneTotal)).putString("last_day", today).apply()
        }
        p.edit().putInt("last_count", phoneTotal).apply()
        val start = p.getInt("start_$today", -1)
        return if (start >= 0 && lastDay != null) (phoneTotal - start).coerceAtLeast(0) else null
    }

    /** Last numbers that loaded (GitHub's free limit sometimes refuses), shown instead of dashes. */
    fun cached(context: android.content.Context): DownloadStats? {
        val p = context.getSharedPreferences("cinedor_admin_dl", android.content.Context.MODE_PRIVATE)
        if (!p.contains("last_count")) return null
        return DownloadStats(p.getInt("last_count", 0), p.getInt("last_tv", 0), null)
    }

    suspend fun stats(context: android.content.Context): DownloadStats? {
        val (phone, tv) = totals() ?: return cached(context)
        context.getSharedPreferences("cinedor_admin_dl", android.content.Context.MODE_PRIVATE).edit().putInt("last_tv", tv).apply()
        return DownloadStats(phone, tv, record(context, phone))
    }
}

object CinedorReleases {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("cinedor_admin_rel", android.content.Context.MODE_PRIVATE)

    /** The last release info that loaded, so the dashboard never shows dashes while GitHub is slow. */
    fun cached(c: android.content.Context): ReleaseInfo? {
        val p = prefs(c)
        val name = p.getString("name", null) ?: return null
        return ReleaseInfo(name, p.getString("tag", "").orEmpty(), p.getInt("dl", 0), p.getString("at", "").orEmpty())
    }

    suspend fun latest(context: android.content.Context? = null): ReleaseInfo? = withContext(Dispatchers.IO) {
        val fresh = runCatching {
            val r = http(
                "https://api.github.com/repos/${ConfigRepo.REPO}/releases/latest",
                headers = mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "Cinedor-Admin")
            )
            if (r.code !in 200..299) return@runCatching null
            val j = JSONObject(r.body)
            val assets = j.optJSONArray("assets")
            var dl = 0
            if (assets != null) for (i in 0 until assets.length()) dl += assets.optJSONObject(i)?.optInt("download_count") ?: 0
            ReleaseInfo(j.optString("name"), j.optString("tag_name"), dl, j.optString("published_at").take(10))
        }.getOrNull()
        if (fresh != null && context != null) {
            prefs(context).edit().putString("name", fresh.name).putString("tag", fresh.tag).putInt("dl", fresh.downloads).putString("at", fresh.publishedAt).apply()
        }
        fresh ?: context?.let { cached(it) }
    }
}

/**
 * Build numbers of TEST builds (GitHub pre-releases). They are only for the owner's own phone, so
 * the "App versions" chart leaves them out and shows real public versions only.
 */
object TestBuilds {
    private fun prefs(c: android.content.Context) = c.getSharedPreferences("cinedor_admin_rel", android.content.Context.MODE_PRIVATE)

    fun cached(c: android.content.Context): Set<Int> =
        prefs(c).getString("test_codes", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet()

    suspend fun refresh(c: android.content.Context): Set<Int> = withContext(Dispatchers.IO) {
        val found = runCatching {
            val out = HashSet<Int>()
            for (page in 1..3) {
                val r = http(
                    "https://api.github.com/repos/${ConfigRepo.REPO}/releases?per_page=100&page=$page",
                    headers = mapOf("Accept" to "application/vnd.github+json", "User-Agent" to "Cinedor-Admin")
                )
                if (r.code !in 200..299) return@runCatching null
                val arr = JSONArray(r.body)
                for (i in 0 until arr.length()) {
                    val rel = arr.optJSONObject(i) ?: continue
                    val tag = rel.optString("tag_name")
                    if (tag.startsWith("tv") || !rel.optBoolean("prerelease")) continue
                    Regex("(\\d+)").findAll(tag).lastOrNull()?.value?.toIntOrNull()?.let { out.add(it) }
                }
                if (arr.length() < 100) break
            }
            out
        }.getOrNull()
        if (found != null) {
            prefs(c).edit().putString("test_codes", found.joinToString(",")).apply()
            found
        } else cached(c)
    }
}


// ------------------------------------------------------------------ users & feedback (Firestore)

data class DeviceInfo(
    val uid: String,
    val country: String,
    val countryName: String,
    val brand: String,
    val model: String,
    val android: String,
    val appVersion: String,
    val lastSeen: String,
    /** When this phone first opened Cinedor (= the install), from Firestore's createTime. */
    val firstSeen: String = ""
)

data class FeedbackEntry(
    val id: String,
    val uid: String,
    val category: String,
    val message: String,
    val contact: String,
    val status: String,
    val reply: String,
    val device: String,
    val country: String,
    val appVersion: String,
    val createdAt: String
) {
    val isFixed get() = status == "fixed"
}

/**
 * The phones people really use. The app's own tests once wrote themselves down as phones called "Robolectric";
 * those are left out by the question itself, so they cost no reads either.
 */
internal object RealPhones {
    /** For every question about phones: the list and the count always agree. */
    val only: JSONObject get() = JSONObject().put("fieldFilter", JSONObject().put("field", JSONObject().put("fieldPath", "brand"))
        .put("op", "NOT_EQUAL").put("value", JSONObject().put("stringValue", "Robolectric")))

    private val fields = listOf("country", "countryName", "brand", "model", "android", "appVersion", "lastSeen")

    /** Every one of them, however many there are, [page] at a time. */
    fun all(docs: String, headers: () -> Map<String, String>, page: Int = 1000, check: (HttpResult) -> Unit): List<DeviceInfo> {
        fun by(f: String) = JSONObject().put("field", JSONObject().put("fieldPath", f)).put("direction", "ASCENDING")
        val out = ArrayList<DeviceInfo>()
        var after: JSONObject? = null
        while (true) {
            val q = JSONObject().put("from", JSONArray().put(JSONObject().put("collectionId", "devices"))).put("where", only)
                .put("select", JSONObject().put("fields", JSONArray(fields.map { JSONObject().put("fieldPath", it) })))
                .put("orderBy", JSONArray().put(by("brand")).put(by("__name__"))).put("limit", page)
            after?.let { q.put("startAt", it) }
            val r = http("$docs:runQuery", "POST", JSONObject().put("structuredQuery", q).toString(), headers = headers())
            check(r)
            val got = JSONArray(r.body).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optJSONObject("document") } }
            got.forEach { d ->
                val f = d.optJSONObject("fields")
                fun v(name: String) = f?.optJSONObject(name)?.let { o -> o.optString("stringValue").ifBlank { o.optString("timestampValue") } }.orEmpty()
                out += DeviceInfo(
                    uid = d.optString("name").substringAfterLast('/'),
                    country = v("country"), countryName = v("countryName"),
                    brand = v("brand"), model = v("model"), android = v("android"),
                    appVersion = v("appVersion"), lastSeen = v("lastSeen"),
                    firstSeen = d.optString("createTime")
                )
            }
            if (got.size < page) return out
            val last = got.last()
            // "before" = false: go on after this one.
            after = JSONObject().put("values", JSONArray().put(last.getJSONObject("fields").getJSONObject("brand")).put(JSONObject().put("referenceValue", last.getString("name")))).put("before", false)
        }
    }
}

/** Reads phone stats and feedback from Firestore as the admin (rules allow only the admin UID). */
class CloudAdmin(private val auth: AdminAuth) {
    companion object { @Volatile private var devicesCache: Pair<Long, List<DeviceInfo>>? = null }

    private val docs = "https://firestore.googleapis.com/v1/projects/cinedor-60aac/databases/(default)/documents"

    private fun bearer() = mapOf("Authorization" to "Bearer " + auth.token())

    private fun v(f: JSONObject?, name: String): String {
        val o = f?.optJSONObject(name) ?: return ""
        return o.optString("stringValue").ifBlank { o.optString("timestampValue") }
    }

    private fun check(r: HttpResult) {
        if (r.code in 200..299) return
        val msg = runCatching { JSONObject(r.body).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty()
        throw AdminException(
            when {
                r.code == 403 -> "Firestore blocked the request. Publish the Cinedor Firestore rules."
                r.code == 404 || "does not exist" in msg -> "Firestore database isn't created yet."
                else -> msg.ifBlank { "Firestore error ${r.code}" }
            }
        )
    }

    /**
     * Every phone is one Firestore read, and Firebase's free plan allows 50,000 reads a day, so the
     * list is kept for 30 minutes instead of being read again each time Home opens.
     */
    suspend fun devices(force: Boolean = false): List<DeviceInfo> {
        val c = devicesCache
        if (!force && c != null && System.currentTimeMillis() - c.first < 30 * 60_000L) return c.second
        return loadDevices().also { devicesCache = System.currentTimeMillis() to it }
    }

    private suspend fun loadDevices(): List<DeviceInfo> = withContext(Dispatchers.IO) {
        RealPhones.all(docs, ::bearer) { check(it) }
    }

    suspend fun feedback(): List<FeedbackEntry> = withContext(Dispatchers.IO) {
        val q = JSONObject().put(
            "structuredQuery", JSONObject()
                .put("from", JSONArray().put(JSONObject().put("collectionId", "feedback")))
                .put("orderBy", JSONArray().put(JSONObject().put("field", JSONObject().put("fieldPath", "createdAt")).put("direction", "DESCENDING")))
                .put("limit", 300)
        )
        val r = http("$docs:runQuery", "POST", q.toString(), headers = bearer())
        check(r)
        val arr = JSONArray(r.body)
        (0 until arr.length()).mapNotNull { i ->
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

    suspend fun setStatus(id: String, fixed: Boolean, reply: String) = withContext(Dispatchers.IO) {
        val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
        val fields = JSONObject()
            .put("status", JSONObject().put("stringValue", if (fixed) "fixed" else "open"))
            .put("reply", JSONObject().put("stringValue", reply))
            .put("fixedAt", JSONObject().put("timestampValue", now))
        val mask = "updateMask.fieldPaths=status&updateMask.fieldPaths=reply&updateMask.fieldPaths=fixedAt"
        val r = http("$docs/feedback/$id?$mask", "POST", JSONObject().put("fields", fields).toString(),
            headers = bearer() + ("X-HTTP-Method-Override" to "PATCH"))
        check(r)
    }

    /** Saves a sent notification so it also appears in every phone's 🔔 inbox. */
    suspend fun logNotification(title: String, body: String, image: String, link: String) = withContext(Dispatchers.IO) {
        val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
        val fields = JSONObject()
            .put("title", JSONObject().put("stringValue", title))
            .put("body", JSONObject().put("stringValue", body))
            .put("image", JSONObject().put("stringValue", image))
            .put("link", JSONObject().put("stringValue", link))
            .put("at", JSONObject().put("timestampValue", now))
        check(http("$docs/notifications", "POST", JSONObject().put("fields", fields).toString(), headers = bearer()))
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        check(http("$docs/feedback/$id", "DELETE", headers = bearer()))
    }
}


/** Titles straight from the Cinedor app's own catalog (same server the app uses). */
object CinedorCatalog {
    /** Server 1 (Cinedor's own worker; needs no key). The earlier worker was suspended. */
    private const val BASE = "https://serverofficial.cinedor.workers.dev"
    private val HOSTS = listOf("https://h5-api.aoneroom.com", "https://moviebox01.com", "https://movie-box.co", "https://themoviebox.xyz")
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    @Volatile private var bearer = ""

    private fun JSONObject.str(vararg keys: String): String {
        for (k in keys) {
            val v = opt(k)
            if (v is String && v.isNotBlank() && v != "null") return v.trim()
            if (v is Number) return v.toString()
        }
        return ""
    }

    private fun JSONObject.img(vararg keys: String): String {
        for (k in keys) {
            when (val v = opt(k)) {
                is String -> if (v.startsWith("http")) return v.trim()
                is JSONObject -> v.str("url", "src", "image", "cover", "poster", "thumbnail", "high", "original").let { if (it.startsWith("http")) return it }
            }
        }
        return ""
    }

    private fun item(o: JSONObject): PosterItem? {
        val obj = o.optJSONObject("subject") ?: o.optJSONObject("item") ?: o
        val title = obj.str("title", "name", "subjectTitle", "movieTitle")
        if (title.isBlank()) return null
        val poster = obj.img("poster", "posterUrl", "cover", "coverUrl", "thumbnail", "thumb", "image", "img", "verticalCover", "pic")
        if (poster.isBlank()) return null
        val backdrop = obj.img("backdrop", "backdropUrl", "banner", "bannerUrl", "horizontalCover", "still").ifBlank { poster }
        val id = obj.str("subjectId", "id", "movieId", "slug", "detailPath", "url").ifBlank { title }
        val rawType = obj.str("subjectType", "type", "mediaType", "category", "contentType")
        val type = when (rawType) { "1" -> "Movie"; "2" -> "Series"; else -> if (rawType.contains("tv", true) || rawType.contains("series", true)) "Series" else "Movie" }
        val year = obj.str("year", "releaseYear").ifBlank { obj.str("releaseDate", "release_date").take(4) }
        return PosterItem(
            id = id.hashCode().toLong(),
            title = title,
            year = year,
            type = type,
            poster = poster,
            backdrop = backdrop,
            overview = obj.str("description", "overview", "synopsis", "plot", "intro"),
            rating = obj.str("imdbRatingValue", "rating", "score").toDoubleOrNull() ?: 0.0,
            cid = id,
            src = obj.str("source", "provider", "site").ifBlank { "moviebox" },
            path = obj.str("detailPath", "url", "link", "slug")
        )
    }

    private fun parse(body: String): List<PosterItem> {
        val out = LinkedHashMap<String, PosterItem>()
        fun walk(node: Any?, depth: Int) {
            if (node == null || depth > 6) return
            when (node) {
                is JSONArray -> for (i in 0 until node.length()) {
                    val o = node.opt(i)
                    if (o is JSONObject) {
                        val pi = item(o)
                        if (pi != null) out.putIfAbsent(pi.title.lowercase() + pi.cid, pi) else walk(o, depth + 1)
                    } else walk(o, depth + 1)
                }
                is JSONObject -> node.keys().forEach { k -> walk(node.opt(k), depth + 1) }
            }
        }
        runCatching { walk(if (body.trim().startsWith("[")) JSONArray(body) else JSONObject(body), 0) }
        return out.values.toList()
    }

    private fun get(path: String): List<PosterItem> = runCatching {
        val r = http(BASE + path, headers = mapOf("Accept" to "application/json"))
        if (r.code in 200..299) parse(r.body) else emptyList()
    }.getOrDefault(emptyList())

    private fun token(): String {
        val ts = System.currentTimeMillis() / 1000L
        val md5 = java.security.MessageDigest.getInstance("MD5").digest(ts.toString().reversed().toByteArray())
            .joinToString("") { "%02x".format(it) }
        return "$ts,$md5"
    }

    private fun direct(host: String, path: String, body: String? = null, withBearer: Boolean = false, withAddress: Boolean = false): HttpResult {
        val c = (URL(host + path).openConnection() as HttpURLConnection).apply {
            requestMethod = if (body != null) "POST" else "GET"
            connectTimeout = 8000; readTimeout = 12000
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Referer", "https://movie-box.co/")
            setRequestProperty("Origin", "https://movie-box.co")
            setRequestProperty("X-Client-Info", """{"timezone":"Asia/Dhaka"}""")
            setRequestProperty("X-Vip-Restrict", "0")
            setRequestProperty("X-No-High-Risk-Restrict", "1")
            setRequestProperty("X-Request-Lang", "en")
            // The old address header only on the second try: some networks get nothing without it.
            if (withAddress) {
                setRequestProperty("X-Forwarded-For", "103.106.238.10")
                setRequestProperty("X-Real-IP", "103.106.238.10")
            }
            if (withBearer && bearer.isNotBlank()) setRequestProperty("Authorization", "Bearer $bearer")
            else setRequestProperty("X-Client-Token", token())
            if (body != null) { doOutput = true; setRequestProperty("Content-Type", "application/json") }
        }
        try {
            if (body != null) c.outputStream.use { it.write(body.toByteArray()) }
            val code = c.responseCode
            if (path.contains("everyone-search")) {
                val x = c.getHeaderField("x-user").orEmpty()
                val tok = runCatching { JSONObject(x).optString("token") }.getOrDefault("")
                    .ifBlank { c.headerFields["Set-Cookie"].orEmpty().firstNotNullOfOrNull { Regex("""(?:^|;\s*)token=([^;]+)""").find(it)?.groupValues?.get(1) }.orEmpty() }
                if (tok.isNotBlank()) bearer = tok
            }
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return HttpResult(code, text)
        } finally { c.disconnect() }
    }

    /** MovieBox straight from the phone, when Server 1's worker has nothing (its host can be rate-limited). */
    @Volatile private var addressHelps = false

    private fun viaMovieBox(path: String, body: String? = null, withBearer: Boolean = false): List<PosterItem> {
        val ways = if (addressHelps) listOf(true, false) else listOf(false, true)
        for (withAddress in ways) {
            for (h in HOSTS) {
                val r = runCatching {
                    if (withBearer && bearer.isBlank()) direct(h, "/wefeed-h5api-bff/subject/everyone-search", withAddress = withAddress)
                    var res = direct(h, path, body, withBearer, withAddress)
                    if (withBearer && res.code in setOf(400, 401)) {
                        // Old login token: get a fresh one and ask again.
                        bearer = ""
                        direct(h, "/wefeed-h5api-bff/subject/everyone-search", withAddress = withAddress)
                        res = direct(h, path, body, withBearer, withAddress)
                    }
                    res
                }.getOrNull() ?: continue
                if (r.code in 200..299) {
                    val l = parse(r.body)
                    if (l.isNotEmpty()) {
                        addressHelps = withAddress
                        return l
                    }
                }
            }
        }
        return emptyList()
    }

    suspend fun trending(): List<PosterItem> = withContext(Dispatchers.IO) {
        get("/api/v1/trending?source=all").ifEmpty { viaMovieBox("/wefeed-h5api-bff/subject/trending?page=1&perPage=28") }
    }
    /**
     * Server 1's newest titles. When the worker can't answer, MovieBox's own newest-first lists
     * (movies and series) are read directly; its Trending list is not "new", so it is never used here.
     */
    suspend fun latest(): List<PosterItem> = withContext(Dispatchers.IO) {
        get("/api/v1/updates-24h?source=all").ifEmpty {
            fun newest(channel: Int) = viaMovieBox(
                "/wefeed-h5api-bff/subject/filter",
                JSONObject().put("channelId", channel).put("page", 1).put("perPage", 24).put("sort", "Latest").toString()
            )
            val movies = newest(1)
            val series = newest(2)
            buildList {
                for (i in 0 until maxOf(movies.size, series.size)) {
                    movies.getOrNull(i)?.let { add(it) }
                    series.getOrNull(i)?.let { add(it) }
                }
            }
        }
    }
    suspend fun search(q: String): List<PosterItem> = withContext(Dispatchers.IO) {
        if (q.isBlank()) emptyList()
        else get("/api/v1/search?q=" + URLEncoder.encode(q, "UTF-8") + "&source=all").ifEmpty {
            val payload = JSONObject().put("keyword", q).put("page", 1).put("perPage", 24).put("subjectType", 0).toString()
            viaMovieBox("/wefeed-h5api-bff/subject/search", payload, withBearer = true)
        }
    }
}


// ------------------------------------------------------------------ team (moderators) & premium codes

data class StaffMember(val uid: String, val name: String, val email: String, val perms: Set<String>, val active: Boolean)
data class PremiumCode(val code: String, val days: Int, val used: Boolean, val usedBy: String, val note: String, val createdAt: String, val plan: String = "pro")

/** The plans of the phone app, as Firebase writes them. Codes from before there were plans count as Pro. */
val PLANS = listOf("basic" to "Basic", "pro" to "Pro", "promax" to "Pro Max", "lifetime" to "Lifetime")
fun planName(wire: String): String = PLANS.firstOrNull { it.first == wire }?.second ?: "Pro"

/** Lifetime is a code of a hundred years. */
const val LIFETIME_DAYS = 36_500

/** What a moderator can be allowed to do, in the groups of the side menu. */
object StaffPerms {
    val groups: List<Pair<String, List<Pair<String, String>>>> = listOf(
        "Main" to listOf(
            "titles" to "New uploads & poster edits",
            "waiting" to "Waiting",
            "ultra" to "Cinedor Ultra",
            "notify" to "Send notifications",
            "feedback" to "Answer feedback",
            "users" to "See users & countries"
        ),
        "Earn" to listOf(
            "premium" to "Make Premium codes",
            "ads" to "Ads & sponsored",
            "links" to "Poster links"
        ),
        "App" to listOf(
            "popups" to "Popups",
            "sections" to "App sections",
            "servers" to "Servers",
            "api" to "API servers",
            "quality" to "Quality",
            "tv" to "Live TV",
            "music" to "Music",
            "community" to "Community",
            "brand" to "Cinedor voice"
        )
    )
    val all: List<String> = groups.flatMap { g -> g.second.map { it.first } }

    /** Written with every list saved since each page has its own permission. */
    private const val MARK = "v2"

    /** "Popups" used to include New uploads, Waiting and Ultra, and "ads" the poster links: whoever had them keeps them. */
    fun expand(saved: Set<String>): Set<String> =
        if (MARK in saved) saved - MARK
        else saved + (if ("popups" in saved) setOf("titles", "waiting", "ultra") else emptySet()) + (if ("ads" in saved) setOf("links") else emptySet())

    fun toSave(perms: Set<String>): Set<String> = perms + MARK
}

class TeamAdmin(private val store: AdminStore, private val auth: AdminAuth) {
    private val docs = "https://firestore.googleapis.com/v1/projects/cinedor-60aac/databases/(default)/documents"
    private fun bearer() = mapOf("Authorization" to "Bearer " + auth.token())
    private fun s(v: String) = JSONObject().put("stringValue", v)

    private fun ok(r: HttpResult) {
        if (r.code in 200..299) return
        val msg = runCatching { JSONObject(r.body).optJSONObject("error")?.optString("message") }.getOrNull().orEmpty()
        throw AdminException(if (r.code == 403) "Firebase blocked this. Publish the latest Cinedor rules." else msg.ifBlank { "Error ${r.code}" })
    }

    suspend fun staff(): List<StaffMember> = withContext(Dispatchers.IO) {
        val r = http("$docs/staff?pageSize=100", headers = bearer())
        if (r.code == 404) return@withContext emptyList()
        ok(r)
        val arr = JSONObject(r.body).optJSONArray("documents") ?: return@withContext emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val d = arr.optJSONObject(i) ?: return@mapNotNull null
            val f = d.optJSONObject("fields")
            val pa = f?.optJSONObject("perms")?.optJSONObject("arrayValue")?.optJSONArray("values")
            StaffMember(
                uid = d.optString("name").substringAfterLast('/'),
                name = f?.optJSONObject("name")?.optString("stringValue").orEmpty(),
                email = f?.optJSONObject("email")?.optString("stringValue").orEmpty(),
                perms = if (pa == null) emptySet() else (0 until pa.length()).mapNotNull { pa.optJSONObject(it)?.optString("stringValue") }.toSet().let(StaffPerms::expand),
                active = f?.optJSONObject("active")?.optBoolean("booleanValue") == true
            )
        }
    }

    private fun saveStaff(m: StaffMember) {
        val perms = JSONArray(); StaffPerms.toSave(m.perms).forEach { perms.put(s(it)) }
        val fields = JSONObject()
            .put("name", s(m.name)).put("email", s(m.email))
            .put("perms", JSONObject().put("arrayValue", JSONObject().put("values", perms)))
            .put("active", JSONObject().put("booleanValue", m.active))
        ok(http("$docs/staff/${m.uid}", "POST", JSONObject().put("fields", fields).toString(),
            headers = bearer() + ("X-HTTP-Method-Override" to "PATCH")))
    }

    suspend fun update(m: StaffMember) = withContext(Dispatchers.IO) { saveStaff(m) }

    /** Creates the moderator's login (email + password) and gives access. */
    suspend fun addModerator(name: String, email: String, password: String, perms: Set<String>): StaffMember = withContext(Dispatchers.IO) {
        if (password.length < 6) throw AdminException("Password must be at least 6 characters")
        val r = http(
            "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${store.apiKey}", "POST",
            JSONObject().put("email", email.trim()).put("password", password).put("returnSecureToken", true).toString()
        )
        val j = runCatching { JSONObject(r.body) }.getOrDefault(JSONObject())
        val uid = if (r.code in 200..299) j.optString("localId") else {
            val code = j.optJSONObject("error")?.optString("message").orEmpty()
            throw AdminException(if ("EMAIL_EXISTS" in code) "This email already has an account. Ask them for their UID or use another email." else code.ifBlank { "Couldn't create the account" })
        }
        val m = StaffMember(uid, name.trim(), email.trim(), perms, true)
        saveStaff(m)
        m
    }

    suspend fun remove(uid: String) = withContext(Dispatchers.IO) { ok(http("$docs/staff/$uid", "DELETE", headers = bearer())) }

    // ---- premium codes
    private fun newCode(): String {
        val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rnd = java.security.SecureRandom()
        fun part() = (1..4).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
        return "CINE-${part()}-${part()}"
    }

    suspend fun makeCodes(plan: String, days: Int, count: Int, note: String): List<String> = withContext(Dispatchers.IO) {
        val now = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
        (1..count.coerceIn(1, 20)).map {
            val code = newCode()
            val fields = JSONObject()
                .put("plan", s(plan))
                .put("days", JSONObject().put("integerValue", (if (plan == "lifetime") LIFETIME_DAYS else days).toString()))
                .put("used", JSONObject().put("booleanValue", false))
                .put("usedBy", s(""))
                .put("note", s(note))
                .put("createdBy", s(store.email))
                .put("createdAt", JSONObject().put("timestampValue", now))
            ok(http("$docs/codes?documentId=$code", "POST", JSONObject().put("fields", fields).toString(), headers = bearer()))
            code
        }
    }

    suspend fun codes(): List<PremiumCode> = withContext(Dispatchers.IO) {
        val q = JSONObject().put(
            "structuredQuery", JSONObject()
                .put("from", JSONArray().put(JSONObject().put("collectionId", "codes")))
                .put("orderBy", JSONArray().put(JSONObject().put("field", JSONObject().put("fieldPath", "createdAt")).put("direction", "DESCENDING")))
                .put("limit", 60)
        )
        val r = http("$docs:runQuery", "POST", q.toString(), headers = bearer())
        ok(r)
        val arr = JSONArray(r.body)
        (0 until arr.length()).mapNotNull { i ->
            val d = arr.optJSONObject(i)?.optJSONObject("document") ?: return@mapNotNull null
            val f = d.optJSONObject("fields")
            PremiumCode(
                code = d.optString("name").substringAfterLast('/'),
                days = f?.optJSONObject("days")?.optString("integerValue")?.toIntOrNull() ?: 0,
                used = f?.optJSONObject("used")?.optBoolean("booleanValue") == true,
                usedBy = f?.optJSONObject("usedBy")?.optString("stringValue").orEmpty(),
                note = f?.optJSONObject("note")?.optString("stringValue").orEmpty(),
                createdAt = f?.optJSONObject("createdAt")?.optString("timestampValue").orEmpty(),
                plan = f?.optJSONObject("plan")?.optString("stringValue").orEmpty().ifBlank { "pro" }
            )
        }
    }

    suspend fun deleteCode(code: String) = withContext(Dispatchers.IO) { ok(http("$docs/codes/$code", "DELETE", headers = bearer())) }
}


/** Titles from Server 2 (the user's own worker set as "server2Url" in System settings). */
object Server2Posters {
    /** Used when the app settings have no Server 2 link (the phone app has the same one built in). */
    const val DEFAULT = "https://cinedor-server2.khanbhai19u.workers.dev"
    private val http = okhttp3.OkHttpClient.Builder()
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    /** Newest uploads: Server 2's Home page plus the first page of its full list. */
    suspend fun newest(base: String): List<PosterItem> =
        (loadPath(base, "/list?page=1") + loadPath(base, "/home")).distinctBy { it.path.ifBlank { it.title } }

    suspend fun load(base: String, query: String): List<PosterItem> =
        loadPath(base, if (query.isBlank()) "/home" else "/search?q=" + URLEncoder.encode(query.trim(), "UTF-8"))

    suspend fun loadPath(base: String, path: String): List<PosterItem> = withContext(Dispatchers.IO) {
        if (!base.startsWith("https://")) return@withContext emptyList()
        runCatching {
            http.newCall(okhttp3.Request.Builder().url(base.trimEnd('/') + path).build()).execute().use { r ->
                val arr = JSONObject(r.body?.string().orEmpty()).optJSONArray("items") ?: return@use emptyList()
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val p = o.optString("path")
                    val t = o.optString("title")
                    if (p.isBlank() || t.isBlank()) return@mapNotNull null
                    val series = p.startsWith("/series/") || p.startsWith("/drama/") || p.startsWith("/anime/")
                    PosterItem(
                        id = p.hashCode().toLong(),
                        title = t,
                        year = Regex("(19|20)\\d{2}").find(t)?.value.orEmpty(),
                        type = if (series) "Series" else "Movie",
                        poster = o.optString("poster"),
                        backdrop = o.optString("poster"),
                        overview = "",
                        rating = 0.0,
                        cid = p, src = "movielinkbd", path = p
                    )
                }.distinctBy { it.id }
            }
        }.getOrDefault(emptyList())
    }
}
