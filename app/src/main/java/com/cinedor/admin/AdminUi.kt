package com.cinedor.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.os.Build
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Liquid Glass for the admin app: real blur behind floating bars, shine + edge light everywhere. */
object AdminGlass {
    /** The page content the floating bars blur. Set in AdminHome. */
    val LocalHaze = staticCompositionLocalOf<HazeState?> { null }
    val realBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}

/** Thin bright edge light of real glass: bright on top, fading, a little light again at the bottom. */
fun Modifier.glassRim(shape: Shape, strength: Float = 1f): Modifier = border(
    width = 1.dp,
    brush = Brush.linearGradient(
        listOf(Color.White.copy(alpha = 0.45f * strength), Color.White.copy(alpha = 0.06f * strength), Color.White.copy(alpha = 0.16f * strength))
    ),
    shape = shape
)

/** Glossy reflection across the top part of the glass. */
fun Modifier.glassSheen(strength: Float = 1f): Modifier = drawBehind {
    val a = 0.16f * strength
    drawRect(
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = a), Color.White.copy(alpha = a * 0.25f), Color.Transparent),
            startY = 0f, endY = size.height * 0.6f
        )
    )
}

/** Clear liquid glass: see-through frosted fill with shine and a bright rim (chips, small buttons). */
fun Modifier.glassBubble(shape: Shape): Modifier = clip(shape)
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.035f))))
    .glassSheen(0.9f)
    .glassRim(shape, 1.1f)

/** Solid smoked glass: a thick dark glass slab with depth, top shine and a fine rim (cards). */
fun Modifier.solidGlass(shape: Shape): Modifier = clip(shape)
    .background(Brush.verticalGradient(listOf(Color(0xFF1B1B1F), Color(0xFF0D0D10), Color(0xFF09090B))))
    .glassSheen(0.55f)
    .glassRim(shape, 0.85f)

/** Bright white glass: main buttons and the chosen chip (black text on it). */
fun Modifier.whiteGlass(shape: Shape): Modifier = clip(shape)
    .background(Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFE4E4EA), Color(0xFFCFCFD6))))
    .glassSheen(0.6f)
    .glassRim(shape, 0.6f)

/** Selected liquid glass (chosen chip / tab): brighter clear glass. */
fun Modifier.glassSelected(shape: Shape): Modifier = clip(shape)
    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.12f))))
    .glassSheen(1.3f)
    .glassRim(shape, 1.6f)

/** Selected / main-action glass: the red-violet colour behind glass, with shine and rim. */
fun Modifier.glassAccent(shape: Shape): Modifier = clip(shape)
    .background(AdminColors.redBrush)
    .glassSheen(1.4f)
    .glassRim(shape, 0.9f)

/** Real blurred glass (Android 12+) over the page, frosted tint on older phones. */
@Composable
fun Modifier.liquidGlass(shape: Shape, state: HazeState? = AdminGlass.LocalHaze.current): Modifier {
    val glass = if (state != null && AdminGlass.realBlur) {
        clip(shape).hazeEffect(
            state = state,
            style = HazeStyle(
                backgroundColor = AdminColors.Bg,
                tints = listOf(HazeTint(Color(0x8C000000))),
                blurRadius = 24.dp,
                noiseFactor = 0.05f
            )
        )
    } else {
        clip(shape).background(Brush.verticalGradient(listOf(Color(0xF2161618), Color(0xF2060607))))
    }
    return glass.glassSheen(0.9f).glassRim(shape)
}

/** Liquid glass card used across the admin app. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = modifier
            .shadow(14.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .solidGlass(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content
    )
}

/** Soft colored light behind the whole app. */
fun Modifier.auroraBackground(): Modifier = this
    .background(AdminColors.Bg)
    .drawBehind {
        fun glow(c: Color, x: Float, y: Float, r: Float) = drawCircle(
            Brush.radialGradient(listOf(c, Color.Transparent), center = androidx.compose.ui.geometry.Offset(size.width * x, size.height * y), radius = size.minDimension * r),
            radius = size.minDimension * r,
            center = androidx.compose.ui.geometry.Offset(size.width * x, size.height * y)
        )
        // Black, with a faint white light at the top and a hint of Cinedor red.
        glow(Color(0x1FFFFFFF), 0.5f, -0.08f, 0.9f)
        glow(Color(0x24FF2D4F), 0.0f, 0.05f, 0.7f)
        glow(Color(0x0FFFFFFF), 0.9f, 0.9f, 0.9f)
    }

@Composable
fun SectionTitle(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    // New heading: small spaced capitals with a thin light line, the hint underneath.
    Column(modifier.padding(start = 22.dp, end = 22.dp, top = if (title.isBlank()) 2.dp else 18.dp, bottom = 8.dp)) {
        if (title.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title.uppercase(), color = AdminColors.Muted, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.8.sp)
            if (title.isNotBlank()) {
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f).height(1.dp).background(Brush.horizontalGradient(listOf(AdminColors.Line, Color.Transparent))))
            }
        }
        if (subtitle != null && subtitle.isNotBlank()) Text(subtitle, color = AdminColors.Muted.copy(alpha = 0.8f), fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
    }
}

/** App-icon style badge: glossy gradient squircle with a white icon (like iOS / One UI icons). */
@Composable
fun IconBadge(icon: ImageVector, tint: Color = AdminColors.RedBright, size: Dp = 40.dp) {
    // Black glass tile: the icon glows in its colour, with a faint coloured light inside the glass.
    val shape = RoundedCornerShape(size * 0.3f)
    Box(
        Modifier
            .size(size)
            .solidGlass(shape)
            .background(Brush.radialGradient(listOf(tint.copy(alpha = 0.30f), Color.Transparent))),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

@Composable
fun StatTile(icon: ImageVector, label: String, value: String, tint: Color, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier, padding = 14.dp) {
        IconBadge(icon, tint, 36.dp)
        Spacer(Modifier.height(12.dp))
        Text(value, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, color = AdminColors.Muted, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
fun StatusChip(on: Boolean, onText: String = "ON", offText: String = "OFF") {
    val c = if (on) AdminColors.Green else AdminColors.Muted
    Row(
        Modifier
            .clip(CircleShape)
            .background(c.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(5.dp))
        Text(if (on) onText else offText, color = c, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, busy: Boolean = false, icon: ImageVector? = null, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(52.dp)
            .shadow(16.dp, RoundedCornerShape(50), ambientColor = Color.White, spotColor = Color.White)
            .whiteGlass(RoundedCornerShape(50))
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (busy) CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        else Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = Color.Black, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = Color.Black, fontWeight = FontWeight.Black, fontSize = 15.sp)
        }
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(52.dp)
            .glassBubble(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = AdminColors.Text, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = AdminColors.Text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

@Composable
fun adminFieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedBorderColor = Color.Transparent,
    focusedContainerColor = Color.White.copy(alpha = 0.08f),
    unfocusedContainerColor = Color.White.copy(alpha = 0.04f),
    focusedBorderColor = Color.White.copy(alpha = 0.55f),
    focusedLabelColor = AdminColors.RedBright,
    unfocusedLabelColor = AdminColors.Muted,
    cursorColor = AdminColors.Red,
    focusedTextColor = AdminColors.Text,
    unfocusedTextColor = AdminColors.Text
)

@Composable
fun AdminField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    singleLine: Boolean = true,
    password: Boolean = false,
    number: Boolean = false,
    leading: ImageVector? = null
) {
    // New field: small capital label above, a filled glass box with no outline (white edge when typing).
    Column(Modifier.fillMaxWidth()) {
    Text(
        label.uppercase(), color = AdminColors.Muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp,
        modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 5.dp)
    )
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        leadingIcon = if (leading != null) { { Icon(leading, contentDescription = null, tint = AdminColors.Muted) } } else null,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = when {
                password -> KeyboardType.Password
                number -> KeyboardType.Number
                else -> KeyboardType.Text
            }
        ),
        colors = adminFieldColors(),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    )
    }
}

/** One capsule with sliding white segments (replaces rows of separate chips). */
@Composable
fun SegmentedBar(modifier: Modifier = Modifier, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(50)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
fun androidx.compose.foundation.layout.RowScope.Seg(text: String, selected: Boolean, icon: ImageVector? = null, onClick: () -> Unit) {
    val fg = if (selected) Color.Black else AdminColors.Muted
    Row(
        Modifier
            .weight(1f)
            .height(40.dp)
            .then(if (selected) Modifier.whiteGlass(RoundedCornerShape(50)) else Modifier.clip(RoundedCornerShape(50)))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, color = fg, fontSize = 12.5.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Square glass choice tile: icon above a short name (white glass when chosen). */
@Composable
fun androidx.compose.foundation.layout.RowScope.ChoiceTile(text: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val fg = if (selected) Color.Black else AdminColors.Text
    Column(
        Modifier
            .weight(1f)
            .height(72.dp)
            .then(if (selected) Modifier.whiteGlass(RoundedCornerShape(20.dp)) else Modifier.glassBubble(RoundedCornerShape(20.dp)))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(6.dp))
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** On a page with a single setting its card is already open instead of a row to tap. */
val LocalCardsOpen = androidx.compose.runtime.compositionLocalOf { false }

/**
 * A setting as one compact row (icon, name, short hint, chevron). Tapping it opens a black-glass
 * sheet from the bottom with everything to change.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun SheetCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (LocalCardsOpen.current) {
        GlassCard(Modifier.padding(horizontal = 16.dp, vertical = 5.dp).fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                IconBadge(icon, tint, 42.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Text(subtitle, color = AdminColors.Muted, fontSize = 12.sp)
                }
                trailing?.invoke()
            }
            content()
        }
        return
    }
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    Row(
        Modifier
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .fillMaxWidth()
            .solidGlass(RoundedCornerShape(22.dp))
            .clickable { open = true }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon, tint, 38.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = AdminColors.Text, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = AdminColors.Muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) {
            trailing()
            Spacer(Modifier.width(6.dp))
        }
        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = AdminColors.Muted, modifier = Modifier.size(20.dp))
    }
    if (open) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = { open = false },
            containerColor = Color(0xFF0B0B0D),
            scrimColor = Color.Black.copy(alpha = 0.6f),
            dragHandle = {
                Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(width = 40.dp, height = 4.dp).clip(CircleShape).background(AdminColors.Line))
            }
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(start = 18.dp, end = 18.dp, bottom = 28.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    IconBadge(icon, tint, 46.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(title, color = AdminColors.Text, fontWeight = FontWeight.Black, fontSize = 20.sp)
                        Text(subtitle, color = AdminColors.Muted, fontSize = 12.sp)
                    }
                }
                content()
                Spacer(Modifier.height(14.dp))
                PrimaryButton("Done", Modifier.fillMaxWidth()) { open = false }
            }
        }
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = AdminColors.Text, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) Text(subtitle, color = AdminColors.Muted, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Color.White,
                checkedThumbColor = Color.Black,
                uncheckedThumbColor = AdminColors.Muted,
                uncheckedTrackColor = AdminColors.Field,
                uncheckedBorderColor = AdminColors.Line
            )
        )
    }
}

@Composable
fun Chip(text: String, selected: Boolean = false, icon: ImageVector? = null, onClick: () -> Unit) {
    val fg = if (selected) Color.Black else AdminColors.Text
    Row(
        Modifier
            .then(if (selected) Modifier.whiteGlass(CircleShape) else Modifier.glassBubble(CircleShape))
            .clickable(onClick = onClick)
            .padding(horizontal = if (icon != null) 11.dp else 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            if (text.isNotEmpty()) Spacer(Modifier.width(5.dp))
        }
        if (text.isNotEmpty()) Text(text, color = fg, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SpacedRow(content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) { content() }
}
