package com.cinedor.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.ManageAccounts
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SpaceDashboard
import androidx.compose.material.icons.rounded.ToggleOn
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/** Every page of the admin app, in the order the side menu shows them. */
enum class AdminPage(val group: String, val label: String, val hint: String, val icon: ImageVector, val tint: Color) {
    DASHBOARD("Main", "Dashboard", "", Icons.Rounded.SpaceDashboard, Color(0xFFFF4D5A)),
    NEW("Main", "New uploads", "", Icons.Rounded.NewReleases, Color(0xFFF5C451)),
    WAITING("Main", "Waiting", "", Icons.Rounded.HourglassTop, Color(0xFFFF4D5A)),
    ULTRA("Main", "Cinedor Ultra", "", Icons.Rounded.HighQuality, Color(0xFFFF4D5A)),
    NOTIFY("Main", "Notifications", "", Icons.Rounded.NotificationsActive, Color(0xFFFB923C)),
    FEEDBACK("Main", "Feedback", "", Icons.Rounded.Forum, Color(0xFF38BDF8)),
    USERS("Main", "Users", "", Icons.Rounded.Groups, Color(0xFF34D399)),

    PREMIUM("Earn", "Premium", "Plans, codes and the gold popup", Icons.Rounded.WorkspacePremium, Color(0xFFFFB020)),
    ADS("Earn", "Ads & sponsored", "Banners on the app and posters in the Home slider", Icons.Rounded.Campaign, Color(0xFFE50914)),
    LINKS("Earn", "Poster links", "What a tap on a poster opens", Icons.Rounded.Link, Color(0xFF3B82F6)),

    POPUPS("App", "Popups", "Tap one to edit, then Publish", Icons.Rounded.Widgets, Color(0xFFA78BFA)),
    CONTROL("App", "App control", "Maintenance, updates and the website", Icons.Rounded.Build, Color(0xFFFB923C)),
    SECTIONS("App", "App sections", "Off hides the section on every phone", Icons.Rounded.ToggleOn, Color(0xFF818CF8)),
    SERVERS("App", "Servers", "Where the app gets its titles from", Icons.Rounded.Dns, Color(0xFF34D399)),
    API("App", "API servers", "Add a server with only a link and a key", Icons.Rounded.Api, Color(0xFF2DD4BF)),
    QUALITY("App", "Quality", "What plays first and what can be downloaded", Icons.Rounded.HighQuality, Color(0xFF60A5FA)),
    TV("App", "Live TV", "Playlist, your own channels and every channel", Icons.Rounded.LiveTv, Color(0xFFF87171)),
    MUSIC("App", "Music", "Songs and YouTube playlists", Icons.Rounded.MusicNote, Color(0xFFE11D48)),
    LOGIN("App", "Login system", "Sign-in for the app's users", Icons.Rounded.ManageAccounts, Color(0xFF2DD4BF)),
    COMMUNITY("App", "Community", "Links on the app's page Cinedor Official Community", Icons.Rounded.Share, Color(0xFF229ED9)),
    BRAND("App", "Cinedor voice", "What is said when a title starts", Icons.Rounded.RecordVoiceOver, Color(0xFFE11D48)),

    TEAM("Admin", "Team", "", Icons.Rounded.AdminPanelSettings, Color(0xFFFF4D5A)),
    SETTINGS("Admin", "Settings", "Notification server and your account", Icons.Rounded.Settings, Color(0xFF94A3B8));

    /** Moderators only see the pages they were given. */
    fun allowed(store: AdminStore): Boolean = when (this) {
        DASHBOARD -> true
        NEW -> store.can("titles") || store.can("notify") || store.can("popups")
        NOTIFY -> store.can("notify")
        FEEDBACK -> store.can("feedback")
        USERS -> store.can("users")
        PREMIUM -> store.can("premium") || store.can("popups")
        ADS -> store.can("ads")
        LINKS -> store.can("links")
        POPUPS -> store.can("popups")
        WAITING -> store.can("waiting")
        ULTRA -> store.can("ultra")
        SECTIONS -> store.can("sections")
        SERVERS -> store.can("servers")
        API -> store.can("api")
        QUALITY -> store.can("quality")
        TV -> store.can("tv")
        MUSIC -> store.can("music")
        COMMUNITY -> store.can("community")
        BRAND -> store.can("brand")
        // Only the owner: these can shut everybody out.
        CONTROL, LOGIN, TEAM, SETTINGS -> store.isAdmin
    }

    /** ON / OFF light in the menu for pages that are one switch; null for the others. */
    fun light(config: JSONObject?): Boolean? {
        fun on(k: String) = config?.optJSONObject(k)?.optBoolean("enabled", false) == true
        return when {
            config == null -> null
            this == LINKS -> on("posterLink")
            this == LOGIN -> on("login")
            else -> null
        }
    }
}

/**
 * The side menu: liquid glass over the blurred page, the brand card on top, every page in groups and
 * Log out at the bottom. Closes with Back, a tap beside it or a swipe to the left.
 */
@Composable
fun AdminMenu(
    open: Boolean,
    current: AdminPage,
    pages: List<AdminPage>,
    config: JSONObject?,
    who: String,
    isAdmin: Boolean,
    onPick: (AdminPage) -> Unit,
    onLogout: () -> Unit,
    onClose: () -> Unit
) {
    androidx.activity.compose.BackHandler(enabled = open, onBack = onClose)
    AnimatedVisibility(open, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)).pointerInput(Unit) { detectTapGestures { onClose() } })
    }
    AnimatedVisibility(
        open,
        enter = slideInHorizontally(tween(260)) { -it },
        exit = slideOutHorizontally(tween(200)) { -it }
    ) {
        val shape = RoundedCornerShape(topEnd = 34.dp, bottomEnd = 34.dp)
        Column(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.82f)
                .widthIn(max = 360.dp)
                .shadow(40.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                .liquidGlass(shape)
                // Smoked, so nothing behind the menu mixes with its words.
                .background(Brush.verticalGradient(listOf(Color(0xE6161618), Color(0xF2060607))))
                .glassSheen(0.5f)
                .pointerInput(Unit) { detectTapGestures {} }
                .pointerInput(Unit) {
                    var moved = 0f
                    detectHorizontalDragGestures(onDragStart = { moved = 0f }) { change, by ->
                        change.consume()
                        moved += by
                        if (moved < -60.dp.toPx()) onClose()
                    }
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("admin_menu")
        ) {
            BrandCard(who, isAdmin, live = config?.optJSONObject("maintenance")?.optBoolean("enabled") != true)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
                pages.groupBy { it.group }.forEach { (group, list) ->
                    Text(
                        group.uppercase(), color = AdminColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp,
                        modifier = Modifier.padding(start = 12.dp, top = 14.dp, bottom = 6.dp)
                    )
                    list.forEach { p -> MenuRow(p, p == current, p.light(config)) { onPick(p) } }
                }
                Spacer(Modifier.height(14.dp))
            }
            Row(
                Modifier
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .glassBubble(RoundedCornerShape(20.dp))
                    .clickable(onClick = onLogout)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null, tint = AdminColors.RedBright, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(14.dp))
                Text("Log out", color = AdminColors.Text, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, modifier = Modifier.weight(1f))
                Text("v${AdminUpdater.currentVersionName}", color = AdminColors.Muted, fontSize = 11.5.sp)
            }
        }
    }
}

@Composable
private fun BrandCard(who: String, isAdmin: Boolean, live: Boolean) {
    Column(
        Modifier
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 2.dp)
            .fillMaxWidth()
            .solidGlass(RoundedCornerShape(26.dp))
            .drawBehind {
                val c = Offset(size.width, 0f)
                drawCircle(Brush.radialGradient(listOf(Color(0x55FF2D4F), Color.Transparent), c, size.width * 0.55f), size.width * 0.55f, c)
            }
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark(46)
            Spacer(Modifier.width(12.dp))
            Column {
                Text("CINEDOR", color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 20.sp, letterSpacing = 3.sp)
                Text(
                    if (isAdmin) "ADMIN CONTROL" else "MODERATOR CONTROL",
                    color = AdminColors.Muted, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 2.sp
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val c = if (live) AdminColors.Green else Color(0xFFFB923C)
            Box(Modifier.size(8.dp).shadow(8.dp, CircleShape, ambientColor = c, spotColor = c).clip(CircleShape).background(c))
            Spacer(Modifier.width(8.dp))
            Text(if (live) "App is live" else "Maintenance is on", color = c, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(" · $who", color = AdminColors.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MenuRow(page: AdminPage, chosen: Boolean, light: Boolean?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .then(if (chosen) Modifier.glassSelected(shape) else Modifier.clip(shape))
            .drawBehind {
                // The chosen page: a red light along its left edge.
                if (chosen) {
                    drawRect(Brush.horizontalGradient(listOf(AdminColors.Red.copy(alpha = 0.45f), Color.Transparent), endX = size.width * 0.5f))
                    drawRect(AdminColors.RedBright, size = androidx.compose.ui.geometry.Size(4.dp.toPx(), size.height))
                }
            }
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 14.dp, top = 7.dp, bottom = 7.dp)
            .testTag("menu_${page.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        IconBadge(page.icon, page.tint, 36.dp)
        Spacer(Modifier.width(13.dp))
        Text(
            page.label, color = if (chosen) Color.White else AdminColors.Text.copy(alpha = 0.86f),
            fontWeight = if (chosen) FontWeight.Black else FontWeight.SemiBold, fontSize = 15.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        if (light != null) StatusChip(light)
    }
}
