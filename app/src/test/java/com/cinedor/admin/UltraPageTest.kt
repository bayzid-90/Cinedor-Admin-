package com.cinedor.admin

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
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

/** Cinedor Ultra: what the Admin app finds by itself, what is added and taken out by hand, and what the phones read. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class UltraPageTest {
    private val c get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val art = System.getenv("POSTER_DIR").orEmpty()
    private var t = 1_800_000_000_000L
    private var saved = """{"premium":{"enabled":true},"serversOn":{"server4":true}}"""
    private var text: String? = null
    private var docWrites = 0
    private val sharp = HashMap<String, Map<Int, String>>()
    private val pages = HashMap<Int, List<List<MediaItem>>>()
    private val looked = ArrayList<String>()
    private val dir by lazy { File(c.cacheDir, "ultra").apply { deleteRecursively(); mkdirs() } }
    private val desk by lazy { WaitAdmin(c, AdminStore(c), { "Firebase" to saved }, { saved = it }, { null }, { }, { t }) }
    private val ultra by lazy { UltraAdmin(dir, desk, { text }, { text = it; docWrites++ }, { t }) }

    private fun film(n: Int, title: String, pic: Int = 0, at: Long = 0L, year: String = "2026", adult: Boolean = false, series: Boolean = false) = MediaItem(
        id = "/$n/$title", title = title, posterUrl = "file://$art/p$pic.png", source = listOf("", "moviebox", "movielinkbd", "movienest", "bdhd", "rtally", Server6Client.SOURCE, Server7Client.SOURCE).getOrElse(n) { "api$n" },
        year = year, addedAt = at, genres = listOf(if (adult) "Adult" else "Action"), mediaType = if (series) MediaCategoryType.SERIES else MediaCategoryType.MOVIE
    )
    private fun go(vararg new: MediaItem, most: Int = 20) = runBlocking { ultra.round(JSONObject(saved), new.groupBy { TitleVersions.serverOf(it) }, most, 60_000L) }
    private val names get() = UltraDoc.of(text).list.map { it.item.title }

    @Before fun up() {
        WaitSource.now = object : WaitSource {
            override suspend fun newest(config: JSONObject?) = emptyMap<Int, List<MediaItem>>()
            override suspend fun page(config: JSONObject?, server: Int, page: Int) = pages[server]?.getOrNull(page - 1).orEmpty()
            override suspend fun look(items: List<MediaItem>): TitleInfo {
                looked += items.first().title
                val s = sharp[items.first().title] ?: mapOf(TitleVersions.serverOf(items.first()) to "1080p")
                return TitleInfo(s.map { (n, q) -> ServerInfo(n, listOf("Original"), listOf(q, "720p"), true, false, QualityPlan.valueOf(q).takeIf { it >= 1440 } ?: 0) }, 0, listOf("Action"), "", "7.1")
            }
        }
    }
    @After fun down() { WaitSource.now = LiveWait; QualitySource.now = Servers; UltraNav.adding = false; Ultra.forget() }

    @Test fun findsNewAndOldOnesByItself() {
        sharp["King"] = mapOf(2 to "2160p"); sharp["Borbaad"] = mapOf(6 to "1440p"); sharp["Old Gem"] = mapOf(2 to "2160p"); sharp["Secret"] = mapOf(2 to "2160p")
        sharp["Off Server"] = mapOf(5 to "2160p", 2 to "1080p")
        pages[2] = listOf(listOf(film(2, "Old Gem", year = "2001"), film(2, "Plain", year = "2003")), listOf(film(2, "Older", year = "1999")))
        val p = go(film(2, "King", at = t - 1000), film(6, "Borbaad"), film(3, "Moana"), film(2, "Secret", adult = true), film(2, "Off Server"))
        // 18+ is never looked at, a server that is switched off doesn't count, the old ones stand behind the new ones.
        assertEquals(3, p.found); assertEquals(setOf("King", "Borbaad"), names.take(2).toSet()); assertEquals("Old Gem", names[2]); assertFalse("Secret" in looked)
        assertEquals(1, docWrites); assertTrue(JSONObject(saved).getJSONObject("premium").getBoolean("enabled"))
        // Nothing is asked twice, and nothing new means nothing is written.
        looked.clear(); go(film(2, "King", at = t - 1000), film(3, "Moana")); assertTrue(looked.toString(), looked.isEmpty()); assertEquals(1, docWrites)
        // The 4K file comes a day later.
        sharp["Moana"] = mapOf(3 to "2160p"); t += 25 * 3_600_000L; go(film(3, "Moana")); assertTrue("Moana" in names); assertEquals("New ones first", "Moana", names[0])
        // What the phones make of it.
        Ultra.update(JSONObject(saved).getJSONObject("ultra")); Server6Client.allowed = true
        val row = Ultra.row(); assertEquals(listOf("4K", "2K"), listOf("King", "Borbaad").map { n -> row.first { it.title == n }.qualityBadge }); assertEquals("movielinkbd", row.first { it.title == "King" }.source)
    }

    @Test fun takenOutStaysOutAndTheSameNameIsNotTheSameFilm() {
        sharp["King"] = mapOf(2 to "2160p"); go(film(2, "King"))
        runBlocking { ultra.takeOut(null, UltraDoc.of(text).list.single()) }; assertTrue(names.isEmpty())
        File(dir, "ultra_seen.json").delete(); go(film(2, "King")); assertTrue(names.isEmpty())
        go(film(2, "King", year = "1997")); assertEquals("1997", UltraDoc.of(text).list.single().item.year)
        runBlocking { val o = UltraDoc.of(text).out.single(); ultra.add(null, Ultra.Entry(o.item, o.quality, t, true)) }; val d = UltraDoc.of(text); assertEquals(2, d.list.size); assertTrue(d.out.isEmpty()); assertTrue(d.list[0].mine)
        runBlocking { ultra.switch(null, false) }; assertFalse(UltraAdmin.on(JSONObject(saved)))
    }

    @Test fun aRoundWithoutTimeLosesNothing() {
        repeat(30) { sharp["Film $it"] = mapOf(2 to "2160p") }
        pages[2] = listOf((0 until 30).map { film(2, "Film $it", year = "2010") })
        repeat(4) { t += 1000; go(most = 10) }; assertEquals(30, names.size); assertEquals(30, looked.size)
    }

    @Test fun thePage() {
        val pics = listOf("King", "Avengers: Doomsday", "Dune: Part Three", "Toofan", "Borbaad", "Stranger Things")
        text = UltraDoc(pics.mapIndexed { i, n -> Ultra.Entry(film(2, n, i), if (i in 3..4) 1440 else 2160, t - i * 1000, i == 3) }, listOf(Ultra.Entry(film(2, "Left", 1), 2160, 1))).json()
        sharp["War 2"] = mapOf(2 to "2160p"); sharp["King"] = mapOf(2 to "2160p"); sharp["Warfare"] = mapOf(2 to "1080p"); sharp["War Room"] = emptyMap()
        QualitySource.now = object : QualitySource by Servers {
            override suspend fun search(text: String) = listOf(film(2, "War 2", 2, year = "2025"), film(6, "War 2", 2, year = "2025"), film(3, "Warfare", 3, year = "2025"), film(4, "War Room", 4, year = "2015"), film(2, "King", 0), film(2, "War Nights", 1, adult = true))
        }
        val cs = ConfigState().also { it.config = JSONObject(saved) }
        val a = org.robolectric.Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val store = AdminStore(a); val auth = AdminAuth(store)
        a.setContent { androidx.compose.material3.MaterialTheme(androidx.compose.material3.darkColorScheme()) { Box(Modifier.fillMaxSize().auroraBackground().padding(top = 12.dp)) { UltraScreen(store, cs, ConfigRepo(store, WorkerApi(store, auth), auth), ultra) } } }
        wait(a) { has(a, "6 titles") }; idle(25); shot(a, "ultra_1")
        press(a, "out_king|m"); wait(a) { "King" !in names && has(a, "5 titles") }
        press(a, "ultra_add"); idle(5); type(a, "", "war"); press(a, "ultra_go"); wait(a) { has(a, "Best is 1080p") && has(a, "No video found") && nodes(a).count { "Add" in texts(it) } == 2 }; assertFalse(has(a, "War Nights")); idle(25); shot(a, "ultra_2")
        press(a, "add_movielinkbd/2/War 2"); wait(a) { "War 2" in names && has(a, "Added") }; assertTrue(UltraDoc.of(text).list.first { it.item.title == "War 2" }.mine); assertTrue("War 2" in saved)
        UltraNav.adding = false; idle(8); tap(a, "Left out"); idle(8); press(a, "back_king|m"); wait(a) { "King" in names }
        press(a, "ultra_on"); wait(a) { !UltraAdmin.on(JSONObject(saved)) && has(a, "Switched off") }
    }

    private fun idle(n: Int) = repeat(n) { Thread.sleep(12); org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(80)) }
    private fun wait(a: ComponentActivity, ok: () -> Boolean) { var n = 0; while (n++ < 250) { idle(2); draw(a); if (ok()) return }; shot(a, "ultra_err"); fail("Waited for nothing: " + nodes(a).flatMap { texts(it) } + " " + saved) }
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
