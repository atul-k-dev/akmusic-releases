package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.IosIconToggleButton

import com.music.bitchord.ui.components.IosIconButton

import com.music.bitchord.ui.components.IosTextButton

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ambient.*
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.music.bitchord.ui.components.ShelfRow
import com.music.bitchord.ui.components.tabActionSurface
import com.music.bitchord.ui.components.LocalPlayingBarsMotion

internal val ambientSecondary @Composable get() = LocalContentColor.current.copy(alpha = .64f)
internal val ambientSquare = RoundedCornerShape(10.dp)

@Composable
internal fun Modifier.ambientCover(shape: androidx.compose.ui.graphics.Shape = ambientSquare) =
    clip(shape).shelfArtworkSurface(shape)

@Composable
internal fun AmbientActions(compact: Boolean = false) {
    val mixer = AmbientMixer.get(LocalContext.current)
    val session by mixer.session.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    var timer by rememberSaveable { mutableStateOf(false) }
    val selected = !compact && session.mix.layers.isNotEmpty()
    val showTimer = selected && session.playing && LocalDensity.current.fontScale < 1.3f
    // Pushed pages already supply the circular surface beside their back button.
    Row(if (compact) Modifier else Modifier.tabActionSurface(),
        verticalAlignment = Alignment.CenterVertically) {
        if (showTimer) {
            IosIconButton(onClick = { timer = true }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Rounded.Timer, stringResource(R.string.amb_timer), Modifier.size(21.dp),
                    tint = if (session.endTime == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary)
            }
        }
        if (selected) {
            IosIconButton(onClick = mixer::togglePlayback, modifier = Modifier.size(40.dp)) {
                PlaybackIcon(session.playing)
            }
        }
        IosIconButton(onClick = { open = true }, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.Tune, stringResource(R.string.amb_mixer), Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurface)
        }
    }
    if (open) MixerSheet(mixer) { open = false }
    if (timer) AmbientTimer(mixer) { timer = false }
}

@Composable
internal fun AmbientScreen(state: LazyListState, padding: PaddingValues, open: (Int) -> Unit) {
    val mixer = AmbientMixer.get(LocalContext.current)
    val session by mixer.session.collectAsStateWithLifecycle()
    val saved by mixer.saved.collectAsStateWithLifecycle()
    val personal by mixer.preferences.collectAsStateWithLifecycle()
    val sheet by mixer.sheetVisible.collectAsStateWithLifecycle()
    var fullscreen by rememberSaveable { mutableStateOf<String?>(null) }
    val hour = rememberSaveable { java.time.LocalTime.now().hour }
    val featured = remember(hour) { AmbientCatalog.featured(hour) }
    val selected = session.mix.layers.keys
    val expand: (Scene) -> Unit = { scene ->
        if (!session.matches(scene)) mixer.play(scene)
        fullscreen = scene.id
    }
    val playMotion = fullscreen == null && !sheet && LocalPlayingBarsMotion.current
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            state = state, contentPadding = tabPadding(padding)) {
            item("heading") { TabHeading(stringResource(R.string.ambient)) }
            item("scenes") {
                FeaturedRail(featured, state, playMotion, session, mixer, expand)
            }
            val pinned = personal.starred.filterNot { mix -> saved.any { it.mix == mix } }
            val last = session.mix.takeIf { it.layers.isNotEmpty() && !session.playing &&
                it !in pinned && saved.none { s -> s.mix == it } }
            if (saved.isNotEmpty() || pinned.isNotEmpty() || last != null) item("saved") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_saved), bottom = 6.dp)
                    MixShelf(saved, pinned, last, session, mixer)
                }
            }
            item("nature") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_sounds)) { open(R.string.amb_sounds) }
                    SoundGrid(AmbientCatalog.weather.take(6), selected, mixer::toggle)
                }
            }
            item("lofi") {
                TrackShelf(AmbientSection.Beats, session, personal.favorites, mixer, open)
            }
            item("soundtracks") {
                TrackShelf(AmbientSection.Soundtracks, session, personal.favorites, mixer, open)
            }
            if (personal.favorites.isNotEmpty()) item("favorites") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_your_sounds), bottom = 6.dp) { open(R.string.amb_favorites) }
                    SoundColumns(personal.favorites.toList(), session, mixer)
                }
            }
            item("moods") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_moods))
                    ExploreRail { width ->
                        items(AmbientCatalog.moments, key = { it }) { mood ->
                            val scene = AmbientCatalog.scenes.last { it.mood == mood }
                            Box(Modifier.width(width).aspectRatio(1.25f).ambientCover()
                                .clickable(role = Role.Button) { open(mood) }) {
                                Artwork(scene.art, Modifier.matchParentSize())
                                Shade(Modifier.matchParentSize())
                                Label(stringResource(mood), 17, 21, Color.White, FontWeight.Bold, lines = 2,
                                    modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
                            }
                        }
                    }
                }
            }
            item("instruments") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_instruments), bottom = 8.dp) { open(R.string.amb_instruments) }
                    SoundColumns(AmbientCatalog.instruments, session, mixer)
                }
            }
            item("escapes") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_escape)) { open(R.string.amb_escape) }
                    ExploreRail { width ->
                        items(AmbientCatalog.escapes, key = { it.id }) { scene ->
                            SceneCard(scene, session, Modifier.width(width * 1.72f), expand)
                        }
                    }
                }
            }
            item("backgrounds") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_backgrounds), bottom = 8.dp) { open(R.string.amb_backgrounds) }
                    SoundColumns(AmbientCatalog.backgrounds, session, mixer, rows = 4)
                }
            }
            item("sleep") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_sleep_section)) { open(R.string.amb_sleep_section) }
                    ExploreRail { width ->
                        items(AmbientCatalog.sleep, key = { it.id }) { scene ->
                            SceneCard(scene, session, Modifier.width(width), expand, portrait = true)
                        }
                    }
                }
            }
            item("meditation") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_meditation), bottom = 8.dp) { open(R.string.amb_meditation) }
                    SoundColumns(AmbientCatalog.meditation, session, mixer)
                }
            }
            item("noise") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_noise)) { open(R.string.amb_noise) }
                    ExploreRail { width ->
                        items(AmbientCatalog.noise, key = { it.id }) { sound ->
                            val active = sound in selected
                            Column(Modifier.width(width * .77f).semantics { this.selected = active }
                                .clickable(role = Role.Button) { mixer.toggle(sound) }) {
                                Box(Modifier.fillMaxWidth().aspectRatio(1f).ambientCover()) {
                                    SoundArt(sound, Modifier.matchParentSize())
                                    ActiveMark(active, Modifier.align(Alignment.TopEnd))
                                }
                                Label(stringResource(sound.title), 14, 18, weight = FontWeight.Medium, lines = 2,
                                    modifier = Modifier.padding(top = 7.dp))
                            }
                        }
                    }
                }
            }
            val recent = personal.recent.filter { it.layers.keys != selected && it !in pinned && saved.none { s -> s.mix == it } }
            if (recent.isNotEmpty()) item("recent") {
                Column {
                    ExploreSectionTitle(stringResource(R.string.amb_recent), bottom = 6.dp)
                    MixShelf(emptyList(), recent, null, session, mixer)
                }
            }
            item("library") {
                Column(Modifier.padding(bottom = 22.dp)) {
                    ExploreSectionTitle(stringResource(R.string.amb_all), top = exploreSectionGap) { open(R.string.amb_all) }
                    IosTextButton(onClick = { open(R.string.amb_credits) }, modifier = Modifier.padding(start = 8.dp)) {
                        Label(stringResource(R.string.amb_credits), 14, 19, ambientSecondary)
                    }
                }
            }
        }
    }
    AmbientCatalog.scenes.find { it.id == fullscreen }?.let { scene ->
        ImmersiveScene(scene, mixer) { fullscreen = null }
    }
}

@Composable
private fun TrackShelf(section: AmbientSection, session: Session, favorites: Set<Sound>,
    mixer: AmbientMixer, open: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth().padding(top = exploreSectionGap, end = exploreEdge),
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                ExploreSectionTitle(stringResource(section.title), top = 0.dp, bottom = 0.dp) { open(section.title) }
            }
            ShuffleControls(section, session, mixer)
        }
        ExploreRail { width ->
            items(AmbientCatalog.tracks(section), key = { it.id }) { sound ->
                val active = sound == session.mix.track
                Column(Modifier.width(width).semantics { selected = active }
                    .clickable(role = Role.Button) {
                        if (active) mixer.togglePlayback() else mixer.toggle(sound)
                    }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f).ambientCover()) {
                        SoundArt(sound, Modifier.matchParentSize())
                        Box(Modifier.align(Alignment.BottomEnd).padding(9.dp).size(32.dp)
                            .background(Color.Black.copy(.62f), CircleShape), contentAlignment = Alignment.Center) {
                            PlaybackIcon(active && session.playing, Color.White)
                        }
                        FavoriteButton(sound, favorites, mixer, Modifier.align(Alignment.TopEnd), true)
                    }
                    Spacer(Modifier.height(7.dp))
                    Label(stringResource(sound.title), 14, 18, weight = FontWeight.Medium, reserve = true)
                    Label(stringResource(requireNotNull(sound.detail)), 13, 17, ambientSecondary, reserve = true)
                }
            }
        }
    }
}

@Composable
internal fun ShuffleControls(section: AmbientSection, session: Session, mixer: AmbientMixer,
    choices: List<Sound> = AmbientCatalog.tracks(section)) {
    val current = session.shuffledTrack?.takeIf { it.section == section }
    IosIconToggleButton(checked = current != null, enabled = current != null || choices.size > 1,
        onCheckedChange = { mixer.shuffle(section, choices) }) {
        Icon(Icons.Rounded.Shuffle, stringResource(
            if (current == null) R.string.amb_shuffle else R.string.amb_shuffle_off, stringResource(section.title)))
    }
    if (current != null && session.playing) {
        IosIconButton(onClick = { mixer.advance(current) }) {
            Icon(Icons.Rounded.SkipNext, stringResource(R.string.amb_skip))
        }
    }
}

@Composable
internal fun Artwork(art: String, modifier: Modifier) {
    AsyncImage(model = AmbientUrls.art(art), contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
}

@Composable
internal fun Shade(modifier: Modifier) {
    Box(modifier.background(Brush.verticalGradient(.23f to Color.Transparent, 1f to Color.Black.copy(.8f))))
}

@Composable
internal fun PlaybackIcon(playing: Boolean, color: Color = MaterialTheme.colorScheme.onSurface) {
    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
        stringResource(if (playing) R.string.amb_pause else R.string.amb_play),
        Modifier.size(24.dp), tint = color)
}

@Composable
private fun FeaturedRail(scenes: List<Scene>, feed: LazyListState, enabled: Boolean,
    session: Session, mixer: AmbientMixer, expand: (Scene) -> Unit) {
    val rail = rememberLazyListState()
    val visible by remember(feed, rail) {
        derivedStateOf {
            val row = feed.layoutInfo.visibleItemsInfo.find { it.key == "scenes" }
            if (row == null || row.offset + row.size < row.size * .5f || feed.isScrollInProgress ||
                rail.isScrollInProgress) null
            else rail.layoutInfo.visibleItemsInfo.minByOrNull { kotlin.math.abs(it.offset) }?.key
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 5.dp)) {
        val height = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
        val landscape = height < 520.dp && maxWidth > height
        val thumbWidth = (height * .35f).coerceIn(120.dp, 168.dp)
        val width = if (landscape) ((maxWidth - 56.dp) / 2).coerceIn(350.dp, 456.dp)
            else ((maxWidth - 80.dp) / 2).coerceIn(116.dp, 180.dp) * 2 + exploreGap
        val lines = if (LocalDensity.current.fontScale > 1.15f || width < 274.dp) 2 else 1
        ShelfRow(state = rail, contentPadding = PaddingValues(horizontal = exploreEdge),
            horizontalArrangement = Arrangement.spacedBy(exploreGap),
            flingBehavior = rememberSnapFlingBehavior(rail, snapPosition = SnapPosition.Start)) {
            items(scenes, key = { it.id }) { scene ->
                val active = session.matches(scene)
                val card = Modifier.width(width).semantics { selected = active }
                    .clickable(role = Role.Button) { mixer.play(scene) }
                val film = enabled && visible == scene.id
                if (landscape) {
                    Row(card, horizontalArrangement = Arrangement.spacedBy(exploreGap),
                        verticalAlignment = Alignment.CenterVertically) {
                        FeaturedImage(scene, active && session.playing, film, expand, Modifier.width(thumbWidth), compact = true)
                        FeaturedLabels(scene, 2, Modifier.weight(1f))
                    }
                } else {
                    Column(card) {
                        FeaturedLabels(scene, lines, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(exploreGap))
                        FeaturedImage(scene, active && session.playing, film, expand, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturedLabels(scene: Scene, lines: Int, modifier: Modifier) {
    Column(modifier) {
        Label(stringResource(scene.mood).uppercase(), 10, 14, ambientSecondary, FontWeight.SemiBold, reserve = true)
        Label(stringResource(scene.title), 17, 21, weight = FontWeight.Medium, reserve = true)
        Label(layerNames(scene.mix, short = true), 17, 21, ambientSecondary, lines = lines, reserve = true)
    }
}

@Composable
private fun FeaturedImage(scene: Scene, playing: Boolean, film: Boolean, expand: (Scene) -> Unit, modifier: Modifier, compact: Boolean = false) {
    Box(modifier.aspectRatio(1.5f).ambientCover(RoundedCornerShape(14.dp))) {
        Artwork(scene.art, Modifier.matchParentSize())
        if (film) AmbientFilm(scene, Modifier.matchParentSize())
        Box(Modifier.align(Alignment.BottomEnd).padding(12.dp).size(40.dp)
            .background(Color.White.copy(.94f), CircleShape), contentAlignment = Alignment.Center) {
            PlaybackIcon(playing, Color.Black)
        }
        IosIconButton(onClick = { expand(scene) }, modifier = Modifier.align(if (compact) Alignment.TopStart else Alignment.TopEnd).padding(6.dp)) {
            Icon(Icons.Rounded.Fullscreen, stringResource(R.string.amb_fullscreen), Modifier.size(34.dp)
                .background(Color.Black.copy(.48f), CircleShape).padding(6.dp), tint = Color.White)
        }
    }
}

@Composable
private fun SceneCard(scene: Scene, session: Session, modifier: Modifier, expand: (Scene) -> Unit, portrait: Boolean = false) {
    val active = session.matches(scene)
    Box(modifier.aspectRatio(if (portrait) .86f else 1.66f).ambientCover()
        .semantics { selected = active }.clickable(role = Role.Button) { expand(scene) }) {
        Artwork(if (portrait) scene.portrait else scene.art, Modifier.matchParentSize())
        Shade(Modifier.matchParentSize())
        Label(stringResource(scene.title), 17, 21, Color.White, FontWeight.Bold, lines = 2,
            modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
        if (active) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(30.dp)
            .background(Color.Black.copy(.5f), CircleShape), contentAlignment = Alignment.Center) {
            PlaybackIcon(session.playing, Color.White)
        }
    }
}

@Composable
internal fun layerNames(mix: Mix, short: Boolean = false): String {
    val resources = LocalContext.current.resources
    return mix.layers.keys.joinToString(" · ") { sound ->
        resources.getString(if (!short) sound.title else when (sound) {
            Sound.Train -> R.string.amb_short_train
            Sound.Guitar -> R.string.amb_short_guitar
            Sound.Shore -> R.string.amb_short_shore
            Sound.Pads -> R.string.amb_short_pads
            Sound.Breeze -> R.string.amb_short_breeze
            else -> sound.title
        })
    }
}

@Composable
private fun ActiveMark(active: Boolean, modifier: Modifier) {
    Icon(if (active) Icons.Rounded.Check else Icons.Rounded.Add, null,
        modifier.padding(7.dp).size(22.dp)
            .background(if (active) Color.White else Color.Black.copy(.52f), CircleShape).padding(3.dp),
        tint = if (active) Color.Black else Color.White)
}

@Composable
private fun SoundGrid(sounds: List<Sound>, active: Set<Sound>, onToggle: (Sound) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = exploreEdge)) {
        val minTile = 22.dp + 57.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns = when {
            maxWidth > 650.dp && (maxWidth - exploreGap * 5) / 6 >= minTile -> 6
            (maxWidth - exploreGap * 2) / 3 < minTile -> 2
            else -> 3
        }
        Column(verticalArrangement = Arrangement.spacedBy(exploreGap)) {
            for (group in sounds.chunked(columns)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(exploreGap)) {
                    for (sound in group) {
                        val on = sound in active
                        val name = stringResource(sound.title)
                        Box(Modifier.weight(1f).aspectRatio(1f).ambientCover()
                            .then(if (on) Modifier.border(2.dp, LocalContentColor.current, ambientSquare) else Modifier)
                            .semantics { selected = on }.clickable(role = Role.Button,
                                onClickLabel = stringResource(if (on) R.string.amb_remove else R.string.amb_layer_add, name)
                            ) { onToggle(sound) }) {
                            SoundArt(sound, Modifier.matchParentSize())
                            Shade(Modifier.matchParentSize())
                            ActiveMark(on, Modifier.align(Alignment.TopEnd))
                            Label(name, 14, 18, Color.White, FontWeight.SemiBold, lines = 2,
                                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 9.dp, vertical = 8.dp))
                        }
                    }
                }
            }
        }
    }
}
