package com.cinedor.admin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * Changes the admin makes to a title, saved in the config as "titleEdits": { "<key>": {...} }.
 * The phone and TV apps use the same key (title without year/brackets), so one edit covers both servers.
 */
object TitleEdits {
    fun key(title: String): String = AdminWatch.titleKey(title)

    fun of(config: JSONObject?, title: String): JSONObject? =
        config?.optJSONObject("titleEdits")?.optJSONObject(key(title))

    /** The title as the phones see it (new poster, name, story). */
    fun apply(config: JSONObject?, item: PosterItem): PosterItem {
        val e = of(config, item.title) ?: return item
        fun link(n: String) = e.optString(n).trim().takeIf { it.startsWith("http") }
        val poster = link("poster")
        return item.copy(
            title = e.optString("title").trim().ifBlank { item.title },
            poster = poster ?: item.poster,
            backdrop = link("backdrop") ?: poster ?: item.backdrop,
            overview = e.optString("overview").trim().ifBlank { item.overview },
            rating = e.optString("rating").toDoubleOrNull() ?: item.rating
        )
    }

    fun isHidden(config: JSONObject?, title: String): Boolean = of(config, title)?.optBoolean("hidden") == true

    /** Pinned titles live in config "pinned" (newest first), each with its key. */
    fun isPinned(config: JSONObject?, title: String): Boolean = isListed(config, "pinned", title)

    /** In the app's big poster slider on Home (config "carousel"). */
    fun inCarousel(config: JSONObject?, title: String): Boolean = isListed(config, "carousel", title)

    fun isListed(config: JSONObject?, list: String, title: String): Boolean {
        val arr = config?.optJSONArray(list) ?: return false
        val k = key(title)
        return (0 until arr.length()).any { arr.optJSONObject(it)?.optString("key") == k }
    }

    /** Pins (at the front) or unpins a title. [shown] is the title with the admin's edits. */
    fun setPinned(config: JSONObject, raw: PosterItem, shown: PosterItem, caption: String, pin: Boolean) =
        setListed(config, "pinned", raw, shown, caption, pin)

    /** Titles saved in a list ("pinned" / "carousel") as posters, newest first. */
    fun listed(config: JSONObject?, list: String): List<PosterItem> {
        val arr = config?.optJSONArray(list) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val link = o.optString("link")
            fun q(n: String) = Regex("[?&]$n=([^&]*)").find(link)?.groupValues?.get(1)
                ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }.orEmpty()
            val title = q("t").ifBlank { o.optString("title") }
            if (title.isBlank()) return@mapNotNull null
            PosterItem(
                id = (link + title).hashCode().toLong(),
                title = title,
                year = "",
                type = q("type").ifBlank { o.optString("type") },
                poster = q("p").ifBlank { o.optString("poster") },
                backdrop = o.optString("backdrop"),
                overview = "",
                rating = 0.0,
                cid = q("id"),
                src = q("src"),
                path = q("path")
            )
        }
    }

    fun setListed(config: JSONObject, list: String, raw: PosterItem, shown: PosterItem, caption: String, pin: Boolean) {
        val k = key(raw.title)
        val old = config.optJSONArray(list) ?: org.json.JSONArray()
        val next = org.json.JSONArray()
        if (pin) {
            next.put(
                JSONObject()
                    .put("key", k)
                    .put("title", shown.title)
                    .put("caption", caption)
                    .put("poster", shown.poster)
                    .put("backdrop", shown.backdrop.ifBlank { shown.poster })
                    .put("link", raw.appLink())
                    .put("type", raw.type)
                    .put("at", System.currentTimeMillis())
            )
        }
        for (i in 0 until old.length()) {
            val o = old.optJSONObject(i) ?: continue
            if (o.optString("key") != k) next.put(o)
        }
        config.put(list, next)
    }

    /** Makes a picked picture small enough for Firestore (under ~700 KB) and phones. */
    suspend fun compress(context: Context, uri: Uri, wide: Boolean): ByteArray = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val maxW = if (wide) 1280 else 780
        val maxH = if (wide) 800 else 1170
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxW || bounds.outHeight / (sample * 2) >= maxH) sample *= 2
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw java.io.IOException("Couldn't open that picture")
        val scale = minOf(1f, maxW.toFloat() / decoded.width, maxH.toFloat() / decoded.height)
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(decoded, (decoded.width * scale).toInt(), (decoded.height * scale).toInt(), true) else decoded
        var quality = 88
        var out: ByteArray
        do {
            val bos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, quality, bos)
            out = bos.toByteArray()
            quality -= 8
        } while (out.size > 700_000 && quality > 30)
        out
    }
}

/**
 * Edit one title: upload your own poster / wide picture (or paste a link), change the name,
 * rating or story, save the current poster to the Gallery to redesign it, hide the title from the app, or
 * go back to the original. [onSave] gets the new edit, or null to remove every change.
 */
@Composable
fun TitleEditDialog(
    item: PosterItem,
    current: JSONObject?,
    repo: ConfigRepo,
    saving: Boolean,
    pinnedNow: Boolean = false,
    /** New edit (null = back to original) and whether the title is pinned on Home. */
    onSave: (JSONObject?, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(current?.optString("title").orEmpty().ifBlank { item.title }) }
    var poster by remember { mutableStateOf(current?.optString("poster").orEmpty()) }
    var backdrop by remember { mutableStateOf(current?.optString("backdrop").orEmpty()) }
    var overview by remember { mutableStateOf(current?.optString("overview").orEmpty().ifBlank { item.overview }) }
    var hidden by remember { mutableStateOf(current?.optBoolean("hidden") == true) }
    var caption by remember { mutableStateOf(current?.optString("caption").orEmpty()) }
    var link by remember { mutableStateOf(current?.optString("link").orEmpty()) }
    var pinned by remember { mutableStateOf(pinnedNow) }
    var rating by remember { mutableStateOf(current?.optString("rating").orEmpty()) }
    var uploading by remember { mutableStateOf("") }
    var savingPic by remember { mutableStateOf(false) }

    fun upload(uri: Uri?, wide: Boolean) {
        if (uri == null) return
        uploading = if (wide) "wide" else "poster"
        scope.launch {
            runCatching { repo.uploadPoster(TitleEdits.compress(context, uri, wide)) }
                .onSuccess { link -> if (wide) backdrop = link else poster = link; Toast.makeText(context, "Picture uploaded", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, it.message ?: "Upload failed", Toast.LENGTH_LONG).show() }
            uploading = ""
        }
    }
    val pickPoster = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { upload(it, false) }
    val pickWide = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { upload(it, true) }

    val shownPoster = poster.ifBlank { item.poster.ifBlank { item.backdrop } }
    val shownWide = backdrop.ifBlank { poster.ifBlank { item.backdrop.ifBlank { item.poster } } }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (!saving && uploading.isEmpty()) onDismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.94f)
                .solidGlass(RoundedCornerShape(26.dp))
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
        ) {
            Text("Edit title", color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 20.sp)
            Text("Changes show on every phone and TV after the app refreshes.", color = AdminColors.Muted, fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                // Poster (tall)
                Column(Modifier.weight(0.42f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)).background(AdminColors.Field),
                        contentAlignment = Alignment.Center
                    ) {
                        coil.compose.AsyncImage(model = shownPoster, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f))
                        if (uploading == "poster") androidx.compose.material3.CircularProgressIndicator(color = AdminColors.RedBright)
                    }
                    Spacer(Modifier.height(6.dp))
                    Chip("New poster", false, icon = Icons.Rounded.Image) { if (uploading.isEmpty()) pickPoster.launch("image/*") }
                }
                // Wide picture (banner)
                Column(Modifier.weight(0.58f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(16.dp)).background(AdminColors.Field),
                        contentAlignment = Alignment.Center
                    ) {
                        coil.compose.AsyncImage(model = shownWide, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f))
                        if (uploading == "wide") androidx.compose.material3.CircularProgressIndicator(color = AdminColors.RedBright)
                    }
                    Spacer(Modifier.height(6.dp))
                    Chip("New wide picture", false, icon = Icons.Rounded.Image) { if (uploading.isEmpty()) pickWide.launch("image/*") }
                    Spacer(Modifier.height(6.dp))
                    Chip(if (savingPic) "Saving…" else "Save poster", false, icon = Icons.Rounded.Download) {
                        if (savingPic) return@Chip
                        savingPic = true
                        scope.launch {
                            val ok = AdminInbox.savePoster(context, shownPoster, item.title)
                            Toast.makeText(context, if (ok) "Saved to Gallery (Pictures/Cinedor)" else "Couldn't save the poster", Toast.LENGTH_SHORT).show()
                            savingPic = false
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            AdminField("Name in the app", title, { title = it.take(120) })
            AdminField("Caption (short line under the name)", caption, { caption = it.take(120) })
            AdminField("Rating, 1 to 10 (empty = original)", rating, { rating = it.take(4) })
            AdminField("Story", overview, { overview = it.take(1000) }, singleLine = false)
            AdminField("Poster link (or upload above)", poster, { poster = it.trim() })
            AdminField("Wide picture link (optional)", backdrop, { backdrop = it.trim() })
            PosterLinkField(link) { link = it }
            ToggleRow(
                if (pinned) "Pinned on Home" else "Pin on Home",
                "Shows first in the app's slider and in Cinedor Picks, with the caption",
                checked = pinned,
                onChange = { pinned = it; if (it) hidden = false }
            )
            ToggleRow(
                if (hidden) "Hidden from the app" else "Shown in the app",
                "Turn off to remove this title from every phone and TV",
                checked = !hidden,
                onChange = { hidden = !it; if (hidden) pinned = false }
            )
            Spacer(Modifier.height(10.dp))
            PrimaryButton(if (saving) "Saving…" else "Save changes", Modifier.fillMaxWidth(), busy = saving, icon = Icons.Rounded.Save) {
                if (saving || uploading.isNotEmpty()) return@PrimaryButton
                val e = JSONObject().put("name", item.title).put("at", System.currentTimeMillis())
                if (title.isNotBlank() && title.trim() != item.title) e.put("title", title.trim())
                if (poster.startsWith("http")) e.put("poster", poster)
                if (backdrop.startsWith("http")) e.put("backdrop", backdrop)
                if (overview.isNotBlank() && overview.trim() != item.overview) e.put("overview", overview.trim())
                if (caption.isNotBlank()) e.put("caption", caption.trim())
                val goes = fullLink(link)
                if (link.isNotBlank() && goes.isEmpty()) {
                    Toast.makeText(context, "That link doesn't look right. Example: https://t.me/yourchannel", Toast.LENGTH_LONG).show()
                    return@PrimaryButton
                }
                if (goes.isNotEmpty()) e.put("link", goes)
                val stars = com.example.data.remote.TitleEdits.cleanRating(rating)
                if (rating.isNotBlank() && stars.isEmpty()) {
                    Toast.makeText(context, "Rating must be a number up to 10. Example: 8.5", Toast.LENGTH_LONG).show()
                    return@PrimaryButton
                }
                if (stars.isNotEmpty()) e.put("rating", stars)
                if (hidden) e.put("hidden", true)
                val changed = e.has("title") || e.has("poster") || e.has("backdrop") || e.has("overview") || e.has("hidden") || e.has("caption") || e.has("link") || e.has("rating")
                onSave(if (changed) e else null, pinned && !hidden)
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current != null) {
                    SecondaryButton("Original", Modifier.weight(1f), icon = Icons.Rounded.Restore) { if (!saving) onSave(null, false) }
                }
                SecondaryButton(
                    if (hidden) "Show again" else "Delete",
                    Modifier.weight(1f),
                    icon = if (hidden) Icons.Rounded.Visibility else Icons.Rounded.Delete
                ) {
                    if (saving) return@SecondaryButton
                    val e = (current?.let { JSONObject(it.toString()) } ?: JSONObject().put("name", item.title))
                    if (hidden) e.remove("hidden") else e.put("hidden", true)
                    e.put("at", System.currentTimeMillis())
                    val keep = e.has("title") || e.has("poster") || e.has("backdrop") || e.has("overview") || e.has("hidden") || e.has("caption") || e.has("link") || e.has("rating")
                    // Deleting also unpins; showing again keeps it unpinned.
                    onSave(if (keep) e else null, false)
                }
            }
            TextButton(onClick = { if (!saving) onDismiss() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Close", color = AdminColors.Muted)
            }
            Spacer(Modifier.width(1.dp))
            if (hidden) Text("Hidden titles stay here so you can show them again.", color = Color(0xFFFFB4B4), fontSize = 11.5.sp)
        }
    }
}
