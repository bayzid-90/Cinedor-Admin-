package com.cinedor.admin

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import android.view.*
import com.example.data.remote.Community
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h1000dp-xxhdpi")
class CommunityPageTest {
    private fun idle() = repeat(12) { Thread.sleep(10); Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)) }
    private fun roots(v: View): List<RootForTest> = (if (v is RootForTest) listOf(v) else emptyList()) + if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
    private fun nodes(v: View) = roots(v).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }
    private fun words(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    private fun has(v: View, t: String) = nodes(v).any { n -> words(n).any { t in it } }
    private fun tap(v: View, t: String) { nodes(v).last { t in words(it) && it.config.getOrNull(SemanticsActions.OnClick) != null }.config[SemanticsActions.OnClick].action!!.invoke(); idle() }
    private fun type(v: View, i: Int, t: String) { nodes(v).filter { it.config.getOrNull(SemanticsActions.SetText) != null }[i].config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(t)); idle() }
    private fun shot(v: View, n: String) { val dir = System.getenv("SCREENSHOT_DIR") ?: return; val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); java.io.File(dir, "comm_admin_$n.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) } }
    private fun names(r: JSONObject) = Community.all(r).map { it.name }

    @Test fun addEditMoveHideDelete() {
        val root = JSONObject(); var changes = 0
        val a = Robolectric.buildActivity(androidx.activity.ComponentActivity::class.java).setup().get()
        a.setContentView(androidx.compose.ui.platform.ComposeView(a).apply { setContent { Column(Modifier.fillMaxSize().auroraBackground().verticalScroll(rememberScrollState())) { SectionTitle("Community", AdminPage.COMMUNITY.hint); CommunityEditor(root) { changes++ } } } })
        val v = a.window.decorView; idle(); shot(v, "list"); assertTrue(has(v, "cinedor.vercel.app"))
        // Looking alone changes nothing.
        tap(v, "Website"); shot(v, "edit"); a.onBackPressedDispatcher.onBackPressed(); idle(); assertEquals(0, changes); assertFalse(root.has("communityPage"))
        tap(v, "Telegram Channel"); type(v, 0, "News"); type(v, 2, "t.me/other"); tap(v, "Save")
        assertEquals("News", names(root)[0]); assertEquals("https://t.me/other", root.getJSONObject("social").getString("telegram")); assertEquals(1, changes)
        tap(v, "Add link"); assertFalse(has(v, "Delete")); type(v, 0, "Our WhatsApp"); tap(v, "Save"); assertEquals(5, names(root).size)
        type(v, 2, "not a link"); tap(v, "Save"); assertEquals(5, names(root).size); type(v, 2, "chat.whatsapp.com/abc"); tap(v, "Save")
        Community.all(root).last().let { assertEquals("Our WhatsApp|whatsapp|https://chat.whatsapp.com/abc|Join", "${it.name}|${it.logo}|${it.url}|${it.button}") }
        shot(v, "whatsapp"); idle()
        // The dots held and pulled down by one row and a bit.
        val dots = roots(v).flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false) }.first { it.config.getOrNull(SemanticsProperties.TestTag) == "move_telegram" }
        val x = dots.positionInRoot.x + dots.size.width / 2; val y = dots.positionInRoot.y + dots.size.height / 2; val d = v.resources.displayMetrics.density; val t0 = android.os.SystemClock.uptimeMillis()
        fun send(action: Int, by: Float, at: Long) { val e = MotionEvent.obtain(t0, t0 + at, action, x, y + by * d, 0); e.source = InputDevice.SOURCE_TOUCHSCREEN; v.dispatchTouchEvent(e); e.recycle(); Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16)) }
        send(MotionEvent.ACTION_DOWN, 0f, 0); for (k in 1..20) send(MotionEvent.ACTION_MOVE, k * 4.5f, k * 16L); send(MotionEvent.ACTION_UP, 90f, 400); idle()
        assertEquals(listOf("Telegram Group", "News"), names(root).take(2)); shot(v, "done")
        tap(v, "Our WhatsApp"); tap(v, "Delete"); tap(shadows().decorView, "Delete it"); assertEquals(5, names(root).size)
        nodes(v).first { it.config.getOrNull(SemanticsProperties.ToggleableState) != null }.config[SemanticsActions.OnClick].action!!.invoke(); idle(); assertTrue(Community.shown(root).isEmpty()); assertEquals(5, names(root).size)
    }
    private fun shadows() = org.robolectric.shadows.ShadowDialog.getLatestDialog().window!!
}
