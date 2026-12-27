package com.cinedor.admin

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

/** "Edit title": the rating the admin types is checked, saved, and can be taken away again. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class RatingFieldTest {
    private val picture = System.getenv("POSTER_FILE")?.let { File(it).toURI().toString() }.orEmpty()
    private val film = PosterItem(1, "Avengers: Doomsday", "2026", "movie", picture, picture, "Earth's heroes stand together against Doctor Doom.", 0.0)
    private var saved: JSONObject? = null
    private var saves = 0

    private fun open(current: JSONObject?) {
        val store = AdminStore(androidx.test.core.app.ApplicationProvider.getApplicationContext())
        val auth = AdminAuth(store); val worker = WorkerApi(store, auth)
        val a = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        a.setContent { MaterialTheme(darkColorScheme()) { TitleEditDialog(film, current, ConfigRepo(store, worker, auth), false, onSave = { e, _ -> saved = e; saves++ }, onDismiss = {}) } }
        idle(30)
    }
    private fun idle(n: Int = 8) = repeat(n) { Thread.sleep(20); Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)) }
    private val view get() = ShadowDialog.getLatestDialog().window!!.decorView
    private fun roots(v: View): List<RootForTest> = (if (v is RootForTest) listOf(v) else emptyList()) + if (v is ViewGroup) (0 until v.childCount).flatMap { roots(v.getChildAt(it)) } else emptyList()
    private fun nodes() = roots(view).flatMap { it.semanticsOwner.getAllSemanticsNodes(true) }
    private fun fields(): List<SemanticsNode> = nodes().filter { it.config.getOrNull(SemanticsActions.SetText) != null }
    private fun rating(t: String) { fields()[2].config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(t)); idle() }
    private fun tap(t: String) { nodes().last { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == t } && n.config.getOrNull(SemanticsActions.OnClick) != null }.config[SemanticsActions.OnClick].action!!.invoke(); idle() }

    @Test fun ratingIsCheckedAndSaved() {
        open(null)
        rating("abc"); tap("Save changes"); assertEquals(0, saves)
        rating("15"); tap("Save changes"); assertEquals(0, saves)
        rating("8,5")
        System.getenv("SCREENSHOT_DIR")?.let { dir ->
            val b = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            repeat(3) { view.draw(android.graphics.Canvas(b).apply { drawColor(0xFF0B0B0D.toInt()) }); idle() }
            File(dir, "rating.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
        }
        tap("Save changes")
        assertEquals("8.5", saved?.optString("rating"))
        // Nothing else was changed, so nothing else is saved.
        assertEquals(setOf("name", "at", "rating"), saved!!.keys().asSequence().toSet())
        assertEquals(8.5, TitleEdits.apply(JSONObject().put("titleEdits", JSONObject().put("avengers doomsday", saved)), film).rating, 0.0)
    }

    @Test fun emptyRatingGoesBackToTheOriginal() {
        open(JSONObject("""{"name":"Avengers: Doomsday","rating":"8.5"}"""))
        rating(""); tap("Save changes")
        assertEquals(1, saves); assertNull(saved)
    }
}
