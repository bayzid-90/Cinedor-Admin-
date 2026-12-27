package com.cinedor.admin

import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import com.example.data.remote.ApiServers
import com.example.data.remote.ApiServers.Verdict
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h1180dp-xxhdpi")
class ApiServersPageTest {
    private val send = ApiServers.send; private val opens = ApiServers.opens
    @After fun back() { ApiServers.send = send; ApiServers.opens = opens }
    private fun idle() = repeat(12) { Thread.sleep(15); Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)) }
    private fun roots(v: View): List<RootForTest> = (if (v is RootForTest) listOf(v) else emptyList()) + if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
    private fun nodes(v: View) = roots(v).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }
    private fun has(v: View, t: String) = nodes(v).any { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { t in it.text } }
    private fun tap(v: View, t: String) { nodes(v).last { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == t } && n.config.getOrNull(SemanticsActions.OnClick) != null }.config[SemanticsActions.OnClick].action!!.invoke(); idle() }

    @Test fun addTestTurnOnAndRemove() {
        ApiServers.send = { _, k -> Thread.sleep(120); if (k == "secret") ApiServers.Reply(200, """{"title":"Inception","year":"2010","streams":[{"url":"https://v.example.com/a.m3u8"},{"url":"https://v.example.com/b.mp4","quality":"720p"}]}""") else ApiServers.Reply(401, "") }
        ApiServers.opens = { true }
        val root = JSONObject(); var changes = 0
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        a.setContent { Column(Modifier.fillMaxSize().auroraBackground().verticalScroll(rememberScrollState())) { SectionTitle("API servers", AdminPage.API.hint); ApiServersEditor(root) { changes++ } } }
        val v = a.window.decorView; idle()
        assertTrue(has(v, "No API added yet")); tap(v, "Add API"); assertTrue(has(v, "Viewers see it as Cinedor 8"))
        fun type(i: Int, t: String) { nodes(v).filter { it.config.getOrNull(SemanticsActions.SetText) != null }[i].config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(t)); idle() }
        type(0, "My video API"); type(1, "https://api.example.com/videos"); type(2, "wrong")
        tap(v, "Test"); idle(); assertTrue(has(v, "The key was refused"))
        type(2, "secret"); assertFalse(has(v, "The key was refused")); tap(v, "Test"); idle(); assertTrue(has(v, "Works ·")); assertTrue(has(v, "2 links (Auto, 720p)"))
        nodes(v).first { it.config.getOrNull(SemanticsProperties.ToggleableState) != null }.config[SemanticsActions.OnClick].action!!.invoke(); idle()
        val o = root.getJSONArray("apiServers").getJSONObject(0)
        assertEquals("My video API|https://api.example.com/videos|secret|true|8", "${o["name"]}|${o["link"]}|${o["key"]}|${o["on"]}|${o["n"]}"); assertTrue(changes > 3)
        ApiServers.configure(root.getJSONArray("apiServers")); assertTrue(ApiServers.isOn(8)); ApiServers.configure(null)
        System.getenv("SCREENSHOT_DIR")?.let { dir -> val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); repeat(3) { v.draw(android.graphics.Canvas(b)); idle() }; File(dir, "api_servers.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        tap(v, "Add API"); assertEquals(2, root.getJSONArray("apiServers").length()); assertTrue(has(v, "Viewers see it as Cinedor 9"))
        tap(v, "Remove"); val d = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!.decorView; tap(d, "Remove")
        assertEquals(1, root.getJSONArray("apiServers").length()); assertEquals("My video API", root.getJSONArray("apiServers").getJSONObject(0)["name"])
    }
    @Test fun everyResultHasWords() = Verdict.entries.forEach { val w = wordsFor(ApiServers.Report(it, 900, 300, 1, listOf("Auto"))); assertTrue(w.title.isNotBlank() && w.detail.isNotBlank()) }
}
