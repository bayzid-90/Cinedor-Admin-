package com.cinedor.admin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler

/** The real admin app with a made-up server: the side menu, every page and who may see it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class AdminMenuTest {
    companion object {
        @Volatile var perms: List<String>? = null
        val saved = mutableListOf<String>()
        private var installed = false
        private fun s(v: String) = JSONObject().put("stringValue", v)
        private val config = JSONObject("""{"premium":{"enabled":true},"community":{"enabled":true},"announcement":{"enabled":false},
            "premiumSystem":{"enabled":true},"posterLink":{"enabled":true,"link":"https://t.me/cinedorbd"},"pinned":[{},{},{}],"apiServers":[{"n":8,"name":"Cinedor1","link":"https://api.example.com/x","on":true,"news":"https://api.example.com/new"},{"n":9,"name":"Off one","link":"https://b.example.com/x","on":false}]}""")

        private fun answer(u: String, body: String): Pair<Int, String> = when {
            "securetoken" in u -> 200 to JSONObject().put("id_token", "t").put("expires_in", "3600").put("refresh_token", "test")
                .put("user_id", if (perms == null) uid() else "mod1").toString()
            "/staff/mod1" in u -> 200 to JSONObject().put("fields", JSONObject().put("active", JSONObject().put("booleanValue", true)).put("name", s("Rafi"))
                .put("perms", JSONObject().put("arrayValue", JSONObject().put("values", JSONArray(perms!!.map { s(it) }))))).toString()
            "/config/app" in u -> {
                if (body.isNotBlank()) saved += JSONObject(body).getJSONObject("fields").getJSONObject("json").getString("stringValue")
                200 to JSONObject().put("fields", JSONObject().put("json", s(config.toString()))).toString()
            }
            "/staff?" in u -> 200 to JSONObject().put("documents", JSONArray().put(JSONObject().put("name", "x/staff/m1").put("fields", JSONObject()
                .put("name", s("Rafi")).put("email", s("rafi@example.com")).put("active", JSONObject().put("booleanValue", true))
                .put("perms", JSONObject().put("arrayValue", JSONObject().put("values", JSONArray(listOf("popups", "feedback").map { s(it) }))))))).toString()
            ":runQuery" in u -> 200 to "[]"
            else -> 404 to "{}"
        }

        private fun uid(): String = Class.forName("com.cinedor.admin.AdminApiKt").declaredFields
            .first { it.name == "ADMIN_UID" }.apply { isAccessible = true }.get(null) as String
    }

    private class Fake(u: URL) : HttpURLConnection(u) {
        private val sent = ByteArrayOutputStream()
        private val r by lazy { answer(url.toString(), sent.toString()) }
        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy() = false
        override fun getOutputStream() = sent
        override fun getResponseCode() = r.first
        override fun getInputStream() = ByteArrayInputStream(r.second.toByteArray())
        override fun getErrorStream() = ByteArrayInputStream(r.second.toByteArray())
    }

    @Before fun offline() {
        // Once per run: it stays from one test to the next.
        runCatching { androidx.work.WorkManager.initialize(ApplicationProvider.getApplicationContext(), androidx.work.Configuration.Builder().build()) }
        saved.clear()
        TitleSource.now = Titles
        if (!installed) {
            installed = true
            URL.setURLStreamHandlerFactory { p ->
                if (p != "https") null else object : URLStreamHandler() { override fun openConnection(u: URL): URLConnection = Fake(u) }
            }
        }
    }

    @org.junit.After fun leave() { AdminStore.sharedPrefs(ApplicationProvider.getApplicationContext<Context>()).edit().clear().commit(); TitleSource.now = EveryServer }

    /** Made-up servers: one title is on two of them, and each has one page of older titles. */
    private object Titles : TitleSource {
        private val art = System.getenv("POSTER_DIR") ?: "/tmp/claude-0/-home-user/1b8995e6-efb2-5581-937b-497591c6ea39/scratchpad/realp"
        private fun t(n: Int, name: String, pic: Int) = PosterItem(
            id = (name + n).hashCode().toLong(), title = name, year = "2026", type = if (pic % 2 == 0) "Movie" else "Series", poster = "file://$art/p$pic.png",
            backdrop = "file://$art/p$pic.png", overview = "", rating = 0.0, cid = "$n-$name",
            src = mapOf(1 to "moviebox", 2 to "movielinkbd", 3 to "movienest", 6 to com.example.data.remote.Server6Client.SOURCE, 7 to com.example.data.remote.Server7Client.SOURCE)[n] ?: "api$n", path = "/x"
        )
        override suspend fun newest(config: JSONObject?) = mapOf(
            1 to listOf(t(1, "First Film", 0), t(1, "Second Show", 1)), 2 to listOf(t(2, "First Film (2026)", 0), t(2, "Third Film", 2)),
            3 to listOf(t(3, "Fourth Show", 3)), 6 to listOf(t(6, "Fifth Film", 4)), 8 to listOf(t(8, "Sixth Show", 5))
        )
        override suspend fun page(config: JSONObject?, server: Int, page: Int) = if (page == 2 && server < 8) listOf(t(server, "Older $server", server % 6)) else emptyList()
        override suspend fun search(config: JSONObject?, text: String) = mapOf(3 to listOf(t(3, "Found Three", 3)), 8 to listOf(t(8, "Found Api", 5)))
    }

    private fun idle(times: Int = 12) = repeat(times) {
        Thread.sleep(15); Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
    }

    private fun roots(v: View): List<RootForTest> =
        (if (v is RootForTest) listOf(v) else emptyList()) + if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()

    private fun nodes(a: MainActivity): List<SemanticsNode> =
        roots(a.window.decorView).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }

    private fun SemanticsNode.words() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
        config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    private fun tag(a: MainActivity, t: String) = nodes(a).firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == t }
    private fun has(a: MainActivity, text: String) = nodes(a).any { n -> n.words().any { text in it } }

    private fun tap(n: SemanticsNode?) { n!!.config[SemanticsActions.OnClick].action!!.invoke(); idle() }
    private fun tap(a: MainActivity, text: String) =
        tap(nodes(a).lastOrNull { n -> n.words().any { it == text } && n.config.getOrNull(SemanticsActions.OnClick) != null })

    private fun shot(a: MainActivity, name: String) {
        val v = a.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        // Drawn twice: pictures only start loading once they have been laid out.
        v.draw(Canvas(b)); idle(if (name.startsWith("new_")) 60 else 1); v.draw(Canvas(b))
        val dir = System.getenv("SCREENSHOT_DIR") ?: return
        File(dir, "admin2_$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun open(p: List<String>?, block: (MainActivity) -> Unit) {
        perms = p
        AdminStore.sharedPrefs(ApplicationProvider.getApplicationContext<Context>()).edit().clear()
            .putString("refresh", "test").putString("email", "cinedor@example.com")
            .putString("role", if (p == null) "admin" else "moderator").putStringSet("perms", p.orEmpty().toSet()).commit()
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            idle(20)
            sc.onActivity { block(it) }
        }
    }

    @Test fun everyPageOpens() = open(null) { a ->
        shot(a, "dashboard")
        val inside = mapOf(
            AdminPage.USERS to "Users", AdminPage.PREMIUM to "Fan Card plans", AdminPage.ADS to "Sponsored",
            AdminPage.LINKS to "Pick a title", AdminPage.POPUPS to "Join us popup", AdminPage.CONTROL to "Force update",
            AdminPage.SECTIONS to "Live TV tab", AdminPage.SERVERS to "Server 2", AdminPage.API to "Add API", AdminPage.TV to "All TV channels",
            AdminPage.MUSIC to "YouTube Music", AdminPage.LOGIN to "Google login", AdminPage.BRAND to "Cinedor voice",
            AdminPage.TEAM to "You · Admin", AdminPage.SETTINGS to "Notification server"
        )
        AdminPage.entries.forEach { p ->
            tap(a, "Menu")
            assertTrue("menu for $p", tag(a, "admin_menu") != null)
            if (p == AdminPage.DASHBOARD) shot(a, "menu")
            tap(tag(a, "menu_${p.name}"))
            idle()
            assertTrue("menu closed after $p", tag(a, "admin_menu") == null)
            assertTrue("title of $p", has(a, p.label))
            inside[p]?.let { assertTrue("$p shows $it", has(a, it)) }
            shot(a, p.name.lowercase())
        }
    }

    @Test fun backClosesMenuThenGoesHome() = open(null) { a ->
        tap(a, "Menu"); tap(tag(a, "menu_SERVERS"))
        tap(a, "Menu")
        a.onBackPressedDispatcher.onBackPressed(); idle()
        assertTrue(tag(a, "admin_menu") == null)
        assertTrue(has(a, "More servers"))
        a.onBackPressedDispatcher.onBackPressed(); idle()
        assertTrue(has(a, "ALL DOWNLOADS"))
        assertFalse(a.isFinishing)
    }

    @Test fun newUploadsShowsEveryServer() = open(null) { a ->
        tap(a, "Menu"); tap(tag(a, "menu_NEW")); idle(120)
        assertEquals(listOf("Server 1", "Server 2", "Server 3", "Server 6", "Server 7", "Cinedor1"), TitleServers.on(config).map { it.name })
        shot(a, "new_all")
        assertTrue(nodes(a).flatMap { it.words() }.toString(), has(a, "All new titles · 6"))
        listOf("Server 3", "Server 6", "Cinedor1").forEach { assertTrue(it, has(a, it)) }
        assertFalse(has(a, "Off one"))
        fun pick(name: String) = tap(nodes(a).first { n -> n.words().firstOrNull() == name && n.words().size == 2 && n.config.getOrNull(SemanticsActions.OnClick) != null })
        pick("Cinedor1")
        shot(a, "new_api")
        assertTrue(nodes(a).flatMap { it.words() }.toString(), has(a, "All new titles · 1")); assertTrue(has(a, "Sixth Show"))
        pick("Server 2")
        assertTrue(has(a, "All new titles · 2"))
    }

    @Test fun savedTitlesKnowTheirServer() {
        com.example.data.remote.ConsoleSource.parse(config.toString())
        fun of(src: String) = PosterItem(1, "X", "", "Movie", "", "", "", 0.0, "1", src).serverNumber()
        assertEquals(listOf(1, 1, 2, 3, 4), listOf("", "moviebox", "movielinkbd", "movienest", "bdhd").map { of(it) })
    }

    @Test fun oldPermissionsKeepTheirPages() {
        assertEquals(setOf("popups", "titles", "waiting", "ultra"), StaffPerms.expand(setOf("popups")))
        assertEquals(setOf("ads", "links"), StaffPerms.expand(setOf("ads")))
        // Saved since then: only what is ticked.
        assertEquals(setOf("popups"), StaffPerms.expand(StaffPerms.toSave(setOf("popups"))))
        assertEquals(StaffPerms.all.size, StaffPerms.all.toSet().size)
    }

    @Test fun eachPageCanBeGivenAlone() = open(StaffPerms.toSave(setOf("music", "tv", "quality", "community", "waiting")).toList()) { a ->
        tap(a, "Menu")
        val seen = AdminPage.entries.filter { tag(a, "menu_${it.name}") != null }.toSet()
        assertEquals(setOf(AdminPage.DASHBOARD, AdminPage.WAITING, AdminPage.QUALITY, AdminPage.TV, AdminPage.MUSIC, AdminPage.COMMUNITY), seen)
        tap(tag(a, "menu_MUSIC")); assertTrue(has(a, "YouTube Music"))
    }

    @Test fun everythingStillLeavesTheOwnersPages() = open(StaffPerms.toSave(StaffPerms.all.toSet()).toList()) { a ->
        tap(a, "Menu")
        assertEquals(setOf(AdminPage.CONTROL, AdminPage.LOGIN, AdminPage.TEAM, AdminPage.SETTINGS), AdminPage.entries.filter { tag(a, "menu_${it.name}") == null }.toSet())
    }

    @Test fun teamShowsEveryPage() = open(null) { a ->
        tap(a, "Menu"); tap(tag(a, "menu_TEAM")); idle()
        listOf("Everything below", "Music", "Live TV", "Cinedor Ultra").forEach { assertTrue(it, has(a, it)) }
        shot(a, "team_perms")
    }

    @Test fun moderatorSeesOnlyOwnPages() = open(listOf("feedback", "ads")) { a ->
        tap(a, "Menu")
        val seen = AdminPage.entries.filter { tag(a, "menu_${it.name}") != null }
        assertEquals(listOf(AdminPage.DASHBOARD, AdminPage.FEEDBACK, AdminPage.ADS, AdminPage.LINKS), seen)
        shot(a, "moderator")
    }

    @Test fun switchIsPublishedWithTheOldSettings() = open(null) { a ->
        tap(a, "Menu"); tap(tag(a, "menu_SECTIONS"))
        val sw = nodes(a).first { it.config.getOrNull(SemanticsProperties.ToggleableState) != null }
        tap(sw)
        assertTrue(has(a, "Unsaved changes"))
        shot(a, "unsaved")
        tap(a, "Publish")
        // The question is its own window.
        val dialog = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView
        val yes = roots(dialog).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }
            .first { n -> n.words() == listOf("Publish") && n.config.getOrNull(SemanticsActions.OnClick) != null }
        tap(yes); idle(20)
        val out = JSONObject(saved.single())
        assertFalse(out.getJSONObject("sections").getBoolean("explore"))
        assertEquals("https://t.me/cinedorbd", out.getJSONObject("posterLink").getString("link"))
        assertEquals(3, out.getJSONArray("pinned").length())
    }
}
