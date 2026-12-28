package com.cinedor.admin

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.data.model.MediaItem
import com.example.data.model.SeasonInfo
import com.example.data.model.StreamOption
import com.example.data.model.isSeriesLike
import com.example.data.remote.QualityPlan
import com.example.data.remote.TitleVersions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject

private val Both = Color(0xFF34D399)
private val StreamOnly = Color(0xFF60A5FA)
private val SaveOnly = Color(0xFFF5C451)
private val Hair = Color.White.copy(alpha = 0.08f)
private val Box24 = RoundedCornerShape(24.dp)
private val RowHeight = 76.dp

private fun Modifier.panel() = clip(Box24).background(Color.White.copy(alpha = 0.045f)).border(0.8.dp, Hair, Box24)

/**
 * Quality: find a movie or series, see every server's qualities with what each can do, and set which
 * plays first, which is offered first for download and which are off. [onSave] stores the settings.
 */
@Composable
fun QualityScreen(config: JSONObject?, version: Int, onSave: suspend (JSONObject) -> Unit) {
    var open by remember { mutableStateOf<MediaItem?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(config, version) { QualitySource.setUp(config) }
    androidx.activity.compose.BackHandler(enabled = open != null) { open = null }
    // Tighter lines, as on the other pages' rows.
    CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides TextStyle(lineHeight = 1.3.em)) {
        val item = open
        if (config == null) Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = AdminColors.Red) }
        else if (item == null) SearchPage(config, version, query, { query = it }) { open = it }
        else key(item.source + item.id + item.title) { TitlePage(item, config, version, onBack = { open = null }, onSave) }
    }
}

@Composable
private fun SearchPage(config: JSONObject, version: Int, query: String, onQuery: (String) -> Unit, onOpen: (MediaItem) -> Unit) {
    var results by remember { mutableStateOf<List<MediaItem>?>(null) }
    var searching by remember { mutableStateOf(false) }
    LaunchedEffect(query, config) {
        val q = query.trim()
        if (q.length < 2) { results = null; searching = false; return@LaunchedEffect }
        searching = true
        kotlinx.coroutines.delay(500)
        results = try { QualitySource.now.search(q) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        searching = false
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 120.dp).imePadding()) {
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(52.dp).clip(CircleShape)
                .background(Color.White.copy(alpha = 0.06f)).border(0.8.dp, Hair, CircleShape).padding(start = 18.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Search, null, tint = AdminColors.Muted, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f), Alignment.CenterStart) {
                if (query.isEmpty()) Text("Search a movie or series", color = AdminColors.Muted, fontSize = 15.sp)
                BasicTextField(
                    query, onQuery, Modifier.fillMaxWidth().testTag("quality_search"), singleLine = true,
                    textStyle = TextStyle(color = AdminColors.Text, fontSize = 15.sp), cursorBrush = SolidColor(AdminColors.Red),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
                )
            }
            if (searching) CircularProgressIndicator(Modifier.padding(end = 10.dp).size(18.dp), AdminColors.Red, 2.dp)
            else if (query.isNotEmpty()) Box(Modifier.size(38.dp).clip(CircleShape).clickable { onQuery("") }, Alignment.Center) {
                Icon(Icons.Rounded.Close, "Clear", tint = AdminColors.Muted, modifier = Modifier.size(18.dp))
            }
        }
        val found = results
        val changed = remember(config, version) { QualityPlans.changed(config) }
        if (query.trim().length >= 2) {
            SectionTitle("Results")
            if (found.isNullOrEmpty()) Note(if (searching || found == null) "Asking every server…" else "Nothing found. Try another spelling.")
            else found.take(60).forEach { m ->
                TitleRow(
                    m.posterUrl, m.title,
                    listOf(m.year, if (m.isSeriesLike) "Series" else "Movie", TitleVersions.displayName(TitleVersions.serverOf(m))).filter { it.isNotBlank() }.joinToString(" · "),
                    QualityPlans.entry(config, m.title) != null || QualityPlans.sounds(config, m.title).isNotEmpty()
                ) { onOpen(m) }
            }
        } else {
            SectionTitle("Changed by you")
            if (changed.isEmpty()) Note("Nothing yet. Search a title to see its qualities and set your own order.")
            changed.forEach { (m, t) ->
                val parts = QualityPlans.parts(t)
                val episodes = parts.filter { it != "all" }.map { it.uppercase().replace("E", " E") }
                val what = if (parts.isEmpty()) (if (m.isSeriesLike) "Series" else "Movie") + " · language" else if (!m.isSeriesLike) "Movie" else "Series · " + (listOfNotNull("whole series".takeIf { "all" in parts }) + episodes).take(3).joinToString(", ") + if (parts.size > 3) "…" else ""
                TitleRow(m.posterUrl, m.title, what, false) { onOpen(m) }
            }
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, color = AdminColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))

@Composable
private fun TitleRow(poster: String, title: String, sub: String, changed: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(poster, null, Modifier.size(44.dp, 62.dp).clip(RoundedCornerShape(10.dp)).background(Hair), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, color = AdminColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(sub, color = AdminColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (changed) Text("Changed by you", color = AdminColors.RedBright, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = AdminColors.Muted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun TitlePage(item: MediaItem, config: JSONObject, version: Int, onBack: () -> Unit, onSave: suspend (JSONObject) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var seasons by remember { mutableStateOf<List<SeasonInfo>?>(null) }
    var oneEpisode by remember { mutableStateOf(false) }
    var season by remember { mutableIntStateOf(1) }
    var episode by remember { mutableIntStateOf(1) }
    var links by remember { mutableStateOf<List<StreamOption>?>(null) }
    var again by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        val s = try { QualitySource.now.seasons(item) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
        s.firstOrNull()?.let { f -> season = f.seasonNumber; episode = f.episodes.first().episode }
        seasons = s
    }
    val series = item.isSeriesLike || !seasons.isNullOrEmpty()
    val ready = seasons != null
    LaunchedEffect(ready, season, episode, again) {
        if (!ready) return@LaunchedEffect
        links = null
        links = try { QualitySource.now.links(item, !series, if (series) season else 0, if (series) episode else 0) }
        catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    }

    val part = if (series && oneEpisode) QualityPlan.part(false, season, episode) else "all"
    val rows = remember(links) { QualityPlans.rows(links.orEmpty()) }
    val own = remember(version, part) { QualityPlans.saved(config, item.title, part) }
    // An episode without its own order starts from the series' one.
    val saved = own ?: if (part != "all") QualityPlans.saved(config, item.title, "all") else null
    var order by remember(rows, saved, part) { mutableStateOf(QualityPlans.start(rows, saved)) }
    var edited by remember(rows, saved, part) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var download by remember { mutableStateOf(false) }
    var server by remember { mutableIntStateOf(0) }
    val checks = remember(links) { mutableStateMapOf<String, QualitySource.Checked>() }
    var checking by remember(links) { mutableStateOf(false) }
    // The languages the phones show, and the ones set here.
    var heard by remember(links) { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    LaunchedEffect(rows) {
        if (rows.isNotEmpty()) heard = try { QualitySource.now.languages(item, rows) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyMap() }
    }
    val fixed = remember(version) { QualityPlans.sounds(config, item.title) }
    var asking by remember { mutableStateOf<QualityRow?>(null) }

    fun storeSound(r: QualityRow, languages: List<String>) {
        if (busy) return
        busy = true
        scope.launch {
            val before = config.optJSONObject("sounds")?.toString()
            QualityPlans.putSound(config, item, series, r.key, languages)
            try {
                onSave(config)
                asking = null
                Toast.makeText(context, "Published. Phones use it after they refresh", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                if (before == null) config.remove("sounds") else config.put("sounds", JSONObject(before))
                if (e is CancellationException) throw e
                Toast.makeText(context, e.message ?: "Couldn't save", Toast.LENGTH_LONG).show()
            } finally { busy = false }
        }
    }
    asking?.let { r -> LanguageDialog(r, fixed[r.key].orEmpty(), heard[r.key].orEmpty(), busy, { asking = null }) { storeSound(r, it) } }

    fun store(o: QualityOrder?, done: String) {
        if (busy) return
        busy = true
        scope.launch {
            val before = config.optJSONObject("quality")?.toString()
            QualityPlans.put(config, item, series, part, o)
            try {
                onSave(config)
                edited = false
                Toast.makeText(context, done, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                if (before == null) config.remove("quality") else config.put("quality", JSONObject(before))
                if (e is CancellationException) throw e
                Toast.makeText(context, e.message ?: "Couldn't save", Toast.LENGTH_LONG).show()
            } finally { busy = false }
        }
    }

    fun check(shown: List<QualityRow>) {
        checking = true
        scope.launch {
            val few = Semaphore(4)
            kotlinx.coroutines.coroutineScope {
                shown.forEach { r ->
                    checks.remove(r.key)
                    launch {
                        few.withPermit {
                            var last = QualitySource.Checked(null, "")
                            for (l in r.links.take(3)) { last = QualitySource.now.check(l); if (last.ok == true) break }
                            checks[r.key] = last
                        }
                    }
                }
            }
            checking = false
        }
    }

    val byKey = remember(rows) { rows.associateBy { it.key } }
    val all = (if (download) order.save else order.play).mapNotNull { byKey[it] }.filter { if (download) it.canSave else it.canWatch }
    val shown = if (server == 0) all else all.filter { it.server == server }
    val off = if (download) order.saveOff else order.playOff
    fun isOff(r: QualityRow) = r.key in off
    // The one users really get first: on, and from a server that is on.
    val first = all.firstOrNull { !isOff(it) && QualityPlans.serverOn(config, it.server) }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(start = 8.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onBack), Alignment.Center) {
                    Icon(Icons.Rounded.ChevronLeft, "Back", tint = AdminColors.Text, modifier = Modifier.size(26.dp))
                }
                AsyncImage(item.posterUrl, null, Modifier.size(50.dp, 72.dp).clip(RoundedCornerShape(12.dp)).background(Hair), contentScale = ContentScale.Crop)
                Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                    Text(item.title, color = AdminColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(item.year, if (series) "Series" else "Movie").filter { it.isNotBlank() }.joinToString(" · "), color = AdminColors.Muted, fontSize = 12.5.sp)
                    Text(
                        if (edited) "Not published yet" else if (own != null) "Changed by you" else if (saved != null) "Same as the whole series" else "The servers' own order",
                        color = if (edited || own != null) AdminColors.RedBright else AdminColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    Modifier.height(38.dp).glassBubble(CircleShape).clickable(enabled = !checking && shown.isNotEmpty()) { check(shown) }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (checking) CircularProgressIndicator(Modifier.size(15.dp), AdminColors.Text, 2.dp)
                    else Icon(Icons.Rounded.NetworkCheck, null, tint = AdminColors.Text, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Check", color = AdminColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (series) {
                Spacer(Modifier.height(12.dp))
                ChipRow {
                    Chip("Whole series", !oneEpisode) { oneEpisode = false }
                    Chip("One episode", oneEpisode) { oneEpisode = true }
                }
                val list = seasons.orEmpty()
                if (oneEpisode && list.isNotEmpty()) {
                    if (list.size > 1) { Spacer(Modifier.height(8.dp)); ChipRow { list.forEach { s -> Chip("Season ${s.seasonNumber}", s.seasonNumber == season) { season = s.seasonNumber; episode = s.episodes.first().episode } } } }
                    Spacer(Modifier.height(8.dp))
                    ChipRow { list.firstOrNull { it.seasonNumber == season }?.episodes.orEmpty().forEach { e -> Chip("E${e.episode}", e.episode == episode) { episode = e.episode } } }
                } else if (!oneEpisode) Note("Shown from S$season E$episode. Your order is used in every episode.")
            }
            Spacer(Modifier.height(14.dp))
            SegmentedBar(Modifier.padding(horizontal = 16.dp)) {
                Seg("Stream", !download, Icons.Rounded.PlayArrow) { download = false }
                Seg("Download", download, Icons.Rounded.Download) { download = true }
            }
            Spacer(Modifier.height(12.dp))
            ChipRow {
                Chip("All ${all.size}", server == 0) { server = 0 }
                // Cinedor 1…5 in the order users know them (server 4 is Cinedor 3, server 3 is Cinedor 4).
                listOf(1, 2, 4, 3, 5, 6, 7).forEach { n ->
                    Chip(TitleVersions.displayName(n) + if (QualityPlans.serverOn(config, n)) "" else " · off", server == n) { server = n }
                }
            }
            Spacer(Modifier.height(12.dp))
            when {
                links == null -> Row(Modifier.fillMaxWidth().padding(24.dp), Arrangement.Center, Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), AdminColors.Red, 2.dp)
                    Spacer(Modifier.width(10.dp)); Text("Asking every server…", color = AdminColors.Muted, fontSize = 13.sp)
                }
                rows.isEmpty() -> Column(Modifier.padding(horizontal = 16.dp)) {
                    Note("No server gave a link for this one right now.")
                    SecondaryButton("Try again", Modifier.fillMaxWidth(), Icons.Rounded.Refresh) { again++ }
                }
                shown.isEmpty() -> Note(emptyNote(server, download, rows))
                else -> Rows(
                    shown, { all.indexOf(it) + 1 }, first?.key, if (download) "Shown first" else "Plays first", download, ::isOff, checks,
                    serverOn = { QualityPlans.serverOn(config, it) }, language = { (fixed[it.key] ?: heard[it.key])?.joinToString(" + ") ?: it.language },
                    byHand = { it.key in fixed }, onLanguage = { asking = it },
                    onMove = { from, to ->
                        fun move(l: List<String>): List<String> {
                            val target = l.indexOf(to)
                            return if (target < 0 || from !in l) l else l.toMutableList().apply { remove(from); add(target, from) }
                        }
                        order = if (download) order.copy(save = move(order.save)) else order.copy(play = move(order.play))
                        edited = true
                    },
                    onSwitch = { r, on ->
                        if (!on && !download && all.count { !isOff(it) } <= 1) Toast.makeText(context, "Keep at least one on, or the video can't play", Toast.LENGTH_SHORT).show()
                        else {
                            fun flip(s: Set<String>) = if (on) s - r.key else s + r.key
                            order = if (download) order.copy(saveOff = flip(order.saveOff)) else order.copy(playOff = flip(order.playOff))
                            edited = true
                        }
                    }
                )
            }
            Spacer(Modifier.height(16.dp))
        }
        Row(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            SecondaryButton("Reset", Modifier.width(112.dp).alpha(if (own != null || edited) 1f else 0.4f), Icons.Rounded.Restore) {
                if (own != null) store(null, "Back to the first order")
                else if (edited) { order = QualityPlans.start(rows, saved); edited = false }
            }
            Spacer(Modifier.width(10.dp))
            PrimaryButton("Publish", Modifier.weight(1f).alpha(if (edited) 1f else 0.4f), busy = busy) {
                if (edited) store(order, "Published. Phones use it after they refresh")
            }
        }
    }
}

private fun emptyNote(server: Int, download: Boolean, rows: List<QualityRow>): String {
    val name = if (server == 0) "This title" else TitleVersions.displayName(server)
    val other = rows.any { server == 0 || it.server == server }
    return if (!other) "$name has no link for this title." else if (download) "$name: stream only, nothing to download." else "$name: download only, nothing to stream."
}

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), content = content)

/** The list: hold the lines on the right and pull a row up or down. */
@Composable
private fun Rows(
    rows: List<QualityRow>, place: (QualityRow) -> Int, first: String?, firstText: String, download: Boolean, isOff: (QualityRow) -> Boolean,
    checks: Map<String, QualitySource.Checked>, serverOn: (Int) -> Boolean, language: (QualityRow) -> String, byHand: (QualityRow) -> Boolean, onLanguage: (QualityRow) -> Unit,
    onMove: (String, String) -> Unit, onSwitch: (QualityRow, Boolean) -> Unit
) {
    val latest by rememberUpdatedState(rows)
    val move by rememberUpdatedState(onMove)
    var held by remember { mutableStateOf<String?>(null) }
    var pulled by remember { mutableFloatStateOf(0f) }
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().panel()) {
        rows.forEachIndexed { i, r ->
            key(r.key) {
                val up = held == r.key
                Box(
                    Modifier.height(RowHeight).zIndex(if (up) 1f else 0f).graphicsLayer { translationY = if (up) pulled else 0f }
                        .then(if (up) Modifier.background(Color(0xFF1C1C20)) else Modifier)
                ) {
                    if (i > 0 && !up) Box(Modifier.padding(start = 36.dp).fillMaxWidth().height(0.8.dp).background(Hair))
                    Row(Modifier.fillMaxSize().padding(start = 14.dp).testTag("row_${r.key}"), verticalAlignment = Alignment.CenterVertically) {
                        val off = isOff(r)
                        Text("${place(r)}", color = if (r.key == first) AdminColors.RedBright else AdminColors.Muted, fontSize = 15.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(24.dp))
                        Column(Modifier.weight(1f).alpha(if (off) 0.45f else 1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(r.quality, color = AdminColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                if (r.key == first) {
                                    Spacer(Modifier.width(8.dp))
                                    Text(firstText, color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.clip(CircleShape).background(AdminColors.Red).padding(horizontal = 8.dp, vertical = 2.dp))
                                }
                            }
                            val size = r.size.ifBlank { QualityPlans.sizeText(checks[r.key]?.size.orEmpty()) }
                            Row(Modifier.clip(RoundedCornerShape(6.dp)).testTag("lang_${r.key}").clickable { onLanguage(r) }, verticalAlignment = Alignment.CenterVertically) {
                                Text(TitleVersions.displayName(r.server) + (if (serverOn(r.server)) "" else " (off)") + " · ", color = AdminColors.Muted, fontSize = 12.sp, maxLines = 1)
                                Text(
                                    language(r), color = if (byHand(r)) AdminColors.RedBright else AdminColors.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(Icons.Rounded.Edit, "Change language", tint = AdminColors.Muted, modifier = Modifier.padding(start = 4.dp).size(12.dp))
                                if (size.isNotBlank()) Text(" · $size", color = AdminColors.Muted, fontSize = 12.sp, maxLines = 1)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                when {
                                    r.canWatch && r.canSave -> Tag(Icons.Rounded.DoneAll, "Stream + Download", Both)
                                    r.canWatch -> Tag(Icons.Rounded.PlayArrow, "Stream only", StreamOnly)
                                    else -> Tag(Icons.Rounded.Download, "Download only", SaveOnly)
                                }
                                Spacer(Modifier.width(10.dp))
                                How(r, download, checks[r.key])
                            }
                        }
                        Box(
                            Modifier.padding(start = 6.dp).size(38.dp, 22.dp).clip(CircleShape)
                                .background(if (!off) Color.White else Color.White.copy(alpha = 0.12f))
                                .toggleable(!off, role = Role.Switch) { onSwitch(r, it) }.padding(3.dp),
                            if (!off) Alignment.CenterEnd else Alignment.CenterStart
                        ) { Box(Modifier.size(16.dp).clip(CircleShape).background(if (!off) Color.Black else AdminColors.Muted)) }
                        Box(
                            Modifier.fillMaxHeight().width(46.dp).testTag("drag_${r.key}").pointerInput(r.key) {
                                val h = RowHeight.toPx()
                                detectDragGestures(
                                    onDragStart = { held = r.key; pulled = 0f },
                                    onDragEnd = { held = null; pulled = 0f },
                                    onDragCancel = { held = null; pulled = 0f }
                                ) { change, by ->
                                    change.consume()
                                    pulled += by.y
                                    val at = latest.indexOfFirst { it.key == r.key }
                                    if (pulled > h * 0.55f && at in 0 until latest.lastIndex) { move(r.key, latest[at + 1].key); pulled -= h }
                                    else if (pulled < -h * 0.55f && at > 0) { move(r.key, latest[at - 1].key); pulled += h }
                                }
                            },
                            Alignment.Center
                        ) { Icon(Icons.Rounded.DragHandle, "Move", tint = AdminColors.Muted, modifier = Modifier.size(22.dp)) }
                    }
                }
            }
        }
    }
}

/** Which language a link is in, when the video or its server says it wrong. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageDialog(r: QualityRow, own: List<String>, heard: List<String>, busy: Boolean, onDismiss: () -> Unit, onSave: (List<String>) -> Unit) {
    var picked by remember(r.key) { mutableStateOf(own.ifEmpty { heard }) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss, containerColor = AdminColors.Card,
        title = { Text("Language", color = AdminColors.Text, fontSize = 19.sp, fontWeight = FontWeight.Black) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("${TitleVersions.displayName(r.server)} · ${r.quality}", color = AdminColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                Text("Now: " + own.ifEmpty { heard }.joinToString(" + ").ifEmpty { "not known" } + if (own.isEmpty()) "" else " (set by you)", color = AdminColors.Muted, fontSize = 12.5.sp)
                Text("Several sounds in one video? Tap them in the video's order.", color = AdminColors.Muted, fontSize = 12.5.sp)
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (Languages + picked).distinct().forEach { l ->
                        val at = picked.indexOf(l)
                        Chip(if (at >= 0 && picked.size > 1) "${at + 1} $l" else l, at >= 0) { picked = if (at >= 0) picked - l else picked + l }
                    }
                }
            }
        },
        confirmButton = {
            val can = !busy && picked.isNotEmpty() && picked != own
            androidx.compose.material3.TextButton(onClick = { onSave(picked) }, enabled = can) { Text("Save", color = if (can) AdminColors.RedBright else AdminColors.Muted, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            if (own.isNotEmpty()) androidx.compose.material3.TextButton(onClick = { onSave(emptyList()) }, enabled = !busy) { Text("Undo", color = AdminColors.Text) }
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Cancel", color = AdminColors.Muted) }
        }
    )
}

private val Languages = listOf(
    "Hindi", "Bangla", "English", "Tamil", "Telugu", "Malayalam", "Kannada", "Urdu", "Korean", "Japanese", "Chinese", "Turkish",
    "Arabic", "Spanish", "Latin Spanish", "French", "Portuguese", "Indonesian", "Thai", "Russian"
)

/** How it opens in the app, or what "Check" found. */
@Composable
private fun RowScope.How(r: QualityRow, download: Boolean, check: QualitySource.Checked?) {
    val good: Boolean
    val text: String
    if (check != null && check.note.isNotBlank()) { good = check.ok == true; text = check.note }
    else if (download) { good = r.save == QualityPlan.Save.IN_APP; text = if (good) "In the app" else "Site page" }
    else { good = r.watch == QualityPlan.Watch.PLAYER; text = if (good) "Our player" else "Web page" }
    Box(Modifier.size(6.dp).clip(CircleShape).background(if (good) Both else if (check?.ok == false) AdminColors.Red else SaveOnly))
    Spacer(Modifier.width(5.dp))
    Text(text, color = AdminColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
}

@Composable
private fun Tag(icon: ImageVector, text: String, color: Color) {
    Icon(icon, null, tint = color, modifier = Modifier.size(14.dp))
    Spacer(Modifier.width(4.dp))
    Text(text, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}
