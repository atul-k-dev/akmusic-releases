package com.music.bitchord.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.ui.components.ShelfRow
import com.music.bitchord.ui.icons.BitChordIcons

/** Shared geometry for New, its editorial pages, and Radio. */
val exploreEdge = 20.dp
val exploreGap = 12.dp
val exploreSectionGap = 32.dp
val exploreScale @Composable get() = 1f / LocalDensity.current.fontScale.coerceAtMost(1f)

@Composable
fun ExplorePageTitle(title: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = exploreEdge)) {
        Text(title, Modifier.padding(bottom = 10.dp).semantics { heading() },
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = (30 * exploreScale).sp, lineHeight = (36 * exploreScale).sp,
            letterSpacing = (-.35f).sp, fontWeight = FontWeight.ExtraBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        HorizontalDivider(thickness = .5.dp, color = MaterialTheme.colorScheme.onBackground.copy(.22f))
    }
}

@Composable
fun ExploreSectionTitle(
    title: String,
    top: Dp = exploreSectionGap,
    bottom: Dp = exploreGap,
    showAll: (() -> Unit)? = null,
) {
    val color = MaterialTheme.colorScheme.onBackground
    Row(Modifier.fillMaxWidth().padding(horizontal = exploreEdge)
        .padding(top = top, bottom = bottom)
        .then(if (showAll == null) Modifier else Modifier.clickable(role = Role.Button, onClick = showAll)),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f, fill = false).semantics { heading() },
            fontSize = (19 * exploreScale).sp, lineHeight = (23 * exploreScale).sp,
            fontWeight = FontWeight.ExtraBold, letterSpacing = (-.3f).sp,
            color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (showAll != null) Icon(BitChordIcons.ChevronRight, null,
            Modifier.size(23.dp).offset(x = (-3).dp), tint = color.copy(.56f))
    }
}

/** Keep the start of every shelf on the same axis when the user swipes. */
@Composable
fun ExploreRail(charts: Boolean = false, tracks: Boolean = false, content: LazyListScope.(Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = if (charts) ((maxWidth - 46.dp) / 2).coerceIn(116.dp, 200.dp)
            else ((maxWidth - 80.dp) / 2).coerceIn(116.dp, 180.dp)
        val spacing = if (!charts) exploreGap else if (tracks) 32.dp else 8.dp
        val state = rememberLazyListState()
        ShelfRow(state = state, contentPadding = PaddingValues(horizontal = exploreEdge),
            horizontalArrangement = Arrangement.spacedBy(spacing),
            flingBehavior = rememberSnapFlingBehavior(state, snapPosition = SnapPosition.Start)) {
            content(width)
        }
    }
}
