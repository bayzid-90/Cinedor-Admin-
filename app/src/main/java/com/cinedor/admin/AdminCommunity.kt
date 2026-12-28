package com.cinedor.admin

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.data.remote.Community
import org.json.JSONObject

@Composable
private fun Logo(logo: String, size: Dp) {
    val (picture, fill) = when (logo) {
        "telegram" -> R.drawable.ic_brand_telegram to listOf(Color.White)
        "facebook" -> R.drawable.ic_brand_facebook to listOf(Color.White)
        "whatsapp" -> R.drawable.ic_brand_whatsapp to listOf(Color(0xFF25D366))
        "youtube" -> R.drawable.ic_brand_youtube to listOf(Color(0xFFFF0033))
        "messenger" -> R.drawable.ic_brand_messenger to listOf(Color(0xFF0A7CFF))
        "instagram" -> R.drawable.ic_brand_instagram to listOf(Color(0xFFFEDA75), Color(0xFFFA7E1E), Color(0xFFD62976), Color(0xFF962FBF), Color(0xFF4F5BD5))
        "tiktok" -> R.drawable.ic_brand_tiktok to listOf(Color(0xFF121212))
        else -> null to listOf(Color(0xFFEC4899))
    }
    Box(Modifier.size(size).clip(CircleShape).background(Brush.verticalGradient((if (fill.size > 1) fill else fill + fill).reversed())).border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape), Alignment.Center) {
        if (picture == null) Icon(Icons.Rounded.Language, null, tint = Color.White, modifier = Modifier.size(size * 0.58f))
        else Image(painterResource(picture), null, Modifier.size(if (fill[0] == Color.White) size else size * 0.52f))
    }
}

private val rowHigh = 70.dp
private val rowGap = 10.dp

/** The links of the app's page "Cinedor Official Community": add, change, move, hide and remove. */
@Composable
fun CommunityEditor(root: JSONObject, onChanged: () -> Unit) {
    val context = LocalContext.current
    var on by remember(root) { mutableStateOf(Community.enabled(root)) }
    var links by remember(root) { mutableStateOf(Community.all(root)) }
    var editing by remember { mutableStateOf<Community.Link?>(null) }
    fun keep(l: List<Community.Link>) { links = l; Community.write(root, on, l); onChanged() }

    editing?.let { l ->
        EditLink(l, isNew = links.none { it.id == l.id }, onBack = { editing = null }, onDelete = { keep(links.filterNot { it.id == l.id }); editing = null }) { done ->
            keep(if (links.any { it.id == done.id }) links.map { if (it.id == done.id) done else it } else links + done)
            editing = null
            Toast.makeText(context, "Saved. Tap Publish to send it to every phone", Toast.LENGTH_LONG).show()
        }
        return
    }

    GlassCard(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
        ToggleRow("Show in the app", Community.NAME, on) { on = it; keep(links) }
    }
    if (links.isEmpty()) GlassCard(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
        Text("No link yet", color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 16.sp)
        Text("The page stays out of the app until it has a link.", color = AdminColors.Muted, fontSize = 12.5.sp)
    }

    val step = with(LocalDensity.current) { (rowHigh + rowGap).toPx() }
    var held by remember { mutableStateOf<String?>(null) }
    var pulled by remember { mutableFloatStateOf(0f) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(rowGap)) {
        links.forEach { l ->
            key(l.id) {
                val up = held == l.id
                val good = Community.web(l.url).isNotEmpty() && l.name.isNotBlank()
                Row(
                    Modifier.zIndex(if (up) 1f else 0f).graphicsLayer { if (up) { translationY = pulled; scaleX = 1.02f; scaleY = 1.02f } }
                        .fillMaxWidth().height(rowHigh).solidGlass(RoundedCornerShape(26.dp)).clickable { editing = l }.padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.fillMaxHeight().width(40.dp).testTag("move_" + l.id).pointerInput(l.id) {
                            detectDragGestures(
                                onDragStart = { held = l.id; pulled = 0f },
                                onDragEnd = { held = null; pulled = 0f; keep(links) },
                                onDragCancel = { held = null; pulled = 0f; keep(links) }
                            ) { change, by ->
                                change.consume(); pulled += by.y
                                val i = links.indexOfFirst { it.id == l.id }
                                val to = if (pulled > step / 2) i + 1 else if (pulled < -step / 2) i - 1 else i
                                if (to != i && to in links.indices) { links = links.toMutableList().apply { add(to, removeAt(i)) }; pulled -= (to - i) * step }
                            }
                        }, Alignment.Center
                    ) { Icon(Icons.Rounded.DragIndicator, "Pull to move", tint = AdminColors.Muted, modifier = Modifier.size(22.dp)) }
                    Logo(l.logo, 42.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(l.name.ifBlank { "No name" }, color = AdminColors.Text, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (good) l.url.substringAfter("://").removePrefix("www.") else "The link is wrong", color = if (good) AdminColors.Muted else AdminColors.RedBright, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    StatusChip(l.on && good)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.ChevronRight, null, tint = AdminColors.Muted, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
    if (links.size < Community.MOST) SecondaryButton("Add link", Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth(), icon = Icons.Rounded.Add) {
        editing = Community.Link("l" + System.currentTimeMillis().toString(36), "", "", "", "", "Join")
    }
    if (links.size > 1) Text("Pull the dots of a link up or down to move it.", color = AdminColors.Muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
}

@Composable
private fun EditLink(link: Community.Link, isNew: Boolean, onBack: () -> Unit, onDelete: () -> Unit, onSave: (Community.Link) -> Unit) {
    val context = LocalContext.current
    // Empty = nobody chose one: the logo follows the link.
    var logo by remember { mutableStateOf(link.logo) }
    var name by remember { mutableStateOf(link.name) }
    var text by remember { mutableStateOf(link.text) }
    var url by remember { mutableStateOf(link.url) }
    var button by remember { mutableStateOf(link.button) }
    var on by remember { mutableStateOf(link.on) }
    var asking by remember { mutableStateOf(false) }
    val good = Community.web(url).isNotEmpty()
    val now = logo.ifEmpty { if (good) Community.logoOf(url) else "" }
    BackHandler(onBack = onBack)
    Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).solidGlass(CircleShape).clickable(onClick = onBack), Alignment.Center) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to the links", tint = AdminColors.Text, modifier = Modifier.size(22.dp)) }
        Text(if (isNew) "Add link" else "Edit link", color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 19.sp, modifier = Modifier.padding(start = 12.dp))
    }
    GlassCard(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
        Text("LOGO", color = AdminColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp, modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
        Community.LOGOS.entries.chunked(4).forEach { four ->
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), Arrangement.spacedBy(6.dp)) {
                four.forEach { (id, label) ->
                    val shape = RoundedCornerShape(20.dp)
                    Column(
                        Modifier.weight(1f).clip(shape).then(if (id == now) Modifier.background(Color.White.copy(alpha = 0.12f)).border(1.5.dp, Color.White, shape) else Modifier).clickable { logo = id }.padding(vertical = 9.dp).testTag("logo_$id"),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) { Logo(id, 44.dp); Text(label, color = if (id == now) AdminColors.Text else AdminColors.Muted, fontSize = 11.sp, maxLines = 1, modifier = Modifier.padding(top = 6.dp)) }
                }
            }
        }
        AdminField("Name", name, { name = it.take(40) })
        AdminField("Small text", text, { text = it.take(60) })
        AdminField("Link", url, { url = it.trim() })
        if (url.isNotBlank() && !good) Text("Write a web link, like https://t.me/cinedorbd", color = Color(0xFFFFB4B4), fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
        AdminField("Button", button, { button = it.take(14) })
        Spacer(Modifier.height(6.dp))
        ToggleRow("Show this link", null, on) { on = it }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp)) {
        if (!isNew) SecondaryButton("Delete", Modifier.weight(1f), icon = Icons.Rounded.Delete) { asking = true }
        PrimaryButton("Save", Modifier.weight(1f), icon = Icons.Rounded.Check) {
            when {
                name.isBlank() -> Toast.makeText(context, "Write a name", Toast.LENGTH_SHORT).show()
                !good -> Toast.makeText(context, "Write the link", Toast.LENGTH_SHORT).show()
                else -> onSave(link.copy(logo = now, name = name.trim(), text = text.trim(), url = Community.web(url), button = button.trim().ifEmpty { "Join" }, on = on))
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false }, containerColor = Color(0xFF151517),
        title = { Text("Delete ${link.name}?", color = AdminColors.Text) },
        text = { Text("It leaves the app after you publish.", color = AdminColors.Muted) },
        confirmButton = { TextButton(onClick = { asking = false; onDelete() }) { Text("Delete it", color = AdminColors.RedBright) } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel", color = AdminColors.Text) } }
    )
}
