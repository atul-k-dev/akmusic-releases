package com.music.bitchord.ui.player

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SearchDock(
    query: String, placeholder: String, editing: Boolean, onQueryChange: (String) -> Unit,
    onEdit: () -> Unit, onVoice: () -> Unit, onSubmit: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val muted = if (ink == Color.White) Color(0xffb3b3b8) else Color(0xff7d7d82)
    val scale = 1f / LocalDensity.current.fontScale.coerceAtMost(1f)
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = (16 * scale).sp, color = ink)
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val manager = LocalFocusManager.current
    fun focusInput() {
        if (editing) {
            focus.requestFocus()
            keyboard?.show()
        } else onEdit()
    }
    LaunchedEffect(editing) { if (editing) focusInput() }
    Row(Modifier.fillMaxSize().padding(start = 39.dp), verticalAlignment = Alignment.CenterVertically) {
        if (editing) {
            BasicTextField(value = query, onValueChange = onQueryChange, singleLine = true,
                textStyle = style, cursorBrush = SolidColor(Color(0xfffa3048)),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    if (query.isNotBlank()) {
                        manager.clearFocus()
                        onSubmit()
                    }
                }),
                modifier = Modifier.weight(1f).focusRequester(focus).semantics { contentDescription = "Search music" },
                decorationBox = { input ->
                    Box(Modifier.fillMaxWidth().height(45.dp), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) Text(placeholder, style = style, color = muted, maxLines = 1)
                        input()
                    }
                })
        } else Text(query.ifEmpty { placeholder }, Modifier.weight(1f), style = style,
            color = if (query.isEmpty()) muted else ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (query.isEmpty()) {
            Box(Modifier.size(45.dp).dockButton("Voice search", action = onVoice), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.MicNone, null, Modifier.size(20.dp), tint = muted)
            }
        } else {
            Box(Modifier.size(45.dp).dockButton("Clear search") {
                onQueryChange("")
                focusInput()
            }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Cancel, null, Modifier.size(19.dp), tint = muted)
            }
        }
    }
}
