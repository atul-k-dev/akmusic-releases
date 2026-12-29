package com.music.bitchord.ui.screens

import com.music.bitchord.ui.icons.SfIcons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew

import com.music.bitchord.ui.components.IosIconButton

import com.music.bitchord.ui.components.IosDropdownMenuItem

import com.music.bitchord.ui.components.IosDropdownMenu

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.*
import com.music.bitchord.ui.components.ShimmerBox
import com.music.bitchord.ui.navigation.AppRoute

internal fun NewActions.openTopic(topic: ExploreTopic) {
    val market = exploreMarket(Recommendations.history.value?.musicLanguages.orEmpty())
    navigate(AppRoute.Explore(topic.title, topic.url(market), topic))
}

@Composable
internal fun MoreToExplore(actions: NewActions) {
    Column(Modifier.fillMaxWidth()) {
        ExploreSectionTitle(stringResource(R.string.more_to_explore), bottom = 6.dp)
        ExploreLink(stringResource(R.string.radio)) { actions.navigate(AppRoute.Radio) }
        for (topic in ExploreTopic.entries) {
            HorizontalDivider(Modifier.padding(start = 20.dp), thickness = .5.dp, color = LocalContentColor.current.copy(.22f))
            ExploreLink(topic.title) { actions.openTopic(topic) }
        }
    }
}

@Composable
private fun ExploreLink(label: String, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open)
        .heightIn(min = 52.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = (16 * exploreScale).sp, lineHeight = (21 * exploreScale).sp)
        Icon(Icons.Rounded.ChevronRight, null, Modifier.size(20.dp), tint = LocalContentColor.current.copy(.52f))
    }
}

@Composable
internal fun ChartsMenu(route: AppRoute.Explore) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        IosIconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.more), Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurface)
        }
        IosDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            IosDropdownMenuItem(leadingIcon = { Icon(SfIcons.Share, null) },
                text = { Text(stringResource(R.string.share)) }, onClick = {
                expanded = false
                context.shareCatalogLink(route.title, route.url)
            })
            IosDropdownMenuItem(leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                text = { Text(stringResource(R.string.new_open_original)) }, onClick = {
                expanded = false
                context.openCatalogLink(route.url)
            })
        }
    }
}

/** The tallest caption in each pair determines the next row's baseline. */
internal fun LazyListScope.exploreGrid(tiles: List<NewItem>?, open: (NewItem) -> Unit) {
    items(if (tiles == null) 4 else (tiles.size + 1) / 2) { row ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(2) { column ->
                val item = tiles?.getOrNull(row * 2 + column)
                when {
                    tiles == null -> Column(Modifier.weight(1f)) {
                        ShimmerBox(Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(5.dp))
                        ShimmerBox(Modifier.padding(top = 7.dp).fillMaxWidth(.57f).height(12.dp), RoundedCornerShape(3.dp))
                    }
                    item == null -> Spacer(Modifier.weight(1f))
                    else -> Column(Modifier.weight(1f).clickable(role = Role.Button) { open(item) }) {
                        Art(item.image, Modifier.fillMaxWidth().aspectRatio(1f), radius = 5)
                        Spacer(Modifier.height(7.dp))
                        Label(item.title, 14, 18, weight = FontWeight.Medium, lines = 2)
                        Label(item.credit.ifBlank { item.description }, 13, 17,
                            LocalContentColor.current.copy(.56f))
                    }
                }
            }
        }
    }
}
