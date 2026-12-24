package com.cinedor.admin

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.data.model.*
import com.example.data.remote.QualityPlan
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.*
import java.io.File

/** The Quality page with made-up servers: what is shown, moved, switched and saved. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QualityPageTest {
    private val dir = System.getenv("POSTER_DIR").orEmpty()
    private fun s(server: Int, q: String, lang: String = "", format: String = "MP4", size: String = "", page: String = "") =
        StreamOption("$server$q", "$q • Server $server", q, "https://x.test/$server/$q", format, lang, size, downloadPage = page)
    private val links = listOf(
        s(1, "720p", "Hindi", size = "1181116006"), s(1, "1080p", "Hindi", size = "2254857830"), s(1, "Auto", "Hindi", "HLS"),
        s(2, "1080p", "Dual Audio", size = "2.8 GB"), s(4, "720p HEVC", "Hindi", size = "640 MB"), s(3, "720p", "Hindi", "WEB"), s(5, "480p", "Hindi", "WEB")
    )
    private val film = MediaItem("1", "Kalki 2898 AD", "$dir/p0.png", year = "2024")
    private val show = MediaItem("2", "Money Heist", "$dir/p1.png", mediaType = MediaCategoryType.SERIES, year = "2017")
    private val asked = mutableListOf<String>()

    private inner class Fake : QualitySource {
        override suspend fun search(text: String) = listOf(film, show)
        override suspend fun seasons(item: MediaItem) = if (item == show) listOf(1, 2).map { n -> SeasonInfo(n, "Season $n", (1..4).map { EpisodeInfo(n, it, "") }) } else emptyList()
        override suspend fun links(item: MediaItem, movie: Boolean, season: Int, episode: Int): List<StreamOption> { asked += "${item.title}|$movie|$season|$episode"; return links }
        override suspend fun check(link: StreamOption) =
            if (link.format == "WEB") QualitySource.Checked(null, "Can't tell from here (403)") else if ("1080p" in link.url && "/2/" in link.url) QualitySource.Checked(false, "Doesn't open (404)") else QualitySource.Checked(true, "Works")
    }

    private lateinit var a: ComponentActivity
    private val config = JSONObject("""{"serversOn":{"server3":true},"posterLink":{"enabled":true}}""")
    private val saves = mutableListOf<JSONObject>()
    private var fail = false

    @Before fun open() {
        QualitySource.now = Fake()
        val tick = mutableIntStateOf(0)
        a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        a.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().auroraBackground().padding(top = 96.dp)) {
                    QualityScreen(config, tick.intValue) { if (fail) error("No internet"); saves += JSONObject(it.toString()); tick.intValue++ }
                }
            }
        }
        idle()
    }
    @After fun close() { QualitySource.now = Servers }

    private val screen = android.graphics.Canvas(android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888))
    private fun idle(n: Int = 14) {
        repeat(n) { Thread.sleep(10); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)) }
        // Drawing places everything, so a finger finds the rows.
        a.window.decorView.draw(screen)
    }
    private fun roots(v: View): List<RootForTest> = (if (v is RootForTest) listOf(v) else emptyList()) + if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
    private fun nodes(merged: Boolean = true) = roots(a.window.decorView).flatMap { it.semanticsOwner.getAllSemanticsNodes(merged) }
    private fun SemanticsNode.words() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    private fun has(t: String) = nodes(false).any { n -> n.words().any { t in it } }
    private fun tap(t: String) { nodes().last { n -> n.words().any { it == t } && n.config.getOrNull(SemanticsActions.OnClick) != null }.config[SemanticsActions.OnClick].action!!.invoke(); idle() }
    private fun tag(t: String) = nodes(false).first { it.config.getOrNull(SemanticsProperties.TestTag) == t }
    private fun order() = nodes(false).mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag)?.takeIf { t -> t.startsWith("row_") }?.let { t -> t.removePrefix("row_") to it.positionInRoot.y } }.sortedBy { it.second }.map { it.first }
    private fun switches() = nodes(false).filter { it.config.getOrNull(SemanticsProperties.ToggleableState) != null }.sortedBy { it.positionInRoot.y }
    private fun find(name: String) { tag("quality_search").config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(name)); idle() }
    private fun openTitle(name: String) { find(name); tap(name) }

    /** A real finger on the lines at the right of a row. */
    private fun drag(key: String, rows: Float) {
        val b = tag("drag_$key").let { androidx.compose.ui.geometry.Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        val h = b.height
        val t0 = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, y: Float, at: Long) { val e = android.view.MotionEvent.obtain(t0, t0 + at, action, b.center.x, y, 0); e.source = android.view.InputDevice.SOURCE_TOUCHSCREEN; a.window.decorView.dispatchTouchEvent(e); e.recycle(); idle(1) }
        send(android.view.MotionEvent.ACTION_DOWN, b.center.y, 0)
        val steps = 24
        for (i in 1..steps) send(android.view.MotionEvent.ACTION_MOVE, b.center.y + h * rows * i / steps, i * 16L)
        send(android.view.MotionEvent.ACTION_UP, b.center.y + h * rows, 500)
        idle(3)
    }
    private fun shot(name: String) {
        val out = System.getenv("SCREENSHOT_DIR") ?: return
        val v = a.window.decorView; val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b))
        File(out, "real_$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
    }

    @Test fun everyServerSaysWhatItCanDo() {
        shot("empty")
        find("ka"); shot("search")
        tap("Kalki 2898 AD"); shot("stream")
        assertEquals(listOf("1|720p|hindi", "1|1080p|hindi", "1|auto|hindi", "2|1080p|dual audio", "3|720p|hindi", "5|480p|hindi"), order())
        listOf("Stream + Download", "Stream only", "Our player", "Web page", "Cinedor 5 · off", "Cinedor 3 · off", "The servers' own order").forEach { assertTrue(it, has(it)) }
        assertFalse(has("Download only"))
        tap("Download"); shot("download")
        assertEquals(listOf("1|1080p|hindi", "2|1080p|dual audio", "1|720p|hindi", "4|720p hevc|hindi"), order())
        assertTrue(has("Download only")); assertTrue(has("640 MB")); assertTrue(has("2.1 GB"))
        tap("Cinedor 4")
        assertTrue(has("Cinedor 4: stream only, nothing to download."))
        assertEquals(listOf("Kalki 2898 AD|true|0|0"), asked)
    }

    @Test fun dragSwitchAndPublish() {
        openTitle("Kalki 2898 AD")
        drag("2|1080p|dual audio", -3f)
        assertEquals("2|1080p|dual audio", order().first())
        drag("1|720p|hindi", 1f)
        assertEquals(listOf("2|1080p|dual audio", "1|1080p|hindi", "1|720p|hindi"), order().take(3))
        switches()[1].config[SemanticsActions.OnClick].action!!.invoke(); idle()
        tap("Download"); drag("1|720p|hindi", -2f)
        assertEquals("1|720p|hindi", order().first())
        assertTrue(has("Not published yet"))
        tap("Stream"); shot("changed")
        tap("Publish")
        val out = saves.single()
        assertTrue(out.getJSONObject("posterLink").getBoolean("enabled"))
        // The phone app reads the very same settings with the very same code.
        QualityPlan.update(out.getJSONObject("quality"))
        val seen = QualityPlan.mark(film.copy(title = "Kalki 2898 AD (2024) [Hindi Dubbed]", source = "movielinkbd"), true, 0, 0, links.shuffled())
        QualityPlan.update(null)
        assertEquals(listOf("2|1080p|dual audio", "1|720p|hindi"), QualityPlan.toWatch(seen).filter { QualityPlan.watch(it) != QualityPlan.Watch.NO }.map(QualityPlan::key).take(2))
        assertEquals("1|720p|hindi", QualityPlan.key(QualityPlan.toSave(seen).first { QualityPlan.isFile(it) }))
        assertTrue(has("Changed by you"))
        // Reset takes it out of the settings again.
        tap("Reset")
        assertFalse(saves.last().has("quality"))
        assertEquals("1|720p|hindi", order().first())
    }

    @Test fun seriesAndOneEpisode() {
        openTitle("Money Heist")
        assertTrue(has("Your order is used in every episode"))
        drag("1|1080p|hindi", -1f); tap("Publish")
        tap("One episode"); tap("Season 2"); tap("E3"); shot("episode")
        assertEquals("Money Heist|false|2|3", asked.last())
        assertEquals("1|1080p|hindi", order().first())
        assertTrue(has("Same as the whole series"))
        drag("3|720p|hindi", -4f); tap("Publish")
        val t = saves.last().getJSONObject("quality").getJSONObject("money heist")
        assertEquals(listOf("all", "s2e3"), QualityPlans.parts(t))
        assertEquals("1|1080p|hindi", t.getJSONObject("all").getJSONArray("play").getString(0))
        assertEquals("3|720p|hindi", t.getJSONObject("s2e3").getJSONArray("play").getString(0))
        tap("Back"); find(""); shot("list")
        assertTrue(has("Series · whole series, S2 E3"))
    }

    @Test fun lastOneCannotBeSwitchedOff() {
        openTitle("Kalki 2898 AD")
        repeat(6) { i -> switches()[i].config[SemanticsActions.OnClick].action!!.invoke(); idle(2) }
        assertEquals(1, switches().count { it.config[SemanticsProperties.ToggleableState] == androidx.compose.ui.state.ToggleableState.On })
    }

    @Test fun checkShowsWhatWorks() {
        openTitle("Kalki 2898 AD"); tap("Check"); shot("check")
        listOf("Works", "Doesn't open (404)", "Can't tell from here (403)").forEach { assertTrue(it, has(it)) }
    }

    @Test fun nothingIsLostWhenSavingFails() {
        openTitle("Kalki 2898 AD"); drag("1|1080p|hindi", -1f); fail = true; tap("Publish")
        assertFalse(config.has("quality"))
        assertTrue(has("Not published yet"))
        assertEquals("1|1080p|hindi", order().first())
    }
}
