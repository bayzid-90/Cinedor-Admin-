package com.cinedor.admin

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import org.junit.Assert.assertEquals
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
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xxhdpi")
class PosterLinkTest {
    @Test fun links() {
        assertEquals("https://t.me/cinedor", fullLink("t.me/cinedor"))
        assertEquals("cinedor://open?page=tv", fullLink("cinedor://open?page=tv"))
        assertEquals("", fullLink("javascript:alert(1)"))
        assertEquals("", fullLink("hello"))
    }

    @Test fun picture() {
        val act = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        act.setContent {
            Column(Modifier.fillMaxSize().background(Color(0xFF0B0B12)).padding(top = 30.dp)) {
                PosterDirectLinkCard(JSONObject().put("enabled", true).put("link", "https://example.com")) {}
                Column(Modifier.padding(22.dp)) {
                    var l by remember { mutableStateOf("cinedor://open?page=tv") }
                    PosterLinkField(l) { l = it }
                }
            }
        }
        repeat(20) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100)) }
        val v = act.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(Canvas(b))
        System.getenv("SCREENSHOT_DIR")?.let { File(it, "poster_link_admin.png").outputStream().use { o -> b.compress(Bitmap.CompressFormat.PNG, 100, o) } }
    }
}
