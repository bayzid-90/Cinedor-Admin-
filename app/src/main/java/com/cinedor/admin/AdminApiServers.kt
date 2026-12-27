package com.cinedor.admin

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.ApiServers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

private val Amber = Color(0xFFF5C451)

/** What the Test button found, in plain words. */
internal class ApiVerdict(val good: Boolean, val color: Color, val icon: ImageVector, val title: String, val detail: String)

internal fun wordsFor(r: ApiServers.Report): ApiVerdict {
    fun sec(ms: Long) = String.format(Locale.US, "%.1f s", ms / 1000.0)
    fun bad(title: String, detail: String) = ApiVerdict(false, AdminColors.RedBright, Icons.Rounded.ErrorOutline, title, detail)
    val links = "${r.links} ${if (r.links == 1) "link" else "links"} (${r.qualities.take(4).joinToString(", ")})"
    return when (r.verdict) {
        ApiServers.Verdict.GOOD -> ApiVerdict(true, AdminColors.Green, Icons.Rounded.CheckCircle, "Works · ${sec(r.ms)}", "$links. The video opens in ${sec(r.videoMs)}.")
        ApiServers.Verdict.SLOW -> ApiVerdict(true, Amber, Icons.Rounded.Schedule, "Works, but slow · ${sec(r.ms)}", "$links. Faster servers will play before this one.")
        ApiServers.Verdict.NO_VIDEO -> ApiVerdict(false, Amber, Icons.Rounded.ErrorOutline, "No video for this title · ${sec(r.ms)}", "The API answers. Try a title that you know it has.")
        ApiServers.Verdict.OTHER_TITLE -> bad("It gave another title", "The app won't play it, so nobody sees the wrong film.")
        ApiServers.Verdict.DEAD_VIDEO -> bad("The video doesn't open", "The API gave $links, but the first one doesn't play.")
        ApiServers.Verdict.WRONG_KEY -> bad("The key was refused", "Check the key, then test again.")
        ApiServers.Verdict.WRONG_LINK -> bad("The link is wrong", "It must start with https:// and be the API's own address.")
        ApiServers.Verdict.BAD_ANSWER -> bad("The app can't read the answer", "Send the format below to the person who makes the API.")
        ApiServers.Verdict.NO_ANSWER -> bad(if (r.code > 0) "The API has an error (${r.code})" else "No answer", if (r.code > 0) "The API itself is failing." else "It is offline, or slower than 8 seconds.")
    }
}

/** API servers: a name, a link, a key and a switch each ("apiServers" in the settings). */
@Composable
fun ApiServersEditor(root: JSONObject, onChanged: () -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val list = remember(root) { root.optJSONArray("apiServers") ?: JSONArray() }
    var title by remember { mutableStateOf("Inception") }
    var year by remember { mutableStateOf("2010") }
    var series by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<JSONObject?>(null) }
    fun changed() { root.put("apiServers", list); onChanged() }

    if (list.length() == 0) GlassCard(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
        Text("No API added yet", color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 16.sp)
        Text("Add one with its link and key. Phones get it as soon as you publish, with no new app.", color = AdminColors.Muted, fontSize = 12.5.sp)
    }
    key(tick) {
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            key(o.optInt("n")) { ApiServerCard(o, ApiServers.Ask(title.trim(), year, series, 1, 1), ::changed) { removing = o } }
        }
    }
    val free = (ApiServers.FIRST..ApiServers.LAST).firstOrNull { n -> tick >= 0 && (0 until list.length()).none { list.optJSONObject(it)?.optInt("n") == n } }
    if (free != null) SecondaryButton("Add API", Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), icon = Icons.Rounded.Add) {
        list.put(JSONObject().put("n", free).put("name", "").put("link", "").put("key", "").put("on", false))
        changed(); tick++
    }

    SheetCard(Icons.Rounded.Speed, Color(0xFF60A5FA), "Title used for Test", title.ifBlank { "Write a title" } + if (series) " · S1 E1" else "") {
        AdminField("Title", title, { title = it })
        AdminField("Year", year, { year = it.filter(Char::isDigit).take(4) }, number = true)
        ToggleRow("It is a series", "Season 1, episode 1 is tested", series) { series = it }
    }
    SheetCard(Icons.Rounded.ContentCopy, Color(0xFFA78BFA), "Format for the API's maker", "What an API must understand and answer") {
        Text(ApiServers.FORMAT, color = AdminColors.Text, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(vertical = 8.dp))
        SecondaryButton("Copy", Modifier.fillMaxWidth(), icon = Icons.Rounded.ContentCopy) {
            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("API format", ApiServers.FORMAT))
            Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
        }
    }
    Text(
        "Every phone gets the key, so it isn't fully secret: don't use a key that costs money. Add only videos that are yours or that you may show.",
        color = AdminColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp)
    )

    removing?.let { o ->
        AlertDialog(
            onDismissRequest = { removing = null },
            containerColor = Color(0xFF151517),
            title = { Text("Remove ${o.optString("name").ifBlank { "this API" }}?", color = AdminColors.Text) },
            text = { Text("Phones stop using it after you publish.", color = AdminColors.Muted) },
            confirmButton = {
                TextButton(onClick = {
                    (0 until list.length()).firstOrNull { list.optJSONObject(it) === o }?.let(list::remove)
                    removing = null; changed(); tick++
                }) { Text("Remove", color = AdminColors.RedBright) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel", color = AdminColors.Text) } }
        )
    }
}

@Composable
private fun ApiServerCard(o: JSONObject, ask: ApiServers.Ask, onChanged: () -> Unit, onRemove: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val n = o.optInt("n")
    var name by remember { mutableStateOf(o.optString("name")) }
    var link by remember { mutableStateOf(o.optString("link")) }
    var secret by remember { mutableStateOf(o.optString("key")) }
    var news by remember { mutableStateOf(o.optString("news")) }
    var on by remember { mutableStateOf(o.optBoolean("on")) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ApiVerdict?>(null) }
    val linkOk = ApiServers.linkOk(link)
    GlassCard(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.Api, Color(0xFF34D399), 42.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name.ifBlank { "New API" }, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 16.sp, maxLines = 1)
                Text("Viewers see it as Cinedor $n", color = AdminColors.Muted, fontSize = 12.sp)
            }
            StatusChip(on && linkOk)
        }
        AdminField("Name (only you see it)", name, { name = it; o.put("name", it.trim()); onChanged() })
        AdminField("API link", link, { link = it.trim(); o.put("link", link); result = null; onChanged() })
        if (link.isNotBlank() && !linkOk) Text("The link must start with https://", color = Color(0xFFFFB4B4), fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
        AdminField("Key (empty if it has none)", secret, { secret = it.trim(); o.put("key", secret); result = null; onChanged() }, password = true)
        AdminField("New list link (only if the API has one)", news, { news = it.trim(); o.put("news", news); onChanged() })
        if (news.isNotBlank() && !ApiServers.linkOk(news)) Text("The link must start with https://", color = Color(0xFFFFB4B4), fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
        else if (news.isNotBlank()) Text("Its new titles come to Waiting and the app by themselves.", color = AdminColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
        Spacer(Modifier.height(6.dp))
        ToggleRow("Use in the app", "Asked together with the other servers", on) { v ->
            if (v && !linkOk) Toast.makeText(context, "Write the API link first", Toast.LENGTH_SHORT).show()
            else { on = v; o.put("on", v); onChanged() }
        }
        result?.let { r ->
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(r.icon, contentDescription = null, tint = r.color, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.title, color = r.color, fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                    Text(r.detail, color = AdminColors.Muted, fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Test", Modifier.weight(1f), busy = busy, icon = Icons.Rounded.Speed) {
                if (ask.title.isBlank()) { Toast.makeText(context, "Write a title to test with", Toast.LENGTH_SHORT).show(); return@PrimaryButton }
                busy = true
                scope.launch {
                    result = try { wordsFor(ApiServers.test(ApiServers.Server(n, name, link, secret, true), ask)) } finally { busy = false }
                }
            }
            SecondaryButton("Remove", Modifier.weight(1f), icon = Icons.Rounded.Delete, onClick = onRemove)
        }
    }
}
