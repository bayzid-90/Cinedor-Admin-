package com.cinedor.admin

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.os.Build
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.layout.onSizeChanged
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Screenshots are allowed in the admin app (no FLAG_SECURE), so problems can be shared.
        val store = AdminStore(applicationContext)
        val auth = AdminAuth(store)
        val api = WorkerApi(store, auth)
        val repo = ConfigRepo(store, api, auth)
        val cloud = CloudAdmin(auth, noBackupFilesDir)
        val team = TeamAdmin(store, auth)
        // Alerts for new feedback, crash reports, premium codes, users and Server 2 uploads.
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 41)
        }
        if (auth.isLoggedIn) AdminWatch.schedule(applicationContext)
        val startTab = intent?.getStringExtra("open_tab").orEmpty()
        // A tapped new-title alert: open that exact title.
        val startTitle = intent?.getStringExtra("open_title")?.takeIf { it.isNotBlank() }?.let { t ->
            NewEntry(
                PosterItem(
                    id = (intent.getStringExtra("open_path").orEmpty() + t).hashCode().toLong(),
                    title = t,
                    year = intent.getStringExtra("open_year").orEmpty(),
                    type = intent.getStringExtra("open_type").orEmpty(),
                    poster = intent.getStringExtra("open_poster").orEmpty(),
                    backdrop = intent.getStringExtra("open_backdrop").orEmpty(),
                    overview = intent.getStringExtra("open_overview").orEmpty(),
                    rating = 0.0,
                    cid = intent.getStringExtra("open_cid").orEmpty(),
                    src = intent.getStringExtra("open_src").orEmpty(),
                    path = intent.getStringExtra("open_path").orEmpty()
                ),
                intent.getIntExtra("open_server", 1)
            )
        }
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = AdminColors.Red,
                    background = AdminColors.Bg,
                    surface = AdminColors.Card,
                    onPrimary = Color.White,
                    onBackground = AdminColors.Text,
                    onSurface = AdminColors.Text
                )
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .auroraBackground()
                ) {
                    var loggedIn by remember { mutableStateOf(auth.isLoggedIn) }
                    if (loggedIn) {
                        AdminHome(store, auth, api, repo, cloud, team, startTab = startTab, startTitle = startTitle, onLogout = {
                            auth.logout(); loggedIn = false; CloudAdmin.forget(noBackupFilesDir); AdminWatch.cancel(applicationContext)
                        })
                    } else {
                        LoginScreen(store, auth, onDone = { loggedIn = true; AdminWatch.schedule(applicationContext) })
                    }
                    AdminUpdatePrompt()
                }
            }
        }
    }
}

// =============================================================== login

@Composable
internal fun LogoMark(size: Int = 44) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .shadow(14.dp, RoundedCornerShape((size / 3.2f).dp), ambientColor = AdminColors.Red, spotColor = AdminColors.Red)
            .clip(RoundedCornerShape((size / 3.2f).dp))
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Image(painterResource(R.drawable.cinedor_logo), contentDescription = null, modifier = Modifier.size((size * 0.74f).dp))
    }
}

@Composable
private fun LoginScreen(store: AdminStore, auth: AdminAuth, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf(store.email) }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(56.dp))
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(120.dp)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent)))
            )
            LogoMark(78)
        }
        Spacer(Modifier.height(18.dp))
        Text("CINEDOR", color = AdminColors.Text, fontWeight = FontWeight.Black, letterSpacing = 6.sp, fontSize = 24.sp)
        Text("ADMIN CONSOLE", color = AdminColors.Muted, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(30.dp))
        GlassCard(Modifier.fillMaxWidth(), padding = 20.dp) {
            Text("Welcome back", color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 22.sp)
            Text("Sign in with the Cinedor admin account", color = AdminColors.Muted, fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            AdminField("Email", email, { email = it.trim() }, leading = Icons.Rounded.Email)
            AdminField("Password", password, { password = it }, password = true, leading = Icons.Rounded.Lock)
            if (error.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(error, color = Color(0xFFFF8A8F), fontSize = 13.sp)
            }
            Spacer(Modifier.height(14.dp))
            PrimaryButton("Sign in", Modifier.fillMaxWidth(), busy = busy) {
                error = ""
                busy = true
                scope.launch {
                    runCatching { auth.login(email, password) }
                        .onSuccess { onDone() }
                        .onFailure { error = it.message ?: "Login failed" }
                    busy = false
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = AdminColors.Muted, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("Only the Cinedor owner account can sign in", color = AdminColors.Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ConnectionFields(store: AdminStore) {
    val context = LocalContext.current
    var worker by remember { mutableStateOf(store.workerUrl) }
    var key by remember { mutableStateOf(store.apiKey) }
    var token by remember { mutableStateOf(store.githubToken) }
    AdminField("Worker address (optional, for notifications)", worker, { worker = it })
    AdminField("GitHub token (publish settings without Worker)", token, { token = it.trim() }, password = true, leading = Icons.Rounded.Key)
    AdminField("Firebase Web API key", key, { key = it })
    Spacer(Modifier.height(8.dp))
    PrimaryButton("Save connection", Modifier.fillMaxWidth()) {
        store.workerUrl = worker
        store.apiKey = key
        store.githubToken = token
        Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
    }
}

// =============================================================== home shell

/** Shared state for the settings file so every tab edits the same copy. */
internal class ConfigState {
    var config by mutableStateOf<JSONObject?>(null)
    var ref by mutableStateOf("")
    var error by mutableStateOf("")
    var loading by mutableStateOf(true)
    var saving by mutableStateOf(false)
    var dirty by mutableStateOf(false)
    var tick by mutableIntStateOf(0)

    fun section(key: String): JSONObject {
        val c = config ?: JSONObject()
        if (key.isBlank()) return c
        return c.optJSONObject(key) ?: JSONObject().also { c.put(key, it) }
    }

    fun changed() { dirty = true }
    fun enabledCount(): Int = listOf("spotlight", "premium", "announcement", "community", "sharePrompt")
        .count { config?.optJSONObject(it)?.optBoolean("enabled") == true }
}

@Composable
private fun AdminHome(store: AdminStore, auth: AdminAuth, api: WorkerApi, repo: ConfigRepo, cloud: CloudAdmin, team: TeamAdmin, startTab: String = "", startTitle: NewEntry? = null, onLogout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember {
        mutableStateOf(
            when (startTab) {
                "new" -> AdminPage.NEW
                "feedback" -> AdminPage.FEEDBACK
                "waiting" -> AdminPage.WAITING
                else -> AdminPage.DASHBOARD
            }
        )
    }
    var menuOpen by remember { mutableStateOf(false) }
    // Back goes to the Dashboard first, then out of the app.
    androidx.activity.compose.BackHandler(enabled = tab != AdminPage.DASHBOARD) { tab = AdminPage.DASHBOARD }
    var confirmLogout by remember { mutableStateOf(false) }
    var confirmPublish by remember { mutableStateOf(false) }
    val cs = remember { ConfigState() }
    // Notification box (bell in the top bar).
    var inboxOpen by remember { mutableStateOf(false) }
    var inboxUnread by remember { mutableIntStateOf(AdminInbox.unread(context)) }
    var openEntry by remember { mutableStateOf<NewEntry?>(startTitle) }
    LaunchedEffect(Unit) {
        while (true) {
            inboxUnread = AdminInbox.unread(context)
            delay(30_000)
        }
    }

    fun load() {
        cs.loading = true
        cs.error = ""
        scope.launch {
            runCatching { repo.load() }
                .onSuccess { (r, text) -> cs.ref = r; cs.config = JSONObject(text); cs.dirty = false; cs.tick++ }
                .onFailure { cs.error = it.message ?: "Couldn't load settings" }
            cs.loading = false
        }
    }
    LaunchedEffect(Unit) {
        load()
        runCatching { auth.checkSession() }.onFailure { if (it is AdminException) onLogout() }
    }

    val haze = remember { HazeState() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    var topBarHeight by remember { mutableStateOf(96.dp) }
    CompositionLocalProvider(AdminGlass.LocalHaze provides haze, LocalSettings provides cs.config) {
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(top = topBarHeight).hazeSource(haze)) {
            when (tab) {
                AdminPage.DASHBOARD -> DashboardScreen(store, api, cs, onGo = { if (it.allowed(store)) tab = it })
                AdminPage.FEEDBACK -> FeedbackScreen(cloud, store, api)
                AdminPage.NEW -> NewUploadsScreen(store, api, cs, repo, openEntry)
                AdminPage.WAITING -> WaitingScreen(store, api, cs, repo)
                AdminPage.ULTRA -> UltraScreen(store, cs, repo)
                AdminPage.NOTIFY -> NotifyScreen(store, api, cloud, cs, repo)
                AdminPage.QUALITY -> QualityScreen(cs.config, cs.tick) { cfg ->
                    repo.save(cfg.toString(2))
                    cs.dirty = false
                    cs.tick++
                }
                AdminPage.USERS -> UsersScreen(remember { UserAdmin(store, auth) }, cloud, store)
                AdminPage.PREMIUM, AdminPage.ADS, AdminPage.LINKS, AdminPage.POPUPS ->
                    androidx.compose.runtime.key(tab) { PopupsScreen(tab, cs, store, team, onGo = { tab = it }) }
                else -> androidx.compose.runtime.key(tab) {
                    CompositionLocalProvider(LocalCardsOpen provides (tab == AdminPage.LOGIN || tab == AdminPage.SECTIONS)) {
                        SystemScreen(tab, store, api, cs, team, onLogout = { confirmLogout = true })
                    }
                }
            }

            // Floating "publish changes" bar whenever settings were edited
            SlideUp(visible = cs.dirty, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
                Row(
                    Modifier
                        .padding(12.dp)
                        .fillMaxWidth()
                        .shadow(24.dp, RoundedCornerShape(24.dp), ambientColor = Color.Black, spotColor = Color.Black)
                        // Solid glass: the page behind never shows through the text.
                        .solidGlass(RoundedCornerShape(24.dp))
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Unsaved changes", color = AdminColors.Text, fontWeight = FontWeight.Bold)
                        Text("Publish to update every phone", color = AdminColors.Muted, fontSize = 12.sp)
                    }
                    PrimaryButton("Publish", Modifier.width(130.dp), busy = cs.saving, icon = Icons.Rounded.CloudUpload) {
                        confirmPublish = true
                    }
                }
            }
        }

        val pages = AdminPage.entries.filter { it.allowed(store) }
        // A page inside Users has its own title and a way back.
        val inUser = tab == AdminPage.USERS && UsersNav.at != UsersNav.At.ALL
        val inWait = tab == AdminPage.WAITING && WaitNav.at != WaitNav.At.LIST
        val inUltra = tab == AdminPage.ULTRA && UltraNav.adding
        val inside = inUser || inWait || inUltra
        Box(Modifier.align(Alignment.TopCenter)) {
        // Header: black fade (no bar), big page title, and one liquid-glass capsule with the actions.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { topBarHeight = with(density) { it.height.toDp() } + 4.dp }
                .background(Brush.verticalGradient(listOf(Color.Black, Color.Black.copy(alpha = 0.92f), Color.Black.copy(alpha = 0f))))
                .statusBarsPadding()
                .padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(48.dp).glassBubble(RoundedCornerShape(17.dp)).clickable { if (inUser) UsersNav.back() else if (inWait) WaitNav.back() else if (inUltra) UltraNav.adding = false else menuOpen = true },
                contentAlignment = Alignment.Center
            ) { Icon(if (inside) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Menu, contentDescription = if (inside) "Back" else "Menu", tint = AdminColors.Text, modifier = Modifier.size(23.dp)) }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (inUser) UsersNav.over else if (inWait) WaitNav.over else if (inUltra) "CINEDOR ULTRA" else if (store.isAdmin) "CINEDOR · ADMIN" else "CINEDOR · MODERATOR",
                        color = AdminColors.Muted, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.6.sp, maxLines = 1
                    )
                }
                Text(if (inUser) UsersNav.title else if (inWait) WaitNav.title else if (inUltra) "Add a title" else tab.label, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 25.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(
                Modifier.liquidGlass(RoundedCornerShape(50)).padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    HeaderIcon(Icons.Rounded.Notifications, "Notifications") {
                        inboxOpen = true
                        AdminInbox.markRead(context)
                        inboxUnread = 0
                    }
                    if (inboxUnread > 0) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp).size(8.dp)
                                .clip(CircleShape).background(AdminColors.Red)
                        )
                    }
                }
                Box(Modifier.width(1.dp).height(18.dp).background(AdminColors.Line))
                HeaderIcon(Icons.Rounded.Refresh, "Reload") { if (tab == AdminPage.USERS && UsersNav.at == UsersNav.At.PHONES) UsersNav.phonesAgain++; load() }
            }
        }

        }
        AdminMenu(
            open = menuOpen, current = tab, pages = pages, config = cs.config.also { cs.tick },
            who = store.displayName.ifBlank { store.email.substringBefore('@') }.ifBlank { "Admin" }, isAdmin = store.isAdmin,
            onPick = { tab = it; UsersNav.at = UsersNav.At.ALL; WaitNav.home(); menuOpen = false },
            onLogout = { menuOpen = false; confirmLogout = true },
            onClose = { menuOpen = false }
        )
    }
    }

    if (inboxOpen) {
        InboxDialog(
            onClose = { inboxOpen = false },
            onSend = { e ->
                inboxOpen = false
                openEntry = NewEntry(e.toPoster(), e.server.coerceAtLeast(1))
                tab = AdminPage.NEW
            }
        )
    }

    if (confirmPublish) {
        AlertDialog(
            onDismissRequest = { confirmPublish = false },
            icon = { Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = AdminColors.RedBright) },
            title = { Text("Publish settings?") },
            text = { Text("Every phone gets these changes the next time Cinedor opens.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmPublish = false
                    val text = cs.config?.toString(2)
                    if (text != null) {
                        cs.saving = true
                        scope.launch {
                            runCatching { repo.save(text) }
                                .onSuccess { cs.dirty = false; Toast.makeText(context, "Published", Toast.LENGTH_SHORT).show() }
                                .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show() }
                            cs.saving = false
                        }
                    }
                }) { Text("Publish", color = AdminColors.RedBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmPublish = false }) { Text("Cancel") } },
            containerColor = AdminColors.Card
        )
    }
    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Log out?") },
            confirmButton = { TextButton(onClick = { confirmLogout = false; onLogout() }) { Text("Log out", color = AdminColors.RedBright) } },
            dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text("Cancel") } },
            containerColor = AdminColors.Card
        )
    }
}

@Composable
private fun HeaderIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = AdminColors.Text, modifier = Modifier.size(19.dp)) }
}

@Composable
private fun TopRoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).glassBubble(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, contentDescription = label, tint = AdminColors.Text, modifier = Modifier.size(19.dp)) }
}

/** Slide-up animation called outside any Row/Column scope. */
@Composable
private fun SlideUp(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) { content() }
}

// =============================================================== dashboard

@Composable
private fun DashboardScreen(store: AdminStore, api: WorkerApi, cs: ConfigState, onGo: (AdminPage) -> Unit) {
    val dashContext = LocalContext.current
    // The last numbers that loaded show at once, then refresh (no more dashes when GitHub is slow).
    var release by remember { mutableStateOf<ReleaseInfo?>(CinedorReleases.cached(dashContext)) }
    var dl by remember { mutableStateOf<DownloadStats?>(DownloadCounter.cached(dashContext)) }
    var workerOnline by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        release = CinedorReleases.latest(dashContext) ?: release
        dl = DownloadCounter.stats(dashContext) ?: dl
        workerOnline = if (store.workerUrl.isBlank()) null else api.health()
    }
    val history = remember { runCatching { JSONArray(store.historyJson()) }.getOrDefault(JSONArray()) }
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val greet = when (hour) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; else -> "Good evening" }
    val maintenance = cs.config?.optJSONObject("maintenance")?.optBoolean("enabled") == true

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 120.dp)) {
        // ---- Command centre: status orb + the big number
        Column(
            Modifier
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .fillMaxWidth()
                .shadow(30.dp, RoundedCornerShape(32.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .solidGlass(RoundedCornerShape(32.dp))
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                            center = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.2f),
                            radius = size.width * 0.6f
                        ),
                        radius = size.width * 0.6f, center = androidx.compose.ui.geometry.Offset(size.width * 0.85f, size.height * 0.2f)
                    )
                }
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(greet.uppercase(), color = AdminColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                    Text(store.email.substringBefore('@').ifBlank { "Admin" }, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 26.sp)
                    Text(DateFormat.getDateInstance(DateFormat.FULL).format(Date()), color = AdminColors.Muted, fontSize = 12.sp)
                }
                StatusOrb(live = !maintenance)
            }
            Spacer(Modifier.height(18.dp))
            Text("ALL DOWNLOADS", color = AdminColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(dl?.phoneTotal?.toString() ?: "—", color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 46.sp, lineHeight = 48.sp)
                Spacer(Modifier.width(10.dp))
                dl?.today?.let {
                    Text(
                        "+$it today", color = AdminColors.Green, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 8.dp).glassBubble(RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniStat("Build", release?.name?.substringAfterLast(' ') ?: "—", Modifier.weight(1f))
                MiniStat("This build", release?.downloads?.toString() ?: "—", Modifier.weight(1f))
                MiniStat("TV app", dl?.tvTotal?.toString() ?: "—", Modifier.weight(1f))
            }
        }

        // ---- Quick actions: round liquid-glass buttons
        val actions = listOf(
            Triple(Icons.Rounded.NotificationsActive, "Notify", AdminPage.NOTIFY),
            Triple(Icons.Rounded.HourglassTop, "Waiting", AdminPage.WAITING),
            Triple(Icons.Rounded.Star, "New", AdminPage.NEW),
            Triple(Icons.Rounded.Campaign, "Ads", AdminPage.ADS),
            Triple(Icons.Rounded.WorkspacePremium, "Premium", AdminPage.PREMIUM),
            Triple(Icons.Rounded.LiveTv, "Live TV", AdminPage.TV),
            Triple(Icons.Rounded.Dns, "Servers", AdminPage.SERVERS),
            Triple(Icons.Rounded.Build, "Maintain", AdminPage.CONTROL)
        ).filter { it.third.allowed(store) }
        if (actions.isNotEmpty()) {
            Overline("Quick actions")
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                actions.forEach { (icon, label, target) ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onGo(target) }) {
                        Box(Modifier.size(62.dp).glassBubble(CircleShape), contentAlignment = Alignment.Center) {
                            Icon(icon, contentDescription = label, tint = AdminColors.Text, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(label, color = AdminColors.Muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // ---- Overview: every number opens its page
        Overline("Overview")
        fun onOff(key: String) = when {
            cs.config == null -> "—"
            cs.config?.optJSONObject(key)?.optBoolean("enabled", false) == true -> "ON"
            else -> "OFF"
        }
        val cards = listOf(
            Stat("Downloads today", dl?.today?.toString() ?: "—", AdminColors.Green, Icons.Rounded.Today, null),
            Stat("Notifications sent", history.length().toString(), AdminColors.RedBright, Icons.Rounded.Notifications, AdminPage.NOTIFY),
            Stat("Active popups", if (cs.config == null) "—" else cs.enabledCount().toString(), Color(0xFFF5C451), Icons.Rounded.Widgets, AdminPage.POPUPS),
            Stat("Pinned titles", (cs.config?.optJSONArray("pinned")?.length() ?: 0).toString(), Color(0xFF8B5CF6), Icons.Rounded.PushPin, AdminPage.NEW),
            Stat("Poster link", onOff("posterLink"), Color(0xFF3B82F6), Icons.Rounded.Link, AdminPage.LINKS),
            Stat("Login system", onOff("login"), Color(0xFF2DD4BF), Icons.Rounded.ManageAccounts, AdminPage.LOGIN)
        ).filter { it.page?.allowed(store) != false }
        cards.chunked(2).forEach { pair ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { MetricCard(it, Modifier.weight(1f), onGo) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        if (AdminPage.USERS.allowed(store)) {
            Spacer(Modifier.height(5.dp))
            Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().solidGlass(RoundedCornerShape(24.dp))) {
                ListRow(AdminPage.USERS.icon, "Users", "Accounts, controls, gifts and phones", AdminPage.USERS.tint) { onGo(AdminPage.USERS) }
            }
        }

        // ---- System, as one grouped glass list
        Overline("System")
        Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().solidGlass(RoundedCornerShape(26.dp))) {
            ListRow(
                Icons.Rounded.CheckCircle, "App settings",
                if (cs.config != null) "Saved in Firebase · ready" else cs.error.ifBlank { "Loading…" },
                if (cs.config != null) AdminColors.Green else AdminColors.Muted
            ) { if (store.isAdmin) onGo(AdminPage.SETTINGS) }
            ListDivider()
            ListRow(
                if (workerOnline == true) Icons.Rounded.CloudDone else Icons.Rounded.Notifications,
                "Push notifications",
                when (workerOnline) {
                    true -> "Online · send from this app"
                    false -> "Server not reachable"
                    null -> "Not set up · Menu › Settings"
                },
                if (workerOnline == true) AdminColors.Green else AdminColors.Muted
            ) { if (store.can("notify")) onGo(AdminPage.NOTIFY) }
            ListDivider()
            ListRow(
                Icons.Rounded.Build, "Maintenance",
                if (maintenance) "ON · the app shows the maintenance screen" else "Off · app is live",
                if (maintenance) Color(0xFFFB923C) else AdminColors.Green
            ) { if (store.isAdmin) onGo(AdminPage.CONTROL) }
        }

        // ---- Recent notifications as a poster strip
        if (history.length() > 0) {
            Overline("Recent notifications")
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (i in 0 until minOf(history.length(), 10)) {
                    val h = history.optJSONObject(i) ?: continue
                    Column(Modifier.width(150.dp).solidGlass(RoundedCornerShape(20.dp))) {
                        Box(Modifier.fillMaxWidth().height(84.dp).background(Color(0xFF141416))) {
                            if (h.optString("image").isNotBlank()) {
                                AsyncImage(model = h.optString("image"), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = AdminColors.Muted, modifier = Modifier.align(Alignment.Center))
                            }
                        }
                        Column(Modifier.padding(10.dp)) {
                            Text(h.optString("title"), color = AdminColors.Text, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(h.optLong("at"))), color = AdminColors.Muted, fontSize = 10.5.sp)
                        }
                    }
                }
            }
        }
    }
}

/** Small uppercase label above a group (new section heading). */
@Composable
private fun Overline(text: String) {
    Text(
        text.uppercase(),
        color = AdminColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 22.dp, bottom = 10.dp)
    )
}

/** Live / maintenance light: a glowing glass orb. */
@Composable
private fun StatusOrb(live: Boolean) {
    val c = if (live) AdminColors.Green else Color(0xFFFB923C)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(58.dp).glassBubble(CircleShape)
                .background(Brush.radialGradient(listOf(c.copy(alpha = 0.55f), c.copy(alpha = 0.08f), Color.Transparent))),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.size(14.dp).shadow(10.dp, CircleShape, ambientColor = c, spotColor = c).clip(CircleShape).background(c))
        }
        Spacer(Modifier.height(4.dp))
        Text(if (live) "LIVE" else "MAINT.", color = c, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier) {
    Column(modifier.glassBubble(RoundedCornerShape(18.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(value, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = AdminColors.Muted, fontSize = 10.5.sp, maxLines = 1)
    }
}

private class Stat(val label: String, val value: String, val accent: Color, val icon: ImageVector, val page: AdminPage?)

/** A number on black glass: its colour lights the top corner, a tap opens its page. */
@Composable
private fun MetricCard(s: Stat, modifier: Modifier, onGo: (AdminPage) -> Unit) {
    Column(
        modifier
            .solidGlass(RoundedCornerShape(26.dp))
            .drawBehind {
                val corner = androidx.compose.ui.geometry.Offset(size.width, 0f)
                val r = size.height * 0.62f
                drawCircle(Brush.radialGradient(listOf(s.accent.copy(alpha = 0.34f), s.accent.copy(alpha = 0.10f)), corner, r), r, corner)
                drawCircle(s.accent.copy(alpha = 0.35f), r, corner, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
            .then(if (s.page != null) Modifier.clickable { onGo(s.page) } else Modifier)
            .padding(16.dp)
    ) {
        IconBadge(s.icon, s.accent, 38.dp)
        Spacer(Modifier.height(14.dp))
        Text(s.value, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 27.sp, maxLines = 1)
        Text(s.label, color = AdminColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ListRow(icon: ImageVector, title: String, value: String, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = AdminColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
            Text(value, color = AdminColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = AdminColors.Muted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ListDivider() {
    Box(Modifier.padding(start = 52.dp).fillMaxWidth().height(1.dp).background(AdminColors.Line))
}

@Composable
private fun StatusLine(icon: ImageVector, title: String, value: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, if (ok) AdminColors.Green else AdminColors.Muted, 34.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = AdminColors.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Text(value, color = if (ok) AdminColors.Green else AdminColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HistoryRow(h: JSONObject) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (h.optString("image").isNotBlank()) {
            AsyncImage(
                model = h.optString("image"),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 54.dp, height = 40.dp).clip(RoundedCornerShape(10.dp))
            )
        } else {
            IconBadge(Icons.Rounded.Notifications, AdminColors.RedBright, 40.dp)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(h.optString("title"), color = AdminColors.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(h.optLong("at"))), color = AdminColors.Muted, fontSize = 11.5.sp)
        }
    }
}

// =============================================================== notifications

private data class AppPage(val key: String, val label: String, val title: String, val body: String, val icon: ImageVector)

/** App pages a notification can open (cinedor://open?page=…). */
private val APP_PAGES = listOf(
    AppPage("home", "Home", "আজকের সেরা মুভি", "Cinedor খুলে দেখুন নতুন কী এসেছে।", Icons.Rounded.Home),
    AppPage("explore", "Explore", "নতুন কিছু খুঁজুন", "হাজারো মুভি আর সিরিজ — ক্যাটাগরি ধরে দেখুন।", Icons.Rounded.Explore),
    AppPage("tv", "Live TV", "Live TV এখন Cinedor-এ", "বাংলাদেশ, ভারত আর খেলার চ্যানেল — 24/7 ফ্রি।", Icons.Rounded.LiveTv),
    AppPage("shorts", "Shorts", "নতুন Shorts", "ছোট ছোট মজার ক্লিপ দেখুন।", Icons.Rounded.PlayCircle),
    AppPage("mylist", "My List", "আপনার লিস্ট", "সেভ করা মুভিগুলো দেখা বাকি আছে!", Icons.Rounded.Bookmark),
    AppPage("ai", "Cinedor Ai", "মুভি খুঁজে পাচ্ছেন না?", "Cinedor Ai-কে গল্পটা বলুন, সে খুঁজে দেবে।", Icons.Rounded.AutoAwesome),
    AppPage("history", "History", "যেখানে থেমেছিলেন", "আপনার দেখা মুভিটা শেষ করুন।", Icons.Rounded.History),
    AppPage("downloads", "Downloads", "ডাউনলোড করুন, অফলাইনে দেখুন", "নেট ছাড়াও মুভি দেখুন।", Icons.Rounded.Download),
    AppPage("premium", "Premium", "Cinedor Premium", "বিজ্ঞাপন ছাড়া দেখুন — এখনই Premium নিন।", Icons.Rounded.WorkspacePremium),
    AppPage("settings", "Settings", "নতুন সেটিংস", "অ্যাপটা নিজের মতো সাজিয়ে নিন।", Icons.Rounded.Settings),
    AppPage("feedback", "Feedback", "আপনার মতামত দিন", "কোন মুভি চান? আমাদের জানান।", Icons.Rounded.Feedback),
    AppPage("me", "Me", "আপনার প্রোফাইল", "Cinedor-এ আপনার সব কিছু এক জায়গায়।", Icons.Rounded.Person)
)

@Composable
internal fun NotifyScreen(store: AdminStore, api: WorkerApi, cloud: CloudAdmin, cs: ConfigState, repo: ConfigRepo) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var feed by remember { mutableStateOf("trending") }
    var popupConfirm by remember { mutableStateOf(false) }
    var collection by remember { mutableStateOf(false) }
    // What a tap on the notification opens: a title, a TV channel, an app page, search or a web page.
    var target by remember { mutableStateOf("title") }
    var server by remember { mutableIntStateOf(1) }
    var targetText by remember { mutableStateOf("") }
    var picks by remember { mutableStateOf<List<PosterItem>>(emptyList()) }
    var popupBusy by remember { mutableStateOf(false) }
    var posters by remember { mutableStateOf<List<PosterItem>>(emptyList()) }
    var loadingPosters by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf<PosterItem?>(null) }
    var wide by remember { mutableStateOf(true) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var image by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    // Live TV: the picked channel and the picture made from its logo (uploaded only when it is sent).
    var tvPick by remember { mutableStateOf<com.example.data.remote.TvChannel?>(null) }
    var tvCard by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(tvPick) {
        tvCard = null
        tvPick?.let { ch -> val logo = TvNotify.logo(context, ch); tvCard = withContext(kotlinx.coroutines.Dispatchers.Default) { TvNotify.card(ch.name, logo) } }
    }
    /** The picture that goes out: a link typed by hand first, then the poster, then the channel's card. */
    suspend fun picture(): String = when {
        target != "tv" -> selected?.poster ?: image
        image.isNotBlank() -> image
        else -> tvCard?.let { repo.uploadPoster(withContext(kotlinx.coroutines.Dispatchers.Default) { TvNotify.jpeg(it) }) }.orEmpty()
    }
    var confirm by remember { mutableStateOf(false) }
    var noServer by remember { mutableStateOf(false) }
    var historyTick by remember { mutableIntStateOf(0) }
    val history = remember(historyTick) { runCatching { JSONArray(store.historyJson()) }.getOrDefault(JSONArray()) }

    // Titles from the Cinedor app itself (falls back to TMDB only if the app's server gives nothing).
    LaunchedEffect(query, feed, server) {
        loadingPosters = true
        posters = if (server != 1) {
            if (query.isNotBlank()) delay(400)
            runCatching { if (query.isBlank()) TitleSource.now.page(cs.config, server, 1) else TitleSource.now.search(cs.config, query.trim())[server].orEmpty() }
                .getOrDefault(emptyList()).distinctBy { it.type + it.id }
        } else if (query.isBlank()) {
            val list = if (feed == "new") CinedorCatalog.latest() else CinedorCatalog.trending()
            list.ifEmpty { PosterSource.trending() }
        } else {
            delay(400)
            CinedorCatalog.search(query).ifEmpty { PosterSource.search(query) }
        }
        loadingPosters = false
    }

    fun pick(p: PosterItem) {
        if (collection) {
            // Collection: up to ten posters in one notification (3 in a row, 10 in a grid when opened)
            picks = if (picks.any { it.id == p.id }) picks.filterNot { it.id == p.id } else (picks + p).take(10)
            if (title.isBlank() || picks.size <= 1) title = "Free Movie & Hot TV Series"
            body = picks.take(3).joinToString(" ·") { it.title } + if (picks.size > 3) " +${picks.size - 3} more" else ""
            image = ""
            link = ""
            return
        }
        selected = p
        title = p.title + (if (p.year.isNotBlank()) " (${p.year})" else "")
        body = p.overview.take(140).let { if (p.overview.length > 140) it.trimEnd() + "…" else it }.ifBlank { "Now streaming on Cinedor. Tap to watch!" }
        image = if (wide) p.backdrop else p.poster
        link = p.appLink()
    }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        SectionTitle("0 · Tap opens", "Anything in the app: a title, a live channel, a page, search or a website")
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceTile("Title", Icons.Rounded.Movie, target == "title") { target = "title"; link = selected?.appLink().orEmpty() }
            ChoiceTile("Live TV", Icons.Rounded.LiveTv, target == "tv") { target = "tv"; collection = false; picks = emptyList(); selected = null; tvPick = null; image = ""; link = "" }
            ChoiceTile("Page", Icons.Rounded.PhoneAndroid, target == "page") { target = "page"; collection = false; picks = emptyList(); selected = null; image = ""; link = "" }
            ChoiceTile("Search", Icons.Rounded.Search, target == "search") { target = "search"; collection = false; picks = emptyList(); selected = null; link = "" }
            ChoiceTile("Web", Icons.Rounded.Language, target == "web") { target = "web"; collection = false; picks = emptyList(); selected = null; link = "" }
        }
        fun enc(v: String) = java.net.URLEncoder.encode(v, "UTF-8")
        when (target) {
            "title" -> {
            SectionTitle("1 · Pick a poster", if (collection) "Tap up to 10 titles — 3 show in a row, all 10 when opened" else "Tap any title — the notification fills itself")
            SegmentedBar(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Seg("One title", !collection) { collection = false; picks = emptyList() }
                Seg("Collection · 10", collection) { collection = true; selected = null; picks = emptyList() }
            }
            ServerPicker(TitleServers.on(cs.config).filter { TitleServers.canList(cs.config, it.n) }, server, null, Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) { server = it }
            Box(Modifier.padding(horizontal = 16.dp)) {
                AdminField("Search movies & series", query, { query = it }, leading = Icons.Rounded.Search)
            }
            Spacer(Modifier.height(6.dp))
            if (loadingPosters && posters.isEmpty()) {
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AdminColors.Red, strokeWidth = 2.dp)
                }
            } else {
                if (query.isBlank() && server == 1) {
                    SegmentedBar(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        Seg("Trending", feed == "trending", icon = Icons.Rounded.Whatshot) { feed = "trending" }
                        Seg("New in 24h", feed == "new", icon = Icons.Rounded.NewReleases) { feed = "new" }
                    }
                } else if (query.isNotBlank()) {
                    Text(
                        "Results for “$query”",
                        color = AdminColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
                    )
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(posters, key = { it.type + it.id }) { p ->
                        val sel = if (collection) picks.any { it.id == p.id } else selected?.id == p.id
                        Column(Modifier.width(116.dp).clickable { pick(p) }) {
                            Box {
                                AsyncImage(
                                    model = p.poster,
                                    contentDescription = p.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .border(if (sel) 3.dp else 1.dp, if (sel) AdminColors.Red else Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                                )
                                if (p.rating > 0) {
                                    Row(
                                        Modifier.padding(6.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFF5C451), modifier = Modifier.size(11.dp))
                                        Text(" %.1f".format(p.rating), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (sel) {
                                    Box(
                                        Modifier.align(Alignment.Center).size(38.dp).clip(CircleShape).background(AdminColors.Red),
                                        contentAlignment = Alignment.Center
                                    ) { Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color.White) }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(p.title, color = AdminColors.Text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${p.type} · ${p.year}", color = AdminColors.Muted, fontSize = 11.sp)
                        }
                    }
                }
            }
            }
            "tv" -> {
                SectionTitle("1 · Pick a channel", "Its logo becomes the picture. Tapping the notification starts the channel")
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    TvChannelPicker(cs.config, tvPick) { ch ->
                        tvPick = ch
                        image = ""
                        link = TvNotify.link(ch)
                        title = "${ch.name} এখন লাইভ"
                        body = "Cinedor-এ এখনই ${ch.name} দেখুন — ফ্রি, 24/7।"
                    }
                }
            }
            "page" -> {
                SectionTitle("1 · Pick a page", "Tapping the notification opens this part of the app")
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    APP_PAGES.chunked(3).forEach { row ->
                        Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { pg ->
                                Chip(pg.label, targetText == pg.key, icon = pg.icon) {
                                    targetText = pg.key
                                    link = "cinedor://open?page=" + pg.key
                                    title = pg.title
                                    body = pg.body
                                }
                            }
                        }
                    }
                }
            }
            "search" -> {
                SectionTitle("1 · What to search", "Tapping the notification shows these search results")
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    AdminField("Search words (e.g. Gopal Bhar)", targetText, { v ->
                        targetText = v
                        link = if (v.isBlank()) "" else "cinedor://search?q=" + enc(v.trim())
                        if (v.isNotBlank()) { title = "${v.trim()} — সব পর্ব এখন Cinedor-এ"; body = "ট্যাপ করে সব দেখুন।" }
                    }, leading = Icons.Rounded.Search)
                }
            }
            "web" -> {
                SectionTitle("1 · Website link", "Tapping the notification opens this page in the browser")
                GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                    AdminField("https://…", targetText, { v ->
                        targetText = v.trim()
                        link = if (v.trim().startsWith("http")) v.trim() else ""
                    })
                }
            }
        }

        SectionTitle("2 · Message")
        GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("New movie", icon = Icons.Rounded.Movie) { title = "New movie on Cinedor"; body = "Watch it now in HD — free." }
                Chip("Episode", icon = Icons.Rounded.Tv) { title = "New episode is here"; body = "The latest episode just dropped. Tap to watch." }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Update", icon = Icons.Rounded.RocketLaunch) { title = "Cinedor update"; body = "A new version is ready. Open the app to update." }
                Chip("Live", icon = Icons.Rounded.SportsSoccer) { title = "Live now"; body = "The match has started. Watch live on Cinedor." }
            }
            Spacer(Modifier.height(10.dp))
            var tplLang by remember { mutableStateOf("bn") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Ready messages", color = AdminColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Chip("বাংলা", selected = tplLang == "bn") { tplLang = "bn" }
                Chip("English", selected = tplLang == "en") { tplLang = "en" }
                Chip("Both", selected = tplLang == "both") { tplLang = "both" }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NOTIF_TEMPLATES.forEach { t ->
                    Chip(t.label) {
                        when (tplLang) {
                            "en" -> { title = t.enTitle; body = t.enBody }
                            "both" -> { title = t.bnTitle; body = t.bnBody + "\n" + t.enBody }
                            else -> { title = t.bnTitle; body = t.bnBody }
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            AdminField("Title", title, { title = it.take(80) })
            AdminField("Message", body, { body = it.take(300) }, singleLine = false)
            AdminField("Picture link (filled from the poster)", image, { image = it.trim() })
            if (selected != null) {
                ToggleRow("Wide picture", "Landscape scene looks best in notifications", wide) {
                    wide = it
                    selected?.let { p -> image = if (it) p.backdrop else p.poster }
                }
            }
            AdminField(
                when (target) {
                    "title" -> "When tapped, open (filled from the poster)"
                    "web" -> "Website link"
                    else -> "App link (filled for you)"
                },
                link, { link = it.trim() }
            )
        }

        SectionTitle("3 · Preview")
        Box(
            Modifier
                .padding(horizontal = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF2A1D22), Color(0xFF0F0B0D))))
                .padding(14.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFFF4F0F1))
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(Color.White), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.cinedor_logo), contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Cinedor · now", color = Color(0xFF555555), fontSize = 12.sp)
                }
                Spacer(Modifier.height(6.dp))
                val channelCard = target == "tv" && tvPick != null && image.isBlank()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title.ifBlank { "Title" }, color = Color(0xFF1B1B1B), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                        Text(body.ifBlank { "Message" }, color = Color(0xFF333333), fontSize = 13.5.sp)
                    }
                    // Exactly as the phones show it: the channel's card on the right.
                    if (channelCard) Box(Modifier.padding(start = 12.dp).size(88.dp, 132.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE2DCDE)), contentAlignment = Alignment.Center) {
                        val card = tvCard
                        if (card == null) CircularProgressIndicator(color = AdminColors.Red, modifier = Modifier.size(26.dp))
                        else Image(card.asImageBitmap(), contentDescription = "Channel card", modifier = Modifier.fillMaxSize())
                    }
                }
                if (collection && picks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    // Same look as the opened notification: rows of five, the tenth marked "More"
                    picks.chunked(5).forEachIndexed { row, chunk ->
                        if (row > 0) Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (i in 0 until 5) {
                                val pk = chunk.getOrNull(i)
                                Box(Modifier.weight(1f).aspectRatio(2f / 3f)) {
                                    if (pk != null) {
                                        AsyncImage(
                                            model = pk.poster,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp))
                                        )
                                        if (row == 1 && i == 4 && picks.size >= 10) {
                                            Box(
                                                Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)),
                                                contentAlignment = Alignment.Center
                                            ) { Text("More ›", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (!collection && image.startsWith("https://")) {
                    Spacer(Modifier.height(8.dp))
                    AsyncImage(
                        model = image,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(if (wide || selected == null) 16f / 9f else 2f / 3f).clip(RoundedCornerShape(12.dp))
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        selected?.let { p ->
            Row(
                Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusChip(p.inCinedor, onText = "In Cinedor · opens its page", offText = "Not in Cinedor · opens search")
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Notification", Modifier.weight(1f), busy = busy, icon = Icons.Rounded.Send) {
                when {
                    title.isBlank() -> Toast.makeText(context, "Pick a poster or write a title", Toast.LENGTH_SHORT).show()
                    target == "tv" && tvPick == null -> Toast.makeText(context, "Pick a channel first", Toast.LENGTH_SHORT).show()
                    target == "tv" && cs.dirty && tvPick?.let { TvNotify.isAdded(it) } == true -> Toast.makeText(context, "Tap Publish first, so the phones get this channel", Toast.LENGTH_LONG).show()
                    target == "tv" && tvCard == null -> Toast.makeText(context, "The logo is still loading", Toast.LENGTH_SHORT).show()
                    store.workerUrl.isBlank() -> noServer = true
                    else -> confirm = true
                }
            }
            SecondaryButton("Popup in app", Modifier.weight(1f), icon = Icons.Rounded.Widgets) {
                when {
                    title.isBlank() -> Toast.makeText(context, "Pick a poster or write a title", Toast.LENGTH_SHORT).show()
                    target == "tv" && tvPick == null -> Toast.makeText(context, "Pick a channel first", Toast.LENGTH_SHORT).show()
                    target == "tv" && tvCard == null -> Toast.makeText(context, "The logo is still loading", Toast.LENGTH_SHORT).show()
                    cs.config == null -> Toast.makeText(context, "Settings are still loading", Toast.LENGTH_SHORT).show()
                    else -> popupConfirm = true
                }
            }
        }
        Text(
            "Notification goes to every phone now · Popup shows inside the app when people open it",
            color = AdminColors.Muted, fontSize = 11.5.sp,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
        )

        if (history.length() > 0) {
            SectionTitle("Sent from this phone")
            GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                for (i in 0 until history.length()) {
                    val h = history.optJSONObject(i) ?: continue
                    HistoryRow(h)
                }
            }
        }
    }

    if (popupConfirm) {
        AlertDialog(
            onDismissRequest = { if (!popupBusy) popupConfirm = false },
            icon = { Icon(Icons.Rounded.Widgets, contentDescription = null, tint = AdminColors.RedBright) },
            title = { Text("Show as popup?") },
            text = { Text("\"$title\" will pop up for everyone the next time they open Cinedor (again every 24 hours until you turn it off in Popups).") },
            confirmButton = {
                TextButton(enabled = !popupBusy, onClick = {
                    popupBusy = true
                    scope.launch {
                        val pic = runCatching { picture() }.getOrElse {
                            Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show(); popupBusy = false; return@launch
                        }
                    val sp = cs.section("spotlight")
                    sp.put("enabled", true)
                    sp.put("id", "spot-" + System.currentTimeMillis())
                    sp.put("title", title.trim())
                    sp.put("message", body.trim())
                    sp.put("image", pic)
                    sp.put("backdrop", selected?.backdrop ?: pic)
                    sp.put("buttonText", "Watch now")
                    sp.put("buttonUrl", link.trim())
                    sp.put("showEveryHours", 24)
                    val text = cs.config?.toString(2).orEmpty()
                        runCatching { if (text.isBlank()) error("Settings are still loading"); repo.save(text) }
                            .onSuccess {
                                cs.dirty = false
                                cs.tick++
                                Toast.makeText(context, "Popup is live", Toast.LENGTH_SHORT).show()
                                popupConfirm = false
                            }
                            .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show() }
                        popupBusy = false
                    }
                }) { Text(if (popupBusy) "Publishing…" else "Show popup", color = AdminColors.RedBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { popupConfirm = false }) { Text("Cancel") } },
            containerColor = AdminColors.Card
        )
    }

    if (noServer) {
        AlertDialog(
            onDismissRequest = { noServer = false },
            icon = { Icon(Icons.Rounded.Notifications, contentDescription = null, tint = AdminColors.RedBright) },
            title = { Text("Send it from Firebase") },
            text = {
                Text(
                    "Your message is ready. Open Firebase → Messaging → New campaign, paste it, choose Topic \"all\" and Publish. " +
                        "The title and message are copied for you.",
                    color = AdminColors.Muted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    noServer = false
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Cinedor notification", title + "\n" + body + (if (image.isNotBlank()) "\n" + image else "")))
                    runCatching {
                        context.startActivity(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://console.firebase.google.com/project/cinedor-60aac/messaging")
                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                }) { Text("Copy & open Firebase", color = AdminColors.RedBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { noServer = false }) { Text("Close") } },
            containerColor = AdminColors.Card
        )
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            icon = { Icon(Icons.Rounded.Campaign, contentDescription = null, tint = AdminColors.RedBright) },
            title = { Text("Send to everyone?") },
            text = { Text("\"$title\" will be sent to every Cinedor user.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    busy = true
                    scope.launch {
                        var sent = image
                        runCatching {
                            if (!collection) sent = picture()
                            api.send(
                                title.trim(), body.trim(), if (collection) "" else sent, link.trim(),
                                images = if (collection) picks.map { it.poster } else emptyList()
                            )
                        }
                            .onSuccess {
                                // The Worker saves a copy for the app's 🔔 inbox.
                                val arr = runCatching { JSONArray(store.historyJson()) }.getOrDefault(JSONArray())
                                val next = JSONArray().put(
                                    JSONObject().put("title", title).put("body", body).put("image", if (target == "tv") sent else image).put("at", System.currentTimeMillis())
                                )
                                for (i in 0 until minOf(arr.length(), 29)) next.put(arr.get(i))
                                store.saveHistory(next.toString())
                                historyTick++
                                Toast.makeText(context, "Sent to all phones", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show() }
                        busy = false
                    }
                }) { Text("Send", color = AdminColors.RedBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
            containerColor = AdminColors.Card
        )
    }
}

/** Ready-made notification messages in Bangla and English. */
data class NotifTemplate(val label: String, val enTitle: String, val enBody: String, val bnTitle: String, val bnBody: String)

val NOTIF_TEMPLATES = listOf(
    NotifTemplate("Share app", "Share Cinedor with your friends 🎬", "Love Cinedor? Tell your friends and family. It's free!",
        "বন্ধুদের Cinedor শেয়ার করুন 🎬", "Cinedor ভালো লাগলে বন্ধু ও পরিবারকে জানান। একদম ফ্রি!"),
    NotifTemplate("Invite 3 days", "Invite a friend, get 3 days free 🎁", "Share your invite code. You both unlock Full HD & 4K for 3 days. Open Me › Go Premium.",
        "বন্ধুকে ইনভাইট করুন, ৩ দিন ফ্রি 🎁", "আপনার কোড শেয়ার করুন। দুজনেই ৩ দিন Full HD ও 4K পাবেন। Me › Go Premium খুলুন।"),
    NotifTemplate("Premium offer", "Go Premium 👑", "1080p, 2K & 4K quality, no ads. Plans start at just ৳25.",
        "Premium নিন 👑", "1080p, 2K ও 4K কোয়ালিটি, কোনো বিজ্ঞাপন নেই। মাত্র ২৫ টাকা থেকে শুরু।"),
    NotifTemplate("New movies", "New movies just added 🍿", "Fresh movies are waiting for you. Tap to watch now.",
        "নতুন মুভি যোগ হয়েছে 🍿", "একদম নতুন মুভি এসেছে। এখনই দেখতে চাপ দিন।"),
    NotifTemplate("New episode", "New episode is here 📺", "The latest episode just dropped. Don't miss it!",
        "নতুন পর্ব এসে গেছে 📺", "লেটেস্ট পর্ব এইমাত্র এসেছে। মিস করবেন না!"),
    NotifTemplate("K-Drama", "New K-Drama on Cinedor 💖", "Your next favourite K-Drama is ready to watch.",
        "Cinedor-এ নতুন K-Drama 💖", "আপনার পরের প্রিয় K-Drama দেখার জন্য রেডি।"),
    NotifTemplate("Anime", "New anime added ✨", "Fresh anime episodes are live now.",
        "নতুন অ্যানিমে যোগ হয়েছে ✨", "নতুন অ্যানিমে পর্ব এখন লাইভ।"),
    NotifTemplate("Live TV", "Live TV is on 📡", "Watch your favourite channels and live matches for free.",
        "লাইভ টিভি চলছে 📡", "প্রিয় চ্যানেল আর লাইভ খেলা ফ্রিতে দেখুন।"),
    NotifTemplate("Weekend", "Weekend plan? 🍿", "Grab some snacks and binge your favourite series on Cinedor.",
        "ছুটির দিনের প্ল্যান? 🍿", "নাস্তা নিয়ে বসুন আর Cinedor-এ প্রিয় সিরিজ দেখে ফেলুন।"),
    NotifTemplate("Good night", "Movie night 🌙", "Pick a movie and relax tonight.",
        "মুভি নাইট 🌙", "একটা মুভি বেছে নিন আর আজ রাতে রিলাক্স করুন।"),
    NotifTemplate("Miss you", "We miss you 💛", "New titles are waiting. Come back and watch!",
        "আপনাকে মিস করছি 💛", "নতুন টাইটেল অপেক্ষা করছে। ফিরে এসে দেখুন!"),
    NotifTemplate("Update", "Cinedor update ready 🚀", "A new version is out with new features. Open the app to update.",
        "Cinedor আপডেট এসেছে 🚀", "নতুন ফিচার সহ নতুন ভার্সন এসেছে। আপডেট করতে অ্যাপ খুলুন।"),
    NotifTemplate("Download", "Watch offline ⬇️", "Download movies and episodes and watch without internet.",
        "অফলাইনে দেখুন ⬇️", "মুভি আর এপিসোড ডাউনলোড করে ইন্টারনেট ছাড়াই দেখুন।"),
    NotifTemplate("Cinedor AI", "Ask Cinedor AI ✨", "Not sure what to watch? Ask Cinedor AI for a suggestion.",
        "Cinedor AI-কে জিজ্ঞেস করুন ✨", "কী দেখবেন বুঝতে পারছেন না? Cinedor AI-এর কাছে সাজেশন নিন।"),
    NotifTemplate("Feedback", "Tell us what you think 💬", "Found a problem or have an idea? Me › Feedback. We reply there.",
        "আপনার মতামত জানান 💬", "সমস্যা বা আইডিয়া আছে? Me › Feedback-এ লিখুন। আমরা সেখানেই উত্তর দিই।"),
    NotifTemplate("Support", "Support Cinedor ❤️", "Cinedor is free. A small donation keeps the servers running.",
        "Cinedor-কে সাপোর্ট করুন ❤️", "Cinedor ফ্রি। ছোট একটি ডোনেশনে সার্ভার চালু থাকে।"),
    NotifTemplate("Eid / festival", "Happy holidays! 🌙", "Wishing you joy from the Cinedor family. Enjoy special titles today.",
        "শুভেচ্ছা! 🌙", "Cinedor পরিবারের পক্ষ থেকে শুভেচ্ছা। আজ উপভোগ করুন বিশেষ টাইটেল।")
)

// =============================================================== popups

private enum class FType { SWITCH, TEXT, AREA, NUMBER, LIST }
private data class PField(val key: String, val type: FType, val label: String, val default: Boolean = false)
private data class PopupDef(val key: String, val title: String, val desc: String, val icon: ImageVector, val tint: Color, val fields: List<PField>)

private val POPUPS = listOf(
    PopupDef("plans", "Fan Card plans", "Basic, Pro, Pro Max and Lifetime · free users keep 1080p · for app 1.0.135 and newer", Icons.Rounded.WorkspacePremium, Color(0xFFF5C451), listOf(
        PField("basic", FType.NUMBER, "Basic, 1 month (৳) — 25"), PField("pro", FType.NUMBER, "Pro, 1 month (৳) — 50"),
        PField("proMax", FType.NUMBER, "Pro Max, 1 month (৳) — 80"), PField("lifetime", FType.NUMBER, "Lifetime, paid once (৳) — 499"),
        PField("freeQuality", FType.NUMBER, "Free users can watch up to (p) — 1080")
    )),
    PopupDef("premiumSystem", "Old app versions: 720p lock & payment", "ON locks people with an OLD app to 720p, keep it OFF · bKash, Nagad and invite days are used by the new plans too", Icons.Rounded.WorkspacePremium, Color(0xFFFFB020), listOf(
        PField("freeMaxQuality", FType.NUMBER, "Free users can watch up to (p) — 720"),
        PField("referralDays", FType.NUMBER, "Days unlocked per invited friend — 3"),
        PField("price1m", FType.TEXT, "1 month price (৳)"), PField("price3m", FType.TEXT, "3 months price (৳)"),
        PField("price12m", FType.TEXT, "1 year price (৳)"),
        PField("bkash", FType.TEXT, "bKash number"), PField("nagad", FType.TEXT, "Nagad number"),
        PField("payInfo", FType.AREA, "Extra payment note (optional)"),
        PField("contactUrl", FType.TEXT, "Link to send payment proof (WhatsApp / Telegram)"),
        PField("shareUrl", FType.TEXT, "Link in the invite message")
    )),
    PopupDef("spotlight", "Featured title popup", "Movie popup with poster & Watch now", Icons.Rounded.Star, Color(0xFFFF4D5A), listOf(
        PField("title", FType.TEXT, "Title"), PField("message", FType.AREA, "Message"),
        PField("image", FType.TEXT, "Picture link"), PField("buttonText", FType.TEXT, "Button text"),
        PField("showEveryHours", FType.NUMBER, "Show again every (hours)"), PField("id", FType.TEXT, "Popup ID (change to show again)")
    )),
    PopupDef("premium", "Premium popup", "Gold popup with perks, price and a button", Icons.Rounded.WorkspacePremium, Color(0xFFF5C451), listOf(
        PField("title", FType.TEXT, "Title"), PField("message", FType.AREA, "Message"),
        PField("perks", FType.LIST, "Perks (comma separated)"), PField("price", FType.TEXT, "Price"),
        PField("buttonText", FType.TEXT, "Button text"), PField("buttonUrl", FType.TEXT, "Button link"),
        PField("showEveryHours", FType.NUMBER, "Show again every (hours)"), PField("id", FType.TEXT, "Popup ID (change to show again)")
    )),
    PopupDef("community", "Join us popup", "Telegram & Facebook buttons", Icons.Rounded.Groups, Color(0xFF2AABEE), listOf(
        PField("title", FType.TEXT, "Title"), PField("message", FType.AREA, "Message"),
        PField("buttonText", FType.TEXT, "Telegram button text"), PField("buttonUrl", FType.TEXT, "Telegram link"),
        PField("secondaryText", FType.TEXT, "Facebook button text"), PField("secondaryUrl", FType.TEXT, "Facebook link"),
        PField("showEveryHours", FType.NUMBER, "Show again every (hours)"), PField("id", FType.TEXT, "Popup ID")
    )),
    PopupDef("sharePrompt", "App share popup", "\"Enjoying the movie?\" — WhatsApp & share", Icons.Rounded.Share, Color(0xFF25D366), listOf(
        PField("afterMinutes", FType.NUMBER, "Show after watching (minutes)"), PField("title", FType.TEXT, "Title"),
        PField("message", FType.AREA, "Message (empty = automatic)"), PField("perks", FType.LIST, "Perks (max 3)"),
        PField("shareMessage", FType.AREA, "Text that gets shared"), PField("buttonUrl", FType.TEXT, "App download link"),
        PField("showEveryHours", FType.NUMBER, "Ask again every (hours)"), PField("id", FType.TEXT, "Popup ID")
    )),
    PopupDef("announcement", "Announcement", "One-time notice when the app opens", Icons.Rounded.Campaign, AdminColors.RedBright, listOf(
        PField("title", FType.TEXT, "Title"), PField("message", FType.AREA, "Message"),
        PField("buttonText", FType.TEXT, "Button text"), PField("buttonUrl", FType.TEXT, "Button link"),
        PField("id", FType.TEXT, "Announcement ID")
    )),
    PopupDef("audioDubs", "Audio & Dubs section", "Language cards on every title page", Icons.Rounded.Headphones, Color(0xFFA78BFA), listOf(
        PField("title", FType.TEXT, "Section title")
    ))
)

@Composable
private fun PopupsScreen(page: AdminPage, cs: ConfigState, store: AdminStore, team: TeamAdmin, onGo: (AdminPage) -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 100.dp)) {
        SectionTitle("", if (cs.ref == "new") "First time: tap one, turn it on, then Publish" else page.hint)
        when {
            cs.config == null && cs.loading -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AdminColors.Red, strokeWidth = 2.dp)
            }
            cs.config == null -> GlassCard(Modifier.padding(16.dp).fillMaxWidth()) {
                Text("Couldn't load settings", color = AdminColors.Text, fontWeight = FontWeight.Bold)
                Text(cs.error, color = AdminColors.Muted, fontSize = 13.sp)
            }
            else -> androidx.compose.runtime.key(cs.tick) {
                @Composable
                fun PopupCard(def: PopupDef) {
                    val obj = cs.section(def.key)
                    var enabled by remember { mutableStateOf(obj.optBoolean("enabled", def.key in setOf("audioDubs", "plans", "premiumSystem"))) }
                    SheetCard(def.icon, def.tint, def.title, def.desc, trailing = { StatusChip(enabled) }) {
                        ToggleRow(if (enabled) "ON — showing to users" else "OFF — hidden", null, enabled) {
                            enabled = it; obj.put("enabled", it); cs.changed()
                        }
                        def.fields.forEach { f -> PopupField(obj, f) { cs.changed() } }
                    }
                }
                when (page) {
                    AdminPage.PREMIUM -> {
                        POPUPS.filter { it.key == "plans" || it.key == "premiumSystem" }.forEach { PopupCard(it) }
                        if (store.can("premium")) PremiumCodesSection(team)
                        if (store.can("popups")) POPUPS.filter { it.key == "premium" }.forEach { PopupCard(it) }
                    }
                    AdminPage.ADS -> {
                        SponsoredEditor(cs.section("sponsored")) { cs.changed() }
                        AdsEditor(cs.section("ads")) { cs.changed() }
                    }
                    AdminPage.LINKS -> {
                        PosterDirectLinkCard(cs.section("posterLink")) { cs.changed() }
                        if (AdminPage.NEW.allowed(store)) GlassCard(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
                            Text("One poster's own link", color = AdminColors.Text, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            Text("Open New uploads, find the title and tap Edit. The link you write there is only for that poster.", color = AdminColors.Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(12.dp))
                            SecondaryButton("Pick a title", Modifier.fillMaxWidth(), icon = Icons.Rounded.Search) { onGo(AdminPage.NEW) }
                        }
                    }
                    else -> {
                        POPUPS.filter { it.key != "plans" && it.key != "premiumSystem" && it.key != "premium" }.forEach { PopupCard(it) }
                        UpdatePageCard(cs.section("")) { cs.changed() }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupField(obj: JSONObject, f: PField, onChanged: () -> Unit) {
    when (f.type) {
        FType.SWITCH -> {
            var checked by remember { mutableStateOf(obj.optBoolean(f.key, f.default)) }
            ToggleRow(f.label, null, checked) { checked = it; obj.put(f.key, it); onChanged() }
        }
        FType.LIST -> {
            val initial = obj.optJSONArray(f.key)?.let { a -> List(a.length()) { a.optString(it) }.joinToString(",") } ?: ""
            var text by remember { mutableStateOf(initial) }
            AdminField(f.label, text, {
                text = it
                obj.put(f.key, JSONArray(it.split(",").map { s -> s.trim() }.filter { s -> s.isNotBlank() }))
                onChanged()
            })
        }
        FType.NUMBER -> {
            var text by remember { mutableStateOf(if (obj.has(f.key)) obj.optInt(f.key).toString() else "") }
            AdminField(f.label, text, {
                text = it.filter { c -> c.isDigit() }
                obj.put(f.key, text.toIntOrNull() ?: 0)
                onChanged()
            }, number = true)
        }
        FType.TEXT, FType.AREA -> {
            var text by remember { mutableStateOf(obj.optString(f.key)) }
            AdminField(f.label, text, { text = it; obj.put(f.key, it); onChanged() }, singleLine = f.type == FType.TEXT)
        }
    }
}

// =============================================================== system

@Composable
private fun SystemScreen(page: AdminPage, store: AdminStore, api: WorkerApi, cs: ConfigState, team: TeamAdmin, onLogout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 100.dp)) {
        if (page.hint.isNotBlank()) SectionTitle("", page.hint)
        if (cs.config != null) {
            androidx.compose.runtime.key(cs.tick) {
                val m = cs.section("maintenance")
                var mOn by remember { mutableStateOf(m.optBoolean("enabled")) }
                var mMsg by remember { mutableStateOf(m.optString("message")) }
                if (page == AdminPage.CONTROL) SheetCard(Icons.Rounded.Build, Color(0xFFFB923C), "Maintenance mode", "Blocks the app with a message", trailing = { StatusChip(mOn) }) {
                    ToggleRow("Turn on maintenance", null, mOn) { mOn = it; m.put("enabled", it); cs.changed() }
                    AdminField("Message", mMsg, { mMsg = it; m.put("message", it); cs.changed() }, singleLine = false)
                }
                val root = cs.section("")
                var minVer by remember { mutableStateOf(root.optInt("minVersionCode", 0).toString()) }
                if (page == AdminPage.CONTROL) SheetCard(Icons.Rounded.SystemUpdate, Color(0xFF60A5FA), "Force update", "Phones below this build must update (0 = off)") {
                    AdminField("Minimum build number", minVer, {
                        minVer = it.filter { c -> c.isDigit() }
                        root.put("minVersionCode", minVer.toIntOrNull() ?: 0)
                        cs.changed()
                    }, number = true)
                }
                // Server 2: link of the extra content worker (worker/server2-worker.js)
                var s2 by remember { mutableStateOf(root.optString("server2Url", "")) }
                if (page == AdminPage.CONTROL) SectionTitle("Website", "cinedor.netlify.app")
                if (page == AdminPage.CONTROL) WebsiteCard(store, cs)
                // Server 1: the Cinedor API on PHP hosting (cinedor-api-php folder). Tried before the Cloudflare worker.
                var s1 by remember { mutableStateOf(root.optString("server1Url", "")) }
                var s1Key by remember { mutableStateOf(root.optString("server1Key", "")) }
                if (page == AdminPage.SERVERS) SheetCard(Icons.Rounded.Dns, Color(0xFF60A5FA), "Server 1 (Cinedor API)", "Your Cinedor API link (PHP hosting), e.g. https://api.yoursite.com. Empty = the old Cloudflare worker only") {
                    AdminField("https://api.yoursite.com", s1, {
                        s1 = it.trim()
                        root.put("server1Url", s1)
                        cs.changed()
                    })
                    AdminField("API key (only if you set keys in config.php)", s1Key, {
                        s1Key = it.trim()
                        root.put("server1Key", s1Key)
                        cs.changed()
                    })
                }
                // Cinedor API (the worker with the control panel at /admin): Cinedor 2-5 go through it first.
                var apiUrl by remember { mutableStateOf(root.optString("apiUrl", "")) }
                var apiKey by remember { mutableStateOf(root.optString("apiKey", "")) }
                if (page == AdminPage.SERVERS) SheetCard(Icons.Rounded.Dns, Color(0xFFE50914), "Cinedor API", "The app asks Cinedor 2, 3, 4 and 5 through this API (servers' own links stay as backups). Empty = off.") {
                    AdminField("https://….workers.dev", apiUrl, {
                        apiUrl = it.trim()
                        root.put("apiUrl", apiUrl)
                        cs.changed()
                    })
                    AdminField("API key (made in the API's control panel)", apiKey, {
                        apiKey = it.trim()
                        root.put("apiKey", apiKey)
                        cs.changed()
                    }, password = true)
                }
                if (page == AdminPage.SERVERS) SheetCard(Icons.Rounded.Dns, Color(0xFF34D399), "Server 2", "Worker links, separated by commas — the first is used, the rest are backups") {
                    AdminField("https://main.workers.dev, https://backup.workers.dev", s2, {
                        s2 = it.trim()
                        root.put("server2Url", s2)
                        cs.changed()
                    })
                }
                if (page == AdminPage.API) ApiServersEditor(root) { cs.changed() }
                if (page == AdminPage.COMMUNITY) CommunityEditor(root) { cs.changed() }
                // The other servers (shown in the app as Cinedor 3 to 7): their links and an on / off switch each.
                var srvTick by remember { mutableIntStateOf(0) }
                val serversOn = remember(cs.tick) { root.optJSONObject("serversOn") ?: JSONObject().also { root.put("serversOn", it) } }
                var s3 by remember { mutableStateOf(root.optString("server3Url", "")) }
                var s4 by remember { mutableStateOf(root.optString("server4Url", "")) }
                var s5 by remember { mutableStateOf(root.optString("server5Url", "")) }
                var s6 by remember { mutableStateOf(root.optString("server6Url", "")) }
                var s7 by remember { mutableStateOf(root.optString("server7Url", "")) }
                if (page == AdminPage.SERVERS) SheetCard(Icons.Rounded.Dns, Color(0xFFF59E0B), "More servers", "Turn a server off to hide all of its titles and links on every phone. Tap Publish after changing.") {
                    listOf(
                        Triple("server3", "Cinedor 4 (MovieNest)", true),
                        Triple("server4", "Cinedor 3 (bdhdmusic23)", false),
                        Triple("server5", "Cinedor 5 (rtally)", false),
                        Triple("server6", "Cinedor 6 (FilmSoo)", true),
                        Triple("server7", "Cinedor 7 (FMXBD)", true)
                    ).forEach { (key, label, byDefault) ->
                        val on = remember(srvTick, cs.tick) { serversOn.optBoolean(key, byDefault) }
                        ToggleRow(label, if (on) "On" else "Off", checked = on, onChange = {
                            serversOn.put(key, it)
                            cs.changed()
                            srvTick++
                        })
                    }
                    Spacer(Modifier.height(8.dp))
                    AdminField("Cinedor 4 worker link (empty = built-in)", s3, {
                        s3 = it.trim()
                        root.put("server3Url", s3)
                        cs.changed()
                    })
                    AdminField("Cinedor 3 site links, comma separated (empty = built-in)", s4, {
                        s4 = it.trim()
                        root.put("server4Url", s4)
                        cs.changed()
                    })
                    AdminField("Cinedor 5 site links, comma separated (empty = built-in)", s5, {
                        s5 = it.trim()
                        root.put("server5Url", s5)
                        cs.changed()
                    })
                    AdminField("Cinedor 6 site links, comma separated (empty = built-in)", s6, {
                        s6 = it.trim()
                        root.put("server6Url", s6)
                        cs.changed()
                    })
                    AdminField("Cinedor 7 site links, comma separated (empty = built-in)", s7, {
                        s7 = it.trim()
                        root.put("server7Url", s7)
                        cs.changed()
                    })
                }
                // Live TV: link of an .m3u playlist that replaces the channel list inside the app
                var tvUrl by remember { mutableStateOf(root.optString("tvPlaylistUrl", "")) }
                if (page == AdminPage.TV) SheetCard(Icons.Rounded.LiveTv, Color(0xFFF87171), "Live TV playlist", ".m3u playlist link (leave empty = channels inside the app)") {
                    AdminField("https://…/channels.m3u", tvUrl, {
                        tvUrl = it.trim()
                        root.put("tvPlaylistUrl", tvUrl)
                        cs.changed()
                    })
                }
                // Live TV channels added one by one (e.g. Nagorik TV): shown first in the app's TV tab.
                var chTick by remember { mutableIntStateOf(0) }
                val chArr = remember(cs.tick, chTick) { root.optJSONArray("tvChannels") ?: JSONArray().also { root.put("tvChannels", it) } }
                var chName by remember { mutableStateOf("") }
                var chUrl by remember { mutableStateOf("") }
                var chLogo by remember { mutableStateOf("") }
                var chGroup by remember { mutableStateOf("") }
                var chReferer by remember { mutableStateOf("") }
                var chAgent by remember { mutableStateOf("") }
                if (page == AdminPage.TV) SheetCard(Icons.Rounded.LiveTv, Color(0xFFEF4444), "Custom TV channels", "Add any channel with its stream link (.m3u8). It shows first in the app's TV tab.") {
                    for (i in 0 until chArr.length()) {
                        val o = chArr.optJSONObject(i) ?: continue
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(o.optString("name"), color = AdminColors.Text, fontWeight = FontWeight.Bold)
                                Text(o.optString("url"), color = AdminColors.Muted, fontSize = 11.sp, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            TextButton(onClick = {
                                chArr.remove(i)
                                cs.changed()
                                chTick++
                            }) { Text("Remove", color = AdminColors.RedBright) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    AdminField("Channel name (e.g. Nagorik TV)", chName, { chName = it })
                    AdminField("Stream link (https://….m3u8)", chUrl, { chUrl = it.trim() })
                    AdminField("Logo link (optional)", chLogo, { chLogo = it.trim() })
                    AdminField("Group, e.g. News, Sports, Bangla (optional)", chGroup, { chGroup = it })
                    AdminField("Referer, if the stream needs one (optional)", chReferer, { chReferer = it.trim() })
                    AdminField("User-Agent, if the stream needs one (optional)", chAgent, { chAgent = it.trim() })
                    SecondaryButton("Add channel", Modifier.fillMaxWidth(), icon = Icons.Rounded.LiveTv) {
                        when {
                            chName.isBlank() -> Toast.makeText(context, "Write the channel name", Toast.LENGTH_SHORT).show()
                            !chUrl.startsWith("http") -> Toast.makeText(context, "Paste the stream link (starts with https://)", Toast.LENGTH_SHORT).show()
                            else -> {
                                chArr.put(JSONObject().put("name", chName.trim()).put("url", chUrl).put("logo", chLogo).put("enabled", true).apply {
                                    if (chGroup.isNotBlank()) put("group", chGroup.trim())
                                    if (chReferer.isNotBlank()) put("referer", chReferer)
                                    if (chAgent.isNotBlank()) put("userAgent", chAgent)
                                })
                                chName = ""; chUrl = ""; chLogo = ""; chGroup = ""; chReferer = ""; chAgent = ""
                                cs.changed()
                                chTick++
                                Toast.makeText(context, "Added — tap Publish to send it to every phone", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
                // Every channel of the app's TV tab with its link and logo: edit or hide any of them.
                if (page == AdminPage.TV) SheetCard(Icons.Rounded.LiveTv, Color(0xFFF59E0B), "All TV channels", "See every channel with its link and logo. Edit a link or logo, rename, or hide it.") {
                    TvChannelsEditor(root) { cs.changed() }
                }
                // Every app section: on = shown in the app, off = hidden on every phone.
                val sections = cs.section("sections")
                var secTick by remember { mutableIntStateOf(0) }
                if (page == AdminPage.SECTIONS) SheetCard(Icons.Rounded.Dashboard, Color(0xFF6366F1), "App sections", "Turn a section off to hide it on every phone. Tap Publish after changing.") {
                    listOf(
                        "explore" to "Explore tab (search)",
                        "tv" to "Live TV tab",
                        "shorts" to "Shorts tab",
                        "myList" to "My List tab",
                        "music" to "Music (in Me)",
                        "collections" to "K-Drama / C-Drama / Anime tiles (Me)",
                        "premium" to "Premium (Me)",
                        "downloads" to "Downloads (Me)",
                        "adult" to "18+ Zone (Me)",
                        "feedback" to "Feedback & help (Me)",
                        "ai" to "Cinedor Ai (Me)",
                        "picks" to "Cinedor Picks row (Home)",
                        "continueWatching" to "Continue Watching (Home)",
                        "newUploads" to "New uploads row (Home)",
                        "banglaLatest" to "Latest Bangla & Dubbed row (Home)",
                        "sports" to "Live sports row (Home)",
                        "snow" to "Winter snow (Home)"
                    ).forEach { (key, label) ->
                        val on = remember(secTick, cs.tick) { sections.optBoolean(key, true) }
                        ToggleRow(label, null, checked = on, onChange = {
                            sections.put(key, it)
                            cs.changed()
                            secTick++
                        })
                    }
                }
                // Songs for the app's Music section ("Cinedor picks", shown first).
                var muTick by remember { mutableIntStateOf(0) }
                val muArr = remember(cs.tick, muTick) { root.optJSONArray("musicTracks") ?: JSONArray().also { root.put("musicTracks", it) } }
                var muTitle by remember { mutableStateOf("") }
                var muArtist by remember { mutableStateOf("") }
                var muUrl by remember { mutableStateOf("") }
                var muCover by remember { mutableStateOf("") }
                // Subtitles from OpenSubtitles.com for videos that have none (then AI translates them).
                var osKey by remember { mutableStateOf(root.optString("openSubtitlesKey", "")) }
                if (page == AdminPage.SERVERS) SheetCard(Icons.Rounded.ClosedCaption, Color(0xFF38BDF8), "Online subtitles", if (osKey.isBlank()) "Off · add a free key to turn on" else "On · finds subtitles for videos without them") {
                    AdminField("OpenSubtitles API key", osKey, { osKey = it.trim(); root.put("openSubtitlesKey", osKey); cs.changed() })
                    Text(
                        "Free key: opensubtitles.com → sign up → open your profile → API consumers → New consumer → copy the API key. When a video has no subtitle, AI Translate finds one (Bangla first, else English) and translates it. Each phone can download a few subtitles a day for free.",
                        color = AdminColors.Muted, fontSize = 11.5.sp
                    )
                }
                if (page == AdminPage.MUSIC) SheetCard(Icons.Rounded.MusicNote, Color(0xFFE11D48), "Music songs", "Add your own songs (direct MP3 / stream link). They show first in the app's Music.") {
                    for (i in 0 until muArr.length()) {
                        val o = muArr.optJSONObject(i) ?: continue
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(o.optString("title"), color = AdminColors.Text, fontWeight = FontWeight.Bold)
                                Text(o.optString("artist").ifBlank { o.optString("url") }, color = AdminColors.Muted, fontSize = 11.sp, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            TextButton(onClick = {
                                muArr.remove(i)
                                cs.changed()
                                muTick++
                            }) { Text("Remove", color = AdminColors.RedBright) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    AdminField("Song name", muTitle, { muTitle = it })
                    AdminField("Artist (optional)", muArtist, { muArtist = it })
                    AdminField("Song link (https://….mp3)", muUrl, { muUrl = it.trim() })
                    AdminField("Cover picture link (optional)", muCover, { muCover = it.trim() })
                    SecondaryButton("Add song", Modifier.fillMaxWidth(), icon = Icons.Rounded.MusicNote) {
                        when {
                            muTitle.isBlank() -> Toast.makeText(context, "Write the song name", Toast.LENGTH_SHORT).show()
                            !muUrl.startsWith("http") -> Toast.makeText(context, "Paste the song link (starts with https://)", Toast.LENGTH_SHORT).show()
                            else -> {
                                muArr.put(JSONObject().put("title", muTitle.trim()).put("artist", muArtist.trim()).put("url", muUrl).put("cover", muCover).put("enabled", true))
                                muTitle = ""; muArtist = ""; muUrl = ""; muCover = ""
                                cs.changed()
                                muTick++
                                Toast.makeText(context, "Added — tap Publish to send it to every phone", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
                // YouTube Music: the official YouTube player in the app's Music section.
                var ytKey by remember { mutableStateOf(root.optString("youtubeApiKey", "")) }
                var plTick by remember { mutableIntStateOf(0) }
                val plArr = remember(cs.tick, plTick) { root.optJSONArray("musicPlaylists") ?: JSONArray().also { root.put("musicPlaylists", it) } }
                var plTitle by remember { mutableStateOf("") }
                var plLink by remember { mutableStateOf("") }
                if (page == AdminPage.MUSIC) SheetCard(Icons.Rounded.SmartDisplay, Color(0xFFFF0033), "YouTube Music", "Every song on YouTube in the app's Music, played with YouTube's own player.") {
                    AdminField("YouTube Data API key", ytKey, { ytKey = it.trim(); root.put("youtubeApiKey", ytKey); cs.changed() })
                    Text(
                        "Free key: console.cloud.google.com → new project → enable \"YouTube Data API v3\" → Credentials → Create API key. With the key the app shows top songs (Bangladesh, India…) and can search any song. Without a key only the playlists below play.",
                        color = AdminColors.Muted, fontSize = 11.5.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Playlists", color = AdminColors.Text, fontWeight = FontWeight.Bold)
                    for (i in 0 until plArr.length()) {
                        val o = plArr.optJSONObject(i) ?: continue
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(o.optString("title"), color = AdminColors.Text, fontWeight = FontWeight.Bold)
                                Text(o.optString("id"), color = AdminColors.Muted, fontSize = 11.sp, maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            }
                            TextButton(onClick = { plArr.remove(i); cs.changed(); plTick++ }) { Text("Remove", color = AdminColors.RedBright) }
                        }
                    }
                    AdminField("Playlist name (e.g. Top Bangla songs)", plTitle, { plTitle = it })
                    AdminField("YouTube playlist link (…?list=PL…)", plLink, { plLink = it.trim() })
                    SecondaryButton("Add playlist", Modifier.fillMaxWidth(), icon = Icons.Rounded.SmartDisplay) {
                        val id = Regex("[?&]list=([A-Za-z0-9_-]+)").find(plLink)?.groupValues?.get(1)
                            ?: plLink.takeIf { Regex("^[A-Za-z0-9_-]{10,}$").matches(it) }
                        when {
                            plTitle.isBlank() -> Toast.makeText(context, "Write the playlist name", Toast.LENGTH_SHORT).show()
                            id == null -> Toast.makeText(context, "Paste a YouTube playlist link (it has ?list= in it)", Toast.LENGTH_LONG).show()
                            else -> {
                                plArr.put(JSONObject().put("title", plTitle.trim()).put("id", id).put("enabled", true))
                                plTitle = ""; plLink = ""
                                cs.changed(); plTick++
                                Toast.makeText(context, "Added — tap Publish to send it to every phone", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
                // Accounts in the phone app (Google / email). Off = the app works as before, nobody loses anything.
                val login = cs.section("login")
                var loginOn by remember { mutableStateOf(login.optBoolean("enabled", false)) }
                var loginGoogle by remember { mutableStateOf(login.optBoolean("google", true)) }
                var loginEmail by remember { mutableStateOf(login.optBoolean("email", true)) }
                var loginNew by remember { mutableStateOf(login.optBoolean("signup", true)) }
                var loginPhones by remember { mutableStateOf(login.optInt("phones", 2).toString()) }
                var loginClient by remember { mutableStateOf(login.optString("googleClientId")) }
                val clientOk = loginClient.endsWith(".apps.googleusercontent.com")
                if (page == AdminPage.LOGIN) SheetCard(Icons.Rounded.ManageAccounts, Color(0xFF34D399), "Login system", "Sign-in on the Me page. The app always works without it.", trailing = { StatusChip(loginOn) }) {
                    ToggleRow("Login system", "Off hides sign-in. Saved lists are kept.", loginOn) { loginOn = it; login.put("enabled", it); cs.changed() }
                    ToggleRow("Google login", if (clientOk) null else "Needs the Web client ID below", loginGoogle) { loginGoogle = it; login.put("google", it); cs.changed() }
                    ToggleRow("Email login", null, loginEmail) { loginEmail = it; login.put("email", it); cs.changed() }
                    ToggleRow("New accounts", "Off = only people who already have an account can sign in", loginNew) { loginNew = it; login.put("signup", it); cs.changed() }
                    AdminField("Phones per account (1 to 10)", loginPhones, {
                        loginPhones = it.filter { c -> c.isDigit() }.take(2)
                        login.put("phones", (loginPhones.toIntOrNull() ?: 2).coerceIn(1, 10)); cs.changed()
                    }, number = true)
                    AdminField("Google Web client ID (….apps.googleusercontent.com)", loginClient, { loginClient = it.trim(); login.put("googleClientId", loginClient); cs.changed() })
                }
                // The short English line Cinedor says when a video starts.
                val voice = cs.section("voiceIntro")
                var voiceOn by remember { mutableStateOf(voice.optBoolean("enabled", true)) }
                var voiceText by remember { mutableStateOf(voice.optString("text", "This video is downloaded from Cinedor.vercel.app")) }
                var voiceMp3 by remember { mutableStateOf(voice.optString("audioUrl", "")) }
                if (page == AdminPage.BRAND) SheetCard(Icons.Rounded.RecordVoiceOver, Color(0xFFE11D48), "Cinedor voice", "Said once when a movie or episode starts (not on Live TV)") {
                    ToggleRow("Voice on", null, checked = voiceOn, onChange = { voiceOn = it; voice.put("enabled", it); cs.changed() })
                    AdminField("What it says (English)", voiceText, { voiceText = it.take(160); voice.put("text", voiceText.trim()); cs.changed() })
                    AdminField("MP3 link (optional, sounds most real)", voiceMp3, { voiceMp3 = it.trim(); voice.put("audioUrl", voiceMp3); cs.changed() })
                    Text(
                        "Without an MP3 the phone's most natural English voice reads the line. For a real human-like voice, make an MP3 with any AI voice site (or record it) and paste its direct link here.",
                        color = AdminColors.Muted, fontSize = 11.5.sp
                    )
                }
            }
        } else if (page != AdminPage.TEAM && page != AdminPage.SETTINGS) {
            GlassCard(Modifier.padding(16.dp).fillMaxWidth()) {
                Text(if (cs.loading) "Loading settings…" else cs.error, color = AdminColors.Muted)
            }
        }

        if (page == AdminPage.SETTINGS) SheetCard(Icons.Rounded.Settings, Color(0xFF94A3B8), "Notification server", "Cloudflare Worker for pushes and poster uploads") {
            ConnectionFields(store)
            Spacer(Modifier.height(10.dp))
            SecondaryButton("Test notification server", Modifier.fillMaxWidth(), icon = Icons.Rounded.CloudDone) {
                scope.launch {
                    val ok = api.health()
                    Toast.makeText(context, if (ok) "Worker is online " else "Can't reach the worker", Toast.LENGTH_SHORT).show()
                }
            }
        }

        if (page == AdminPage.TEAM && store.isAdmin) TeamSection(team)

        if (page == AdminPage.SETTINGS) SectionTitle("Account")
        if (page == AdminPage.SETTINGS) GlassCard(Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LogoMark(44)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(store.email.ifBlank { "Admin" }, color = AdminColors.Text, fontWeight = FontWeight.Bold)
                    Text("Cinedor Admin ${AdminUpdater.currentVersionName} · updates itself", color = AdminColors.Muted, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton("Log out", Modifier.fillMaxWidth(), icon = Icons.Rounded.Logout) { onLogout() }
        }
    }
}

// =============================================================== new uploads

private data class NewEntry(
    val item: PosterItem,
    val server: Int,
    val servers: Set<Int> = setOf(server),
    /** The title as the server gives it (before the admin's edits): edits and "seen" use this. */
    val raw: PosterItem = item
) {
    val key: String get() = AdminWatch.newKey(raw, server)
    val isSeries: Boolean get() = item.type == "Series" || item.type.contains("tv", true)
}

private fun agoText(ms: Long?): String {
    if (ms == null || ms <= 0L) return "today"
    val m = (System.currentTimeMillis() - ms) / 60_000L
    return when {
        m < 1 -> "just now"
        m < 60 -> "${m}m ago"
        m < 24 * 60 -> "${m / 60}h ago"
        else -> "${m / (24 * 60)}d ago"
    }
}

private val ServerBlue = Color(0xFF3B82F6)
private val ServerGreen = Color(0xFF10B981)
private val Violet = Color(0xFF8B5CF6)

private fun serverColor(n: Int): Color = when (n) {
    1 -> ServerBlue
    2 -> ServerGreen
    3 -> Color(0xFFF59E0B)
    4 -> Color(0xFF14B8A6)
    5 -> Color(0xFFA855F7)
    6 -> Color(0xFFEC4899)
    7 -> Color(0xFFF97316)
    else -> Color(0xFF64748B)
}

/** One row of pills, a pill for each server; it slides when there are many. [count] null = no "All" and no numbers. */
@Composable
private fun ServerPicker(servers: List<TitleServer>, picked: Int, count: ((Int) -> Int)?, modifier: Modifier = Modifier, onPick: (Int) -> Unit) {
    Row(
        modifier.liquidGlass(RoundedCornerShape(50)).padding(4.dp).clip(RoundedCornerShape(50)).horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ((if (count != null) listOf(TitleServer(0, "All")) else emptyList()) + servers).forEach { s ->
            val on = s.n == picked
            Row(
                Modifier.height(40.dp)
                    .then(if (on) Modifier.whiteGlass(RoundedCornerShape(50)) else Modifier.clip(RoundedCornerShape(50)))
                    .clickable { onPick(s.n) }.padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.name, color = if (on) Color.Black else AdminColors.Muted, fontSize = 12.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                if (count != null) {
                    Spacer(Modifier.width(6.dp))
                    Text(count(s.n).toString(), color = if (on) Color(0x99000000) else AdminColors.Muted.copy(alpha = 0.7f), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * The newest titles of every server that is on (18+ ones only in Waiting):
 * a big banner for the newest title, then a poster grid. Each title has one-tap buttons to
 * send it as a notification to every phone or show it as a popup in the app.
 */
@Composable
private fun NewUploadsScreen(store: AdminStore, api: WorkerApi, cs: ConfigState, repo: ConfigRepo, openTitle: NewEntry? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("cinedor_admin_new", android.content.Context.MODE_PRIVATE) }
    val seenBefore = remember { prefs.getStringSet("seen", emptySet()).orEmpty().toSet() }
    var firstSeen by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    var entries by remember { mutableStateOf<List<NewEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var server by remember { mutableIntStateOf(0) } // 0 = all
    val servers = TitleServers.on(cs.config)
    // Older titles, page by page: how far each server was read, and which have no more.
    val pages = remember { androidx.compose.runtime.mutableStateMapOf<Int, Int>() }
    val ended = remember { androidx.compose.runtime.mutableStateMapOf<Int, Boolean>() }
    var loadingMore by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf("all") }
    // Opened from a new-title alert or the notification box: that title's card shows straight away.
    var selected by remember(openTitle) { mutableStateOf(openTitle) }
    var busy by remember { mutableStateOf(false) }
    var confirmNotify by remember { mutableStateOf(false) }
    var confirmPopup by remember { mutableStateOf(false) }
    // Editable text of the notification / popup before it is sent.
    var editTitle by remember { mutableStateOf("") }
    var editBody by remember { mutableStateOf("") }
    var editButton by remember { mutableStateOf("Watch now") }
    // Edit poster / name / story, hide a title, and search any title by name.
    var editing by remember { mutableStateOf<NewEntry?>(null) }
    var savingEdit by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(true) } // the search box is always there now
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<NewEntry>>(emptyList()) }

    LaunchedEffect(query, cs.config) {
        val q = query.trim()
        if (q.length < 2) { results = emptyList(); searching = false; return@LaunchedEffect }
        searching = true
        kotlinx.coroutines.delay(450)
        fun show(by: Map<Int, List<PosterItem>>) {
            val found = inTurns(by.map { (n, l) -> l.map { NewEntry(it, n) } })
            results = found.groupBy { it.key }.values.map { same -> same.first().copy(servers = same.map { it.server }.toSet()) }
        }
        // Server 1 and 2 answer first; the others follow when the slowest one is done.
        val quick = launch { runCatching { TitleSource.now.quick(cs.config, q) }.getOrNull()?.let { show(it) } }
        val all = runCatching { TitleSource.now.search(cs.config, q) }.getOrDefault(emptyMap())
        quick.cancel()
        if (all.isNotEmpty() || results.isEmpty()) show(all)
        searching = false
    }

    fun saveEdit(e: NewEntry, edit: JSONObject?, pin: Boolean) {
        val cfg = cs.config
        if (cfg == null) {
            Toast.makeText(context, "Settings are still loading", Toast.LENGTH_SHORT).show()
            return
        }
        val all = cfg.optJSONObject("titleEdits") ?: JSONObject().also { cfg.put("titleEdits", it) }
        val k = TitleEdits.key(e.raw.title)
        if (edit == null) all.remove(k) else all.put(k, edit)
        val wasPinned = TitleEdits.isPinned(cfg, e.raw.title)
        if (pin || wasPinned) {
            TitleEdits.setPinned(cfg, e.raw, TitleEdits.apply(cfg, e.raw), edit?.optString("caption").orEmpty(), pin)
        }
        savingEdit = true
        scope.launch {
            runCatching { repo.save(cfg.toString(2)) }
                .onSuccess {
                    cs.dirty = false
                    cs.tick++
                    Toast.makeText(
                        context,
                        when {
                            edit?.optBoolean("hidden") == true -> "Removed from the app"
                            pin && !wasPinned -> "Pinned on Home in every phone"
                            !pin && wasPinned -> "Unpinned"
                            edit == null -> "Back to the original"
                            else -> "Saved. Phones show it after they refresh"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                    editing = null
                }
                .onFailure { Toast.makeText(context, it.message ?: "Couldn't save", Toast.LENGTH_LONG).show() }
            savingEdit = false
        }
    }
    val canEdit = store.can("titles")

    /** Pin to the top of the app's Home / put in the big poster slider (one tap, saved at once). */
    fun toggleList(e: NewEntry, list: String) {
        val cfg = cs.config
        if (cfg == null) {
            Toast.makeText(context, "Settings are still loading", Toast.LENGTH_SHORT).show()
            return
        }
        if (savingEdit) return
        val on = !TitleEdits.isListed(cfg, list, e.raw.title)
        TitleEdits.setListed(
            cfg, list, e.raw, TitleEdits.apply(cfg, e.raw),
            TitleEdits.of(cfg, e.raw.title)?.optString("caption").orEmpty(), on
        )
        savingEdit = true
        scope.launch {
            runCatching { repo.save(cfg.toString(2)) }
                .onSuccess {
                    cs.dirty = false
                    cs.tick++
                    Toast.makeText(
                        context,
                        when {
                            list == "pinned" && on -> "Pinned: shows first in the app"
                            list == "pinned" -> "Unpinned"
                            on -> "Added to the poster carousel"
                            else -> "Removed from the poster carousel"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                }
                .onFailure {
                    // Undo the local change when saving failed.
                    TitleEdits.setListed(cfg, list, e.raw, e.raw, "", !on)
                    Toast.makeText(context, it.message ?: "Couldn't save", Toast.LENGTH_LONG).show()
                }
            savingEdit = false
        }
    }
    /** The next page of the chosen server, or of all of them. */
    fun loadMore() {
        if (loadingMore || loading) return
        val ask = (if (server == 0) servers.map { it.n } else listOf(server)).filter { it !in ended }
        loadingMore = true
        scope.launch {
            val got = kotlinx.coroutines.coroutineScope {
                ask.map { n -> async { n to runCatching { TitleSource.now.page(cs.config, n, (pages[n] ?: 1) + 1) }.getOrDefault(emptyList()) } }.map { it.await() }
            }
            got.forEach { (n, l) -> if (l.isEmpty()) ended[n] = true else pages[n] = (pages[n] ?: 1) + 1 }
            val older = got.map { (n, l) -> l.map { NewEntry(it, n) } }.let { inTurns(it) }.groupBy { it.key }
            // A title that is there already only gets the badge of the other server.
            val had = entries.map { e -> older[e.key]?.let { same -> e.copy(servers = e.servers + same.map { it.server }) } ?: e }
            val keys = entries.map { it.key }.toSet()
            entries = had + older.filterKeys { it !in keys }.values.map { same -> same.first().copy(servers = same.map { it.server }.toSet()) }
            loadingMore = false
        }
    }
    fun isPinnedE(e: NewEntry) = TitleEdits.isPinned(cs.config, e.raw.title)
    fun inCarouselE(e: NewEntry) = TitleEdits.inCarousel(cs.config, e.raw.title)

    LaunchedEffect(reloadTick, cs.config) {
        loading = true
        val interleaved = runCatching { TitleSource.now.newest(cs.config) }.getOrDefault(emptyMap())
            .map { (n, l) -> l.map { NewEntry(it, n) } }.let { inTurns(it) }
        pages.clear()
        ended.clear()
        // One card per title: a title on many servers (or under two addresses) shows once,
        // with the badge of each server.
        val mixed = interleaved.groupBy { it.key }.values.map { same ->
            same.first().copy(servers = same.map { it.server }.toSet())
        }
        AdminWatch.rememberFirstSeen(context, mixed.map { it.key })
        firstSeen = AdminWatch.firstSeen(context)
        // Not seen in this tab yet first, then the most recently noticed.
        entries = mixed.sortedWith(compareBy<NewEntry> { if (it.key in seenBefore) 1 else 0 }.thenByDescending { firstSeen[it.key] ?: 0L })
        loading = false
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            val keys = (seenBefore + entries.map { it.key }).toList().takeLast(4000).toSet()
            prefs.edit().putStringSet("seen", keys).apply()
        }
    }

    @Suppress("UNUSED_VARIABLE") val editsVersion = cs.tick // re-read the edits after a save
    val searchMode = searchOpen && query.trim().length >= 2
    val pinnedList = if (kind == "pinned") {
        (TitleEdits.listed(cs.config, "pinned") + TitleEdits.listed(cs.config, "carousel"))
            .map { NewEntry(it, it.serverNumber()) }
            .distinctBy { it.key }
    } else emptyList()
    val shown = (if (searchMode) results else if (kind == "pinned") pinnedList else entries)
        .map { it.copy(item = TitleEdits.apply(cs.config, it.raw)) }
        // Pinned titles first, like in the app.
        .sortedBy { if (TitleEdits.isPinned(cs.config, it.raw.title)) 0 else 1 }
        .filter { e ->
        (server == 0 || server in e.servers) &&
            when (kind) {
                "movie" -> !e.isSeries
                "series" -> e.isSeries
                else -> true // "all" and "pinned"
            }
    }
    val freshCount = entries.count { it.key !in seenBefore }

    fun titleOf(e: NewEntry): String =
        e.item.title + (if (e.item.year.isNotBlank() && e.item.year !in e.item.title) " (${e.item.year})" else "")
    fun bodyOf(e: NewEntry): String =
        e.item.overview.take(140).let { if (e.item.overview.length > 140) it.trimEnd() + "…" else it }
            .ifBlank { "New on Cinedor — tap to watch now!" }
    fun askNotify(e: NewEntry) {
        if (!store.can("notify")) return
        if (store.workerUrl.isBlank()) {
            Toast.makeText(context, "Set the notification server in Menu › Settings first", Toast.LENGTH_LONG).show()
            return
        }
        selected = e
        editTitle = titleOf(e)
        editBody = bodyOf(e)
        confirmNotify = true
    }
    fun askPopup(e: NewEntry) {
        if (!store.can("popups")) return
        if (cs.config == null) {
            Toast.makeText(context, "Settings are still loading", Toast.LENGTH_SHORT).show()
            return
        }
        selected = e
        editTitle = titleOf(e)
        editBody = bodyOf(e)
        editButton = "Watch now"
        confirmPopup = true
    }

    val full = androidx.compose.foundation.lazy.grid.GridItemSpan(3)
    androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
        columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(3),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 170.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Header: a status line and three big numbers on bare black (no card).
        item(span = { full }) {
            Column(Modifier.padding(horizontal = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(8.dp).clip(CircleShape)
                            .background(if (loading) AdminColors.Muted else if (freshCount > 0) AdminColors.Red else AdminColors.Green)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (loading) "Checking every server…" else if (freshCount > 0) "$freshCount new since you last looked" else "You're all caught up",
                        color = AdminColors.Muted, fontSize = 12.5.sp
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "TOTAL" to entries.size.toString(),
                        "NEW" to freshCount.toString(),
                        "SERVERS" to servers.count { s -> entries.any { s.n in it.servers } }.toString()
                    ).forEach { (label, value) ->
                        Column(Modifier.weight(1f).solidGlass(RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                            Text(label, color = AdminColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                            Text(value, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 26.sp)
                        }
                    }
                }
            }
        }
        // Filters
        item(span = { full }) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val from = if (searchMode) results else entries
                    ServerPicker(servers, server, { n -> if (n == 0) from.size else from.count { n in it.servers } }, Modifier.weight(1f)) { server = it }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(48.dp).liquidGlass(CircleShape).clickable { if (!loading) reloadTick++ },
                        contentAlignment = Alignment.Center
                    ) {
                        if (loading) androidx.compose.material3.CircularProgressIndicator(color = AdminColors.Text, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        else Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = AdminColors.Text, modifier = Modifier.size(20.dp))
                    }
                }
                SegmentedBar {
                    Seg("All", kind == "all") { kind = "all" }
                    Seg("Movies", kind == "movie", icon = Icons.Rounded.Movie) { kind = "movie" }
                    Seg("Series", kind == "series", icon = Icons.Rounded.Tv) { kind = "series" }
                    Seg("Pinned", kind == "pinned", icon = Icons.Rounded.PushPin) { kind = "pinned" }
                }
                if (searchOpen) {
                    AdminField("Search any title", query, { query = it.take(80) }, leading = Icons.Rounded.Search)
                    Text(
                        when {
                            query.trim().length < 2 -> "Type a name: every server is searched. Tap a poster to edit it."
                            searching -> "Searching every server…"
                            else -> "${shown.size} found"
                        },
                        color = AdminColors.Muted, fontSize = 12.sp
                    )
                }
            }
        }
        if (searchMode) {
            if (shown.isEmpty() && !searching) {
                item(span = { full }) {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Text("Nothing found for \"${query.trim()}\"", color = AdminColors.Text, fontWeight = FontWeight.Bold)
                        Text("Try a shorter name or another spelling.", color = AdminColors.Muted, fontSize = 12.sp)
                    }
                }
            }
            items(shown.size, key = { "q_" + shown[it].key }) { i ->
                val e = shown[i]
                NewPosterCard(
                    e = e,
                    isNew = false,
                    ago = e.item.year.ifBlank { "" },
                    canNotify = store.can("notify"),
                    canPopup = store.can("popups"),
                    canEdit = canEdit,
                    hidden = TitleEdits.isHidden(cs.config, e.raw.title),
                    pinned = TitleEdits.isPinned(cs.config, e.raw.title),
                    carousel = TitleEdits.inCarousel(cs.config, e.raw.title),
                    onOpen = { selected = e },
                    onNotify = { askNotify(e) },
                    onPopup = { askPopup(e) },
                    onEdit = { editing = e },
                    onPin = { toggleList(e, "pinned") },
                    onCarousel = { toggleList(e, "carousel") }
                )
            }
        } else if (loading && entries.isEmpty()) {
            item(span = { full }) {
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.CircularProgressIndicator(color = AdminColors.RedBright)
                }
            }
        } else if (shown.isEmpty()) {
            item(span = { full }) {
                GlassCard(Modifier.fillMaxWidth()) {
                    val silent = server != 0 && !TitleServers.canList(cs.config, server)
                    Text(if (silent) "${TitleServers.name(cs.config, server)} has no new list link" else "Nothing new here right now.", color = AdminColors.Text, fontWeight = FontWeight.Bold)
                    Text(if (silent) "Add it in API servers to see its titles here." else "New movies and series show up here as soon as they're added.", color = AdminColors.Muted, fontSize = 12.sp)
                }
            }
        } else {
            // Banner: the newest title
            val hero = shown.first()
            item(span = { full }, key = "hero_" + hero.key) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .shadow(18.dp, RoundedCornerShape(24.dp), ambientColor = AdminColors.Red, spotColor = AdminColors.Red)
                        .clip(RoundedCornerShape(24.dp))
                        .background(AdminColors.Card)
                        .clickable { selected = hero }
                ) {
                    coil.compose.AsyncImage(
                        model = hero.item.backdrop.ifBlank { hero.item.poster },
                        contentDescription = hero.item.title,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color(0x33000000), 1f to Color(0xEE0B0710))
                        )
                    )
                    Row(Modifier.align(Alignment.TopStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Pill(if (hero.key !in seenBefore) "NEW" else "LATEST", AdminColors.Red)
                        hero.servers.sorted().forEach { sv -> Pill(TitleServers.name(cs.config, sv), serverColor(sv)) }
                        Pill(agoText(firstSeen[hero.key]), Color.Black.copy(alpha = 0.55f))
                    }
                    Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                        Text(
                            hero.item.title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp, maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            (if (hero.isSeries) "Series" else "Movie") + if (hero.item.year.isNotBlank()) " · ${hero.item.year}" else "",
                            color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            if (canEdit) ActionPill(if (isPinnedE(hero)) "Pinned" else "Pin", Icons.Rounded.PushPin, if (isPinnedE(hero)) Violet else Color(0xFF475569)) { toggleList(hero, "pinned") }
                            if (canEdit) ActionPill(if (inCarouselE(hero)) "In carousel" else "Carousel", Icons.Rounded.ViewCarousel, if (inCarouselE(hero)) ServerBlue else Color(0xFF475569)) { toggleList(hero, "carousel") }
                            if (store.can("notify")) ActionPill("Notify", Icons.Rounded.NotificationsActive, AdminColors.Red) { askNotify(hero) }
                            if (store.can("popups")) ActionPill("Popup", Icons.Rounded.Widgets, Violet) { askPopup(hero) }
                            if (canEdit) ActionPill("Edit", Icons.Rounded.Edit, Color(0xFF475569)) { editing = hero }
                        }
                    }
                }
            }
            item(span = { full }) {
                Text("All new titles · ${shown.size}", color = AdminColors.Text, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp))
            }
            items(shown.size - 1, key = { shown[it + 1].key }) { i ->
                val e = shown[i + 1]
                NewPosterCard(
                    e = e,
                    isNew = e.key !in seenBefore,
                    ago = agoText(firstSeen[e.key]),
                    canNotify = store.can("notify"),
                    canPopup = store.can("popups"),
                    canEdit = canEdit,
                    hidden = TitleEdits.isHidden(cs.config, e.raw.title),
                    pinned = TitleEdits.isPinned(cs.config, e.raw.title),
                    carousel = TitleEdits.inCarousel(cs.config, e.raw.title),
                    onOpen = { selected = e },
                    onNotify = { askNotify(e) },
                    onPopup = { askPopup(e) },
                    onEdit = { editing = e },
                    onPin = { toggleList(e, "pinned") },
                    onCarousel = { toggleList(e, "carousel") }
                )
            }
            if (kind != "pinned" && (if (server == 0) servers.any { it.n !in ended } else server !in ended)) item(span = { full }, key = "more") {
                SecondaryButton(if (loadingMore) "Loading…" else "Load more", Modifier.fillMaxWidth(), icon = Icons.Rounded.ExpandMore) { loadMore() }
            }
        }
    }

    editing?.let { e ->
        TitleEditDialog(
            item = e.raw,
            current = TitleEdits.of(cs.config, e.raw.title),
            repo = repo,
            saving = savingEdit,
            pinnedNow = TitleEdits.isPinned(cs.config, e.raw.title),
            onSave = { edit, pin -> saveEdit(e, edit, pin) },
            onDismiss = { editing = null }
        )
    }

    // Details for a tapped title.
    val sel = selected
    if (sel != null && !confirmNotify && !confirmPopup) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { selected = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .solidGlass(RoundedCornerShape(26.dp))
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f)) {
                    coil.compose.AsyncImage(
                        model = sel.item.backdrop.ifBlank { sel.item.poster },
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to AdminColors.Card)))
                    Row(Modifier.align(Alignment.TopStart).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        sel.servers.sorted().forEach { sv -> Pill(TitleServers.name(cs.config, sv), serverColor(sv)) }
                        Pill(agoText(firstSeen[sel.key]), Color.Black.copy(alpha = 0.55f))
                    }
                }
                Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
                    Text(sel.item.title, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 20.sp)
                    Text(
                        (if (sel.isSeries) "Series" else "Movie") + if (sel.item.year.isNotBlank()) " · ${sel.item.year}" else "",
                        color = AdminColors.Muted, fontSize = 12.sp
                    )
                    if (sel.item.overview.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(sel.item.overview, color = AdminColors.Muted, fontSize = 13.sp, maxLines = 4, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(14.dp))
                    if (store.can("notify")) {
                        PrimaryButton("Send notification to everyone", Modifier.fillMaxWidth(), busy = busy, icon = Icons.Rounded.NotificationsActive) { askNotify(sel) }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (store.can("popups")) {
                        SecondaryButton("Show as popup in app", Modifier.fillMaxWidth(), icon = Icons.Rounded.Widgets) { askPopup(sel) }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (canEdit) {
                        SecondaryButton(
                            if (isPinnedE(sel)) "Unpin from the top" else "Pin to the top of the app",
                            Modifier.fillMaxWidth(), icon = Icons.Rounded.PushPin
                        ) { toggleList(sel, "pinned") }
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton(
                            if (inCarouselE(sel)) "Remove from poster carousel" else "Add to poster carousel",
                            Modifier.fillMaxWidth(), icon = Icons.Rounded.ViewCarousel
                        ) { toggleList(sel, "carousel") }
                        Spacer(Modifier.height(8.dp))
                        SecondaryButton("Edit poster, name or delete", Modifier.fillMaxWidth(), icon = Icons.Rounded.Edit) {
                            editing = sel
                            selected = null
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                    TextButton(onClick = { selected = null }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Close", color = AdminColors.Muted)
                    }
                }
            }
        }
    }

    if (sel != null && confirmNotify) {
        AlertDialog(
            onDismissRequest = { confirmNotify = false; selected = null },
            title = { Text("Send notification") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    coil.compose.AsyncImage(
                        model = sel.item.poster.ifBlank { sel.item.backdrop },
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.size(width = 72.dp, height = 108.dp).clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(Modifier.height(10.dp))
                    AdminField("Title", editTitle, { editTitle = it.take(80) })
                    AdminField("Message", editBody, { editBody = it.take(300) }, singleLine = false)
                    Text("Goes to every Cinedor user with this poster. Tapping it opens this title.", color = AdminColors.Muted, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = editTitle.isNotBlank(), onClick = {
                    confirmNotify = false
                    busy = true
                    val sendTitle = editTitle.trim()
                    val sendBody = editBody.trim()
                    scope.launch {
                        runCatching { api.send(sendTitle, sendBody, sel.item.poster, sel.item.appLink()) }
                            .onSuccess {
                                val arr = runCatching { JSONArray(store.historyJson()) }.getOrDefault(JSONArray())
                                val next = JSONArray().put(
                                    JSONObject().put("title", sendTitle).put("body", sendBody).put("image", sel.item.poster).put("at", System.currentTimeMillis())
                                )
                                for (i in 0 until minOf(arr.length(), 29)) next.put(arr.get(i))
                                store.saveHistory(next.toString())
                                Toast.makeText(context, "Sent to all phones", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show() }
                        busy = false
                        selected = null
                    }
                }) { Text("Send", color = AdminColors.RedBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmNotify = false; selected = null }) { Text("Cancel") } },
            containerColor = AdminColors.Card
        )
    }

    if (sel != null && confirmPopup) {
        AlertDialog(
            onDismissRequest = { if (!busy) { confirmPopup = false; selected = null } },
            title = { Text("Popup in app") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    coil.compose.AsyncImage(
                        model = sel.item.poster.ifBlank { sel.item.backdrop },
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.size(width = 72.dp, height = 108.dp).clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(Modifier.height(10.dp))
                    AdminField("Title", editTitle, { editTitle = it.take(80) })
                    AdminField("Message", editBody, { editBody = it.take(300) }, singleLine = false)
                    AdminField("Button text", editButton, { editButton = it.take(24) })
                    Text("Pops up with this poster when people open Cinedor. Turn it off any time in Popups.", color = AdminColors.Muted, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(enabled = !busy && editTitle.isNotBlank(), onClick = {
                    val sp = cs.section("spotlight")
                    sp.put("enabled", true)
                    sp.put("id", "spot-" + System.currentTimeMillis())
                    sp.put("title", editTitle.trim())
                    sp.put("message", editBody.trim())
                    sp.put("image", sel.item.poster)
                    sp.put("backdrop", sel.item.backdrop.ifBlank { sel.item.poster })
                    sp.put("buttonText", editButton.trim().ifBlank { "Watch now" })
                    sp.put("buttonUrl", sel.item.appLink())
                    val text = cs.config?.toString(2).orEmpty()
                    if (text.isBlank()) return@TextButton
                    busy = true
                    scope.launch {
                        runCatching { repo.save(text) }
                            .onSuccess {
                                cs.dirty = false
                                cs.tick++
                                Toast.makeText(context, "Popup is live", Toast.LENGTH_SHORT).show()
                                confirmPopup = false
                                selected = null
                            }
                            .onFailure { Toast.makeText(context, it.message ?: "Failed", Toast.LENGTH_LONG).show() }
                        busy = false
                    }
                }) { Text(if (busy) "Publishing…" else "Show popup", color = AdminColors.RedBright, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmPopup = false; selected = null }) { Text("Cancel") } },
            containerColor = AdminColors.Card
        )
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Text(
        text,
        color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.85f), color.copy(alpha = 0.6f))))
            .glassRim(RoundedCornerShape(50), 0.8f)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun ActionPill(text: String, icon: ImageVector, color: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .glassBubble(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.22f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun NewPosterCard(
    e: NewEntry,
    isNew: Boolean,
    ago: String,
    canNotify: Boolean,
    canPopup: Boolean,
    canEdit: Boolean = false,
    hidden: Boolean = false,
    pinned: Boolean = false,
    carousel: Boolean = false,
    onOpen: () -> Unit,
    onNotify: () -> Unit,
    onPopup: () -> Unit,
    onEdit: () -> Unit = {},
    onPin: () -> Unit = {},
    onCarousel: () -> Unit = {}
) {
    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .shadow(10.dp, RoundedCornerShape(18.dp))
                .clip(RoundedCornerShape(18.dp))
                .background(AdminColors.Card)
                .clickable(onClick = onOpen)
        ) {
            coil.compose.AsyncImage(
                model = e.item.poster.ifBlank { e.item.backdrop },
                contentDescription = e.item.title,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color(0xE6000000))))
            Row(Modifier.align(Alignment.TopStart).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                e.servers.sorted().take(4).forEach { sv ->
                    Text(
                        if (sv < 8) "S$sv" else "API",
                        color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Black,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(serverColor(sv))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (pinned) {
                Icon(
                    Icons.Rounded.PushPin, contentDescription = "Pinned", tint = Color.White,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Violet)
                        .padding(4.dp)
                        .size(13.dp)
                )
            }
            if (hidden) {
                Text(
                    "HIDDEN",
                    color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.Center)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            if (isNew) {
                Text(
                    "NEW",
                    color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Black,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(AdminColors.Red)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Column(Modifier.align(Alignment.BottomStart).padding(8.dp)) {
                Text(
                    e.item.title, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, lineHeight = 13.sp
                )
                Text((if (e.isSeries) "Series" else "Movie") + " · " + ago, color = Color.White.copy(alpha = 0.7f), fontSize = 9.5.sp)
            }
        }
        if (canNotify || canPopup || canEdit) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (canNotify) RoundAction(Icons.Rounded.NotificationsActive, AdminColors.Red, Modifier.weight(1f), onNotify)
                if (canPopup) RoundAction(Icons.Rounded.Widgets, Violet, Modifier.weight(1f), onPopup)
                if (canEdit) RoundAction(Icons.Rounded.Edit, Color(0xFF94A3B8), Modifier.weight(1f), onEdit)
            }
        }
        if (canEdit) {
            Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ToggleAction(Icons.Rounded.PushPin, "Pin", pinned, Violet, Modifier.weight(1f), onPin)
                ToggleAction(Icons.Rounded.ViewCarousel, "Slide", carousel, ServerBlue, Modifier.weight(1f), onCarousel)
            }
        }
    }
}

/** Pin / carousel button on a poster card: filled when it is on. */
@Composable
private fun ToggleAction(icon: ImageVector, label: String, on: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .height(28.dp)
            .clip(RoundedCornerShape(50))
            .background(if (on) color else color.copy(alpha = 0.16f))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = if (on) Color.White else color, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(3.dp))
        Text(label, color = if (on) Color.White else color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun RoundAction(icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(30.dp)
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.18f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(17.dp))
    }
}

// =============================================================== notification box

/** Every alert the admin app received: new titles with posters (save to Gallery, send again) and other alerts. */
@Composable
private fun InboxDialog(onClose: () -> Unit, onSend: (InboxEntry) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val boxItems = remember(tick) { AdminInbox.all(context) }
    var saving by remember { mutableStateOf<String?>(null) }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .background(AdminColors.Bg)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Notifications, contentDescription = null, tint = AdminColors.RedBright, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Notifications", color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 22.sp)
                    Text("${boxItems.size} saved · new titles, feedback, crashes", color = AdminColors.Muted, fontSize = 12.sp)
                }
                if (boxItems.isNotEmpty()) {
                    TextButton(onClick = { AdminInbox.clear(context); tick++ }) { Text("Clear", color = AdminColors.Muted) }
                }
                TopRoundButton(Icons.Rounded.Close, "Close", onClose)
            }
            if (boxItems.isEmpty()) {
                GlassCard(Modifier.padding(16.dp).fillMaxWidth()) {
                    Text("Nothing yet.", color = AdminColors.Text, fontWeight = FontWeight.Bold)
                    Text("New movies and series, feedback and crash reports appear here as they arrive.", color = AdminColors.Muted, fontSize = 12.sp)
                }
            }
            androidx.compose.foundation.lazy.LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(boxItems.size, key = { "${boxItems[it].at}_${boxItems[it].title}" }) { i ->
                    val e = boxItems[i]
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(AdminColors.Card)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (e.kind == "title" && (e.poster.isNotBlank() || e.backdrop.isNotBlank())) {
                            coil.compose.AsyncImage(
                                model = e.poster.ifBlank { e.backdrop },
                                contentDescription = e.title,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.size(width = 64.dp, height = 96.dp).clip(RoundedCornerShape(12.dp))
                            )
                        } else {
                            Box(
                                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(AdminColors.Red.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    if (e.title.contains("crash", true)) Icons.Rounded.Build else Icons.Rounded.Feedback,
                                    contentDescription = null, tint = AdminColors.RedBright, modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.title, color = AdminColors.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(e.text + " · " + agoText(e.at), color = AdminColors.Muted, fontSize = 11.5.sp, maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (e.kind == "title") {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Chip(if (saving == e.title) "Saving…" else "Save poster", false, icon = Icons.Rounded.Download) {
                                        if (saving != null) return@Chip
                                        saving = e.title
                                        scope.launch {
                                            val ok = AdminInbox.savePoster(context, e.poster.ifBlank { e.backdrop }, e.title)
                                            saving = null
                                            Toast.makeText(context, if (ok) "Saved to Gallery (Pictures/Cinedor)" else "Couldn't save the poster", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                    Chip("Send", false, icon = Icons.Rounded.NotificationsActive) { onSend(e) }
                                    Chip("", false, icon = Icons.Rounded.Close) { AdminInbox.remove(context, e); tick++ }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


/**
 * Website control (config "web"): what the poster cards on the website show, its servers and the
 * link of this Admin worker, which counts the website's views. Pins and captions come from the same
 * "Pin on Home" as the app. The top viewed titles are read from the worker.
 */
@Composable
private fun WebsiteCard(store: AdminStore, cs: ConfigState) {
    val scope = rememberCoroutineScope()
    val web = remember(cs.tick) { cs.section("web") }
    var tick by remember { mutableIntStateOf(0) }
    var statsUrl by remember(cs.tick) { mutableStateOf(web.optString("statsUrl", "")) }
    var top by remember { mutableStateOf<List<Pair<String, Int>>?>(null) }
    var topError by remember { mutableStateOf("") }
    var loadingTop by remember { mutableStateOf(false) }
    val base = statsUrl.trim().trimEnd('/').ifBlank { store.workerUrl }
    SheetCard(Icons.Rounded.Language, Color(0xFF22D3EE), "Website", "Poster badges, views, upload time and servers on the website. Tap Publish after changing.") {
        Text("Poster cards", color = AdminColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
        listOf(
            Triple("views", "Views", "How many people watched it on the website"),
            Triple("dates", "Upload time", "\"2 দিন আগে\" under the poster"),
            Triple("pinBadge", "Pinned badge", "Titles pinned with Pin on Home"),
            Triple("caption", "Caption", "The yellow text you write when pinning, e.g. Best Quality"),
            Triple("quality", "Quality badge", "WEB-DL, HDRip, 4K…"),
            Triple("rating", "IMDb rating", null),
            Triple("badges", "Language and type", "বাংলা ডাব, হিন্দি, মুভি, সিরিজ")
        ).forEach { (key, label, hint) ->
            val on = remember(tick, cs.tick) { web.optBoolean(key, true) }
            ToggleRow(label, hint, checked = on, onChange = { web.put(key, it); cs.changed(); tick++ })
        }
        Text("Servers on the website", color = AdminColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        val serversOn = remember(cs.tick) { cs.section("serversOn") }
        listOf(
            Triple("server1", "Cinedor 1 (MovieBox)", true),
            Triple("server4", "Cinedor 3 (download and watch)", false)
        ).forEach { (key, label, byDefault) ->
            val on = remember(tick, cs.tick) { serversOn.optBoolean(key, byDefault) }
            ToggleRow(label, "Same switch as the app", checked = on, onChange = { serversOn.put(key, it); cs.changed(); tick++ })
        }
        Text(
            "Cinedor 2 is always on. Cinedor 4 (MovieNest) can't play on a website, so it is not shown there.",
            color = AdminColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
        )
        // Phone app release time on the website's download page (countdown until then).
        var release by remember(cs.tick) { mutableStateOf(if (web.has("appRelease")) web.optString("appRelease") else "2026-12-16 13:30") }
        Text("Phone app release", color = AdminColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
        AdminField("Date and time, Bangladesh (2026-12-16 13:30). Empty = download now", release, {
            release = it.trim()
            web.put("appRelease", release)
            cs.changed()
        })
        val badRelease = release.isNotBlank() && !Regex("""\d{4}-\d{2}-\d{2} \d{1,2}:\d{2}""").matches(release)
        if (badRelease) Text("Write it like 2026-12-16 13:30 (24-hour time)", color = AdminColors.RedBright, fontSize = 12.sp)
        AdminField("View counter link (empty = this Admin worker)", statsUrl, {
            statsUrl = it.trim()
            web.put("statsUrl", statsUrl)
            cs.changed()
        })
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Most watched on the website", color = AdminColors.Text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(enabled = !loadingTop, onClick = {
                loadingTop = true
                topError = ""
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { http("$base/web/stats") } }
                    val j = r.getOrNull()?.takeIf { it.code in 200..299 }?.let { runCatching { JSONObject(it.body) }.getOrNull() }
                    if (j == null) {
                        topError = "The worker did not answer. Deploy the new worker file first."
                    } else {
                        val arr = j.optJSONArray("top") ?: JSONArray()
                        top = (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { it.optString("name").ifBlank { it.optString("k") } to it.optInt("n") } }
                    }
                    loadingTop = false
                }
            }) { Text(if (loadingTop) "Loading…" else "Load", color = AdminColors.RedBright) }
        }
        if (topError.isNotBlank()) Text(topError, color = AdminColors.RedBright, fontSize = 12.sp)
        top?.let { list ->
            if (list.isEmpty()) Text("No views yet.", color = AdminColors.Muted, fontSize = 13.sp)
            list.take(15).forEachIndexed { i, (name, n) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}.", color = AdminColors.Muted, fontSize = 13.sp, modifier = Modifier.width(28.dp))
                    Text(name, color = AdminColors.Text, fontSize = 13.5.sp, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(n.toString(), color = Color(0xFF22D3EE), fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }
            }
        }
    }
}
