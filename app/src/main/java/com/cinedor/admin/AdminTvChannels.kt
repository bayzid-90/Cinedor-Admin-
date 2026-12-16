package com.cinedor.admin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One channel of the app's Live TV list, as the phone app builds it from its playlists. */
data class AdminTvChannel(val name: String, val url: String, val logo: String, val group: String, val links: Int)

object AdminTvList {
    private const val RAW = "https://raw.githubusercontent.com/bayzid-90/Cinedor/main/core/src/main/assets/"
    // Same order the phone app reads them in, so a channel gets the same name there and here.
    private val sources = listOf(
        RAW + "tv_channels.m3u", RAW + "tv_more.m3u", RAW + "tv_bdxi.m3u",
        "https://iptv-org.github.io/iptv/countries/bd.m3u",
        "https://iptv-org.github.io/iptv/countries/in.m3u"
    )

    /** Must match TvChannels.keyOf in the phone app. */
    fun key(name: String): String = name.lowercase().replace(Regex("[^a-z0-9]"), "")

    suspend fun load(): List<AdminTvChannel> = withContext(Dispatchers.IO) {
        val text = sources.joinToString("\n") { u ->
            runCatching { http(u).takeIf { it.code in 200..299 }?.body }.getOrNull().orEmpty()
        }
        parse(text)
    }

    private data class Entry(val name: String, val tvgId: String, val group: String, val logo: String, val quality: Int, val url: String)

    fun parse(text: String): List<AdminTvChannel> {
        val entries = mutableListOf<Entry>()
        var info: String? = null
        text.lineSequence().map { it.trim() }.forEach { line ->
            when {
                line.startsWith("#EXTINF", true) -> info = line
                line.startsWith("http", true) && info != null -> {
                    val inf = info!!
                    val title = inf.substringAfterLast(",").trim()
                    val q = Regex("\\((\\d{3,4})[pi]\\)").find(title)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    val name = title.replace(Regex("\\s*\\(\\d{3,4}[pi]\\)\\s*"), " ").replace(Regex("\\s*\\[[^]]*]"), "").trim()
                    fun attr(k: String) = Regex("$k=\"([^\"]*)\"").find(inf)?.groupValues?.get(1).orEmpty()
                    if (name.isNotBlank()) entries += Entry(name, attr("tvg-id"), attr("group-title"), attr("tvg-logo"), q, line)
                    info = null
                }
            }
        }
        return entries.groupBy { it.tvgId.substringBefore("@").ifBlank { it.name.lowercase() }.lowercase() }
            .map { (_, list) ->
                val first = list.first()
                val best = list.sortedWith(compareByDescending<Entry> { it.url.startsWith("https") }.thenByDescending { it.quality }).first()
                AdminTvChannel(
                    name = first.name,
                    url = best.url,
                    logo = list.firstOrNull { it.logo.isNotBlank() }?.logo.orEmpty(),
                    group = first.group,
                    links = list.map { it.url }.distinct().size
                )
            }
            .sortedBy { it.name.lowercase() }
    }
}

/** "All TV channels": every channel with its link and logo; edit the link / logo / name or hide it. */
@Composable
fun TvChannelsEditor(root: JSONObject, onChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var channels by remember { mutableStateOf<List<AdminTvChannel>?>(null) }
    var loading by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var shown by remember { mutableIntStateOf(30) }
    var editing by remember { mutableStateOf<AdminTvChannel?>(null) }
    var tick by remember { mutableIntStateOf(0) }

    fun arr(): JSONArray = root.optJSONArray("tvOverrides") ?: JSONArray().also { root.put("tvOverrides", it) }
    fun overrideOf(ch: AdminTvChannel): JSONObject? {
        val a = arr(); val k = AdminTvList.key(ch.name)
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (o.optString("key") == k) return o }
        return null
    }
    fun removeOverride(ch: AdminTvChannel) {
        val a = arr(); val k = AdminTvList.key(ch.name)
        for (i in a.length() - 1 downTo 0) if (a.optJSONObject(i)?.optString("key") == k) a.remove(i)
    }

    fun featuredKey(): String = root.optJSONObject("tvFeatured")?.takeIf { it.optBoolean("enabled", true) }?.optString("key").orEmpty()

    // The channel on top of the app's Live TV ("Live now"), with a button to take it off.
    val feat = remember(tick) { root.optJSONObject("tvFeatured")?.takeIf { it.optBoolean("enabled", true) } }
    if (feat != null) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x33E50914)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("ON TOP NOW", color = AdminColors.RedBright, fontSize = 10.5.sp, fontWeight = FontWeight.Black)
                Text(feat.optString("title").ifBlank { feat.optString("name") }, color = AdminColors.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (feat.optString("title").isNotBlank()) Text(feat.optString("name"), color = AdminColors.Muted, fontSize = 11.sp, maxLines = 1)
            }
            TextButton(onClick = {
                root.remove("tvFeatured"); onChanged(); tick++
                Toast.makeText(context, "Removed — tap Publish to send it to every phone", Toast.LENGTH_LONG).show()
            }) { Text("Remove", color = AdminColors.RedBright, fontWeight = FontWeight.Bold) }
        }
    }

    if (channels == null) {
        SecondaryButton(if (loading) "Loading…" else "Load all channels", Modifier.fillMaxWidth(), icon = Icons.Rounded.LiveTv) {
            if (loading) return@SecondaryButton
            loading = true
            scope.launch {
                val list = runCatching { AdminTvList.load() }.getOrDefault(emptyList())
                loading = false
                if (list.isEmpty()) Toast.makeText(context, "Couldn't load the channel list. Check the internet.", Toast.LENGTH_LONG).show()
                else channels = list
            }
        }
        if (loading) CircularProgressIndicator(color = AdminColors.RedBright, strokeWidth = 2.dp, modifier = Modifier.padding(top = 10.dp).size(20.dp))
        return
    }

    val all = channels.orEmpty()
    val q = query.trim().lowercase()
    val filtered = remember(all, q) { if (q.isBlank()) all else all.filter { it.name.lowercase().contains(q) } }
    Text("${all.size} channels · tap one to edit its link, logo or name, or to hide it. Tap Publish after.", color = AdminColors.Muted, fontSize = 12.sp)
    AdminField("Search channel", query, { query = it; shown = 30 }, leading = Icons.Rounded.Search)
    Spacer(Modifier.height(6.dp))
    val tickRead = tick // re-read overrides after an edit
    filtered.take(shown).forEach { ch ->
        val ov = remember(tickRead, ch.name) { overrideOf(ch) }
        val hidden = ov?.optBoolean("hidden", false) == true
        val logo = ov?.optString("logo").orEmpty().ifBlank { ch.logo }
        val link = ov?.optString("url").orEmpty().ifBlank { ch.url }
        val title = ov?.optString("name").orEmpty().ifBlank { ch.name }
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(12.dp)).background(AdminColors.Field)
                .clickable { editing = ch }.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x22FFFFFF)), contentAlignment = Alignment.Center) {
                if (logo.startsWith("http")) coil.compose.AsyncImage(
                    model = logo, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.size(42.dp)
                ) else Text(title.take(2).uppercase(), color = AdminColors.Muted, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = if (hidden) AdminColors.Muted else AdminColors.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(link, color = AdminColors.Muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val tag = buildList {
                    if (AdminTvList.key(ch.name) == featuredKey()) add("ON TOP")
                    if (ov != null) add(if (hidden) "HIDDEN" else "EDITED")
                    if (ch.links > 1) add("${ch.links} links")
                }.joinToString(" · ")
                if (tag.isNotBlank()) Text(tag, color = if (hidden) AdminColors.RedBright else AdminColors.Green, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
            }
            androidx.compose.material3.Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = AdminColors.Muted, modifier = Modifier.size(18.dp))
        }
    }
    if (filtered.size > shown) {
        TextButton(onClick = { shown += 40 }, modifier = Modifier.fillMaxWidth()) {
            Text("Show more (${filtered.size - shown} left)", color = AdminColors.RedBright)
        }
    }

    editing?.let { ch ->
        val ov = overrideOf(ch)
        var name by remember(ch) { mutableStateOf(ov?.optString("name").orEmpty().ifBlank { ch.name }) }
        var url by remember(ch) { mutableStateOf(ov?.optString("url").orEmpty().ifBlank { ch.url }) }
        var logo by remember(ch) { mutableStateOf(ov?.optString("logo").orEmpty().ifBlank { ch.logo }) }
        var hide by remember(ch) { mutableStateOf(ov?.optBoolean("hidden", false) == true) }
        val wasTop = AdminTvList.key(ch.name) == featuredKey()
        var top by remember(ch) { mutableStateOf(wasTop) }
        var topTitle by remember(ch) { mutableStateOf(if (wasTop) root.optJSONObject("tvFeatured")?.optString("title").orEmpty() else "") }
        var topNote by remember(ch) { mutableStateOf(if (wasTop) root.optJSONObject("tvFeatured")?.optString("note").orEmpty() else "") }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit ${ch.name}") },
            text = {
                Column {
                    AdminField("Channel name", name, { name = it })
                    AdminField("Stream link (.m3u8)", url, { url = it.trim() })
                    AdminField("Logo link", logo, { logo = it.trim() })
                    ToggleRow("Hide this channel", "Off the list on every phone", checked = hide, onChange = { hide = it })
                    ToggleRow("Show on top (LIVE NOW)", "Big card on top of the app's Live TV", checked = top, onChange = { top = it })
                    if (top) {
                        AdminField("Show name (optional, e.g. BPL Final)", topTitle, { topTitle = it.take(60) })
                        AdminField("Small line (optional, e.g. Today 7:00 PM)", topNote, { topNote = it.take(80) })
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    removeOverride(ch)
                    val o = JSONObject().put("key", AdminTvList.key(ch.name)).put("orig", ch.name)
                    var changed = false
                    if (name.isNotBlank() && name.trim() != ch.name) { o.put("name", name.trim()); changed = true }
                    if (url.startsWith("http") && url != ch.url) { o.put("url", url); changed = true }
                    if (logo.startsWith("http") && logo != ch.logo) { o.put("logo", logo); changed = true }
                    if (hide) { o.put("hidden", true); changed = true }
                    if (changed) arr().put(o)
                    if (top) {
                        root.put("tvFeatured", JSONObject().put("enabled", true).put("key", AdminTvList.key(ch.name))
                            .put("name", name.trim().ifBlank { ch.name }).put("title", topTitle.trim()).put("note", topNote.trim()))
                    } else if (wasTop) root.remove("tvFeatured")
                    onChanged(); tick++; editing = null
                    Toast.makeText(context, "Saved — tap Publish to send it to every phone", Toast.LENGTH_LONG).show()
                }) { Text("Save", color = AdminColors.RedBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                Row {
                    if (ov != null) TextButton(onClick = {
                        removeOverride(ch); onChanged(); tick++; editing = null
                    }) { Text("Reset", color = AdminColors.Muted) }
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                }
            },
            containerColor = AdminColors.Card
        )
    }
}
