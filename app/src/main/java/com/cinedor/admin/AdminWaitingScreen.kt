package com.cinedor.admin

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.remote.ApiServers
import com.example.data.remote.TitleVersions
import com.example.data.remote.Waiting
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Which part of Waiting is open; the header of the app shows its title and a Back button. */
object WaitNav {
    enum class At { LIST, ONE, EDIT, APPROVE, MANY, AUTO }
    var at by mutableStateOf(At.LIST)
    var card by mutableStateOf<WaitCard?>(null)
    val picked = mutableStateMapOf<String, Boolean>()
    val title: String get() = when (at) {
        At.LIST -> "Waiting"; At.ONE -> card?.name.orEmpty(); At.EDIT -> "Edit"; At.APPROVE -> "Approve"
        At.MANY -> "${picked.size} selected"; At.AUTO -> "Auto and history"
    }
    val over: String get() = when (at) { At.EDIT, At.APPROVE -> card?.name.orEmpty().uppercase(); else -> "WAITING" }
    fun back() { at = if (at == At.EDIT || at == At.APPROVE) At.ONE else At.LIST; if (at == At.LIST) picked.clear() }
    fun home() { at = At.LIST; picked.clear() }
}

private val Amber = Color(0xFFFFB020)
private val Blue = Color(0xFF38BDF8)
private val Orange = Color(0xFFFB923C)
private val Violet = Color(0xFFA78BFA)
private val GreenBrush = Brush.verticalGradient(listOf(Color(0xFF3DDC84), Color(0xFF129350)))

private fun clock(t: Long): String {
    val day = SimpleDateFormat("d MMM", Locale.ENGLISH)
    val time = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(t))
    val today = day.format(Date()); val tomorrow = day.format(Date(System.currentTimeMillis() + DAY_MS))
    return when (val d = day.format(Date(t))) { today -> "Today $time"; tomorrow -> "Tomorrow $time"; else -> "$d $time" }
}
private fun left(t: Long): String { val m = ((t - System.currentTimeMillis()).coerceAtLeast(0) + 59_999) / 60_000; return if (m < 60) "$m min" else if (m < 48 * 60) "${m / 60} h" else "${m / 1440} d" }

@Composable private fun Label(t: String) = Text(t, color = AdminColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, modifier = Modifier.padding(start = 22.dp, top = 18.dp, bottom = 9.dp))
@Composable private fun Small(t: String, color: Color = AdminColors.Muted, modifier: Modifier = Modifier) = Text(t, modifier, color = color, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
@Composable private fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .07f)))
@Composable private fun Panel(padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) = GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), padding, content = content)

@Composable
private fun Tag(t: String, color: Color? = null) = Text(
    t, color = color ?: AdminColors.Text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
    modifier = Modifier.clip(CircleShape).background((color ?: Color.White).copy(alpha = if (color == null) .10f else .18f)).padding(horizontal = 9.dp, vertical = 4.dp)
)

@Composable
private fun Round(icon: ImageVector, label: String, tag: String, size: Dp = 42.dp, green: Boolean = false, tint: Color = Color.White, onClick: () -> Unit) = Box(
    Modifier.size(size).then(if (green) Modifier.clip(CircleShape).background(GreenBrush).glassRim(CircleShape, .8f) else Modifier.glassBubble(CircleShape)).clickable(onClick = onClick).testTag(tag),
    Alignment.Center
) { Icon(icon, label, tint = tint, modifier = Modifier.size(size * .5f)) }

@Composable
private fun Plate(icon: ImageVector, tint: Color) = Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = .18f)), Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }

@Composable
private fun GreenSwitch(on: Boolean, tag: String, onChange: (Boolean) -> Unit) = Switch(
    on, onChange, Modifier.testTag(tag),
    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF1FA85B), checkedThumbColor = Color.White, uncheckedThumbColor = Color.White, uncheckedTrackColor = Color(0xFF2E2D32), uncheckedBorderColor = Color.Transparent)
)

@Composable
private fun SwitchLine(icon: ImageVector, tint: Color, title: String, sub: String, on: Boolean, tag: String, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
    Plate(icon, tint); Spacer(Modifier.width(12.dp))
    Column(Modifier.weight(1f)) { Text(title, color = AdminColors.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold); Text(sub, color = AdminColors.Muted, fontSize = 12.sp, lineHeight = 15.sp) }
    Spacer(Modifier.width(8.dp)); GreenSwitch(on, tag, onChange)
}

@Composable
private fun AutoOrHand(auto: Boolean, tag: String, onPick: (Boolean) -> Unit) = Row(Modifier.clip(CircleShape).background(Color(0xFF0B0A0C)).border(1.dp, Color.White.copy(alpha = .1f), CircleShape).padding(3.dp)) {
    listOf(true to "Auto", false to "By hand").forEach { (v, t) ->
        val on = v == auto
        Text(t, color = if (!on) AdminColors.Muted else if (v) Color.White else Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(CircleShape).then(if (!on) Modifier else if (v) Modifier.background(GreenBrush) else Modifier.background(Color.White)).clickable { onPick(v) }.padding(horizontal = 11.dp, vertical = 8.dp).testTag("${tag}_$t"))
    }
}

/** The floating glass bar with the main button of a page. */
@Composable
private fun BoxScope.Bottom(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .9f), Color.Black))).navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 14.dp),
    Arrangement.spacedBy(10.dp), content = content
)

@Composable
internal fun WaitingScreen(store: AdminStore, api: WorkerApi, cs: ConfigState, repo: ConfigRepo, own: WaitAdmin? = null) {
    val context = LocalContext.current
    val desk = remember { own ?: WaitAdmin(context.applicationContext, store, repo) }
    val scope = rememberCoroutineScope()
    val nav = WaitNav
    var cards by remember { mutableStateOf<List<WaitCard>?>(null) }
    var answered by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var history by remember { mutableStateOf<List<WaitDone>>(emptyList()) }
    val info = remember { mutableStateMapOf<String, TitleInfo>() }
    var again by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var minute by remember { mutableIntStateOf(0) }
    @Suppress("UNUSED_EXPRESSION") cs.tick
    val config = cs.config
    val rules = remember(config, cs.tick) { WaitAdmin.rules(config) }
    fun say(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()
    androidx.activity.compose.BackHandler(enabled = nav.at != WaitNav.At.LIST) { nav.back() }

    LaunchedEffect(config != null, rules.on, again) {
        if (config == null || !rules.on) return@LaunchedEffect
        loading = true
        runCatching { desk.find(config) }.onSuccess { f ->
            cards = f.cards; answered = f.servers
            runCatching { desk.keepBack(config, f.cards, cs) }.onSuccess { cards = desk.again(f.cards, cs.config) }
        }.onFailure { if (cards == null) cards = emptyList(); say(it.message ?: "Couldn't read the servers") }
        history = desk.history()
        loading = false
    }
    // The time goes on: titles whose time has come leave the page by themselves.
    LaunchedEffect(Unit) { while (true) { delay(1_000); minute++; if (minute % 5 == 0) cards = cards?.let { desk.again(it, cs.config) }; if (minute % 180 == 0 && nav.at == WaitNav.At.LIST) again++ } }
    val now = remember(cards, cs.tick) { cards?.let { desk.again(it, cs.config) } }
    val waiting = now.orEmpty().filter { it.waits }.sortedBy { if (it.at > 0) it.at else Long.MAX_VALUE }

    // What each server has for the titles on the page, a few at a time.
    LaunchedEffect(waiting.map { it.key }.toSet(), loading) {
        if (loading) return@LaunchedEffect
        waiting.filter { it.key !in info }.take(40).chunked(3).forEach { three ->
            coroutineScope { three.map { c -> async { runCatching { info[c.key] = WaitSource.now.look(c.copies.map { it.item }) } } }.awaitAll() }
        }
        // "Hold when no video": those without one stay, those that have one now go on.
        if (config == null || config.optJSONObject("waiting")?.optBoolean("noVideo", true) == false) return@LaunchedEffect
        val none = waiting.filter { it.why == Waiting.Why.WAITS && info[it.key]?.let { i -> !i.plays && i.servers.none { s -> s.saves } } == true }.flatMap { c -> c.copies.filter { !it.state.shows }.map { it.key } }
        val kept = config.optJSONObject("waiting")?.optJSONArray("noVideoFor")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() }.orEmpty()
        val back = waiting.filter { info[it.key]?.plays == true }.flatMap { c -> c.copies.map { it.key } }.filter { it in kept && it in rules.held }
        if (none.isNotEmpty() || back.isNotEmpty()) runCatching { desk.change(cs) { c -> if (none.isNotEmpty()) desk.hold(c, none, true); if (back.isNotEmpty()) desk.release(c, back) } }
    }

    /** One saved change: the settings, then the history. */
    fun run(done: String, notes: List<WaitDone> = emptyList(), after: () -> Unit = {}, edit: (JSONObject) -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { desk.change(cs, edit) }.onSuccess {
                say(done); after()
                if (notes.isNotEmpty()) { desk.note(notes); history = (notes + history).take(60) }
            }.onFailure { say(it.message ?: "Couldn't save") }
            busy = false
        }
    }
    fun send(c: WaitCard, p: Promo, at: Long) {
        if (!p.notify || c.adult) return
        val shown = TitleEdits.apply(cs.config, c.poster()); val caption = TitleEdits.of(cs.config, c.item.title)?.optString("caption").orEmpty()
        val title = shown.title.let { t -> TitleVersions.displayTitle(t) + if (c.year.isNotBlank() && c.year !in t) " (${c.year})" else "" }
        val body = caption.ifBlank { shown.overview.take(140) }.ifBlank { "New on Cinedor. Tap to watch." }
        if (at > 0) WaitAdmin.notifyLater(context, at, title, body, shown.poster, c.poster().appLink())
        else scope.launch { runCatching { api.send(title, body, shown.poster, c.poster().appLink()) }.onFailure { say("In the app, but the notification wasn't sent: " + (it.message ?: "try again")) } }
    }
    fun approve(list: List<WaitCard>, p: Promo, at: Long, after: () -> Unit = {}) = run(
        (if (list.size == 1) list[0].name else "${list.size} titles") + if (at > 0) " goes in ${clock(at)}" else if (list.size == 1) " is in the app" else " are in the app",
        list.map { desk.done(it, if (at > 0) "time" else "ok") }, { list.forEach { send(it, p, at) }; after() }
    ) { c -> list.forEach { desk.approve(c, it, at) }; list.reversed().forEach { desk.promote(c, it, p, at) } }
    fun leaveOut(list: List<WaitCard>, after: () -> Unit = {}) = run(if (list.size == 1) "${list[0].name} is left out" else "${list.size} left out", list.map { desk.done(it, "no") }, after) { c -> list.forEach { desk.leaveOut(c, it) } }

    val card = nav.card?.let { c -> now?.firstOrNull { it.key == c.key } ?: c }
    Box(Modifier.fillMaxSize()) {
        when {
            config == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { if (cs.error.isBlank()) CircularProgressIndicator(color = AdminColors.RedBright) else Text(cs.error, color = AdminColors.Text, textAlign = TextAlign.Center, modifier = Modifier.padding(30.dp)) }
            !rules.on -> Off(busy) { run("Waiting is on") { desk.turnOn(it) } }
            nav.at == WaitNav.At.AUTO -> AutoPage(config, rules, answered, history, now.orEmpty(), { edit -> run("Saved", edit = edit) }, desk) { d ->
                scope.launch { desk.forget(d); history = desk.history() }
                run(if (d.what == "no") "Brought back" else "Back to Waiting") { c -> if (d.what == "no") desk.bringBack(c, d.keys + d.copies); desk.undo(c, d) }
            }
            nav.at == WaitNav.At.MANY -> ManyPage(waiting, busy, store.can("notify"), { l, p, at -> approve(l, p, at) { nav.home() } }) { l -> leaveOut(l) { nav.home() } }
            nav.at == WaitNav.At.LIST || card == null -> ListPage(waiting, now, info, rules, cs.config, loading, busy, minute, { nav.at = WaitNav.At.AUTO }, { again++ },
                { v -> run(if (v) "Auto is on" else "You approve by hand now", after = { again++ }) { desk.set(it, "auto", v) } }, { l -> approve(l, Promo(), 0L) }) { leaveOut(listOf(it)) }
            nav.at == WaitNav.At.ONE -> OnePage(card, info[card.key], cs.config, rules, busy, { leaveOut(listOf(card)) { nav.home() } }, { info.remove(card.key); scope.launch { runCatching { info[card.key] = WaitSource.now.look(card.copies.map { it.item }) }.onFailure { say("Couldn't check the video") } } }) { key, name, out ->
                run(if (out) "$name is left out" else "$name is back", if (out) listOf(desk.done(card, "no", listOf(key))) else emptyList()) { c -> if (out) desk.leaveOut(c, card, listOf(key)) else desk.bringBack(c, listOf(key)) }
            }
            nav.at == WaitNav.At.EDIT -> EditPage(card, cs.config, info[card.key], repo, busy) { e -> run(if (e == null) "Back to the original" else "Saved", after = { nav.at = WaitNav.At.ONE }) { desk.edit(it, card.item.title, e) } }
            else -> ApprovePage(card, cs.config, busy, store.can("notify") && store.workerUrl.isNotBlank()) { p, at -> approve(listOf(card), p, at) { nav.home() } }
        }
    }
}

@Composable
private fun Off(busy: Boolean, onStart: () -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 120.dp)) {
    Panel(22.dp) {
        Box(Modifier.size(62.dp).glassBubble(CircleShape), Alignment.Center) { Icon(Icons.Rounded.HourglassTop, null, tint = AdminColors.RedBright, modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.height(16.dp))
        Text("Waiting is off", color = AdminColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Black)
        Text("New titles go straight into the app now. Turn this on and they come here first. After 5 minutes they go in by themselves.", color = AdminColors.Muted, fontSize = 13.5.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Turn on", Modifier.fillMaxWidth().testTag("wait_on"), busy, Icons.Rounded.PowerSettingsNew, onStart)
    }
    Text("Titles that are in the app already stay as they are.", color = AdminColors.Muted, fontSize = 12.5.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
}

// ------------------------------------------------------------------ 1. the list

@Composable
private fun BoxScope.ListPage(
    waiting: List<WaitCard>, all: List<WaitCard>?, info: Map<String, TitleInfo>, rules: Waiting.Rules, config: JSONObject?, loading: Boolean, busy: Boolean, tick: Int,
    onAuto: () -> Unit, onReload: () -> Unit, onSwitch: (Boolean) -> Unit, onApprove: (List<WaitCard>) -> Unit, onLeave: (WaitCard) -> Unit
) {
    var kind by remember { mutableStateOf("All") }
    var sure by remember { mutableStateOf(false) }
    val next = remember(waiting, tick) { waiting.filter { it.why == Waiting.Why.WAITS && it.copies.any { c -> rules.autoFor(c.server, it.adult) } }.minOfOrNull { it.at } ?: 0L }
    val sharp = waiting.filter { (info[it.key]?.sharp ?: 0) >= 1440 && !it.adult }
    val kinds = listOfNotNull("All" to waiting, ("4K / 2K" to sharp).takeIf { sharp.isNotEmpty() || kind == "4K / 2K" }, "Films" to waiting.filter { !it.adult && !it.series }, "Series" to waiting.filter { !it.adult && it.series }, "18+" to waiting.filter { it.adult })
    val shown = kinds.first { it.first == kind }.second
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = 130.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val sec = ((next - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
                    Box(Modifier.size(64.dp).drawBehind {
                        val w = 6.dp.toPx(); val o = Offset(w / 2, w / 2); val s = Size(size.width - w, size.height - w)
                        drawArc(Color.White.copy(alpha = .13f), 0f, 360f, false, o, s, style = Stroke(w))
                        if (next > 0) drawArc(AdminColors.RedBright, -90f, 360f * (sec / (rules.minutes * 60f)).coerceIn(0f, 1f), false, o, s, style = Stroke(w, cap = StrokeCap.Round))
                    }, Alignment.Center) {
                        if (next > 0) Text("%d:%02d".format(sec / 60, sec % 60), color = AdminColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Black)
                        else Icon(if (waiting.isEmpty()) Icons.Rounded.Check else Icons.Rounded.PanTool, null, tint = AdminColors.Text, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (all == null) "Looking…" else if (waiting.isEmpty()) "Nothing waits" else "${waiting.size} waiting", color = AdminColors.Text, fontSize = 19.sp, fontWeight = FontWeight.Black)
                        Text(if (rules.auto) "They go in after ${if (rules.minutes == 60) "1 hour" else "${rules.minutes} min"}" else "They wait for your OK", color = AdminColors.Muted, fontSize = 12.5.sp, lineHeight = 16.sp)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { GreenSwitch(rules.auto, "wait_auto") { if (!busy) onSwitch(it) }; Text("Auto", color = AdminColors.Muted, fontSize = 11.5.sp) }
                }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                kinds.forEach { (k, l) -> Chip("$k ${l.size}", kind == k) { kind = k } }
                Chip("", icon = Icons.Rounded.Tune) { onAuto() }
                Chip("", icon = Icons.Rounded.Refresh) { if (!loading) onReload() }
            }
        }
        if (all == null) item { Box(Modifier.fillMaxWidth().height(180.dp), Alignment.Center) { CircularProgressIndicator(color = AdminColors.RedBright, strokeWidth = 2.dp) } }
        else if (shown.isEmpty()) item { Panel { Text("Nothing here now", color = AdminColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold); Text("New titles of every server come here by themselves.", color = AdminColors.Muted, fontSize = 13.sp) } }
        else items(shown, key = { it.key }) { c -> WaitRow(c, info[c.key], config, { onApprove(listOf(c)) }, { onLeave(c) }) { WaitNav.card = c; WaitNav.at = WaitNav.At.ONE } }
    }
    if (waiting.isNotEmpty()) Bottom {
        SecondaryButton("Select", Modifier.weight(.42f).clip(CircleShape).background(Color(0xFF141416)).testTag("wait_select"), Icons.Rounded.Checklist) { WaitNav.picked.clear(); WaitNav.at = WaitNav.At.MANY }
        PrimaryButton("Approve all", Modifier.weight(.58f).testTag("wait_all"), busy, Icons.Rounded.DoneAll) { sure = true }
    }
    if (sure) AlertDialog(
        onDismissRequest = { sure = false }, containerColor = Color(0xFF151517),
        title = { Text("Put ${shown.size} ${if (shown.size == 1) "title" else "titles"} in the app?", color = AdminColors.Text) },
        text = { Text(if (kind == "All") "Everything that waits goes in now." else "Everything under $kind goes in now.", color = AdminColors.Muted) },
        confirmButton = { TextButton({ sure = false; if (shown.isNotEmpty()) onApprove(shown) }) { Text("Approve", color = AdminColors.Green, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ sure = false }) { Text("Cancel", color = AdminColors.Text) } }
    )
}

@Composable
private fun Plays(i: TitleInfo?) = Row(verticalAlignment = Alignment.CenterVertically) {
    val (icon, tint, t) = when {
        i == null -> Triple(Icons.Rounded.MoreHoriz, AdminColors.Muted, "Checking video")
        i.plays -> Triple(Icons.Rounded.PlayCircle, AdminColors.Green, "Video plays")
        i.servers.any { it.saves } -> Triple(Icons.Rounded.DownloadForOffline, Blue, "Download only")
        else -> Triple(Icons.Rounded.Error, Amber, "No video yet")
    }
    Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(5.dp)); Text(t, color = tint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

private fun kindText(c: WaitCard, i: TitleInfo?): String = listOf(
    if (c.adult) "18+" else "", if (c.series) "Series" else "Movie", c.year, i?.genres?.firstOrNull { it != "Adult" }.orEmpty(), if (c.series && (i?.episodes ?: 0) > 0) "${i!!.episodes} episodes" else ""
).filter { it.isNotBlank() }.joinToString(" · ")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WaitRow(c: WaitCard, i: TitleInfo?, config: JSONObject?, onYes: () -> Unit, onNo: () -> Unit, onOpen: () -> Unit) {
    val e = TitleEdits.of(config, c.item.title)
    GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth().testTag("wait_${c.key}"), 11.dp, onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(TitleEdits.apply(config, c.poster()).poster, null, Modifier.size(68.dp, 102.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFF1A1A1E)), contentScale = ContentScale.Crop)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(e?.optString("title").orEmpty().ifBlank { c.name }, color = AdminColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Small(kindText(c, i))
                FlowRow(Modifier.padding(top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(5.dp), Arrangement.spacedBy(5.dp), maxLines = 2) {
                    if ((i?.sharp ?: 0) >= 1440) SharpTag(i!!.sharp)
                    c.servers.forEach { Tag(TitleVersions.displayName(it)) }
                    if (c.extra) Tag("New Dub", Violet)
                    (c.dubs + i?.languages.orEmpty().filter { it != "Original" }).distinct().take(4).ifEmpty { listOf(if (i == null) "" else "Original") }.filter { it.isNotBlank() }.forEach { Tag(it, Color(0xFFFF7A83)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Plays(i) }
                    Small(if (c.why == Waiting.Why.SET_TIME) clock(c.at) else if (c.at > 0) left(c.at) else "")
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { Round(Icons.Rounded.Check, "Approve", "yes_${c.key}", green = true, onClick = onYes); Round(Icons.Rounded.Close, "Leave out", "no_${c.key}", onClick = onNo) }
        }
    }
}

// ------------------------------------------------------------------ 2. one title

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxScope.OnePage(c: WaitCard, i: TitleInfo?, config: JSONObject?, rules: Waiting.Rules, busy: Boolean, onLeave: () -> Unit, onTest: () -> Unit, onCopy: (String, String, Boolean) -> Unit) {
    val shown = TitleEdits.apply(config, c.poster()); val e = TitleEdits.of(config, c.item.title)
    val rating = e?.optString("rating").orEmpty().ifBlank { c.item.rating.ifBlank { i?.rating.orEmpty() } }.takeIf { (it.toDoubleOrNull() ?: 0.0) > 0 }.orEmpty()
    val story = shown.overview.ifBlank { i?.story.orEmpty() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 120.dp)) {
        Box(Modifier.fillMaxWidth().height(300.dp)) {
            AsyncImage(shown.backdrop.ifBlank { shown.poster }, null, Modifier.fillMaxWidth().height(250.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent(); drawRect(Brush.verticalGradient(.45f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            }, contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .55f), Color.Transparent))))
            Row(Modifier.align(Alignment.BottomStart).padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
                AsyncImage(shown.poster, null, Modifier.size(104.dp, 154.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF1A1A1E)).glassRim(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.padding(bottom = 4.dp)) {
                    Text(e?.optString("title").orEmpty().ifBlank { c.name }, color = Color.White, fontSize = 21.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Small(kindText(c, i), Color.White.copy(alpha = .8f), Modifier.padding(vertical = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (rating.isNotBlank()) Tag("★ $rating", Color(0xFFF5C451))
                        if (c.extra) Tag("New Dub", Violet)
                        i?.servers?.flatMap { it.qualities }?.maxByOrNull { com.example.data.remote.QualityPlan.valueOf(it) }?.let { Tag(it) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp), Arrangement.SpaceEvenly) {
            listOf(Triple(Icons.Rounded.PlayArrow, "Test play", AdminColors.Green to onTest), Triple(Icons.Rounded.Edit, "Edit", Color.White to { WaitNav.at = WaitNav.At.EDIT }),
                Triple(Icons.Rounded.Schedule, "Set time", Blue to { WaitNav.at = WaitNav.At.APPROVE }), Triple(Icons.Rounded.Delete, "Leave out", Color(0xFFFF5A66) to onLeave)
            ).forEach { (icon, t, x) -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Round(icon, t, "one_$t", 54.dp, tint = x.first) { if (!busy) x.second() }; Text(t, color = AdminColors.Text, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) } }
        }
        if (story.isNotBlank()) { Panel { Text(story, color = AdminColors.Text.copy(alpha = .85f), fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = 6, overflow = TextOverflow.Ellipsis) }; Spacer(Modifier.height(10.dp)) }
        Label("WHAT EACH SERVER HAS")
        Panel(14.dp) {
            if (i == null) Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), AdminColors.RedBright, 2.dp); Spacer(Modifier.width(12.dp)); Text("Asking every server", color = AdminColors.Muted, fontSize = 13.sp) }
            val rows = i?.servers ?: c.servers.map { n -> ServerInfo(n, c.copies.filter { it.server == n }.map { it.language }, emptyList(), plays = false, saves = false) }
            rows.forEachIndexed { x, s ->
                if (x > 0 || i == null) Line()
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Plate(Icons.Rounded.Dns, Color(0xFF34D399)); Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(TitleVersions.displayName(s.server), color = AdminColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Small(s.qualities.joinToString(" · ").ifBlank { if (i == null) "Quality comes in a moment" else "Quality unknown" })
                        }
                        if (i != null) Text(if (s.plays) "Plays" else if (s.saves) "Download" else "No video", color = if (s.plays) AdminColors.Green else if (s.saves) Blue else Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    FlowRow(Modifier.padding(start = 47.dp, top = 8.dp), Arrangement.spacedBy(7.dp), Arrangement.spacedBy(7.dp)) {
                        s.languages.ifEmpty { listOf("Unknown") }.forEach { l ->
                            val key = "${c.key}|${s.server}|${l.lowercase()}"; val out = key in rules.no
                            Row(Modifier.clip(CircleShape).background(if (out) Color(0x33FF5A66) else Color.White.copy(alpha = .09f)).clickable { if (!busy && l != "Unknown") onCopy(key, "${TitleVersions.displayName(s.server)} $l", !out) }.testTag("copy_${s.server}_$l").padding(start = 11.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(l, color = if (out) Color(0xFFFF8A92) else AdminColors.Text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold); Spacer(Modifier.width(5.dp))
                                Icon(if (out) Icons.Rounded.Add else Icons.Rounded.Close, if (out) "Bring back" else "Leave out", tint = AdminColors.Muted, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
        Text("Tap a language to leave out only that one.", color = AdminColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 24.dp, top = 9.dp))
    }
    Bottom { PrimaryButton("Approve", Modifier.fillMaxWidth().testTag("one_go"), busy, Icons.Rounded.Check) { WaitNav.at = WaitNav.At.APPROVE } }
}

// ------------------------------------------------------------------ 3. edit

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxScope.EditPage(c: WaitCard, config: JSONObject?, i: TitleInfo?, repo: ConfigRepo, busy: Boolean, onSave: (JSONObject?) -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    val raw = remember(c.key) { c.poster() }; val old = remember(c.key) { TitleEdits.of(config, raw.title) }
    fun was(n: String, d: String = "") = old?.optString(n).orEmpty().ifBlank { d }
    val story0 = raw.overview.ifBlank { i?.story.orEmpty() }
    val rate0 = c.item.rating.ifBlank { i?.rating.orEmpty() }
    var title by remember(c.key) { mutableStateOf(was("title", raw.title)) }
    var caption by remember(c.key) { mutableStateOf(was("caption")) }
    var story by remember(c.key) { mutableStateOf(was("overview", story0)) }
    var rating by remember(c.key) { mutableStateOf(was("rating", rate0)) }
    var year by remember(c.key) { mutableStateOf(was("year", c.year)) }
    var type by remember(c.key) { mutableStateOf(was("type", if (c.series) "Series" else "Movie")) }
    var langs by remember(c.key) { mutableStateOf(was("language").split(" + ").filter { it.isNotBlank() }.toSet()) }
    var poster by remember(c.key) { mutableStateOf(was("poster")) }
    var wide by remember(c.key) { mutableStateOf(was("backdrop")) }
    var up by remember { mutableStateOf("") }
    fun upload(uri: Uri?, w: Boolean) { if (uri == null) return; up = if (w) "wide" else "poster"; scope.launch {
        runCatching { repo.uploadPoster(TitleEdits.compress(context, uri, w)) }.onSuccess { if (w) wide = it else poster = it }.onFailure { Toast.makeText(context, it.message ?: "Upload failed", Toast.LENGTH_LONG).show() }
        up = ""
    } }
    val pickPoster = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { upload(it, false) }
    val pickWide = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { upload(it, true) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(top = 4.dp, bottom = 130.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
            AsyncImage(poster.ifBlank { raw.poster }, "Poster", Modifier.size(112.dp, 166.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFF1A1A1E)).glassRim(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                EditRow(Icons.Rounded.Image, Color(0xFFFF5A66), if (up == "poster") "Uploading…" else "Change poster") { if (up.isEmpty()) pickPoster.launch("image/*") }
                EditRow(Icons.Rounded.Panorama, Blue, if (up == "wide") "Uploading…" else "Wide picture") { if (up.isEmpty()) pickWide.launch("image/*") }
                EditRow(Icons.Rounded.RestartAlt, Amber, "Original again") { if (!busy) onSave(null) }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            AdminField("Name", title, { title = it.take(120) })
            AdminField("Short caption", caption, { caption = it.take(120) })
            AdminField("Story line", story, { story = it.take(1000) }, singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f)) { AdminField("Rating", rating, { rating = it.take(4) }) }
                Box(Modifier.weight(1f)) { AdminField("Year", year, { year = it.filter(Char::isDigit).take(4) }, number = true) }
            }
        }
        Label("TYPE")
        Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { (if (c.series) listOf("Series", "Anime", "Drama") else listOf("Movie")).forEach { t -> Chip(t, type == t) { type = t } } }
        Label("LANGUAGE")
        FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { listOf("Hindi", "English", "Bangla", "Tamil", "Telugu", "Korean", "Urdu", "Japanese").forEach { l -> Chip(l, l in langs) { langs = if (l in langs) langs - l else langs + l } } }
        Text(if (c.series) "Pick a language only when the server says it wrong." else "Pick a language only when the server says it wrong. A movie can't become a series: it wouldn't play.", color = AdminColors.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp))
    }
    Bottom {
        PrimaryButton("Save", Modifier.fillMaxWidth().testTag("edit_save"), busy, Icons.Rounded.Check) {
            if (up.isNotEmpty()) return@PrimaryButton
            val stars = com.example.data.remote.TitleEdits.cleanRating(rating)
            if (rating.isNotBlank() && stars.isEmpty() && rating != rate0) { Toast.makeText(context, "Rating must be a number up to 10. Example: 8.5", Toast.LENGTH_LONG).show(); return@PrimaryButton }
            // What this page doesn't show (a link, hidden) stays.
            val e = JSONObject((old ?: JSONObject()).toString()).put("name", raw.title).put("at", System.currentTimeMillis())
            fun put(n: String, v: String, d: String) { if (v.isNotBlank() && v.trim() != d) e.put(n, v.trim()) else e.remove(n) }
            put("title", title, raw.title); put("caption", caption, ""); put("overview", story, story0); put("poster", poster, ""); put("backdrop", wide, "")
            put("rating", stars, com.example.data.remote.TitleEdits.cleanRating(rate0)); put("year", year.takeIf { it.length == 4 }.orEmpty(), c.year)
            put("type", type, if (c.series) "Series" else "Movie"); put("language", langs.joinToString(" + "), "")
            onSave(if (e.length() > 2) e else null)
        }
    }
}

@Composable
private fun EditRow(icon: ImageVector, tint: Color, t: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().height(48.dp).glassBubble(CircleShape).clickable(onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp)); Text(t, color = AdminColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f))
    Icon(Icons.Rounded.ChevronRight, null, tint = AdminColors.Muted, modifier = Modifier.size(18.dp))
}

// ------------------------------------------------------------------ 4. approve

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WhenRow(at: Long, onPick: (Long) -> Unit) {
    val context = LocalContext.current
    val hour = remember { System.currentTimeMillis() + 3_600_000L }
    val eight = remember { Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 20); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); if (timeInMillis < System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis }
    FlowRow(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        Chip("Now", at == 0L) { onPick(0) }; Chip("In 1 hour", at == hour) { onPick(hour) }; Chip(clock(eight), at == eight) { onPick(eight) }
        Chip(if (at > 0 && at != hour && at != eight) clock(at) else "Other time", at > 0 && at != hour && at != eight) {
            val c = Calendar.getInstance()
            DatePickerDialog(context, { _, y, m, d -> TimePickerDialog(context, { _, h, min ->
                val t = Calendar.getInstance().apply { set(y, m, d, h, min, 0) }.timeInMillis
                if (t > System.currentTimeMillis()) onPick(t) else Toast.makeText(context, "That time is over", Toast.LENGTH_SHORT).show()
            }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), false).show() }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }
    }
}

@Composable
private fun BoxScope.ApprovePage(c: WaitCard, config: JSONObject?, busy: Boolean, canNotify: Boolean, onSend: (Promo, Long) -> Unit) {
    val shown = TitleEdits.apply(config, c.poster()); val e = TitleEdits.of(config, c.item.title)
    var at by remember { mutableLongStateOf(0L) }
    val on = remember { mutableStateMapOf("first" to !c.adult) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 4.dp, bottom = 130.dp)) {
        Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().aspectRatio(2.05f).clip(RoundedCornerShape(28.dp)).background(Color(0xFF1A1A1E)).glassRim(RoundedCornerShape(28.dp))) {
            AsyncImage(shown.backdrop.ifBlank { shown.poster }, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = .85f))))
            Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                Text(e?.optString("title").orEmpty().ifBlank { c.name }, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Small(e?.optString("caption").orEmpty().ifBlank { c.servers.joinToString(" · ") { TitleVersions.displayName(it) } }, Color.White.copy(alpha = .85f))
            }
        }
        Label("WHEN"); WhenRow(at) { at = it }
        Label("ALSO")
        if (c.adult) Panel { Text("18+ titles go only to the 18+ Zone. No notification, popup or place on Home.", color = AdminColors.Muted, fontSize = 13.sp, lineHeight = 18.sp) }
        else Panel(14.dp) {
            if (canNotify) { SwitchLine(Icons.Rounded.Notifications, Orange, "Notification", if (at > 0) "This phone sends it then" else "To everybody, with the poster", on["notify"] == true, "also_notify") { on["notify"] = it }; Line() }
            SwitchLine(Icons.Rounded.ViewCarousel, Color(0xFFFF5A66), "Top slider on Home", "Place 1", on["slider"] == true, "also_slider") { on["slider"] = it }; Line()
            SwitchLine(Icons.Rounded.PushPin, Color(0xFFF5C451), "Pin in Cinedor Picks", "For 3 days", on["pin"] == true, "also_pin") { on["pin"] = it }; Line()
            SwitchLine(Icons.Rounded.WebAsset, Violet, "Popup", "When people open the app", on["popup"] == true, "also_popup") { on["popup"] = it }; Line()
            SwitchLine(Icons.Rounded.FiberNew, Color(0xFF34D399), "Recently Added", "First in the row", on["first"] == true, "also_first") { on["first"] = it }
        }
    }
    Bottom { PrimaryButton(if (at > 0) "Send ${clock(at)}" else "Send to the app", Modifier.fillMaxWidth().testTag("send"), busy, Icons.Rounded.RocketLaunch) {
        fun o(n: String) = !c.adult && on[n] == true
        onSend(Promo(canNotify && o("notify"), o("slider"), o("pin"), o("popup"), o("first")), at)
    } }
}

// ------------------------------------------------------------------ 5. many

@Composable
private fun BoxScope.ManyPage(waiting: List<WaitCard>, busy: Boolean, canNotify: Boolean, onApprove: (List<WaitCard>, Promo, Long) -> Unit, onLeave: (List<WaitCard>) -> Unit) {
    val picked = WaitNav.picked; val list = waiting.filter { it.key in picked }
    var time by remember { mutableStateOf(false) }; var at by remember { mutableLongStateOf(0L) }
    var pin by remember { mutableStateOf(false) }; var tell by remember { mutableStateOf(false) }
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 260.dp), horizontalArrangement = Arrangement.spacedBy(11.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        item(span = { GridItemSpan(3) }) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Chip("Select all", list.size == waiting.size && list.isNotEmpty()) { waiting.forEach { picked[it.key] = true } }; Chip("Clear") { picked.clear() } } }
        gridItems(waiting) { c ->
            val on = c.key in picked
            Column(Modifier.clickable { if (on) picked.remove(c.key) else picked[c.key] = true }.testTag("pick_${c.key}")) {
                Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(19.dp)).background(Color(0xFF1A1A1E)).border(if (on) 2.5.dp else 1.dp, if (on) Color.White else Color.White.copy(alpha = .14f), RoundedCornerShape(19.dp))) {
                    AsyncImage(c.item.posterUrl, c.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = if (on) 1f else .6f)
                    Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(7.dp).size(27.dp).clip(CircleShape).background(Color.Black.copy(alpha = .62f)))
                }
                Text(c.name, color = AdminColors.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(14.dp).fillMaxWidth().shadow(24.dp, RoundedCornerShape(30.dp)).solidGlass(RoundedCornerShape(30.dp)).clickable(enabled = false) {}.padding(vertical = 15.dp)) {
        if (time) { WhenRow(at) { at = it }; Spacer(Modifier.height(13.dp)) }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            @Composable fun act(icon: ImageVector, t: String, tint: Color, on: Boolean, f: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(50.dp).then(if (on) Modifier.whiteGlass(CircleShape) else Modifier.glassBubble(CircleShape)).clickable(onClick = f).testTag("many_$t").semantics { contentDescription = t }, Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(23.dp)) }
                Text(t, color = AdminColors.Text, fontSize = 11.5.sp, modifier = Modifier.padding(top = 5.dp))
            }
            act(Icons.Rounded.Schedule, "Set time", Blue, time) { time = !time; if (!time) at = 0 }
            act(Icons.Rounded.PushPin, "Pin", Color(0xFFE0A21B), pin) { pin = !pin }
            // One notification each: more than three at once is too much for people.
            if (canNotify) act(Icons.Rounded.Notifications, "Notify", Orange, tell) { tell = !tell }
            act(Icons.Rounded.Delete, "Leave out", Color(0xFFFF5A66), false) { if (list.isNotEmpty() && !busy) onLeave(list) }
        }
        if (tell && list.size > 3) Text("Only 3 at a time can send a notification.", color = Amber, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
        Spacer(Modifier.height(14.dp))
        PrimaryButton(if (list.isEmpty()) "Pick titles" else "Approve ${list.size}", Modifier.padding(horizontal = 15.dp).fillMaxWidth().testTag("many_ok"), busy, Icons.Rounded.DoneAll) {
            if (list.isNotEmpty()) onApprove(list, Promo(notify = tell && list.size <= 3, pin = pin), at)
        }
    }
}

private fun LazyGridScope.gridItems(l: List<WaitCard>, content: @Composable (WaitCard) -> Unit) = items(l.size, key = { l[it].key }) { content(l[it]) }

// ------------------------------------------------------------------ 6. auto and history

@Composable
private fun AutoPage(config: JSONObject, r: Waiting.Rules, answered: Set<Int>, history: List<WaitDone>, cards: List<WaitCard>, onEdit: ((JSONObject) -> Unit) -> Unit, desk: WaitAdmin, onUndo: (WaitDone) -> Unit) {
    val apis = (0 until (config.optJSONArray("apiServers")?.length() ?: 0)).mapNotNull { config.optJSONArray("apiServers")?.optJSONObject(it) }.filter { it.optBoolean("on") }
    val servers = (1..7).filter { QualityPlans.serverOn(config, it) }.sortedBy { TitleVersions.displayName(it) } + apis.map { it.optInt("n") }
    // What went in without anybody, from the titles read just now.
    val said = history.flatMap { it.copies }.toSet()
    val auto = cards.filter { c -> !c.waits && !c.out && c.copies.none { it.key in said } && c.copies.all { it.state.why in setOf(Waiting.Why.AUTO, Waiting.Why.FREE, Waiting.Why.FORGOTTEN) } }
        .map { c -> WaitDone(c.name, c.item.posterUrl, "auto", "Auto", c.copies.maxOf { it.state.at.takeIf { t -> t > 0 } ?: it.came }, emptyList(), c.copies.map { it.key }) }
    val log = (history + auto).sortedByDescending { it.at }.take(60)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 130.dp)) {
        item {
            Label("GO TO THE APP AFTER")
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { listOf(5 to "5 min", 10 to "10 min", 30 to "30 min", 60 to "1 hour").forEach { (m, t) -> Chip(t, r.minutes == m) { onEdit { desk.set(it, "minutes", m) } } } }
            Label("EVERY SERVER")
            Panel(14.dp) {
                if (!r.auto) Text("Auto is off, so every server waits for you.", color = Amber, fontSize = 12.5.sp, modifier = Modifier.padding(bottom = 8.dp))
                servers.forEach { n ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Plate(Icons.Rounded.Dns, Color(0xFF34D399)); Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(TitleVersions.displayName(n), color = AdminColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            val news = n < ApiServers.FIRST || apis.firstOrNull { it.optInt("n") == n }?.optString("news").orEmpty().isNotBlank()
                            if (!news) Small("No new list link") else if (answered.isNotEmpty() && n !in answered) Small("Didn't answer", Amber)
                        }
                        AutoOrHand(r.servers[n.toString()] != false, "srv_$n") { v -> onEdit { desk.setServer(it, n.toString(), v) } }
                    }
                    Line()
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Plate(Icons.Rounded.Lock, Color(0xFFFF5A66)); Spacer(Modifier.width(11.dp))
                    Text("18+ Zone", color = AdminColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    AutoOrHand(r.servers[Waiting.ADULT] == true, "srv_18") { v -> onEdit { desk.setServer(it, Waiting.ADULT, v) } }
                }
            }
            Spacer(Modifier.height(12.dp))
            Panel(14.dp) {
                SwitchLine(Icons.Rounded.Update, Blue, "Forgotten? Send after 24 h", "So the app never stays empty", r.day, "wait_day") { v -> onEdit { desk.set(it, "day", v) } }; Line()
                SwitchLine(Icons.Rounded.PlayCircle, AdminColors.Green, "Hold when no video", "Checked while Waiting is open", config.optJSONObject("waiting")?.optBoolean("noVideo", true) != false, "wait_novideo") { v -> onEdit { desk.set(it, "noVideo", v) } }; Line()
                SwitchLine(Icons.Rounded.HourglassTop, AdminColors.RedBright, "Waiting", "Off: new titles go straight in", true, "wait_off") { onEdit { desk.set(it, "on", false) }; WaitNav.home() }
            }
            Label("HISTORY")
            if (log.isEmpty()) Panel { Text("Nothing yet", color = AdminColors.Muted, fontSize = 13.sp) }
        }
        items(log.size) { x ->
            val d = log[x]
            Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth().solidGlass(RoundedCornerShape(20.dp)).padding(9.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(d.poster, null, Modifier.size(42.dp, 60.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF1A1A1E)), contentScale = ContentScale.Crop)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(d.title, color = AdminColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        val (icon, tint) = when (d.what) { "no" -> Icons.Rounded.Cancel to Color(0xFFFF5A66); "auto" -> Icons.Rounded.Bolt to Blue; "time" -> Icons.Rounded.Schedule to Blue; else -> Icons.Rounded.CheckCircle to AdminColors.Green }
                        Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(5.dp))
                        Small((if (d.what == "no") "Left out · " else "") + d.who + " · " + ago(d.at).let { if (it == "now") it else "$it ago" })
                    }
                }
                Chip(if (d.what == "no") "Bring back" else "Undo") { onUndo(d) }
            }
        }
    }
}
