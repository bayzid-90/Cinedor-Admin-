package com.cinedor.admin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.data.remote.TvChannel
import com.example.data.remote.TvChannels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * A Live TV channel as a notification: the app's own channel list with its logos, and a picture
 * made from the logo. The picture has the 2:3 shape of a poster, so every version of the phone app
 * shows it whole.
 */
object TvNotify {
    private const val RAW = "https://raw.githubusercontent.com/bayzid-90/Cinedor/main/core/src/main/assets/"
    private const val M3U = "https://iptv-org.github.io/iptv/countries/"
    /** The phone app reads the same playlists in the same order (TvChannels.load). */
    private val sources = listOf("tv_channels", "tv_more", "tv_bdxi", "tv_india2", "tv_ua").map { "$RAW$it.m3u" } + listOf("bd", "in", "pk", "id").map { "$M3U$it.m3u" }
    /** Replaced in tests. */
    internal var read: (String) -> String = { u -> runCatching { http(u).takeIf { it.code in 200..299 }?.body }.getOrNull().orEmpty() }
    @Volatile private var kept: List<TvChannel> = emptyList()
    /** The extra playlist [kept] was made with: another one in the panel means reading again. */
    @Volatile private var keptExtra = ""

    /** A channel added in the panel, not one of the app's own. */
    fun isAdded(ch: TvChannel) = ch.id.startsWith("admin_")

    suspend fun channels(context: Context, config: JSONObject?): List<TvChannel> = withContext(Dispatchers.IO) {
        val extra = config?.optString("tvPlaylistUrl").orEmpty().trim().takeIf { it.startsWith("http") }.orEmpty()
        val list = kept.takeIf { keptExtra == extra }.orEmpty().ifEmpty {
            val text = coroutineScope { (sources.take(5) + listOfNotNull(extra.ifEmpty { null }) + sources.drop(5)).map { u -> async { read(u) } }.awaitAll() }.joinToString("\n")
            runCatching { TvChannels.withLogos(context, TvChannels.parse(text)) }.getOrDefault(emptyList()).also { kept = it; keptExtra = extra }
        }
        val all = withConfig(list, config)
        // An added channel without a logo link gets the official logo of its name, when there is one.
        val bare = all.filter { isAdded(it) && it.logo.isBlank() }
        if (bare.isEmpty()) return@withContext all
        val found = runCatching { TvChannels.withLogos(context, bare) }.getOrDefault(bare).associateBy { it.id }
        all.map { found[it.id] ?: it }
    }

    /** What the admin added, renamed or hid ("tvChannels", "tvOverrides"), as the phones see it. */
    internal fun withConfig(list: List<TvChannel>, config: JSONObject?): List<TvChannel> {
        fun rows(k: String) = config?.optJSONArray(k)?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
        val own = rows("tvChannels").filter { it.optBoolean("enabled", true) && it.optString("name").isNotBlank() && it.optString("url").trim().startsWith("http") }
            .map { TvChannels.adminChannel(it.optString("name").trim(), it.optString("url").trim(), it.optString("logo").trim(), it.optString("group").trim()) }
            .distinctBy { it.id }.reversed()
        val over = rows("tvOverrides").associateBy { it.optString("key") }
        val names = own.map { TvChannels.keyOf(it.name) }.toSet()
        // The added ones first, the newest on top.
        return own + list.mapNotNull { ch ->
            val o = over[TvChannels.keyOf(ch.name)] ?: return@mapNotNull ch
            if (o.optBoolean("hidden")) null
            else ch.copy(name = o.optString("name").ifBlank { ch.name }, logo = o.optString("logo").ifBlank { ch.logo }, logos = listOf(ch.logo) + ch.logos)
        }.filter { TvChannels.keyOf(it.name) !in names }.distinctBy { it.id }.sortedBy { c -> KNOWN.indexOf(plain(c.name)).let { if (it < 0) KNOWN.size else it } }
    }

    /** The channels people know best come first. */
    private val KNOWN = listOf("T Sports", "Gazi", "NTV", "RTV", "ATN Bangla", "Maasranga", "Bangla Vision", "Ekattor", "Ekhon", "DBC News", "Boishakhi", "Channel 9", "Channel S", "BTV", "Star Jalsha", "Zee Bangla", "Colors Bangla", "Sony Aath",
        "Jalsha Movies", "Sangeet Bangla", "Star Sports 1", "Sky Sports Premier League", "TNT Sports 1", "BBC News").map { plain(it) }
    private fun plain(n: String) = n.lowercase().replace(Regex("\\b(hd|sd|tv)\\b"), "").replace(Regex("[^a-z0-9]"), "")

    fun link(ch: TvChannel): String {
        val id = java.net.URLEncoder.encode(ch.id, "UTF-8")
        val name = java.net.URLEncoder.encode(ch.name, "UTF-8")
        return "cinedor://tv?id=$id&t=$name"
    }

    fun links(ch: TvChannel): List<String> = ch.logoCandidates.let { l -> l.take(4) + l.take(2).map { "https://wsrv.nl/?w=500&output=png&url=" + java.net.URLEncoder.encode(it, "UTF-8") } }

    /** The channel's logo; the next link is tried when one is dead, the last way is a picture proxy (SVG logos too). */
    suspend fun logo(context: Context, ch: TvChannel): Bitmap? {
        val loader = coil.Coil.imageLoader(context)
        for (u in links(ch)) {
            val r = loader.execute(coil.request.ImageRequest.Builder(context).data(u).allowHardware(false).size(600).build())
            (r as? coil.request.SuccessResult)?.drawable?.toBitmap()?.let { return it.copy(Bitmap.Config.ARGB_8888, false) }
        }
        return null
    }

    /** The empty edge around a logo is cut off, so small logos fill the plate. */
    private fun trimmed(b: Bitmap): Bitmap {
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        var l = b.width; var t = b.height; var r = -1; var d = -1
        for (y in 0 until b.height) for (x in 0 until b.width) if (px[y * b.width + x] ushr 24 > 24) { if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > d) d = y }
        return if (r < l || d < t) b else Bitmap.createBitmap(b, l, t, r - l + 1, d - t + 1)
    }

    /** White letters cannot be seen on white: a logo with more white than black in it gets a dark plate. */
    internal fun needsDark(b: Bitmap): Boolean {
        var seen = 0; var clear = 0; var light = 0; var dark = 0
        val step = maxOf(1, minOf(b.width, b.height) / 60)
        for (y in 0 until b.height step step) for (x in 0 until b.width step step) {
            val p = b.getPixel(x, y)
            if (p ushr 24 < 100) { clear++; continue }
            seen++
            val l = 0.299 * (p shr 16 and 255) + 0.587 * (p shr 8 and 255) + 0.114 * (p and 255)
            if (l > 215) light++ else if (l < 60) dark++
        }
        return seen > 0 && clear > (seen + clear) / 20 && light > seen / 8 && light > dark
    }

    /** The picture of the notification: LIVE, the logo on its plate and the channel's name. */
    fun card(name: String, logoIn: Bitmap?): Bitmap {
        val w = 600; val h = 900
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(out)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(0xFFFF4B4F.toInt(), 0xFFD9101B.toInt(), 0xFF7C0610.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        // Two waves like the app's own pages.
        fun wave(y: Float, a: Int) { val path = android.graphics.Path(); path.moveTo(0f, y); path.cubicTo(w * .3f, y - 90, w * .55f, y + 110, w.toFloat(), y - 40); path.lineTo(w.toFloat(), h.toFloat()); path.lineTo(0f, h.toFloat()); path.close(); p.color = a; c.drawPath(path, p) }
        wave(640f, 0x22FFFFFF); wave(720f, 0x30000000)
        // LIVE
        val live = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFD9101B.toInt(); textSize = 66f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); letterSpacing = 0.06f }
        val lw = live.measureText("LIVE") + 132
        p.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(RectF((w - lw) / 2, 44f, (w + lw) / 2, 144f), 50f, 50f, p)
        p.color = 0xFFD9101B.toInt(); c.drawCircle((w - lw) / 2 + 54, 94f, 17f, p)
        c.drawText("LIVE", (w - lw) / 2 + 88, 117f, live)
        // The logo
        val logo = logoIn?.let { trimmed(it) }
        val plate = RectF(44f, 186f, 556f, 698f)
        p.setShadowLayer(26f, 0f, 12f, 0x55000000); p.color = if (logoIn != null && needsDark(logoIn)) 0xFF1B1416.toInt() else 0xFFFFFFFF.toInt()
        c.drawRoundRect(plate, 76f, 76f, p); p.clearShadowLayer()
        if (logo != null) {
            val room = 424f; val s = minOf(room / logo.width, room / logo.height)
            val lW = logo.width * s; val lH = logo.height * s
            p.color = 0xFFFFFFFF.toInt()
            c.drawBitmap(logo, null, RectF(plate.centerX() - lW / 2, plate.centerY() - lH / 2, plate.centerX() + lW / 2, plate.centerY() + lH / 2), p)
        } else text(c, name, plate.centerX(), plate.centerY(), 420, 92f, 0xFFD9101B.toInt(), 3)
        text(c, name, w / 2f, 800f, 540, 68f, 0xFFFFFFFF.toInt(), 2)
        return out
    }

    private fun text(c: Canvas, t: String, x: Float, y: Float, width: Int, size: Float, color: Int, lines: Int) {
        var s = size; var l: StaticLayout
        do {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; textSize = s; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
            l = StaticLayout.Builder.obtain(t, 0, t.length, tp, width).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).build()
            s -= 6f
        } while (s > 36f && (l.height > size * 1.25f * lines || l.getEllipsisCount(l.lineCount - 1) > 0))
        c.save(); c.translate(x - width / 2f, y - l.height / 2f); l.draw(c); c.restore()
    }

    fun jpeg(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
}

private const val ADDED = "Added by me"
private val KINDS = listOf("Bangladesh", "Sports", "News", "Kolkata", "India", "All")

/** The app's channels with their logos; one tap picks a channel. */
@Composable
fun TvChannelPicker(config: JSONObject?, picked: TvChannel?, onPick: (TvChannel) -> Unit) {
    val context = LocalContext.current
    var all by remember { mutableStateOf<List<TvChannel>?>(null) }
    var kind by remember { mutableStateOf("Bangladesh") }
    var query by remember { mutableStateOf("") }
    var shown by remember { mutableIntStateOf(12) }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(config, again) { all = null; all = TvNotify.channels(context, config) }
    LaunchedEffect(kind, query) { shown = 12 }
    AdminField("Search a channel", query, { query = it }, leading = Icons.Rounded.Search)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) { ((if (all.orEmpty().any { TvNotify.isAdded(it) }) listOf(ADDED) else emptyList()) + KINDS).forEach { k -> Chip(k, kind == k && query.isBlank()) { kind = k; query = "" } } }
    val list = all
    if (list == null) { Box(Modifier.fillMaxWidth().height(120.dp), Alignment.Center) { CircularProgressIndicator(color = AdminColors.RedBright) }; return }
    val key = TvChannels.keyOf(query)
    val found = remember(list, kind, key) {
        when {
            key.isNotEmpty() -> list.filter { TvChannels.keyOf(it.name).contains(key) }.sortedBy { !TvChannels.keyOf(it.name).startsWith(key) }
            kind == "All" -> list
            kind == ADDED -> list.filter { TvNotify.isAdded(it) }
            kind == "Kolkata" -> list.filter { "Bangla" in it.tags && "Bangladesh" !in it.tags }
            else -> list.filter { kind in it.tags || it.group == kind }
        }
    }
    if (found.isEmpty()) {
        Text(if (list.isEmpty()) "Channels are not loading. Check the internet." else "No channel found", color = AdminColors.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 12.dp))
        if (list.isEmpty()) SecondaryButton("Try again", Modifier.fillMaxWidth()) { again++ }
    }
    found.take(shown).chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), Arrangement.spacedBy(10.dp)) {
            row.forEach { ch ->
                val on = picked?.id == ch.id
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) AdminColors.Red.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f))
                    .then(if (on) Modifier.border(2.dp, AdminColors.RedBright, RoundedCornerShape(18.dp)) else Modifier).clickable { onPick(ch) }.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(62.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE9E6E8)).padding(7.dp), Alignment.Center) { ChannelLogo(ch) }
                    Text(ch.name, color = AdminColors.Text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
    if (found.size > shown) SecondaryButton("Show more (${found.size - shown})", Modifier.fillMaxWidth().padding(top = 6.dp)) { shown += 24 }
}

@Composable
private fun ChannelLogo(ch: TvChannel) {
    val links = remember(ch) { TvNotify.links(ch) }
    var i by remember(ch) { mutableIntStateOf(0) }
    if (i < links.size) coil.compose.AsyncImage(links[i], null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit, onError = { i++ })
    else Icon(Icons.Rounded.LiveTv, null, tint = AdminColors.Red, modifier = Modifier.size(28.dp))
}
