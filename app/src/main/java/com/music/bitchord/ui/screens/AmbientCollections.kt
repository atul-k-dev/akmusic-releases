package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.DrawerStyle

import com.music.bitchord.ui.icons.SfIcons

import com.music.bitchord.ui.components.IosSwitch

import com.music.bitchord.ui.components.IosIconButton

import com.music.bitchord.ui.components.IosTextButton

import com.music.bitchord.ui.components.IosDropdownMenuItem

import com.music.bitchord.ui.components.IosDropdownMenu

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.ambient.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.draw.drawWithCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import kotlin.math.sin

@Composable
internal fun SoundArt(sound: Sound, modifier: Modifier) {
    if (sound.art != null) {
        Artwork(sound.art, modifier)
        return
    }
    val index = AmbientCatalog.noise.indexOf(sound)
    val tones = noiseColors[index]
    Box(modifier.drawWithCache {
        val fill = Brush.linearGradient(listOf(Color(tones.first), Color(tones.second)))
        val paths = List(22) { line ->
            Path().apply {
                for (i in 0..80) {
                    val x = i / 80f
                    val y = .23f + line * .026f + .14f * sin(x * (5 + index) + line * .11f) +
                        .06f * sin(x * 11f - line * .065f + index)
                    if (i == 0) moveTo(0f, y * size.height) else lineTo(x * size.width, y * size.height)
                }
            }
        }
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = size.width * .0035f)
        onDrawBehind {
            drawRect(fill)
            paths.forEach { drawPath(it, Color.White.copy(.48f), style = stroke) }
        }
    })
}

private val noiseColors = listOf(
    0xff9caab6 to 0xff435969, 0xff9a725a to 0xff432c27, 0xffc48997 to 0xff6b384f,
    0xff839b8d to 0xff2e4646, 0xff6999ae to 0xff344c60, 0xff807468 to 0xff302a32,
    0xff72779e to 0xff292843, 0xff686884 to 0xff242632,
    0xff93afc6 to 0xff2e3e56, 0xff699f93 to 0xff183635, 0xffaaa59e to 0xff4c414d,
    0xff91a9b3 to 0xff335065, 0xffcd9b71 to 0xff4e3227, 0xff8d779b to 0xff35223e,
    0xff6b8fbb to 0xff222544,
)

@Composable
internal fun FavoriteButton(sound: Sound, favorites: Set<Sound>, mixer: AmbientMixer,
    modifier: Modifier = Modifier, overArt: Boolean = false) {
    val on = sound in favorites
    IosIconButton(onClick = { mixer.favorite(sound) }, modifier = modifier) {
        Icon(if (on) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            stringResource(if (on) R.string.amb_unfavorite else R.string.amb_favorite, stringResource(sound.title)),
            if (overArt) Modifier.size(30.dp).background(Color.Black.copy(.52f), CircleShape).padding(6.dp)
            else Modifier.size(21.dp),
            tint = if (overArt) Color.White else if (on) MaterialTheme.colorScheme.primary else ambientSecondary)
    }
}

@Composable
internal fun SoundColumns(sounds: List<Sound>, session: Session, mixer: AmbientMixer, rows: Int = 3) {
    ExploreRail { width ->
        items(sounds.chunked(rows), key = { it.first().id }) { group ->
            Column(Modifier.width(width * 2 + exploreGap)) {
                group.forEachIndexed { i, sound ->
                    if (i > 0) Hairline()
                    SoundRow(sound, session, mixer)
                }
            }
        }
    }
}

@Composable
private fun Hairline() {
    HorizontalDivider(Modifier.padding(start = 60.dp), thickness = .5.dp, color = LocalContentColor.current.copy(.16f))
}

@Composable
internal fun SoundRow(
    sound: Sound,
    session: Session,
    mixer: AmbientMixer,
    favorites: Set<Sound>? = null,
    inDrawer: Boolean = false,
) {
    val on = sound in session.mix.layers
    val title = stringResource(sound.title)
    val action = stringResource(if (on) R.string.amb_remove else R.string.amb_layer_add, title)
    val description = when {
        sound.bpm != null && sound.key != null -> stringResource(R.string.amb_bpm, sound.bpm, sound.key)
        sound.detail != null -> stringResource(sound.detail)
        else -> stringResource(sound.section.title)
    }
    Row(Modifier.fillMaxWidth().semantics { selected = on }
        .clickable(role = Role.Button, onClickLabel = action) { mixer.toggle(sound) }
        .heightIn(min = 56.dp)
        .then(if (inDrawer) Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            else Modifier.padding(vertical = 4.dp)), verticalAlignment = Alignment.CenterVertically) {
        SoundArt(sound, if (inDrawer) Modifier.size(42.dp).ambientCover(DrawerStyle.tile)
            else Modifier.size(48.dp).ambientCover(RoundedCornerShape(6.dp)))
        Spacer(Modifier.width(exploreGap))
        Column(Modifier.weight(1f)) {
            Label(title, 14, 20, weight = FontWeight.Medium, lines = 2)
            Label(description, 13, 17, ambientSecondary, lines = 2)
        }
        if (favorites != null) FavoriteButton(sound, favorites, mixer)
        Icon(if (on) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline, null, Modifier.size(24.dp),
            tint = if (on) MaterialTheme.colorScheme.primary else ambientSecondary)
    }
}

@Composable
internal fun AmbientCollectionScreen(title: Int, state: LazyListState, padding: PaddingValues) {
    val mixer = AmbientMixer.get(LocalContext.current)
    val session by mixer.session.collectAsStateWithLifecycle()
    val personal by mixer.preferences.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val section = AmbientSection.entries.firstOrNull { it.title == title }
    val scenes = when (title) {
        R.string.amb_escape -> AmbientCatalog.escapes
        R.string.amb_sleep_section -> AmbientCatalog.sleep
        else -> AmbientCatalog.scenes.filter { it.mood == title }
    }
    var fullscreen by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AmbientSection.All) }
    var tempo by rememberSaveable { mutableIntStateOf(0) }
    val all = section == AmbientSection.All
    val selected = if (all) filter else section
    val sounds = remember(context, selected, query, tempo, personal.favorites) {
        Sound.entries.filter { sound ->
            val matches = when (selected) {
                AmbientSection.All -> true
                AmbientSection.Favorites -> sound in personal.favorites
                else -> selected == sound.section
            }
            matches && (selected != AmbientSection.Beats || when (tempo) {
                1 -> (sound.bpm ?: Int.MAX_VALUE) < 75
                2 -> (sound.bpm ?: 0) >= 75
                else -> true
            }) && (query.isBlank() || listOfNotNull(sound.title, sound.section.title, sound.detail)
                .any { context.getString(it).contains(query.trim(), ignoreCase = true) })
        }
    }
    val credits = if (section == AmbientSection.Credits) rememberCredits() else emptyList()
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), state = state,
            contentPadding = padding) {
            item("heading") { ExplorePageTitle(stringResource(title)) }
            if (section == AmbientSection.Credits) {
                item("credits") {
                    Column(Modifier.padding(exploreEdge)) {
                        Label(stringResource(R.string.amb_noise_art), 16, 21, weight = FontWeight.Bold)
                        Label(stringResource(R.string.amb_noise_credit), 14, 19, ambientSecondary, lines = 3)
                    }
                }
                items(credits, key = { it.id }) { CreditRow(it) }
            } else if (section != null) {
                item("search") {
                    Column(Modifier.padding(horizontal = exploreEdge, vertical = 8.dp)) {
                        OutlinedTextField(query, { query = it }, singleLine = true,
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                            placeholder = { Label(stringResource(R.string.amb_search), 16, 21) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            trailingIcon = if (query.isEmpty()) null else ({
                                IosIconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, stringResource(R.string.amb_reset))
                                }
                            }))
                        if (all) FilterMenu(AmbientSection.entries.filter { it != AmbientSection.Credits }.map { it.title },
                            filter.title) { choice -> filter = AmbientSection.entries.first { it.title == choice } }
                        if (selected == AmbientSection.Beats) {
                            val filters = listOf(R.string.amb_all_beats, R.string.amb_slow_filter, R.string.amb_up_filter)
                            FilterMenu(filters, filters[tempo]) { tempo = filters.indexOf(it) }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Label(stringResource(R.string.amb_stream_count, sounds.size), 13, 18, ambientSecondary,
                                modifier = Modifier.weight(1f).padding(vertical = 6.dp))
                            if (selected == AmbientSection.Beats || selected == AmbientSection.Soundtracks) {
                                ShuffleControls(selected, session, mixer, sounds)
                            }
                        }
                    }
                }
                itemsIndexed(sounds, key = { _, sound -> sound.id }) { index, sound ->
                    Column(Modifier.padding(horizontal = exploreEdge)) {
                        if (index > 0) Hairline()
                        SoundRow(sound, session, mixer, personal.favorites)
                    }
                }
                if (sounds.isEmpty()) item("empty") {
                    Label(stringResource(if (selected == AmbientSection.Favorites && query.isBlank())
                        R.string.amb_empty_favorites else R.string.amb_nothing), 15, 21, ambientSecondary, lines = 3,
                        modifier = Modifier.padding(exploreEdge))
                }
                if (all) item("history") {
                    Row(Modifier.fillMaxWidth().padding(exploreEdge), verticalAlignment = Alignment.CenterVertically) {
                        Label(stringResource(R.string.amb_history), 15, 20, lines = 2, modifier = Modifier.weight(1f))
                        IosSwitch(personal.rememberRecent, mixer::history)
                    }
                }
            } else {
                items(scenes, key = { it.id }) { scene ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { mixer.play(scene) }
                        .padding(horizontal = exploreEdge, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(72.dp).ambientCover(), contentAlignment = Alignment.Center) {
                            Artwork(scene.art, Modifier.matchParentSize())
                            Box(Modifier.matchParentSize().background(Color.Black.copy(.30f)))
                            PlaybackIcon(session.matches(scene) && session.playing, Color.White)
                        }
                        Spacer(Modifier.width(exploreGap))
                        Column(Modifier.weight(1f)) {
                            Label(stringResource(scene.title), 16, 21, weight = FontWeight.SemiBold, lines = 2)
                            Label(layerNames(scene.mix), 14, 18, ambientSecondary, lines = 3)
                        }
                        IosIconButton(onClick = {
                            if (!session.matches(scene)) mixer.play(scene)
                            fullscreen = scene.id
                        }) { Icon(Icons.Rounded.Fullscreen, stringResource(R.string.amb_fullscreen)) }
                    }
                }
            }
        }
    }
    scenes.find { it.id == fullscreen }?.let { scene -> ImmersiveScene(scene, mixer) { fullscreen = null } }
}

@Composable
private fun FilterMenu(choices: List<Int>, selected: Int, choose: (Int) -> Unit) {
    fun label(id: Int) = if (id == R.string.amb_all) R.string.amb_categories else id
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clickable(role = Role.Button) { expanded = true }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Label(stringResource(label(selected)), 16, 21, weight = FontWeight.SemiBold, lines = 2)
            Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.amb_filter))
        }
        IosDropdownMenu(expanded, { expanded = false }) {
            choices.forEach { id ->
                IosDropdownMenuItem(text = { Text(stringResource(label(id))) },
                    trailingIcon = if (id == selected) ({ Icon(SfIcons.Check, null) }) else null,
                    onClick = { expanded = false; choose(id) })
            }
        }
    }
}

private data class Credit(val id: String, val title: String, val creator: String,
    val details: String, val source: String, val license: String)

@Composable
private fun rememberCredits(): List<Credit> {
    val context = LocalContext.current
    val credits by produceState(emptyList<Credit>(), context) {
        value = withContext(Dispatchers.IO) {
            listOf("audio", "art").flatMap { file ->
                val json = context.assets.open("ambient/$file.json").bufferedReader().use { JSONArray(it.readText()) }
                List(json.length()) { i ->
                    val row = json.getJSONObject(i)
                    val id = row.getString("id")
                    val sound = if (file == "audio") Sound.entries.find { it.id == id } else null
                    val sourceTitle = row.optString("title")
                    val title = when {
                        sound == null -> sourceTitle
                        row.getString("source").startsWith("https://") &&
                            !sourceTitle.equals(context.getString(sound.title), ignoreCase = true) ->
                            context.getString(sound.title) + " · " + sourceTitle
                        else -> context.getString(sound.title)
                    }
                    Credit("$file/$id", title,
                        listOf(row.getString("creator"), row.optString("album"), row.optString("sampleCredit"))
                            .filter(String::isNotBlank).joinToString(" · "),
                        row.getString("license") + " · " + row.getString("modifications"),
                        row.getString("source"), row.optString("licenseUrl"))
                }.distinctBy { Triple(it.source, it.title, it.details) }
            }
        }
    }
    return credits
}

@Composable
private fun CreditRow(credit: Credit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(horizontal = exploreEdge, vertical = 8.dp)) {
        Label(credit.title, 15, 20, weight = FontWeight.SemiBold, lines = 16)
        Label(credit.creator, 14, 19, lines = 5)
        Label(credit.details, 13, 18, ambientSecondary, lines = 8)
        Row {
            if (credit.source.startsWith("https://")) IosTextButton(onClick = { context.openCatalogLink(credit.source) }) {
                Text(stringResource(R.string.amb_source))
            }
            if (credit.license.startsWith("https://")) IosTextButton(onClick = { context.openCatalogLink(credit.license) }) {
                Text(stringResource(R.string.amb_license))
            }
        }
        HorizontalDivider(color = ambientSecondary.copy(.18f), thickness = .5.dp)
    }
}
