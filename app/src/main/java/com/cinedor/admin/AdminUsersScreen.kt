package com.cinedor.admin

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.UserControls
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Which page of Users is open; the header of the app shows its title and a Back button. */
object UsersNav {
    enum class At { ALL, ONE, CONTROLS, PREMIUM, SPECIAL, MANY, PHONES }
    var at by mutableStateOf(At.ALL)
    var user by mutableStateOf<AppUser?>(null)
    val picked = mutableStateMapOf<String, AppUser>()
    /** One more each time the Phones page is reloaded by hand, and the one already counted. */
    var phonesAgain by mutableStateOf(0)
    var phonesRead = 0
    val title: String get() = when (at) {
        At.ALL -> "Users"; At.ONE -> user?.name.orEmpty().ifBlank { "User" }; At.CONTROLS -> "Controls"; At.PREMIUM -> "Premium"
        At.SPECIAL -> "Special"; At.MANY -> "Many users"; At.PHONES -> "Phones"
    }
    val over: String get() = when (at) {
        At.CONTROLS, At.PREMIUM, At.SPECIAL -> (user?.name.orEmpty() + " · " + user?.cd.orEmpty()).uppercase(); else -> "USERS"
    }
    fun back() { at = if (at == At.CONTROLS || at == At.PREMIUM || at == At.SPECIAL) At.ONE else At.ALL }
}

private val Gold = Color(0xFFF5C451)
private val badgeLook = mapOf(
    "vip" to (Icons.Rounded.WorkspacePremium to listOf(Color(0xFFFFF0B8), Color(0xFFE0A52A))), "verified" to (Icons.Rounded.Verified to listOf(Color(0xFF6EA6FF), Color(0xFF1F5BE0))),
    "early" to (Icons.Rounded.LocalFireDepartment to listOf(Color(0xFFFF7A80), Color(0xFFB80A14))), "supporter" to (Icons.Rounded.Favorite to listOf(Color(0xFFE88BD0), Color(0xFF9C1C7C)))
)

fun ago(t: Long, now: Long = System.currentTimeMillis()): String = when (val m = (now - t) / 60_000L) {
    in Long.MIN_VALUE..0 -> if (t <= 0) "–" else "now"; in 1..59 -> "$m min"; in 60..1439 -> "${m / 60} h"; in 1440..43_199 -> "${m / 1440} d"
    else -> if (t <= 0) "–" else day(t)
}
private fun day(t: Long): String = if (t <= 0) "–" else SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(t))

@Composable
private fun Avatar(u: AppUser, size: Dp) {
    val c = listOf(0xFF6A5AF0, 0xFFE8571E, 0xFF16A067, 0xFF2B7BEA, 0xFFC93585, 0xFF0C8FB4)[Math.floorMod(u.uid.hashCode(), 6)]
    Box(Modifier.size(size).clip(CircleShape).background(Brush.verticalGradient(listOf(Color(c), Color(c).copy(red = Color(c).red * .6f, green = Color(c).green * .6f, blue = Color(c).blue * .6f)))), Alignment.Center) {
        if (u.account) Text(u.name.trim().take(1).uppercase().ifBlank { "?" }, color = Color.White, fontSize = (size.value * .42f).sp, fontWeight = FontWeight.SemiBold)
        else Icon(Icons.Rounded.Smartphone, null, tint = Color.White, modifier = Modifier.size(size * .5f))
        if (u.photo.isNotBlank()) coil.compose.AsyncImage(u.photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun Badge(id: String) {
    val (icon, c) = badgeLook[id] ?: return
    val fg = if (id == "vip") Color(0xFF3D2500) else Color.White
    Row(Modifier.clip(CircleShape).background(Brush.verticalGradient(c)).padding(start = 5.dp, end = 9.dp, top = 3.dp, bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(3.dp))
        Text(UserAdmin.BADGES.first { it.first == id }.second, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable private fun Label(t: String) = Text(t, color = AdminColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, modifier = Modifier.padding(start = 22.dp, top = 18.dp, bottom = 8.dp))
@Composable private fun Sub(t: String, color: Color = AdminColors.Muted) = Text(t, color = color, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
@Composable private fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = .07f)))
@Composable private fun Card(padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) = GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), padding, content = content)
@Composable private fun Wait(h: Dp = 120.dp) = Box(Modifier.fillMaxWidth().height(h), Alignment.Center) { CircularProgressIndicator(color = AdminColors.RedBright, strokeWidth = 2.dp) }

@Composable
private fun Info(icon: ImageVector, a: String, b: String, tint: Color = AdminColors.Muted, onClick: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically
) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
    Text(a, color = AdminColors.Muted, fontSize = 13.5.sp); Spacer(Modifier.width(10.dp))
    Text(b, color = AdminColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
}

@Composable
private fun UserRow(u: AppUser, plan: String, picking: Boolean, picked: Boolean, onHold: () -> Unit, onClick: () -> Unit) {
    @OptIn(ExperimentalFoundationApi::class)
    Row(Modifier.fillMaxWidth().combinedClickable(onLongClick = onHold, onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp).testTag("user_${u.uid}"), verticalAlignment = Alignment.CenterVertically) {
        if (picking) Box(Modifier.size(44.dp), Alignment.Center) { Icon(if (picked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, tint = if (picked) Color.White else AdminColors.Muted, modifier = Modifier.size(28.dp)) }
        else Avatar(u, 44.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(u.name.ifBlank { "User" }, color = AdminColors.Text, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Sub(listOf(u.cd, plan).filter { it.isNotBlank() }.joinToString(" · "))
        }
        if (u.isBlocked()) Text("Blocked", color = AdminColors.RedBright, fontSize = 12.sp, fontWeight = FontWeight.Bold) else Sub(ago(u.seenAt))
    }
}

/** All / On / Off. A switch that can only be taken away has no On. */
@Composable
private fun Three(state: Int, offOnly: Boolean, tag: String, onPick: (Int) -> Unit) = Row(Modifier.clip(CircleShape).background(Color(0xFF0B0A0C)).border(1.dp, Color.White.copy(alpha = .1f), CircleShape).padding(3.dp)) {
    listOf("All", "On", "Off").forEachIndexed { i, t ->
        if (i == 1 && offOnly) return@forEachIndexed
        val on = state == i
        Text(t, color = if (!on) AdminColors.Muted else if (i == 0) Color.Black else Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(CircleShape).background(if (!on) SolidBrush else Brush.verticalGradient(when (i) { 0 -> listOf(Color.White, Color(0xFFD3D1D7)); 1 -> listOf(Color(0xFF3DDC84), Color(0xFF12934C)); else -> listOf(Color(0xFFFF4A50), Color(0xFFC80D16)) }))
                .clickable { onPick(i) }.padding(horizontal = 11.dp, vertical = 8.dp).testTag("${tag}_$t"))
    }
}
private val SolidBrush = androidx.compose.ui.graphics.SolidColor(Color.Transparent)

private fun iconOf(id: String): Pair<ImageVector, Color> = when (id) {
    "ads" -> Icons.Rounded.Campaign to Color(0xFFFF5A66); "sponsored" -> Icons.Rounded.ViewCarousel to Color(0xFFFB923C); "posterLink" -> Icons.Rounded.Link to Color(0xFF60A5FA)
    "voiceIntro" -> Icons.Rounded.RecordVoiceOver to Gold; "popups" -> Icons.Rounded.Widgets to Color(0xFFA78BFA); "premiumPopup" -> Icons.Rounded.WorkspacePremium to Gold
    "sharePopup" -> Icons.Rounded.Share to Color(0xFF34D399); "communityPopup" -> Icons.Rounded.Groups to Color(0xFF38BDF8); "newsPopup" -> Icons.Rounded.Newspaper to Color(0xFFFB923C)
    "notifications" -> Icons.Rounded.Notifications to Color(0xFF38BDF8); "cast" -> Icons.Rounded.Cast to Color(0xFF38BDF8); "mini" -> Icons.Rounded.PictureInPictureAlt to Color(0xFFA78BFA)
    "onlineSubs" -> Icons.Rounded.ClosedCaption to Gold; "download" -> Icons.Rounded.Download to Color(0xFF34D399); "kids" -> Icons.Rounded.ChildCare to Color(0xFFF9A8D4)
    "s:tv" -> Icons.Rounded.LiveTv to Color(0xFFF87171); "s:shorts" -> Icons.Rounded.SmartDisplay to Color(0xFFFF5A66); "s:music" -> Icons.Rounded.MusicNote to Color(0xFFE879F9)
    "s:ai" -> Icons.Rounded.AutoAwesome to Color(0xFF818CF8); "s:adult" -> Icons.Rounded.Lock to Color(0xFFFF5A66); "s:explore" -> Icons.Rounded.Search to Color(0xFF38BDF8)
    "s:myList" -> Icons.Rounded.Bookmark to Color(0xFF34D399); "s:premium" -> Icons.Rounded.CreditCard to Gold; "s:feedback" -> Icons.Rounded.Forum to Color(0xFF60A5FA); "s:snow" -> Icons.Rounded.AcUnit to Color(0xFF7DD3FC)
    else -> if (id.startsWith("server")) Icons.Rounded.Dns to Color(0xFF34D399) else Icons.Rounded.ViewAgenda to Color(0xFF818CF8)
}

/** The switches of one user or of many. [changes] holds only what was touched. */
@Composable
private fun Switches(now: JSONObject, changes: MutableMap<String, Int>, nums: MutableMap<String, Int>, many: Boolean = false) {
    var tab by remember { mutableStateOf("Ads") }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) { UserControls.groups.map { it.name }.distinct().forEach { g -> Chip(g, tab == g) { tab = g } } }
    Spacer(Modifier.height(4.dp))
    UserControls.groups.filter { it.name == tab }.forEach { g ->
        Label(g.title)
        Card(14.dp) {
            if (g.title == "PLAYER") NumberRow(Icons.Rounded.HighQuality, "Best quality", listOf(0 to "By plan", 480 to "480p", 720 to "720p", 1080 to "1080p", 1440 to "2K", 4320 to "4K"), nums["quality"] ?: UserControls.num(now, "quality") ?: 0) { nums["quality"] = it }
            if (g.title == "DOWNLOAD") NumberRow(Icons.Rounded.FileDownload, "At the same time", listOf(0 to "By plan") + (1..5).map { it to "$it" }, nums["downloads"] ?: UserControls.num(now, "downloads") ?: 0) { nums["downloads"] = it }
            g.switches.forEachIndexed { i, sw ->
                if (i > 0) Line()
                val (icon, tint) = iconOf(sw.id)
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = .16f)), Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text(sw.label, color = AdminColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 17.sp)
                        val until = now.optJSONObject("on")?.optJSONObject(sw.id)?.optLong("u") ?: 0L
                        if (sw.id !in changes && until > System.currentTimeMillis()) Sub("Until ${day(until)}") else if (sw.note.isNotBlank()) Sub(sw.note)
                    }
                    Spacer(Modifier.width(6.dp))
                    // For many users nothing is chosen until it is touched.
                    Three(changes[sw.id] ?: if (many) -1 else UserAdmin.state(now, sw.id), sw.offOnly, sw.id) { changes[sw.id] = it }
                }
            }
        }
    }
}

@Composable
private fun NumberRow(icon: ImageVector, title: String, all: List<Pair<Int, String>>, now: Int, onPick: (Int) -> Unit) = Column(Modifier.padding(bottom = 10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = AdminColors.Text, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Text(title, color = AdminColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 9.dp), Arrangement.spacedBy(7.dp)) { all.forEach { (v, t) -> Chip(t, v == now) { onPick(v) } } }
}

private val TIMES = listOf(0 to "Always", 1 to "1 day", 7 to "7 days", 30 to "30 days")

@Composable
private fun HowLong(days: Int, onPick: (Int) -> Unit) {
    Label("HOW LONG")
    Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) { TIMES.forEach { (d, t) -> Chip(t, d == days) { onPick(d) } } }
    if (days > 0) Text("Back to normal by itself on ${day(System.currentTimeMillis() + days * DAY_MS)}", color = AdminColors.Muted, fontSize = 12.5.sp, modifier = Modifier.padding(start = 22.dp, top = 9.dp))
}

private fun JSONObject.take(changes: Map<String, Int>, nums: Map<String, Int>, days: Int) {
    UserAdmin.tidy(this)
    val until = if (days == 0) 0L else System.currentTimeMillis() + days * DAY_MS
    changes.forEach { (id, v) -> UserControls.set(this, id, when (v) { 1 -> true; 2 -> false; else -> null }, until) }
    nums.forEach { (id, v) -> UserControls.setNum(this, id, v.takeIf { it > 0 }, until) }
}
/** "Ads off, Shorts on" for the history. */
private fun saying(changes: Map<String, Int>, nums: Map<String, Int>): String {
    val parts = changes.map { (id, v) -> UserControls.all.first { it.id == id }.label + when (v) { 1 -> " on"; 2 -> " off"; else -> " as all" } } +
        nums.map { (id, v) -> if (id == "quality") "Quality " + (if (v == 0) "by plan" else "${v}p") else "Downloads " + (if (v == 0) "by plan" else "$v") }
    return parts.take(2).joinToString(", ") + if (parts.size > 2) " +${parts.size - 2}" else ""
}

@Composable
fun UsersScreen(admin: UserAdmin, cloud: CloudAdmin, store: AdminStore) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf<UserPage?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val nav = UsersNav
    androidx.activity.compose.BackHandler(enabled = nav.at != UsersNav.At.ALL) { nav.back() }
    fun say(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()
    /** Runs one change, says how it went and shows the new state. */
    fun run(done: String, after: () -> Unit = {}, job: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            runCatching { job() }.onSuccess { say(done); after(); tick++ }.onFailure { say(it.message ?: "Couldn't save") }
            busy = false
        }
    }
    var problem by remember { mutableStateOf("") }
    LaunchedEffect(nav.user?.uid, tick) {
        val u = nav.user ?: return@LaunchedEffect
        if (page?.user?.uid != u.uid) page = null
        problem = ""
        runCatching { admin.page(u) }.onSuccess { page = it; nav.user = it.user }.onFailure { problem = it.message ?: "Couldn't load this user" }
    }
    val p = page?.takeIf { it.user.uid == nav.user?.uid }
    when (nav.at) {
        UsersNav.At.ALL -> AllUsers(admin, store)
        UsersNav.At.PHONES -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 120.dp)) { UsersSection(cloud) }
        UsersNav.At.MANY -> ManyUsers(admin, busy, tick) { done, after, job -> run(done, after, job) }
        else -> key(nav.at) { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 120.dp)) {
            if (p == null) { if (problem.isBlank()) Wait() else Card { Text(problem, color = AdminColors.Text, fontSize = 14.sp); Spacer(Modifier.height(12.dp)); SecondaryButton("Try again", Modifier.fillMaxWidth()) { tick++ } } }
            else when (nav.at) {
                UsersNav.At.ONE -> OneUser(p, store.isAdmin, admin) { done, job -> run(done, {}, job) }
                UsersNav.At.CONTROLS -> {
                    val changes = remember(tick) { mutableStateMapOf<String, Int>() }; val nums = remember(tick) { mutableStateMapOf<String, Int>() }
                    var days by remember { mutableIntStateOf(0) }
                    Switches(p.controls, changes, nums)
                    HowLong(days) { days = it }
                    PrimaryButton("Save for ${p.user.name}", Modifier.padding(16.dp).fillMaxWidth().testTag("save"), busy, Icons.Rounded.Check) {
                        if (changes.isEmpty() && nums.isEmpty()) say("Nothing is changed") else run("Saved") { admin.controls(listOf(p.user.uid), saying(changes, nums) + " · ${p.user.name}", "tune") { it.take(changes, nums, days) } }
                    }
                    val set = p.controls.optJSONObject("on") != null || p.controls.optJSONObject("num") != null
                    if (set) SecondaryButton("Back to normal", Modifier.padding(horizontal = 16.dp).fillMaxWidth(), Icons.Rounded.RestartAlt) { run("Same as everybody now") { admin.controls(listOf(p.user.uid), "Back to normal · ${p.user.name}", "tune") { it.remove("on"); it.remove("num") } } }
                }
                UsersNav.At.PREMIUM -> PlanPage(p, busy, admin) { done, job -> run(done, {}, job) }
                else -> SpecialPage(p, busy, admin) { done, job -> run(done, {}, job) }
            }
        } }
    }
}

// ------------------------------------------------------------------ 1. everybody

@Composable
private fun AllUsers(admin: UserAdmin, store: AdminStore) {
    val context = LocalContext.current
    var stats by remember { mutableStateOf<UserStats?>(null) }
    var plans by remember { mutableStateOf<Map<String, UserPlan>?>(null) }
    var list by remember { mutableStateOf<List<AppUser>?>(null) }
    var error by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("New") }
    var query by remember { mutableStateOf("") }
    var again by remember { mutableIntStateOf(0) }
    var more by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val nav = UsersNav
    LaunchedEffect(again) {
        runCatching { stats = admin.stats(context) }.onFailure { error = it.message ?: "Couldn't load users" }
        plans = runCatching { admin.plans() }.getOrDefault(emptyMap())
    }
    LaunchedEffect(kind, query, again) {
        list = null; more = false
        if (query.isNotBlank()) kotlinx.coroutines.delay(500)
        runCatching {
            when {
                query.isNotBlank() -> admin.search(query)
                kind == "Premium" -> admin.byIds(admin.plans().keys.take(100).toList())
                kind == "Ending soon" -> admin.byIds(admin.plans().filter { it.value.left <= 3 }.entries.sortedBy { it.value.until }.map { it.key }.take(100))
                kind == "Blocked" -> admin.blocked()
                else -> admin.newest().also { more = it.size == 40 }
            }
        }.onSuccess { list = it; error = "" }.onFailure { list = emptyList(); error = it.message ?: "Couldn't load users" }
    }
    val picking = nav.picked.isNotEmpty()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 130.dp)) {
        item {
            Card {
                val st = stats
                if (st == null) { if (error.isBlank()) Wait(150.dp) else Text(error, color = AdminColors.Text, fontSize = 14.sp) } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("ALL ACCOUNTS", color = AdminColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                            Text("%,d".format(st.total), color = AdminColors.Text, fontSize = 38.sp, fontWeight = FontWeight.Black)
                        }
                        Column(horizontalAlignment = Alignment.End) { Text("+${st.today}", color = AdminColors.Green, fontSize = 20.sp, fontWeight = FontWeight.Black); Sub("today") }
                    }
                    val top = maxOf(1, st.perDay.max())
                    Row(Modifier.fillMaxWidth().height(62.dp).padding(top = 8.dp), Arrangement.spacedBy(5.dp), Alignment.Bottom) {
                        st.perDay.forEachIndexed { i, v -> Box(Modifier.weight(1f).fillMaxHeight(maxOf(.07f, v / top.toFloat())).clip(RoundedCornerShape(5.dp)).background(if (i == st.perDay.lastIndex) Brush.verticalGradient(listOf(Color(0xFFFF5A60), Color(0xFFC80D16))) else androidx.compose.ui.graphics.SolidColor(Color.White.copy(alpha = .18f)))) }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 13.dp)) {
                        listOf(st.week to "7 days", st.month to "30 days", st.usedToday to "used today", (plans?.size ?: 0) to "Premium").forEach { (v, t) ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text("%,d".format(v), color = AdminColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold); Sub(t) }
                        }
                    }
                    if (st.total > 0) Text("Gmail ${"%,d".format(st.google)} · Email ${"%,d".format(st.total - st.google)}", color = AdminColors.Muted, fontSize = 12.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 11.dp))
                }
            }
            Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag("users_search"), singleLine = true, shape = RoundedCornerShape(20.dp), colors = adminFieldColors(),
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = AdminColors.Muted) }, placeholder = { Text("CD number, code, name or Gmail", color = AdminColors.Muted, fontSize = 14.sp, maxLines = 1) },
                    trailingIcon = if (query.isBlank()) null else { { Icon(Icons.Rounded.Close, "Clear", tint = AdminColors.Muted, modifier = Modifier.clip(CircleShape).clickable { query = "" }.padding(8.dp)) } })
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), Arrangement.spacedBy(8.dp)) {
                listOf("New", "Premium", "Ending soon", "Blocked").forEach { k -> Chip(k, kind == k && query.isBlank()) { kind = k; query = "" } }
                if (store.isAdmin) Chip("Many users", icon = Icons.Rounded.GroupAdd) { nav.at = UsersNav.At.MANY }
                Chip("Phones", icon = Icons.Rounded.Smartphone) { nav.at = UsersNav.At.PHONES }
            }
            if (picking) Row(Modifier.padding(start = 22.dp, end = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${nav.picked.size} picked", color = AdminColors.Text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Chip("Clear") { nav.picked.clear() }; Spacer(Modifier.width(8.dp)); Chip("Go on", true) { nav.at = UsersNav.At.MANY }
            }
        }
        val l = list
        if (l == null) item { Wait() }
        else if (l.isEmpty()) item { Card { Text(error.ifBlank { if (query.isNotBlank()) "Nobody found" else if (kind == "New") "No accounts yet. They come with the new phone app." else "Nobody here" }, color = AdminColors.Muted, fontSize = 14.sp); if (error.isNotBlank()) { Spacer(Modifier.height(12.dp)); SecondaryButton("Try again", Modifier.fillMaxWidth()) { error = ""; again++ } } } }
        else items(l, key = { it.uid }) { u ->
            val pl = plans?.get(u.uid)
            UserRow(u, pl?.let { planName(it.plan) + if (kind == "Ending soon") ", ${it.left} days left" else "" } ?: "Free", picking, u.uid in nav.picked,
                onHold = { if (store.isAdmin) { if (u.uid in nav.picked) nav.picked.remove(u.uid) else nav.picked[u.uid] = u } }) {
                if (picking) { if (u.uid in nav.picked) nav.picked.remove(u.uid) else nav.picked[u.uid] = u } else { nav.user = u; nav.at = UsersNav.At.ONE }
            }
        }
        if (l != null && more && query.isBlank() && kind == "New") item {
            SecondaryButton("Show more", Modifier.padding(16.dp).fillMaxWidth()) {
                scope.launch { runCatching { admin.newest(l.last()) }.onSuccess { n -> list = (l + n).distinctBy { it.uid }; more = n.size == 40 }.onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() } }
            }
        }
    }
}

// ------------------------------------------------------------------ 2. one user

@Composable
private fun RowScope.Round(icon: ImageVector, t: String, tint: Color, onClick: () -> Unit) = Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.size(56.dp).glassBubble(CircleShape), Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp)) }
    Text(t, color = AdminColors.Text, fontSize = 12.5.sp, modifier = Modifier.padding(top = 7.dp))
}

@Composable
private fun OneUser(p: UserPage, isAdmin: Boolean, admin: UserAdmin, run: (String, suspend () -> Unit) -> Unit) {
    val context = LocalContext.current
    val u = p.user
    @Suppress("DEPRECATION") val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    var ask by remember { mutableStateOf("") }
    var out by remember { mutableStateOf<UserPhone?>(null) }
    Card {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.border(3.dp, Brush.linearGradient(if (p.plan?.active == true) listOf(Color(0xFFFFE9A6), Color(0xFFC98A12)) else listOf(Color(0xFF5A5760), Color(0xFF2C2A30))), CircleShape).padding(5.dp)) { Avatar(u, 76.dp) }
            Row(Modifier.padding(top = 9.dp).clip(CircleShape).clickable(enabled = u.number.isNotBlank()) { clip.setText(AnnotatedString(u.cd)); Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show() }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(u.cd.ifBlank { u.name }, color = AdminColors.Text, fontSize = 21.sp, fontWeight = FontWeight.Black)
                if (u.number.isNotBlank()) Icon(Icons.Rounded.ContentCopy, "Copy", tint = AdminColors.Muted, modifier = Modifier.padding(start = 8.dp).size(16.dp))
            }
            if (u.account) Sub(u.email + " · " + if (u.provider == "google") "Gmail" else "Email")
            val badges = UserAdmin.badges(p.controls)
            if (badges.isNotEmpty()) Row(Modifier.padding(top = 9.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { badges.forEach { Badge(it) } }
            if (u.isBlocked()) Text(if (u.blockedUntil == 0L) "Blocked" else "Blocked until ${day(u.blockedUntil)}", color = AdminColors.RedBright, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(top = 9.dp))
        }
    }
    if (isAdmin) Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth()) {
        Round(Icons.Rounded.Tune, "Controls", Color.White) { UsersNav.at = UsersNav.At.CONTROLS }
        Round(Icons.Rounded.WorkspacePremium, "Premium", Gold) { UsersNav.at = UsersNav.At.PREMIUM }
        Round(Icons.Rounded.Redeem, "Special", Color(0xFFFF5A66)) { UsersNav.at = UsersNav.At.SPECIAL }
        Round(Icons.AutoMirrored.Rounded.Chat, "Message", Color(0xFF38BDF8)) { ask = "message" }
    } else Spacer(Modifier.height(12.dp))
    Card(14.dp) {
        Info(Icons.Rounded.WorkspacePremium, "Plan", p.plan?.takeIf { it.active }?.let { planName(it.plan) + if (it.plan == "lifetime") "" else ", ${it.left} days left" } ?: "Free"); Line()
        if (u.account) { Info(Icons.Rounded.Event, "Joined", day(u.createdAt)); Line() }
        Info(Icons.Rounded.Schedule, "Last here", ago(u.seenAt)); Line()
        Info(Icons.Rounded.Public, "Country", p.country.ifBlank { "–" }); Line()
        Info(Icons.Rounded.SystemUpdate, "App", listOf(p.app, if (p.android.isBlank()) "" else "Android ${p.android}").filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "–" }); Line()
        Info(Icons.Rounded.GroupAdd, "Invited", if (p.invited == 1) "1 friend" else "${p.invited} friends")
    }
    if (u.account) {
        Label("PHONES · ${u.phones.size}")
        Card(14.dp) {
            if (u.phones.isEmpty()) Sub("Signed in on no phone")
            u.phones.forEachIndexed { i, ph ->
                if (i > 0) Line()
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Smartphone, null, tint = AdminColors.Muted, modifier = Modifier.size(21.dp)); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { Text(ph.name, color = AdminColors.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Sub(ago(ph.seenAt)) }
                    if (isAdmin) Chip("Sign out") { out = ph; ask = "signout" }
                }
            }
        }
    }
    if (!isAdmin) return
    Spacer(Modifier.height(11.dp))
    Card(14.dp) { Info(Icons.Rounded.StickyNote2, p.note.ifBlank { "My note" }.take(60), if (p.note.isBlank()) "Write" else "Edit", Gold) { ask = "note" } }
    if (u.account) {
        Label("ACCOUNT")
        Card(14.dp) {
            Info(Icons.Rounded.Edit, "Change the name", "") { ask = "name" }; Line()
            if (u.photo.isNotBlank()) { Info(Icons.Rounded.HideImage, "Remove the photo", "") { run("Photo removed") { admin.removePhoto(u) } }; Line() }
            if (u.phones.size > 1) { Info(Icons.AutoMirrored.Rounded.Logout, "Sign out all phones", "") { out = null; ask = "signout" }; Line() }
            if (u.isBlocked()) Info(Icons.Rounded.LockOpen, "Unblock", "", AdminColors.Green) { run("Unblocked") { admin.unblock(u) } }
            else Info(Icons.Rounded.Block, "Block", "", AdminColors.RedBright) { ask = "block" }
        }
    }
    fun close() { ask = "" }
    when (ask) {
        "message" -> Ask("Message to ${u.name}", "Send", listOf("Title" to "", "Message" to ""), ::close, "Comes once, the next time the app loads this user's settings.") { v ->
            if (v[0].isNotBlank()) { close(); run("Sent") { admin.controls(listOf(u.uid), "Message · ${u.name}", "chat") { it.put("msg", messageOf(v[0], v[1])) } } }
        }
        "note" -> Ask("My note", "Save", listOf("Only you see it" to p.note), ::close) { v -> close(); run("Saved") { admin.note(u, v[0]) } }
        "name" -> Ask("Change the name", "Save", listOf("Name" to u.name), ::close) { v -> if (v[0].isNotBlank()) { close(); run("Name changed") { admin.rename(u, v[0]) } } }
        "signout" -> Ask(if (out == null) "Sign out all phones?" else "Sign out ${out!!.name}?", "Sign out", emptyList(), ::close, "It happens the next time the phone saves the account.") { val ph = out; close(); run("Signed out") { admin.signOut(u, ph) } }
        "block" -> {
            var days by remember { mutableIntStateOf(7) }
            Ask("Block ${u.name}?", "Block", listOf("Why (the user sees it)" to ""), ::close, top = { Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(7.dp)) { listOf(1 to "1 day", 7 to "7 days", 30 to "30 days", 0 to "For good").forEach { (d, t) -> Chip(t, d == days) { days = d } } } }) { v ->
                close(); run("Blocked") { admin.block(u, days.takeIf { it > 0 }, v[0]) }
            }
        }
    }
}

private fun messageOf(title: String, text: String) = JSONObject().put("id", System.currentTimeMillis().toString(36)).put("title", title.trim().take(60)).put("text", text.trim().take(400))

@Composable
private fun Ask(title: String, yes: String, fields: List<Pair<String, String>>, onClose: () -> Unit, text: String = "", top: (@Composable () -> Unit)? = null, onYes: (List<String>) -> Unit) {
    val v = remember { mutableStateListOf(*fields.map { it.second }.toTypedArray()) }
    AlertDialog(onDismissRequest = onClose, containerColor = Color(0xFF17171B), title = { Text(title, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 20.sp) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { top?.invoke(); fields.forEachIndexed { i, f -> AdminField(f.first, v[i], { v[i] = it }, singleLine = f.first != "Message") }; if (text.isNotBlank()) Text(text, color = AdminColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp)) } },
        confirmButton = { TextButton(onClick = { onYes(v.toList()) }) { Text(yes, color = AdminColors.RedBright, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel", color = AdminColors.Text) } })
}

// ------------------------------------------------------------------ 4. the plan

@Composable
private fun PlanPage(p: UserPage, busy: Boolean, admin: UserAdmin, run: (String, suspend () -> Unit) -> Unit) {
    val now = p.plan?.takeIf { it.active }
    var plan by remember(p) { mutableStateOf(now?.plan ?: "free") }
    var left by remember(p) { mutableIntStateOf(if (now?.plan == "lifetime") 30 else now?.left ?: 30) }
    var stop by remember { mutableStateOf(false) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.user, 46.dp); Spacer(Modifier.width(12.dp))
            Column { Text(now?.let { planName(it.plan) } ?: "Free", color = if (now != null) Gold else AdminColors.Text, fontSize = 22.sp, fontWeight = FontWeight.Black); Sub(now?.let { if (it.plan == "lifetime") "Never ends" else "Ends ${day(it.until)}" } ?: "No plan now") }
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 13.dp), Arrangement.spacedBy(8.dp)) { PLANS.forEach { (w, t) -> Chip(t, plan == w) { if (plan == "free" || now?.plan != w) left = if (now?.plan == w) now.left else 30; plan = w } } }
    if (plan != "free" && plan != "lifetime") Card {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Sub("Days left")
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).glassBubble(CircleShape).clickable { left = maxOf(1, left - 1) }, Alignment.Center) { Icon(Icons.Rounded.Remove, "Less", tint = AdminColors.Text) }
                Text("$left", color = AdminColors.Text, fontSize = 44.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, modifier = Modifier.width(130.dp).testTag("days"))
                Box(Modifier.size(48.dp).glassBubble(CircleShape).clickable { left++ }, Alignment.Center) { Icon(Icons.Rounded.Add, "More", tint = AdminColors.Text) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(3, 7, 30).forEach { d -> Chip("+$d") { left += d } } }
        }
    }
    if (p.codes.isNotEmpty()) {
        Label("CODES USED")
        Card(14.dp) { p.codes.forEachIndexed { i, c -> if (i > 0) Line(); Info(Icons.Rounded.ConfirmationNumber, planName(c.plan) + " · " + c.code, c.createdAt.take(10)) } }
    }
    Row(Modifier.padding(16.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        if (now != null) SecondaryButton("Stop plan", Modifier.weight(1f)) { stop = true }
        PrimaryButton("Save", Modifier.weight(1f).testTag("save"), busy) {
            if (plan == "free") { if (now != null) stop = true }
            else if (plan == now?.plan && (plan == "lifetime" || left == now.left)) run("Nothing is changed") {}
            else run("Saved") { admin.apply("${planName(plan)}${if (plan == "lifetime") "" else ", $left days"} · ${p.user.name}", "plan", admin.planWrites(p.user.uid, p.plan, plan, left, p.user.account)) }
        }
    }
    if (stop && now != null) Ask("Stop ${planName(now.plan)}?", "Stop", emptyList(), { stop = false }, "${now.left.takeIf { now.plan != "lifetime" }?.let { "$it days are lost. " }.orEmpty()}You can undo it in Many users › History.") { stop = false; run("Stopped") { admin.apply("${planName(now.plan)} stopped · ${p.user.name}", "plan", admin.planWrites(p.user.uid, p.plan, now.plan, 0)) } }
}

// ------------------------------------------------------------------ 5. special things

@Composable
private fun SpecialPage(p: UserPage, busy: Boolean, admin: UserAdmin, run: (String, suspend () -> Unit) -> Unit) {
    var open by remember { mutableStateOf("gift") }
    val u = p.user
    val sp = UserAdmin.special(p.controls)
    fun save(what: String, done: String = "Saved", more: List<UserWrite> = emptyList(), edit: (JSONObject) -> Unit) = run(done) { admin.controls(listOf(u.uid), "$what · ${u.name}", "special", more, edit) }
    fun look(id: String) = UserAdmin.LOOKS.firstOrNull { it.first == id }?.second ?: "–"
    val price = sp.optJSONObject("price")?.takeIf { it.optLong("until") > System.currentTimeMillis() }
    class Tile(val id: String, val icon: ImageVector, val tint: Long, val name: String, val now: String)
    val badges = UserAdmin.badges(p.controls)
    val tiles = listOf(
        Tile("badge", Icons.Rounded.WorkspacePremium, 0xFFD99A1C, "Badge", when (badges.size) { 0 -> "–"; 1 -> UserAdmin.BADGES.first { it.first == badges[0] }.second; else -> "${badges.size}" }),
        Tile("gift", Icons.Rounded.Redeem, 0xFFE5141F, "Gift box", if (sp.has("gift")) "Sent" else "Send"), Tile("card", Icons.Rounded.Style, 0xFF7B52F0, "Own card", look(sp.optString("card"))),
        Tile("number", Icons.Rounded.Pin, 0xFF2B7BEA, "CD number", if (u.account) "Change" else "–"), Tile("welcome", Icons.Rounded.WavingHand, 0xFFFB7A2C, "Welcome", if (sp.has("welcome")) "On" else "Off"),
        Tile("films", Icons.Rounded.MovieFilter, 0xFF0EA57A, "Own films", (sp.optJSONArray("films")?.length() ?: 0).let { if (it == 0) "–" else "$it" }), Tile("price", Icons.Rounded.Sell, 0xFF5A9E1B, "Own price", price?.let { "৳${it.optInt("amount")}" } ?: "–"),
        Tile("tester", Icons.Rounded.Science, 0xFF6D78F5, "Tester", if (sp.optBoolean("tester")) "On" else "Off"), Tile("theme", Icons.Rounded.Palette, 0xFFB63AD6, "Theme", look(sp.optString("theme"))),
        Tile("requests", Icons.AutoMirrored.Rounded.PlaylistAddCheck, 0xFF0C9FC4, "Requests", "Soon"), Tile("birthday", Icons.Rounded.Cake, 0xFFE34D97, "Birthday", "Soon"), Tile("streak", Icons.Rounded.LocalFireDepartment, 0xFFF0580C, "Streak", "Soon")
    )
    tiles.chunked(3).forEach { row ->
        Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            row.forEach { t ->
                val soon = t.now == "Soon"
                Column(Modifier.weight(1f).solidGlass(RoundedCornerShape(22.dp)).then(if (open == t.id) Modifier.border(1.5.dp, Color.White, RoundedCornerShape(22.dp)) else Modifier).clickable(enabled = !soon) { open = t.id }.padding(vertical = 12.dp).testTag("tile_${t.id}"), horizontalAlignment = Alignment.CenterHorizontally) {
                    val c = Color(t.tint).copy(alpha = if (soon) .4f else 1f)
                    Box(Modifier.size(46.dp).clip(CircleShape).background(c).background(Brush.radialGradient(listOf(Color.White.copy(alpha = .5f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(45f, 30f), radius = 75f)), Alignment.Center) { Icon(t.icon, null, tint = Color.White, modifier = Modifier.size(23.dp)) }
                    Text(t.name, color = if (soon) AdminColors.Muted else AdminColors.Text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 7.dp))
                    Text(t.now, color = if (t.now == "On") AdminColors.Green else AdminColors.Muted, fontSize = 11.sp)
                }
            }
        }
    }
    val tile = tiles.first { it.id == open }
    Label(tile.name.uppercase())
    Card { key(open, p) { when (open) {
        "badge" -> {
            val on = remember { mutableStateListOf(*badges.toTypedArray()) }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { UserAdmin.BADGES.forEach { (id, t) -> Chip(t, id in on, badgeLook[id]?.first) { if (id in on) on.remove(id) else on.add(id) } } }
            SaveIt(busy) { save("Badge: " + on.joinToString { b -> UserAdmin.BADGES.first { it.first == b }.second }.ifBlank { "none" }) { UserAdmin.setSpecial(it, "badges", JSONArray(on.toList())) } }
        }
        "gift" -> {
            var kind by remember { mutableStateOf("days") }; var days by remember { mutableIntStateOf(7) }; var badge by remember { mutableStateOf("vip") }; var card by remember { mutableStateOf("gold") }; var text by remember { mutableStateOf("Thank you for being with Cinedor") }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { listOf("days" to "Premium days", "badge" to "Badge", "card" to "Card").forEach { (k, t) -> Chip(t, k == kind) { kind = k } } }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { when (kind) {
                "days" -> listOf(1, 3, 7, 30).forEach { d -> Chip(if (d == 1) "1 day" else "$d days", d == days) { days = d } }
                "badge" -> UserAdmin.BADGES.forEach { (id, t) -> Chip(t, id == badge) { badge = id } }
                else -> UserAdmin.LOOKS.forEach { (id, t) -> Chip(t, id == card) { card = id } }
            } }
            AdminField("Message", text, { text = it.take(120) })
            val lifetime = p.plan?.active == true && p.plan.plan == "lifetime"
            if (kind == "days") Text(if (lifetime) "This user has Lifetime: more days change nothing." else p.plan?.takeIf { it.active }?.let { "Adds the days to ${planName(it.plan)}." } ?: "Gives Pro for these days.", color = AdminColors.Muted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 9.dp))
            Spacer(Modifier.height(14.dp))
            PrimaryButton("Send to ${u.name}", Modifier.fillMaxWidth(), busy, Icons.Rounded.Redeem) {
                if (kind == "days" && lifetime) return@PrimaryButton
                val g = JSONObject().put("id", System.currentTimeMillis().toString(36)).put("kind", kind).put("text", text.trim())
                    .put("what", when (kind) { "days" -> "$days days of ${planName(p.plan?.takeIf { it.active }?.plan ?: "pro")}"; "badge" -> UserAdmin.BADGES.first { it.first == badge }.second; else -> UserAdmin.LOOKS.first { it.first == card }.second + " card" })
                save("Gift: ${g.getString("what")}", "Sent", if (kind == "days") admin.addDays(u.uid, p.plan, days, u.account) else emptyList()) { j ->
                    UserAdmin.setSpecial(j, "gift", g)
                    if (kind == "badge") UserAdmin.setSpecial(j, "badges", JSONArray((UserAdmin.badges(j) + badge).distinct())) else if (kind == "card") UserAdmin.setSpecial(j, "card", card)
                }
            }
        }
        "card", "theme" -> {
            var pick by remember { mutableStateOf(sp.optString(open)) }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { (listOf("" to "By plan".takeIf { open == "card" }.orEmpty().ifBlank { "Normal" }) + UserAdmin.LOOKS).forEach { (id, t) -> Chip(t, id == pick) { pick = id } } }
            SaveIt(busy) { save("${tile.name}: ${look(pick).replace("–", "normal")}") { UserAdmin.setSpecial(it, open, pick) } }
        }
        "number" -> if (!u.account) Sub("Needs an account") else {
            var no by remember { mutableStateOf("") }
            Text("Now ${u.cd}", color = AdminColors.Muted, fontSize = 13.sp)
            OutlinedTextField(no, { no = it.filter { c -> c.isDigit() }.take(6) }, Modifier.fillMaxWidth().padding(top = 10.dp).testTag("number"), singleLine = true, shape = RoundedCornerShape(18.dp), colors = adminFieldColors(), prefix = { Text("CD ", color = AdminColors.Muted) },
                placeholder = { Text("777 777", color = AdminColors.Muted) }, keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            SaveIt(busy) { run("Number changed") { admin.number(u, no) } }
        }
        "welcome" -> {
            var t by remember { mutableStateOf(sp.optString("welcome")) }
            AdminField("Line under \"Welcome, ${u.name}\"", t, { t = it.take(80) })
            SaveIt(busy) { save(if (t.isBlank()) "Welcome off" else "Welcome") { UserAdmin.setSpecial(it, "welcome", t.trim()) } }
        }
        "price" -> {
            var plan by remember { mutableStateOf(price?.optString("plan") ?: "pro") }; var amount by remember { mutableStateOf(price?.optInt("amount")?.toString().orEmpty()) }; var hours by remember { mutableIntStateOf(24) }
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) { PLANS.filter { it.first != "free" }.forEach { (w, t) -> Chip(t, w == plan) { plan = w } } }
            AdminField("Price in taka (empty = none)", amount, { amount = it.filter { c -> c.isDigit() }.take(5) }, number = true)
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) { listOf(24 to "24 hours", 72 to "3 days", 168 to "7 days").forEach { (h, t) -> Chip(t, h == hours) { hours = h } } }
            SaveIt(busy) { val a = amount.toIntOrNull() ?: 0; save(if (a == 0) "Own price off" else "${planName(plan)} for ৳$a") { UserAdmin.setSpecial(it, "price", if (a == 0) null else JSONObject().put("plan", plan).put("amount", a).put("until", System.currentTimeMillis() + hours * 3_600_000L)) } }
        }
        "tester" -> ToggleRow("Gets new things first", "Before everybody else", sp.optBoolean("tester")) { on -> save(if (on) "Tester on" else "Tester off") { UserAdmin.setSpecial(it, "tester", if (on) true else null) } }
        "films" -> Films(sp.optJSONArray("films") ?: JSONArray(), busy) { list -> save("Own films: ${list.length()}") { UserAdmin.setSpecial(it, "films", list) } }
    } } }
}

@Composable private fun SaveIt(busy: Boolean, onClick: () -> Unit) { Spacer(Modifier.height(14.dp)); PrimaryButton("Save", Modifier.fillMaxWidth().testTag("save_special"), busy, onClick = onClick) }

@Composable
private fun Films(now: JSONArray, busy: Boolean, onSave: (JSONArray) -> Unit) {
    val list = remember { mutableStateListOf<JSONObject>().apply { for (i in 0 until now.length()) add(now.getJSONObject(i)) } }
    var q by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<PosterItem>>(emptyList()) }
    val settings = LocalSettings.current
    LaunchedEffect(q) { if (q.length < 2) found = emptyList() else { kotlinx.coroutines.delay(500); found = runCatching { inTurns(TitleSource.now.search(settings, q).values) }.getOrDefault(emptyList()).filter { it.inCinedor && it.poster.isNotBlank() }.distinctBy { AdminWatch.titleKey(it.title) }.take(30) } }
    if (list.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), Arrangement.spacedBy(9.dp)) { list.toList().forEach { f -> Box(Modifier.clickable { list.remove(f) }) {
        coil.compose.AsyncImage(f.optString("p"), f.optString("t"), Modifier.size(72.dp, 108.dp).clip(RoundedCornerShape(13.dp)).background(AdminColors.Field), contentScale = ContentScale.Crop)
        Icon(Icons.Rounded.Cancel, "Remove", tint = Color.White, modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp))
    } } }
    AdminField("Find a title (up to 10)", q, { q = it }, leading = Icons.Rounded.Search)
    if (found.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp), Arrangement.spacedBy(9.dp)) { found.forEach { f -> coil.compose.AsyncImage(f.poster, f.title, Modifier.size(72.dp, 108.dp).clip(RoundedCornerShape(13.dp)).background(AdminColors.Field).clickable {
        if (list.size < 10 && list.none { it.optString("l") == f.appLink() }) list.add(JSONObject().put("t", f.title).put("p", f.poster).put("l", f.appLink()))
    }, contentScale = ContentScale.Crop) } }
    SaveIt(busy) { onSave(JSONArray(list.toList())) }
}

// ------------------------------------------------------------------ 6. many users and the history

@Composable
private fun ManyUsers(admin: UserAdmin, busy: Boolean, tick: Int, run: (String, () -> Unit, suspend () -> Unit) -> Unit) {
    val context = LocalContext.current
    var stats by remember { mutableStateOf<UserStats?>(null) }
    var premium by remember { mutableStateOf<Int?>(null) }
    var log by remember { mutableStateOf<List<LogEntry>?>(null) }
    var crowd by remember { mutableStateOf(if (UsersNav.picked.isNotEmpty()) UserAdmin.Crowd.PICKED else UserAdmin.Crowd.PREMIUM) }
    val changes = remember(tick) { mutableStateMapOf<String, Int>() }; val nums = remember(tick) { mutableStateMapOf<String, Int>() }
    var days by remember(tick) { mutableIntStateOf(0) }; var give by remember(tick) { mutableIntStateOf(0) }
    var title by remember(tick) { mutableStateOf("") }; var text by remember(tick) { mutableStateOf("") }
    var part by remember { mutableStateOf("Switches") }
    var sure by remember { mutableStateOf<List<AppUser>?>(null) }
    var finding by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(tick) { log = runCatching { admin.history() }.getOrDefault(emptyList()) }
    LaunchedEffect(Unit) { premium = runCatching { admin.plans().size }.getOrNull(); stats = runCatching { admin.stats(context) }.getOrNull() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(bottom = 120.dp)) {
        listOf(
            listOf(Triple(UserAdmin.Crowd.FREE, "Free users", stats?.let { s -> premium?.let { maxOf(0, s.total - it) } }), Triple(UserAdmin.Crowd.PREMIUM, "Premium", premium)),
            listOf(Triple(UserAdmin.Crowd.NEW, "New this week", stats?.week), Triple(UserAdmin.Crowd.PICKED, "Picked by me", UsersNav.picked.size))
        ).forEach { row ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), Arrangement.spacedBy(10.dp)) { row.forEach { (c, t, n) ->
                val (icon, tint) = when (c) { UserAdmin.Crowd.FREE -> Icons.Rounded.Person to AdminColors.Muted; UserAdmin.Crowd.PREMIUM -> Icons.Rounded.WorkspacePremium to Gold; UserAdmin.Crowd.NEW -> Icons.Rounded.FiberNew to Color(0xFF34D399); else -> Icons.Rounded.Checklist to Color(0xFF60A5FA) }
                Column(Modifier.weight(1f).solidGlass(RoundedCornerShape(22.dp)).then(if (crowd == c) Modifier.border(2.dp, Color.White, RoundedCornerShape(22.dp)) else Modifier).clickable { crowd = c }.padding(14.dp).testTag("crowd_$c")) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)); Text(n?.let { "%,d".format(it) } ?: "–", color = AdminColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.End, modifier = Modifier.weight(1f)) }
                    Text(t, color = AdminColors.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 9.dp))
                }
            } }
        }
        if (crowd == UserAdmin.Crowd.PICKED && UsersNav.picked.isEmpty()) Text("Hold a user in the list to pick.", color = AdminColors.Muted, fontSize = 13.sp, modifier = Modifier.padding(start = 22.dp, top = 8.dp))
        Row(Modifier.padding(16.dp), Arrangement.spacedBy(8.dp)) { listOf("Switches", "Add days", "Message").forEach { t -> Chip(t, t == part) { part = t } } }
        when (part) {
            "Switches" -> { Switches(JSONObject(), changes, nums, many = true); HowLong(days) { days = it } }
            "Add days" -> Card { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(1, 3, 7, 30).forEach { d -> Chip("+$d", d == give) { give = if (give == d) 0 else d } } }; Text("Whoever has a plan gets more days of it, the others get Pro.", color = AdminColors.Muted, fontSize = 12.5.sp, modifier = Modifier.padding(top = 10.dp)) }
            else -> Card { AdminField("Title", title, { title = it }); AdminField("Message", text, { text = it }, singleLine = false) }
        }
        val any = when (part) { "Switches" -> changes.isNotEmpty() || nums.isNotEmpty(); "Add days" -> give > 0; else -> title.isNotBlank() }
        PrimaryButton("Go on", Modifier.padding(16.dp).fillMaxWidth().testTag("many_go"), busy || finding, Icons.Rounded.Check) {
            if (!any) Toast.makeText(context, "Choose what to change first", Toast.LENGTH_SHORT).show()
            else { finding = true; scope.launch {
                runCatching { admin.crowd(crowd, UsersNav.picked.values) }.onSuccess { if (it.isEmpty()) Toast.makeText(context, "Nobody is in this group", Toast.LENGTH_SHORT).show() else sure = it }.onFailure { Toast.makeText(context, it.message, Toast.LENGTH_LONG).show() }
                finding = false
            } }
        }
        Label("HISTORY")
        Card(14.dp) {
            val l = log
            if (l == null) Wait(70.dp) else if (l.isEmpty()) Sub("Nothing is changed yet")
            l.orEmpty().forEachIndexed { i, e ->
                if (i > 0) Line()
                Row(Modifier.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    val (icon, tint) = when (e.icon) { "plan" -> Icons.Rounded.WorkspacePremium to Gold; "block" -> Icons.Rounded.Block to Color(0xFFFB923C); "special" -> Icons.Rounded.Redeem to Color(0xFFFF5A66); "chat" -> Icons.AutoMirrored.Rounded.Chat to Color(0xFF38BDF8); "phone" -> Icons.Rounded.Smartphone to Color(0xFF34D399); "number" -> Icons.Rounded.Pin to Color(0xFF60A5FA); "person" -> Icons.Rounded.Person to Color(0xFFA78BFA); else -> Icons.Rounded.Tune to Color(0xFFA78BFA) }
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = .16f)), Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) { Text(e.text, color = if (e.undone) AdminColors.Muted else AdminColors.Text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 17.sp); Sub(ago(e.at).let { if (it == "now") it else "$it ago" }) }
                    if (e.undone) Sub("Undone") else Chip("Undo") { run("Undone", {}) { admin.undo(e, l.orEmpty()) } }
                }
            }
        }
    }
    sure?.let { who ->
        val what = when (part) { "Switches" -> saying(changes, nums) + if (days > 0) " for $days days" else ""; "Add days" -> "+$give days"; else -> "Message: $title" }
        Ask("Do this for ${"%,d".format(who.size)} users?", "Yes, for all ${"%,d".format(who.size)}", emptyList(), { sure = null }, what + "\n\nYou can undo it in the history.") {
            sure = null
            val ids = who.map { it.uid }
            run("Done for ${ids.size} users", { UsersNav.picked.clear() }) {
                val name = "$what · ${"%,d".format(ids.size)} users"
                when (part) {
                    "Switches" -> { val c = changes.toMap(); val m = nums.toMap(); val d = days; admin.controls(ids, name, "tune") { it.take(c, m, d) } }
                    "Add days" -> { val plans = admin.plansOf(ids); admin.apply(name, "plan", ids.flatMap { admin.addDays(it, plans[it], give) }) }
                    else -> { val m = messageOf(title, text); admin.controls(ids, name, "chat") { it.put("msg", JSONObject(m.toString())) } }
                }
            }
        }
    }
}
