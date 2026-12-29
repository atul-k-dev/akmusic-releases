package com.music.bitchord.ui.screens

import com.music.bitchord.ui.icons.SfIcons

import com.music.bitchord.ui.components.IosIconButton

import com.music.bitchord.ui.components.IosDropdownMenuItem

import com.music.bitchord.ui.components.IosDropdownMenu

import com.music.bitchord.ui.components.IosAlertDialog
import com.music.bitchord.ui.components.IosAlertButton

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ambient.*

private enum class MixAction(val label: Int) {
    Edit(R.string.amb_edit), Rename(R.string.amb_rename),
    Duplicate(R.string.amb_duplicate), Delete(R.string.amb_delete)
}

@Composable
internal fun MixShelf(saved: List<SavedMix>, others: List<Mix>, last: Mix?, session: Session, mixer: AmbientMixer) {
    val personal by mixer.preferences.collectAsStateWithLifecycle()
    val entries = buildList {
        last?.let { add(SavedMix(stringResource(R.string.amb_continue), it)) }
        addAll(saved)
        others.forEach { mix ->
            val title = AmbientCatalog.scene(mix)?.let { stringResource(it.title) }
                ?: mix.track?.let { stringResource(it.title) }
                ?: mix.layers.keys.take(2).map { stringResource(it.title) }.joinToString(" + ")
            add(SavedMix(title, mix))
        }
    }
    var action by remember { mutableStateOf<Pair<SavedMix, MixAction>?>(null) }
    @Composable fun Rows(list: List<SavedMix>, modifier: Modifier) {
        Column(modifier) {
            list.forEach { entry ->
                val scene = AmbientCatalog.scene(entry.mix)
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { mixer.play(entry.mix) }
                    .padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(50.dp).ambientCover(RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                        if (scene != null) Artwork(scene.art, Modifier.matchParentSize())
                        else SoundArt(entry.mix.track
                            ?: entry.mix.layers.keys.first(), Modifier.matchParentSize())
                        Box(Modifier.matchParentSize().background(Color.Black.copy(.35f)))
                        PlaybackIcon(entry.mix == session.mix && session.playing, Color.White)
                    }
                    Spacer(Modifier.width(exploreGap))
                    Column(Modifier.weight(1f)) {
                        Label(entry.name, 16, 21, weight = FontWeight.Medium)
                        Label(layerNames(entry.mix), 14, 18, ambientSecondary, lines = 2)
                    }
                    if (entry in saved) {
                        var menu by remember(entry) { mutableStateOf(false) }
                        Box {
                            IosIconButton(onClick = { menu = true }) {
                                Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.more))
                            }
                            IosDropdownMenu(menu, { menu = false }) {
                                MixAction.entries.forEach { option ->
                                    val icon = when (option) {
                                        MixAction.Edit -> SfIcons.Sliders
                                        MixAction.Rename -> SfIcons.Pencil
                                        MixAction.Duplicate -> SfIcons.ContentCopy
                                        MixAction.Delete -> SfIcons.Trash
                                    }
                                    IosDropdownMenuItem(
                                        destructive = option == MixAction.Delete,
                                        text = { Text(stringResource(option.label)) },
                                        leadingIcon = { Icon(icon, null) },
                                        onClick = {
                                            menu = false
                                            if (option == MixAction.Edit) mixer.edit(entry)
                                            action = entry to option
                                        },
                                    )
                                }
                            }
                        }
                    } else {
                        val on = entry.mix in personal.starred
                        IosIconButton(onClick = { mixer.star(entry.mix) }) {
                            Icon(if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                stringResource(if (on) R.string.amb_unfavorite else R.string.amb_favorite, entry.name))
                        }
                    }
                }
            }
        }
    }
    if (entries.size <= 2) Rows(entries, Modifier.padding(horizontal = exploreEdge))
    else ExploreRail { width ->
        items(entries.chunked(3), key = { it.first().name + it.first().mix.toString() }) {
            Rows(it, Modifier.width(width * 2 + exploreGap))
        }
    }
    action?.let { (entry, option) ->
        when (option) {
            MixAction.Edit -> MixerSheet(mixer, entry) { action = null }
            MixAction.Delete -> IosAlertDialog(destructive = true, onDismissRequest = { action = null },
                title = { Text(stringResource(R.string.amb_remove_mix, entry.name)) },
                confirmButton = {
                    IosAlertButton(onClick = { mixer.delete(entry); action = null }) {
                        Text(stringResource(R.string.amb_delete), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { IosAlertButton(onClick = { action = null }) { Text(stringResource(R.string.cancel)) } })
            else -> SaveMix(mixer, entry, option == MixAction.Rename) { action = null }
        }
    }
}
