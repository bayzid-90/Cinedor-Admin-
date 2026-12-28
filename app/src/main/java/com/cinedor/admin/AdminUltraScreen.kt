package com.cinedor.admin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.MediaItem
import com.example.data.model.isSeriesLike
import com.example.data.remote.TitleVersions
import com.example.data.remote.Ultra
import com.example.data.remote.Waiting
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Whether "Add a title" is open; the header of the app shows its name and a Back button. */
object UltraNav { var adding by mutableStateOf(false) }

/** "4K" / "2K" on red. */
@Composable
internal fun SharpTag(quality: Int, modifier: Modifier = Modifier) = Text(
    Ultra.label(quality), modifier.clip(CircleShape).background(Color(0xFFE50914)).padding(horizontal = 9.dp, vertical = 4.dp),
    color = Color.White, fontSize = 11.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1
)

@Composable
private fun Dot(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, tag: String, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.size(40.dp).clickable(onClick = onClick).testTag(tag), Alignment.Center) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = .68f)), Alignment.Center) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(16.dp)) }
    }

@Composable
internal fun UltraScreen(store: AdminStore, cs: ConfigState, repo: ConfigRepo, own: UltraAdmin? = null) {
    val context = LocalContext.current
    val desk = remember { own ?: WaitAdmin(context.applicationContext, store, repo).let { UltraAdmin(context.applicationContext, it, repo) } }
    val scope = rememberCoroutineScope()
    var doc by remember { mutableStateOf<UltraDoc?>(null) }
    var failed by remember { mutableStateOf(false) }
    var again by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf<Job?>(null) }
    var step by remember { mutableStateOf<UltraAdmin.Progress?>(null) }
    @Suppress("UNUSED_EXPRESSION") cs.tick
    val config = cs.config
    val on = UltraAdmin.on(config)
    fun say(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()
    androidx.activity.compose.BackHandler(enabled = UltraNav.adding) { UltraNav.adding = false }
    DisposableEffect(Unit) { onDispose { UltraNav.adding = false } }
    LaunchedEffect(again) { failed = false; runCatching { desk.doc() }.onSuccess { doc = it }.onFailure { if (it is CancellationException) throw it; failed = true } }

    fun act(done: String, f: suspend () -> UltraDoc?) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { f() }.onSuccess { if (it != null) doc = it; say(done) }.onFailure { say(it.message ?: "Couldn't save. Try again.") }
            busy = false
        }
    }
    fun lookNow() {
        if (search?.isActive == true) { search?.cancel(); return }
        step = UltraAdmin.Progress(0, 0)
        search = scope.launch {
            try {
                val p = desk.round(config, WaitSource.now.newest(config), 60, 15 * 60_000L, cs) { step = it }
                doc = desk.doc()
                say(if (p.looked == 0) "It is looking already, or there is nothing new to look at" else "Looked at ${p.looked}, found ${p.found}")
            } catch (e: CancellationException) { throw e } catch (e: Exception) { say(e.message ?: "Couldn't look now") }
            finally { step = null }
        }
    }

    if (UltraNav.adding) AddPage(desk, config, doc, busy) { e -> act("${TitleVersions.displayTitle(e.item.title)} is in Cinedor Ultra") { desk.add(cs, e) } }
    else Box(Modifier.fillMaxSize()) {
        var kind by remember { mutableStateOf("All") }
        val d = doc
        val list = d?.list.orEmpty()
        val shown = when (kind) { "4K" -> list.filter { it.quality >= 2160 }; "2K" -> list.filter { it.quality < 2160 }; "Added by me" -> list.filter { it.mine }; "Left out" -> d?.out.orEmpty(); else -> list }
        LazyVerticalGrid(GridCells.Adaptive(100.dp), Modifier.fillMaxSize().testTag("ultra_list"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 130.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                GlassCard(Modifier.fillMaxWidth(), 16.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (!on) "Switched off" else if (d == null) "Cinedor Ultra" else "${list.size} ${if (list.size == 1) "title" else "titles"}", color = AdminColors.Text, fontSize = 19.sp, fontWeight = FontWeight.Black)
                            Text(if (!on) "The row is hidden on every phone" else "2K and 4K videos of every server come here by themselves", color = AdminColors.Muted, fontSize = 12.5.sp, lineHeight = 16.sp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(on, { v -> act(if (v) "Cinedor Ultra is on" else "Cinedor Ultra is off") { desk.switch(cs, v); null } }, Modifier.testTag("ultra_on"),
                            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF1FA85B), checkedThumbColor = Color.White, uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFF2E2D32), uncheckedBorderColor = Color.Transparent))
                    }
                    if (on) {
                        Spacer(Modifier.height(12.dp))
                        val s = step
                        SecondaryButton(if (s == null) "Look now" else "Stop · looked at ${s.looked}, found ${s.found}", Modifier.fillMaxWidth().testTag("ultra_look"), if (s == null) Icons.Rounded.Search else Icons.Rounded.Close) { if (config != null) lookNow() }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { listOf("All", "4K", "2K", "Added by me", "Left out").forEach { k -> Chip(k, kind == k) { kind = k } } }
            }
            if (d == null || shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), Alignment.Center) {
                    if (failed) SecondaryButton("Try again", icon = Icons.Rounded.Refresh) { again++ }
                    else if (d == null) CircularProgressIndicator(color = AdminColors.RedBright, strokeWidth = 2.dp)
                    else Text(if (kind == "All") "Nothing yet. Tap Look now, or add a title." else "Nothing here", color = AdminColors.Muted, fontSize = 13.5.sp, textAlign = TextAlign.Center)
                }
            }
            items(shown, key = { kind + it.item.source + it.item.id }) { e ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(.68f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF1A1A1E))) {
                        AsyncImage(e.item.posterUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        SharpTag(e.quality, Modifier.align(Alignment.TopStart).padding(6.dp))
                        val name = TitleVersions.displayTitle(e.item.title)
                        if (kind == "Left out") Dot(Icons.Rounded.Undo, "Put back", "back_${e.key}", Modifier.align(Alignment.TopEnd)) { act("$name is back") { desk.add(cs, e) } }
                        else Dot(Icons.Rounded.Close, "Take out", "out_${e.key}", Modifier.align(Alignment.TopEnd)) { act("$name is taken out") { desk.takeOut(cs, e) } }
                    }
                    Text(TitleVersions.displayTitle(e.item.title), Modifier.fillMaxWidth().padding(top = 6.dp), color = AdminColors.Text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (e.mine) "Added by me" else "Auto", Modifier.fillMaxWidth(), color = AdminColors.Muted, fontSize = 11.5.sp, maxLines = 1)
                }
            }
        }
        if (d != null) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .9f), Color.Black))).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 14.dp)) {
            PrimaryButton("Add movie or series", Modifier.fillMaxWidth().testTag("ultra_add"), false, Icons.Rounded.Add) { UltraNav.adding = true }
        }
    }
}

/** Search every server; each result is looked into, and only one with a 2K or 4K video can be added. */
@Composable
private fun AddPage(desk: UltraAdmin, config: JSONObject?, doc: UltraDoc?, busy: Boolean, onAdd: (Ultra.Entry) -> Unit) {
    var text by remember { mutableStateOf("") }
    var asked by remember { mutableStateOf("") }
    var turn by remember { mutableIntStateOf(0) }
    var results by remember { mutableStateOf<List<List<MediaItem>>?>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    val looks = remember { mutableStateMapOf<String, UltraAdmin.Look?>() }
    val focus = LocalFocusManager.current
    fun id(l: List<MediaItem>) = l.first().source + l.first().id
    fun go() { if (text.isNotBlank()) { focus.clearFocus(); asked = text.trim(); turn++ } }

    LaunchedEffect(turn) {
        if (asked.isBlank()) return@LaunchedEffect
        results = null; failed = false; looks.clear()
        QualitySource.setUp(config)
        val got = runCatching { QualitySource.now.search(asked) }.onFailure { if (it is CancellationException) throw it; failed = true }.getOrDefault(emptyList())
        val left = got.filter { !Waiting.isAdult(it) }.toMutableList()
        val groups = ArrayList<List<MediaItem>>()
        while (left.isNotEmpty() && groups.size < 15) { val same = left.filter { Ultra.same(it, left.first()) }; groups += same; left.removeAll(same) }
        results = groups
        groups.chunked(3).forEach { three -> coroutineScope { three.map { g -> async { val a = desk.look(config, g); looks[id(g)] = a } }.awaitAll() } }
    }

    LazyColumn(Modifier.fillMaxSize().testTag("ultra_results"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 60.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            OutlinedTextField(
                text, { text = it }, Modifier.fillMaxWidth().testTag("ultra_search"), singleLine = true, shape = CircleShape, colors = adminFieldColors(),
                placeholder = { Text("Movie or series name", color = AdminColors.Muted) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = AdminColors.Muted) },
                trailingIcon = { if (text.isNotEmpty()) IconButton({ text = "" }) { Icon(Icons.Rounded.Close, "Clear", tint = AdminColors.Muted) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { go() })
            )
        }
        item { PrimaryButton("Search", Modifier.fillMaxWidth().testTag("ultra_go"), results == null, Icons.Rounded.Search) { go() } }
        val r = results
        if (r != null && r.isEmpty() && asked.isNotBlank()) item {
            Text(if (failed) "The servers didn't answer. Try again." else "Nothing found for \"$asked\"", Modifier.fillMaxWidth().padding(vertical = 30.dp), color = AdminColors.Muted, fontSize = 13.5.sp, textAlign = TextAlign.Center)
        }
        items(r.orEmpty(), key = { id(it) }) { g ->
            val m = g.first(); val k = id(g); val a = looks[k]
            GlassCard(Modifier.fillMaxWidth().testTag("result_$k"), 11.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(g.firstOrNull { it.posterUrl.isNotBlank() }?.posterUrl, null, Modifier.size(60.dp, 88.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF1A1A1E)), contentScale = ContentScale.Crop)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(TitleVersions.displayTitle(m.title), color = AdminColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 18.sp, overflow = TextOverflow.Ellipsis)
                        Text(listOf(if (m.isSeriesLike) "Series" else "Movie", m.year.take(4)).filter { it.isNotBlank() }.joinToString(" · "), color = AdminColors.Muted, fontSize = 12.5.sp)
                        if (a != null) Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                            if (a.quality >= 1440) SharpTag(a.quality)
                            Text(a.servers.take(2).joinToString(", ") { TitleVersions.displayName(it) }, color = AdminColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    @Composable fun note(t: String) = Text(t, Modifier.widthIn(max = 92.dp), color = AdminColors.Muted, fontSize = 12.5.sp, lineHeight = 15.sp, textAlign = TextAlign.End)
                    when {
                        doc?.has(m) == true -> Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Rounded.Check, null, tint = AdminColors.Green, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Added", color = AdminColors.Green, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
                        k !in looks -> CircularProgressIndicator(Modifier.size(20.dp), color = AdminColors.RedBright, strokeWidth = 2.dp)
                        a == null -> note("No video found")
                        a.quality < 1440 -> note(if (a.best > 0) "Best is ${a.best}p" else "No 2K or 4K")
                        else -> PrimaryButton("Add", Modifier.width(84.dp).testTag("add_$k"), busy) { onAdd(Ultra.Entry(a.item, a.quality, System.currentTimeMillis(), mine = true)) }
                    }
                }
            }
        }
    }
}
