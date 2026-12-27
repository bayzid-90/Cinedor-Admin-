package com.cinedor.admin

import android.os.Looper
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.*
import com.example.data.remote.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import java.io.File

/** The Waiting page: what comes, what the admin decides, and what the phones make of it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class WaitingPageTest {
    private val c get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val real = System.currentTimeMillis()
    private var t = real
    private var saved = """{"premium":{"enabled":true}}"""
    private var from = "Firebase"
    private var log: String? = null
    private val list = HashMap<Int, List<MediaItem>>()
    private val art = System.getenv("POSTER_DIR") ?: "/tmp/claude-0/-home-user/1b8995e6-efb2-5581-937b-497591c6ea39/scratchpad/realp"
    private val store by lazy { AdminStore(c).apply { displayName = "Rakib" } }
    private val desk by lazy { WaitAdmin(c, store, { from to saved }, { saved = it }, { log }, { log = it }, { t }) }
    private val noVideo = HashSet<String>()

    private fun film(n: Int, title: String, at: Long = 0L, pic: Int = 0, series: Boolean = false, adult: Boolean = false, year: String = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR).toString()) = MediaItem(
        id = "$n$title", title = title, posterUrl = if (pic < 0) "" else "file://$art/p$pic.png", backdropUrl = if (pic < 0) "" else "file://$art/p$pic.png", mediaType = if (series) MediaCategoryType.SERIES else MediaCategoryType.MOVIE,
        source = listOf("", "moviebox", "movielinkbd", "movienest", "bdhd", "rtally", Server6Client.SOURCE, Server7Client.SOURCE).getOrElse(n) { "api$n" }, year = year, addedAt = at,
        genres = if (adult) listOf("Adult") else listOf("Action"), description = "The heroes come together again when a new danger puts every world at risk.", rating = "8.4"
    )
    private fun on(more: (JSONObject) -> Unit = {}) = runBlocking { desk.change(null) { desk.turnOn(it); more(it) } }
    private fun find() = runBlocking { desk.find(JSONObject(saved)).cards }
    private fun edit(f: (JSONObject) -> Unit) = runBlocking { desk.change(null, f) }
    /** What a phone shows, from the saved settings. */
    private fun phone(m: MediaItem): Boolean { Waiting.update(JSONObject(saved).optJSONObject("waiting")); return Waiting.visible(m).also { Waiting.update(null) } }

    @Before fun up() {
        c.getSharedPreferences("cinedor_admin_waiting", 0).edit().clear().commit(); WaitNav.home(); WaitNav.card = null
        Waiting.now = { t }
        WaitSource.now = object : WaitSource {
            override suspend fun newest(config: JSONObject?) = list.toMap()
            override suspend fun look(items: List<MediaItem>): TitleInfo {
                val ok = items.none { it.title in noVideo }
                return TitleInfo(items.map { TitleVersions.serverOf(it) }.distinct().map { n -> ServerInfo(n, items.filter { TitleVersions.serverOf(it) == n }.map { TitleVersions.languageOf(it) }.distinct() + if (n == 1) listOf("Hindi", "Tamil") else emptyList(), if (ok) listOf("1080p", "720p", "480p") else emptyList(), ok, ok) }, if (items[0].mediaType == MediaCategoryType.SERIES) 8 else 0, listOf("Action"), "", "")
            }
        }
    }
    @After fun down() { WaitSource.now = LiveWait; Waiting.now = System::currentTimeMillis; Waiting.update(null); WaitNav.home() }

    @Test fun oldTitlesNeverFloodThePage() {
        list[1] = listOf(film(1, "Moana")); list[4] = listOf(film(4, "Old", t - 9_000_000)); on(); assertTrue(find().isEmpty())
        t += 60_000; val dune = film(4, "Dune", t); list[4] = listOf(dune) + list[4]!!; list[1] = listOf(film(1, "Mantis")) + list[1]!!
        // A server added later: what it has the first time is old.
        list[8] = listOf(film(8, "From My API")); val got = find()
        assertEquals(setOf("Dune", "Mantis"), got.map { it.name }.toSet()); assertEquals(listOf("Dune"), got.filter { it.waits }.map { it.name })
        list[8] = listOf(film(8, "Second", t + 1)) + list[8]!!; t += 2; assertTrue(find().any { it.name == "Second" && it.waits })
        assertFalse(phone(dune)); t += 6 * 60_000; assertTrue(phone(dune)); assertTrue(find().none { it.waits })
        assertTrue("Other settings stay", JSONObject(saved).getJSONObject("premium").getBoolean("enabled"))
    }

    @Test fun byHandEverythingWaitsAndUndoWorks() {
        list[1] = listOf(film(1, "Moana")); on { desk.set(it, "auto", false) }; find(); t += 60_000
        val dune = film(4, "Dune", t); val mantis = film(1, "Mantis"); list[4] = listOf(dune); list[1] = listOf(mantis, film(1, "Moana"))
        // Server 1 gives no time: the Admin app puts it on hold itself.
        // An old film that turns up in a popular list is not new.
        list[1] = list[1]!! + film(1, "Man on Fire", year = "2004") + film(1, "Heat").copy(releaseDate = "1995-12-15"); find(); assertTrue(find().none { it.name == "Man on Fire" || it.name == "Heat" })
        find() // the first look at Server 4 makes it known
        assertTrue(phone(mantis)); assertEquals(2, runBlocking { desk.keepBack(JSONObject(saved), find()) }); assertFalse(phone(mantis)); assertFalse(phone(dune)); assertTrue(phone(film(1, "Moana")))
        for (m in listOf(dune, mantis)) {
            val card = find().first { it.name == m.title }; val done = desk.done(card, "ok")
            edit { desk.approve(it, card) }; t += 5_000; assertTrue(phone(m)); assertFalse(find().first { it.name == m.title }.waits)
            edit { desk.undo(it, done) }; assertFalse(phone(m)); assertTrue(find().first { it.name == m.title }.waits)
            edit { desk.leaveOut(it, card) }; assertFalse(phone(m)); t += 90_000_000; assertFalse("Left out for good", phone(m)); t -= 90_000_000
            edit { desk.undo(it, desk.done(card, "no")) }; assertTrue(find().first { it.name == m.title }.waits)
            edit { desk.approve(it, card, t + 3_600_000) }; assertFalse(phone(m)); t += 3_601_000; assertTrue(phone(m)); t -= 3_601_000
        }
        t += 100_000_000; assertTrue("Nobody looked: it goes in after a day", phone(film(4, "Third", t - 90_000_000)))
    }

    @Test fun aNewDubWaitsAloneAndOneServerCanBeLeftOut() {
        val old = film(4, "Dune", t - 5_000_000); list[4] = listOf(old); on { desk.set(it, "auto", false) }; find(); t += 60_000
        val hindi = film(6, "Dune [Hindi]", t); list[6] = listOf(hindi); find()
        val card = find().single(); assertTrue(card.extra); assertEquals(listOf("Hindi"), card.dubs); assertTrue(phone(old)); assertFalse(phone(hindi))
        edit { desk.leaveOut(it, card) }; assertTrue("The film stays", phone(old)); assertFalse(phone(hindi))
        edit { desk.undo(it, desk.done(card, "no")) }; edit { desk.approve(it, card) }; assertTrue(phone(hindi))
        edit { desk.leaveOut(it, card, listOf(Waiting.copyKey(hindi))) }; assertFalse(phone(hindi)); assertTrue(phone(old)); edit { desk.bringBack(it, listOf(Waiting.copyKey(hindi))) }; assertTrue(phone(hindi))
        // A series that this site dates again: its next episode goes straight in.
        val s = film(2, "Gift (2026) S01 [Ep 01 Added]", t, series = true); list[2] = listOf(film(2, "Before", 5)); find(); list[2] = listOf(s) + list[2]!!
        val sc = find().first { it.series }; assertFalse(phone(s)); edit { desk.approve(it, sc) }; assertTrue(phone(s.copy(addedAt = t + 9_000_000, title = "Gift (2026) S01 [Ep 01-02 Added]")))
    }

    @Test fun promotionsGoWithItButNeverForAdultTitles() {
        list[4] = listOf(film(4, "Old", 5), film(4, "Older", 5, adult = true)); on(); find(); t += 1000
        list[4] = listOf(film(4, "Dune", t), film(4, "Night", t, adult = true)); val (adult, dune) = find().partition { it.adult }.let { it.first.single() to it.second.single() }
        edit { desk.edit(it, "Dune", JSONObject("""{"title":"Dune Three","caption":"The war begins"}""")); desk.approve(it, dune, real + 3_600_000); desk.promote(it, dune, Promo(slider = true, pin = true, popup = true, first = true), real + 3_600_000); desk.promote(it, adult, Promo(slider = true, pin = true, popup = true, first = true)) }
        val j = JSONObject(saved); assertEquals(1, j.getJSONArray("carousel").length()); assertEquals("Dune Three", j.getJSONArray("pinned").getJSONObject(0).getString("title")); assertEquals("The war begins", j.getJSONObject("spotlight").getString("message"))
        val conf = ConsoleSource.parse(saved)!!; assertTrue("Not before its time", conf.carousel.isEmpty() && conf.pinned.isEmpty()); assertFalse(conf.spotlight!!.enabled)
        edit { desk.promote(it, dune, Promo(slider = true, pin = true, popup = true)) }; ConsoleSource.parse(saved)!!.let { assertEquals(1, it.carousel.size); assertEquals(1, it.pinned.size); assertTrue(it.spotlight!!.enabled) }
        assertFalse("18+ waits for a hand even in Auto", run { t += 3_600_000; phone(film(4, "Night", real + 1000, adult = true)) }); ConsoleSource.parse("{}")
    }

    @Test fun nothingIsSavedOverSettingsThatCouldNotBeRead() {
        from = "GitHub"; val before = saved
        assertTrue(runCatching { on() }.isFailure); assertEquals(before, saved)
    }

    /** Every page, tapped through. Pictures go to SCREENSHOT_DIR. */
    @Test fun pages() {
        t = real - 600_000; Waiting.now = System::currentTimeMillis
        list[1] = listOf(film(1, "Moana")); list[4] = listOf(film(4, "Old", 5), film(4, "Older", 5, adult = true)); list[6] = listOf(film(6, "Before", 5)); list[2] = listOf(film(2, "Before", 5)); on(); find(); t = real
        list[1] = listOf(film(1, "Moana"))
        list[6] = listOf(film(6, "Avengers: Doomsday [Hindi]", real - 60_000, 0), film(6, "Ray Gunn [Bangla]", real - 5_000, 3), film(6, "Recep Ivedik 8", real - 1_000, 5))
        list[4] = listOf(film(4, "Avengers: Doomsday", real - 90_000, 0), film(4, "Dune: Part Three", real - 30_000, 1), film(4, "Night Shift", real - 9_000, -1, adult = true), film(4, "Proxies S01", real - 20_000, 4, series = true), film(4, "Spider-Man: Brand New Day", real - 10_000, 2))
        noVideo += "Proxies S01"
        val a = org.robolectric.Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val auth = AdminAuth(store); val api = WorkerApi(store, auth); val repo = ConfigRepo(store, api, auth); val cs = ConfigState().apply { config = JSONObject("{}") }
        a.setContent { androidx.compose.material3.MaterialTheme(androidx.compose.material3.darkColorScheme()) { Box(Modifier.fillMaxSize().auroraBackground().padding(top = 12.dp)) { WaitingScreen(store, api, cs, repo, desk) } } }
        idle(10); shot(a, "wait_off"); saved = """{"premium":{"enabled":true}}"""; t = real - 600_000; press(a, "wait_on"); wait(a) { JSONObject(saved).optJSONObject("waiting")?.optBoolean("on") == true }; t = real
        wait(a) { has(a, "Avengers: Doomsday") && nodes(a).any { "Video plays" in texts(it) } }
        wait(a) { (JSONObject(saved).getJSONObject("waiting").optJSONObject("held")?.length() ?: 0) == 1 }; idle(10); shot(a, "wait_1")
        press(a, "wait_avengers doomsday|m"); wait(a) { WaitNav.at == WaitNav.At.ONE }; idle(20); shot(a, "wait_2"); end(a); shot(a, "wait_2b")
        press(a, "copy_6_Hindi"); wait(a) { JSONObject(saved).getJSONObject("waiting").optJSONObject("no")?.has("avengers doomsday|m|6|hindi") == true }; idle(5); shot(a, "wait_2c"); press(a, "copy_6_Hindi"); wait(a) { JSONObject(saved).getJSONObject("waiting").getJSONObject("no").length() == 0 }
        press(a, "one_Edit"); idle(15); shot(a, "wait_3"); type(a, "The heroes come", "Doom is coming for every world."); type(a, "8.4", "9.1"); press(a, "edit_save"); wait(a) { JSONObject(saved).optJSONObject("titleEdits")?.optJSONObject("avengers doomsday")?.optString("rating") == "9.1" }
        press(a, "one_go"); idle(15); press(a, "also_slider"); idle(5); shot(a, "wait_4"); press(a, "send"); wait(a) { WaitNav.at == WaitNav.At.LIST && JSONObject(saved).getJSONObject("waiting").getJSONObject("ok").has("avengers doomsday|m") }
        assertEquals(1, JSONObject(saved).getJSONArray("carousel").length()); wait(a) { !has(a, "Avengers: Doomsday") }
        press(a, "no_ray gunn|m"); wait(a) { JSONObject(saved).getJSONObject("waiting").getJSONObject("no").has("ray gunn|m") }; wait(a) { log?.contains("Ray Gunn") == true }
        press(a, "wait_select"); idle(10); press(a, "pick_dune part three|m"); press(a, "pick_spider man brand new day|m"); idle(5); shot(a, "wait_5")
        press(a, "many_ok"); wait(a) { JSONObject(saved).getJSONObject("waiting").getJSONObject("ok").has("dune part three|m") && WaitNav.at == WaitNav.At.LIST }; wait(a) { log?.contains("Dune") == true }
        WaitNav.at = WaitNav.At.AUTO; idle(15); shot(a, "wait_6"); press(a, "srv_6_By hand"); wait(a) { JSONObject(saved).getJSONObject("waiting").optJSONObject("servers")?.optString("6") == "hand" }
        end(a); shot(a, "wait_6b"); tap(a, "Bring back"); wait(a) { !JSONObject(saved).getJSONObject("waiting").getJSONObject("no").has("ray gunn|m") }; wait(a) { log?.contains("Ray Gunn") == false }
    }

    private fun idle(n: Int) = repeat(n) { Thread.sleep(12); org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(80)) }
    private fun wait(a: ComponentActivity, ok: () -> Boolean) { var n = 0; while (n++ < 250) { idle(2); draw(a); if (ok()) return }; shot(a, "wait_err"); fail("Waited for nothing: " + nodes(a).flatMap { texts(it) } + " " + saved) }
    private fun roots(v: android.view.View): List<RootForTest> = (if (v is RootForTest) listOf(v) else emptyList()) + if (v is android.view.ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
    private fun nodes(a: ComponentActivity) = roots(a.window.decorView).flatMap { it.semanticsOwner.getAllSemanticsNodes(true) }
    private fun texts(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun has(a: ComponentActivity, t: String) = nodes(a).any { t in texts(it) }
    private fun click(n: SemanticsNode) { (n.config.getOrNull(SemanticsActions.OnClick) ?: error("no click")).action!!.invoke(); idle(4) }
    private fun tap(a: ComponentActivity, t: String) = click(nodes(a).first { t in texts(it) && it.config.getOrNull(SemanticsActions.OnClick) != null })
    private fun press(a: ComponentActivity, tag: String) { draw(a); click(nodes(a).firstOrNull { it.config.getOrNull(SemanticsProperties.TestTag) == tag } ?: error("no $tag in " + nodes(a).mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) })) }
    private fun type(a: ComponentActivity, was: String, text: String) { nodes(a).first { it.config.getOrNull(SemanticsProperties.EditableText)?.text?.startsWith(was) == true }.config[SemanticsActions.SetText].action!!.invoke(androidx.compose.ui.text.AnnotatedString(text)); idle(3) }
    private fun end(a: ComponentActivity) { nodes(a).filter { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }.forEach { it.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, 9000f) }; idle(12) }
    private fun draw(a: ComponentActivity): Bitmap { val v = a.window.decorView; return Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) } }
    private fun shot(a: ComponentActivity, n: String) { val d = System.getenv("SCREENSHOT_DIR") ?: return; draw(a); idle(12); File(d).mkdirs(); File(d, "$n.png").outputStream().use { draw(a).compress(Bitmap.CompressFormat.PNG, 100, it) } }
}
