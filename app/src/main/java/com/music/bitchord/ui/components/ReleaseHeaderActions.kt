package com.music.bitchord.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.screens.openCatalogLink
import com.music.bitchord.ui.screens.shareCatalogLink

@Composable
internal fun ReleaseHeaderActions(
    title: String, url: String?, searchLabel: Int? = null, search: (() -> Unit)? = null,
    sort: (() -> Unit)? = null, more: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val ink = MaterialTheme.colorScheme.onSurface
    var expanded by remember(url) { mutableStateOf(false) }
    if (url != null) IosIconButton(onClick = { context.shareCatalogLink(title, url) }) {
        Icon(SfIcons.Share, stringResource(R.string.share), Modifier.size(22.dp), tint = ink)
    }
    Box {
        IosIconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.MoreHoriz, stringResource(R.string.more), Modifier.size(22.dp), tint = ink)
        }
        IosDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (search != null && searchLabel != null) IosDropdownMenuItem(text = { Text(stringResource(searchLabel)) },
                leadingIcon = { Icon(BitChordIcons.Search, null) },
                onClick = { expanded = false; search() })
            if (sort != null) IosDropdownMenuItem(text = { Text(stringResource(R.string.sort_songs)) },
                leadingIcon = { Icon(SfIcons.Reorder, null) },
                onClick = { expanded = false; sort() })
            if (url?.startsWith("https://music.apple.com/") == true) IosDropdownMenuItem(text = { Text(stringResource(R.string.new_open_original)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                onClick = { expanded = false; context.openCatalogLink(url) })
            if (url != null) IosDropdownMenuItem(text = { Text(stringResource(R.string.new_copy)) },
                leadingIcon = { Icon(SfIcons.ContentCopy, null) }, onClick = {
                expanded = false
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText(title, url))
            })
            if (more != null) IosDropdownMenuItem(text = { Text(stringResource(R.string.more)) },
                leadingIcon = { Icon(SfIcons.Miscellaneous, null) },
                onClick = { expanded = false; more() })
        }
    }
}
