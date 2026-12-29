package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The same inset and hairline apply to every side, including the lower corners. */
object DrawerStyle {
    val gutter = 18.dp
    val panel = RoundedCornerShape(36.dp).continuous(.6f)
    val group = RoundedCornerShape(21.dp).continuous(.6f)
    val tile = RoundedCornerShape(12.dp).continuous(.6f)
    fun surface(dark: Boolean) = if (dark) Color(0xFF151516) else Color(0xFFF2F2F5)
    fun card(dark: Boolean) = if (dark) Color(0xFF252526) else Color.White
    fun rim(dark: Boolean) = if (dark) Color.White.copy(.095f) else Color.Black.copy(.055f)
    fun ink(dark: Boolean) = if (dark) Color.White else Color(0xFF151516)
}

fun Modifier.drawerPanel(dark: Boolean, large: Boolean): Modifier =
    iosDepth(DrawerStyle.panel, dark, large)
        .border(Dp.Hairline, DrawerStyle.rim(dark), DrawerStyle.panel)
        .clip(DrawerStyle.panel)
        .background(DrawerStyle.surface(dark))

fun Modifier.drawerGroup(dark: Boolean): Modifier =
    clip(DrawerStyle.group).background(DrawerStyle.card(dark))

@Composable
fun DrawerDivider(dark: Boolean, start: Dp = 16.dp) {
    Spacer(Modifier.fillMaxWidth().padding(start = start, end = 14.dp)
        .height(.5.dp).background(DrawerStyle.ink(dark).copy(.09f)))
}

@Composable
fun ColumnScope.DrawerHandle(dark: Boolean) {
    Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp, bottom = 3.dp)
        .size(34.dp, 4.dp).background(DrawerStyle.ink(dark).copy(.28f), CircleShape))
}

@Composable
fun DrawerIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    dark: Boolean,
    enabled: Boolean = true,
    prominent: Boolean = false,
) {
    val fill = if (prominent && enabled) DrawerStyle.ink(dark) else DrawerStyle.card(dark)
    val ink = if (prominent && enabled) DrawerStyle.surface(dark) else DrawerStyle.ink(dark)
    IosIconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Box(Modifier.size(36.dp).background(fill, CircleShape)
            .border(Dp.Hairline, DrawerStyle.rim(dark), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, label, Modifier.size(19.dp), tint = ink.copy(alpha = if (enabled) 1f else .32f))
        }
    }
}

/** Keeps the heading centred even with only a leading dismissal control. */
@Composable
fun DrawerBar(
    title: String,
    closeLabel: String,
    onClose: () -> Unit,
    dark: Boolean,
    trailing: (@Composable () -> Unit)? = null,
    leadingIcon: ImageVector = Icons.Rounded.Close,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DrawerIconButton(leadingIcon, closeLabel, onClose, dark)
        Text(
            title, modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            color = DrawerStyle.ink(dark), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold,
            ),
        )
        if (trailing == null) Spacer(Modifier.width(48.dp)) else trailing()
    }
}
