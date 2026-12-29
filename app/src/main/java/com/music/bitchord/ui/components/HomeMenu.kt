package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.model.HomeChip
import com.music.bitchord.ui.icons.SfIcons

@Composable
internal fun Modifier.tabActionSurface(): Modifier {
    val colors = MaterialTheme.colorScheme
    val fill = if (colors.background == Color.Black) Color(0xFF262628) else colors.surfaceVariant
    return background(fill, CircleShape)
}

@Composable
internal fun TabOptions(
    description: String,
    onSettings: () -> Unit,
    refreshing: Boolean = false,
    filtered: Boolean = false,
    items: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IosIconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp).tabActionSurface()) {
            if (refreshing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Rounded.MoreHoriz, description,
                tint = if (filtered) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
        IosDropdownMenu(
            expanded = menu,
            onDismissRequest = { menu = false },
            ) {
            IosDropdownMenuItem(
                text = { Text(stringResource(R.string.settings)) },
                leadingIcon = { Icon(SfIcons.Settings, null) },
                onClick = { menu = false; onSettings() },
            )
            items { menu = false }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeMenu(
    chips: List<HomeChip>,
    selected: HomeChip?,
    showFilters: Boolean,
    refreshing: Boolean,
    onRefresh: (() -> Unit)?,
    onSettings: () -> Unit,
    onHistory: (() -> Unit)? = null,
    onSelect: (HomeChip?) -> Unit,
) {
    var filters by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.home_filters)
    TabOptions(stringResource(R.string.home_options), onSettings, refreshing, selected != null) { dismiss ->
        if (onHistory != null) IosDropdownMenuItem(
            text = { Text(stringResource(R.string.listening_history)) },
            leadingIcon = { Icon(SfIcons.History, null) },
            onClick = { dismiss(); onHistory() },
        )
        if (showFilters) IosDropdownMenuItem(
            text = { Text(label) },
            leadingIcon = { Icon(SfIcons.Tune, null) },
            onClick = { dismiss(); filters = true },
        )
        if (onRefresh != null) IosDropdownMenuItem(
            text = { Text(stringResource(R.string.home_refresh)) },
            leadingIcon = { Icon(SfIcons.Cached, null) },
            enabled = !refreshing,
            onClick = { dismiss(); onRefresh() },
        )
    }
    if (filters && showFilters) {
        IosBottomSheet(
            onDismissRequest = { filters = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            title = label,
        ) {
            val dark = darkSurface()
            LazyColumn(
                Modifier.fillMaxWidth().padding(horizontal = DrawerStyle.gutter)
                    .padding(bottom = DrawerStyle.gutter).drawerGroup(dark).selectableGroup(),
            ) {
                item {
                    FilterOption(stringResource(R.string.home_all), selected == null) {
                        filters = false
                        onSelect(null)
                    }
                }
                items(chips) { chip ->
                    DrawerDivider(dark, start = 18.dp)
                    FilterOption(chip.title, chip == selected) {
                        filters = false
                        onSelect(chip)
                    }
                }
                if (chips.isEmpty()) item {
                    Text(stringResource(R.string.home_no_filters), Modifier.padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun FilterOption(label: String, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp)
            .selectable(active, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp))
        if (active) {
            Box(Modifier.size(22.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center) {
                Icon(SfIcons.Check, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}
