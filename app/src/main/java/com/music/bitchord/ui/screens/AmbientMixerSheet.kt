package com.music.bitchord.ui.screens

import android.os.SystemClock
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ambient.*
import com.music.bitchord.playback.audio.bitperfect.BitPerfectOutput
import com.music.bitchord.playback.cast.CastController
import com.music.bitchord.ui.components.DrawerDivider
import com.music.bitchord.ui.components.DrawerIconButton
import com.music.bitchord.ui.components.DrawerStyle
import com.music.bitchord.ui.components.IosAlertButton
import com.music.bitchord.ui.components.IosAlertDialog
import com.music.bitchord.ui.components.IosBottomSheet
import com.music.bitchord.ui.components.IosIconButton
import com.music.bitchord.ui.components.IosSlider
import com.music.bitchord.ui.components.IosTextButton
import com.music.bitchord.ui.components.PillTextField
import com.music.bitchord.ui.components.darkSurface
import com.music.bitchord.ui.components.drawerGroup
import com.music.bitchord.ui.components.iosPress
import com.music.bitchord.ui.icons.SfIcons
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MixerSheet(mixer: AmbientMixer, editing: SavedMix? = null, close: () -> Unit) {
    DisposableEffect(mixer) {
        mixer.sheetVisible.value = true
        onDispose { mixer.sheetVisible.value = false }
    }
    val session by mixer.session.collectAsStateWithLifecycle()
    val mix = session.mix
    val empty = mix.layers.isEmpty()
    var saving by rememberSaveable { mutableStateOf(false) }
    var timer by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(empty) }
    val choose = adding || empty
    val ink = MaterialTheme.colorScheme.onSurface
    val dark = darkSurface()
    IosBottomSheet(
        onDismissRequest = close,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        title = stringResource(if (choose) R.string.amb_add else R.string.amb_mixer),
        trailing = {
            when {
                choose && !empty -> DrawerIconButton(
                    SfIcons.Check, stringResource(android.R.string.ok), { adding = false }, dark,
                    prominent = true,
                )
                choose -> Spacer(Modifier.width(48.dp))
                else -> IosTextButton(
                    onClick = {
                        if (editing != null) {
                            mixer.save(editing.name, mix, editing)
                            close()
                        } else saving = true
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = ink),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    Label(stringResource(if (editing != null) R.string.amb_update else R.string.save),
                        16, 21, weight = FontWeight.Medium)
                }
            }
        },
    ) {
        if (choose) {
            MixerPicker(session, mixer, Modifier.weight(1f, fill = false))
        } else {
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = DrawerStyle.gutter),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item("layers") {
                    Column(Modifier.fillMaxWidth().drawerGroup(dark)) {
                        mix.layers.keys.forEachIndexed { index, sound ->
                            key(sound.id) {
                                if (index > 0) DrawerDivider(dark, start = 70.dp)
                                MixerChannel(sound, mix, mixer)
                            }
                        }
                        DrawerDivider(dark)
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            MixerAction(stringResource(R.string.amb_add), SfIcons.Add,
                                Modifier.weight(1f).fillMaxHeight()) { adding = true }
                            Box(Modifier.width(.5.dp).height(20.dp).background(ink.copy(.12f)))
                            MixerAction(stringResource(R.string.amb_clear), SfIcons.Trash,
                                Modifier.weight(1f).fillMaxHeight(), destructive = true) { mixer.clear(); close() }
                        }
                    }
                }
                item("levels") {
                    Column(Modifier.fillMaxWidth().drawerGroup(dark).padding(vertical = 4.dp)) {
                        SongVolume()
                        Level(stringResource(R.string.amb_master), mix.master, false,
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
                            fullWidth = true, change = mixer::master)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(DrawerStyle.gutter)
                .height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MixerAction(stringResource(if (session.playing) R.string.amb_pause else R.string.amb_play),
                    if (session.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    Modifier.weight(1f).fillMaxHeight(), large = true, filled = true, onClick = mixer::togglePlayback)
                MixerAction(stringResource(R.string.amb_timer), SfIcons.SleepTimer,
                    Modifier.weight(1f).fillMaxHeight(), large = true, enabled = session.playing,
                    end = session.endTime) { timer = true }
            }
        }
    }
    if (saving && !empty) SaveMix(mixer) { saving = false }
    if (timer) AmbientTimer(mixer) { timer = false }
}

@Composable
private fun MixerAction(
    title: String,
    icon: ImageVector,
    modifier: Modifier,
    large: Boolean = false,
    filled: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    end: Long? = null,
    onClick: () -> Unit,
) {
    val ink = LocalContentColor.current
    val content = when {
        filled -> MaterialTheme.colorScheme.surface
        !enabled -> ink.copy(.48f)
        destructive -> MaterialTheme.colorScheme.error
        else -> ink
    }
    val showIcon = LocalDensity.current.fontScale < 1.4f || end != null
    val source = remember { MutableInteractionSource() }
    Row(modifier.iosPress(source).heightIn(min = if (large) 50.dp else 46.dp)
        .clip(CircleShape).background(if (filled) ink else if (large) DrawerStyle.card(darkSurface()) else Color.Transparent)
        .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        if (showIcon) Icon(icon, if (end != null) title else null,
            Modifier.size(if (large) 21.dp else 18.dp), tint = content)
        if (end != null) {
            CompositionLocalProvider(LocalContentColor provides content) { Remaining(end) }
        } else {
            Label(title, if (large) 16 else 15, 20, content, if (large) FontWeight.SemiBold else FontWeight.Medium, lines = 2)
        }
    }
}

@Composable
private fun MixerChannel(sound: Sound, mix: Mix, mixer: AmbientMixer) {
    val name = stringResource(sound.title)
    val muted = sound in mix.muted
    val ink = LocalContentColor.current
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(46.dp).ambientCover(DrawerStyle.tile)
            .clickable(role = Role.Button) { mixer.mute(sound) }) {
            SoundArt(sound, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Color.Black.copy(if (muted) .7f else .36f)),
                contentAlignment = Alignment.Center) {
                Icon(if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                    stringResource(if (muted) R.string.amb_unmute else R.string.amb_mute, name),
                    Modifier.size(24.dp), tint = Color.White)
            }
        }
        Spacer(Modifier.width(exploreGap))
        Level(name, mix.layers.getValue(sound), muted, Modifier.weight(1f)) { mixer.volume(sound, it) }
        IosIconButton(onClick = { mixer.toggle(sound) }) {
            Icon(Icons.Rounded.Remove, stringResource(R.string.amb_remove, name),
                Modifier.size(28.dp).background(ink.copy(.065f), CircleShape).padding(5.dp), tint = ink.copy(.8f))
        }
    }
}

@Composable
private fun SongVolume() {
    // These routes bypass the local music processor and have their own volume controls.
    val cast by CastController.state.collectAsStateWithLifecycle()
    val bitPerfect by BitPerfectOutput.status.collectAsStateWithLifecycle()
    if (cast.casting || bitPerfect.active) return
    val volume by AmbientMusic.songLevel.collectAsStateWithLifecycle()
    Level(stringResource(R.string.amb_song_volume), volume, false,
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
        fullWidth = true, change = AmbientMusic::setSongLevel)
    DrawerDivider(darkSurface())
}

@Composable
private fun Level(label: String, level: Float, muted: Boolean, modifier: Modifier,
    fullWidth: Boolean = false, change: (Float) -> Unit) {
    val ink = LocalContentColor.current
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(label, if (fullWidth) 16 else 15, 21, ink.copy(if (muted) .62f else 1f),
                weight = FontWeight.SemiBold, lines = 2, modifier = Modifier.weight(1f))
            Label("${(level * 100).roundToInt()}%", 14, 18, ink.copy(.7f), FontWeight.Medium)
        }
        IosSlider(level, change, modifier = Modifier.semantics { contentDescription = label },
            activeColor = ink.copy(if (muted) .34f else .96f), inactiveColor = ink.copy(.15f))
    }
}

@Composable
private fun MixerPicker(session: Session, mixer: AmbientMixer, modifier: Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val groups = remember(query, context) {
        val search = query.trim()
        Sound.entries.filter { sound ->
            search.isEmpty() || listOfNotNull(sound.title, sound.section.title, sound.detail)
                .any { context.getString(it).contains(search, ignoreCase = true) }
        }.groupBy { it.section }
    }
    val ink = LocalContentColor.current
    val dark = darkSurface()
    LazyColumn(modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = DrawerStyle.gutter, end = DrawerStyle.gutter, bottom = DrawerStyle.gutter)) {
        item("search") {
            TextField(query, { query = it }, singleLine = true,
                placeholder = { Label(stringResource(R.string.amb_search), 16, 21, ink.copy(.72f)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = ink.copy(.7f)) },
                trailingIcon = if (query.isEmpty()) null else ({
                    IosIconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.amb_reset))
                    }
                }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = DrawerStyle.card(dark), unfocusedContainerColor = DrawerStyle.card(dark),
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = ink, unfocusedTextColor = ink,
                ),
                shape = CircleShape, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
        }
        groups.forEach { (section, choices) ->
            item("section-" + section.name) {
                Label(stringResource(section.title), 17, 22, weight = FontWeight.Bold, lines = 2,
                    modifier = Modifier.padding(top = 16.dp, bottom = 6.dp).semantics { heading() })
            }
            itemsIndexed(choices, key = { _, sound -> sound.id }) { index, sound ->
                val square = CornerSize(0.dp)
                val shape = when {
                    choices.size == 1 -> DrawerStyle.group
                    index == 0 -> DrawerStyle.group.copy(bottomStart = square, bottomEnd = square)
                    index == choices.lastIndex -> DrawerStyle.group.copy(topStart = square, topEnd = square)
                    else -> RectangleShape
                }
                Column(Modifier.fillMaxWidth().clip(shape).background(DrawerStyle.card(dark))) {
                    if (index > 0) DrawerDivider(dark, start = 66.dp)
                    SoundRow(sound, session, mixer, inDrawer = true)
                }
            }
        }
        if (groups.isEmpty()) item {
            Label(stringResource(R.string.amb_nothing), 15, 20, modifier = Modifier.padding(top = 16.dp))
        }
    }
}

@Composable
internal fun Remaining(end: Long) {
    val seconds by produceState(initialValue = 0L, end) {
        do {
            value = ((end - SystemClock.elapsedRealtime() + 999) / 1000).coerceAtLeast(0)
            delay(1000)
        } while (value > 0)
    }
    Label("%d:%02d".format(seconds / 60, seconds % 60), 14, 18)
}

@Composable
internal fun SaveMix(mixer: AmbientMixer, entry: SavedMix? = null, rename: Boolean = false,
    close: () -> Unit) {
    val existing by mixer.saved.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(if (rename) entry?.name.orEmpty() else "") }
    val replacement = entry.takeIf { rename }
    val duplicate = existing.any { it != replacement && it.name.equals(name.trim(), ignoreCase = true) }
    IosAlertDialog(onDismissRequest = close, title = { Text(stringResource(if (rename) R.string.amb_rename else R.string.amb_new_mix)) },
        text = {
            Column {
                PillTextField(name, { name = it.take(48) }, stringResource(R.string.amb_mix_name))
                if (duplicate) {
                    Text(stringResource(R.string.amb_save_duplicate), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            IosAlertButton(onClick = { mixer.save(name, entry?.mix ?: mixer.session.value.mix, replacement); close() }, enabled = name.isNotBlank() && !duplicate) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { IosAlertButton(onClick = close) { Text(stringResource(R.string.cancel)) } })
}

@Composable
internal fun AmbientTimer(mixer: AmbientMixer, close: () -> Unit) {
    val session by mixer.session.collectAsStateWithLifecycle()
    if (!session.playing) {
        LaunchedEffect(Unit) { close() }
        return
    }
    TimerDialog { minutes ->
        if (minutes != null) mixer.timer(minutes.takeIf { it > 0 })
        close()
    }
}

@Composable
private fun TimerDialog(finish: (Int?) -> Unit) {
    var minutes by rememberSaveable { mutableStateOf("") }
    val amount = minutes.toIntOrNull()
    IosAlertDialog(onDismissRequest = { finish(null) }, title = { Text(stringResource(R.string.amb_timer)) },
        text = {
            Column {
                Label(stringResource(R.string.amb_timer_end), 14, 19, lines = 2)
                listOf(15, 30, 45, 60, 90).forEach { duration ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { finish(duration) }.heightIn(min = 50.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Label(stringResource(R.string.amb_minutes, duration), 16, 20, MaterialTheme.colorScheme.onSurface)
                    }
                }
                PillTextField(minutes, { minutes = it.filter(Char::isDigit).take(4) },
                    placeholder = stringResource(R.string.amb_timer_custom),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
        },
        confirmButton = {
            IosAlertButton(onClick = { finish(amount) }, enabled = amount != null && amount in 1..1440) {
                Text(stringResource(R.string.amb_timer_start))
            }
        },
        dismissButton = { IosAlertButton(onClick = { finish(0) }) { Text(stringResource(R.string.amb_timer_off)) } })
}
