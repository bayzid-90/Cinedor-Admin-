package com.cinedor.admin

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.*
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Live TV notifications: the channel list, the link and the picture made from the logo. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class TvNotifyTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val m3u = """
        #EXTM3U
        #EXTINF:-1 tvg-id="TSports.bd@SD" tvg-logo="https://x.test/t.png",T Sports (720p)
        https://x.test/t.m3u8
        #EXTINF:-1 tvg-id="NTV.bd@SD" tvg-logo="https://x.test/n.png",NTV (720p)
        https://x.test/n.m3u8
        #EXTINF:-1 tvg-id="Old.bd@SD",Old TV
        https://x.test/o.m3u8
    """.trimIndent()

    @Test fun listFollowsThePanel() {
        val list = com.example.data.remote.TvChannels.parse(m3u)
        val cfg = JSONObject("""{"tvChannels":[{"name":"Nagorik TV","url":"https://x.test/a.m3u8","logo":"https://x.test/a.png"}],"tvOverrides":[{"key":"oldtv","hidden":true},{"key":"ntv","name":"NTV News","logo":"https://x.test/new.png"}]}""")
        val got = TvNotify.withConfig(list, cfg)
        assertEquals(setOf("Nagorik TV", "T Sports", "NTV News"), got.map { it.name }.toSet())
        assertEquals("https://x.test/new.png", got.first { it.name == "NTV News" }.logo)
        val u = android.net.Uri.parse(TvNotify.link(got.first { it.name == "T Sports" }))
        assertEquals("tv", u.host); assertEquals("T Sports", u.getQueryParameter("t")); assertTrue(u.getQueryParameter("id")!!.startsWith("tv_"))
    }

    @Test fun addedChannelsComeFirst() {
        val cfg = JSONObject("""{"tvChannels":[{"name":"First One","url":"https://x.test/1.m3u8"},{"name":"Off One","url":"https://x.test/2.m3u8","enabled":false},{"name":"No Link","url":""},{"name":"T Sports","url":"https://x.test/3.m3u8","group":"Sports"}]}""")
        val got = TvNotify.withConfig(com.example.data.remote.TvChannels.parse(m3u), cfg)
        assertEquals("Newest first; the playlist's T Sports is replaced", listOf("T Sports", "First One"), got.take(2).map { it.name })
        assertTrue(got.take(2).all { TvNotify.isAdded(it) }); assertEquals(1, got.count { it.name == "T Sports" })
        assertTrue(got.none { it.name == "Off One" || it.name == "No Link" })
        // The same id the phone app gives it.
        assertEquals("admin_t_sports", android.net.Uri.parse(TvNotify.link(got[0])).getQueryParameter("id"))
    }

    @Test fun cardIsAPoster() {
        fun logo(c: Int) = Bitmap.createBitmap(300, 120, Bitmap.Config.ARGB_8888).also { b -> for (x in 100 until 200) for (y in 30 until 90) b.setPixel(x, y, c) }
        assertTrue(TvNotify.needsDark(logo(Color.WHITE))); assertFalse(TvNotify.needsDark(logo(Color.BLUE)))
        val b = TvNotify.card("T Sports", logo(Color.BLUE))
        assertEquals(2f / 3f, b.width / b.height.toFloat(), 0.001f)
        assertEquals("The logo fills the plate", Color.BLUE, b.getPixel(110, 442)); assertEquals(Color.WHITE, b.getPixel(300, 230))
        assertNotEquals(Color.WHITE, TvNotify.card("T Sports", logo(Color.WHITE)).getPixel(300, 230))
        TvNotify.card("A channel whose logo cannot be found anywhere", null)
        val j = TvNotify.jpeg(b); assertTrue("${j.size}", j.size in 5_000..300_000)
    }

    /** The Notify page itself: pick a channel, see its card, send without a server. */
    @Test fun pickOnThePage() {
        val pic = System.getenv("LIVE_TV") != null
        if (!pic) TvNotify.read = { u -> if (u.endsWith("tv_channels.m3u")) m3u else "" }
        try {
            val store = AdminStore(ctx); val auth = AdminAuth(store); val worker = WorkerApi(store, auth)
            val cs = ConfigState().apply { config = JSONObject(if (pic) """{"tvChannels":[{"name":"Sony Aath","url":"https://x.test/s.m3u8"},{"name":"Cinedor TV","url":"https://x.test/c.m3u8"},{"name":"Zee Bangla HD","url":"https://x.test/z.m3u8"}]}""" else """{"tvChannels":[{"name":"My New TV","url":"https://x.test/n.m3u8"}]}"""); loading = false }
            val a = org.robolectric.Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
            a.setContentCompat { NotifyScreen(store, worker, CloudAdmin(auth), cs, ConfigRepo(store, worker, auth)) }
            idle(20); tap(a, "Live TV")
            val name = if (pic) System.getenv("LIVE_PICK") ?: "Zee Bangla HD" else "My New TV"
            var tries: Int; if (pic) { tries = 0; while (tries++ < 600 && !has(a, "Added by me")) idle(2); tap(a, "Added by me") }
            tries = 0; while (tries++ < 1500 && !has(a, name)) idle(2)
            if (!has(a, name)) { if (pic) shot(a, "admin_err"); fail("No $name: " + nodes(a).flatMap { texts(it) }) }
            tap(a, name); tries = 0; while (tries++ < 400 && nodes(a).none { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains("Channel card") }) idle(2)
            assertTrue(nodes(a).any { n -> n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains("Channel card") })
            assertTrue(nodes(a).any { n -> n.config.getOrNull(SemanticsProperties.EditableText)?.text == "$name এখন লাইভ" })
            if (pic) { idle(500); shot(a, "admin_1"); nodes(a).first { it.config.getOrNull(SemanticsActions.ScrollBy) != null && (it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.maxValue?.invoke() ?: 0f) > 500f }.let { n -> n.config[SemanticsActions.ScrollBy].action!!.invoke(0f, n.children.first { c -> true }.let { 100000f }) }; idle(20); shot(a, "admin_2") }
        } finally { TvNotify.read = { u -> runCatching { http(u).takeIf { it.code in 200..299 }?.body }.getOrNull().orEmpty() } }
    }
    private fun ComponentActivity.setContentCompat(c: @androidx.compose.runtime.Composable () -> Unit) { setContent { androidx.compose.material3.MaterialTheme(androidx.compose.material3.darkColorScheme()) { c() } } }
    private fun idle(n: Int) = repeat(n) { Thread.sleep(15); org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)) }
    private fun roots(v: android.view.View): List<RootForTest> = (if (v is RootForTest) listOf(v) else emptyList()) + if (v is android.view.ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
    private fun nodes(a: ComponentActivity) = roots(a.window.decorView).flatMap { it.semanticsOwner.getAllSemanticsNodes(true) }
    private fun texts(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun has(a: ComponentActivity, t: String) = nodes(a).any { t in texts(it) && it.config.getOrNull(SemanticsActions.OnClick) != null }
    private fun tap(a: ComponentActivity, t: String) { nodes(a).first { t in texts(it) && it.config.getOrNull(SemanticsActions.OnClick) != null }.config[SemanticsActions.OnClick].action!!.invoke(); idle(10) }
    private fun shot(a: ComponentActivity, n: String) { val v = a.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); File(System.getenv("SCREENSHOT_DIR")!!, "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }

    /** Pictures with the real channels (only when asked for: LIVE_TV=1). */
    @Test fun livePictures() {
        if (System.getenv("LIVE_TV") == null) return
        val dir = File(System.getenv("SCREENSHOT_DIR")!!).apply { mkdirs() }
        val log = File(dir, "live.txt"); log.writeText("")
        val list = runBlocking { TvNotify.channels(ctx, null) }
        val bd = list.filter { "Bangladesh" in it.tags }
        log.appendText("all ${list.size} logos ${list.count { it.logo.startsWith("http") }} bd ${bd.size} logos ${bd.count { it.logo.startsWith("http") }}\n")
        log.appendText(list.filter { c -> ("Bangladesh" in c.tags || "Bangla" in c.tags || "Sports" in c.tags) && c.logoCandidates.any { "imgur" !in it } }.joinToString("\n") { it.name + " " + it.logo } + "\n")
        (System.getenv("LIVE_NAMES") ?: "Zee Bangla HD,Star Jalsha HD").split(",").forEach { n ->
            val k = com.example.data.remote.TvChannels.keyOf(n)
            val ch = list.firstOrNull { com.example.data.remote.TvChannels.keyOf(it.name) == k } ?: list.firstOrNull { com.example.data.remote.TvChannels.keyOf(it.name).contains(k) }
            if (ch == null) { log.appendText("no $n\n"); return@forEach }
            val l = java.util.concurrent.Executors.newSingleThreadExecutor().submit<Bitmap?> { runBlocking { TvNotify.logo(ctx, ch) } }
            repeat(400) { if (!l.isDone) { Thread.sleep(25); org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle() } }
            val b = if (l.isDone) l.get() else null
            log.appendText("${ch.name} ${ch.logoCandidates.take(2)} -> ${b?.width}x${b?.height}\n")
            File(dir, "card_$k.jpg").writeBytes(TvNotify.jpeg(TvNotify.card(ch.name, b)))
        }
    }
}
