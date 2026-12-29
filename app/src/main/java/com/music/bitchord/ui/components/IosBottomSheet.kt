package com.music.bitchord.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import kotlinx.coroutines.launch

@Composable
internal fun Modifier.iosPresentation(origin: TransformOrigin = TransformOrigin.Center): Modifier {
    val reduced = LocalReduceMotion.current
    val progress = remember { Animatable(0f) }
    LaunchedEffect(reduced) {
        progress.animateTo(1f, if (reduced) tween(95) else spring(.92f, 610f))
    }
    return graphicsLayer {
        transformOrigin = origin
        alpha = (progress.value * 1.75f).coerceIn(0f, 1f)
        if (!reduced) {
            scaleX = .87f + .13f * progress.value
            scaleY = scaleX
        }
    }
}

/** Keep Material's modal window, nested scroll, predictive Back and IME handling.
 * Draw the actual panel inside the moving window so the edge and shadow travel together. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IosBottomSheet(
    onDismissRequest: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    large: Boolean = false,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    properties: ModalBottomSheetProperties = ModalBottomSheetProperties(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = darkSurface()
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismissRequest)
    val close: () -> Unit = {
        scope.launch {
            sheetState.hide()
            if (!sheetState.isVisible) dismiss()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest, sheetState = sheetState,
        shape = RectangleShape, containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface, tonalElevation = 0.dp,
        scrimColor = IosSurface.sheetScrim(dark), properties = properties,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) }, dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(IosSurface.inset)
                .drawerPanel(dark, large),
        ) {
            DrawerHandle(dark)
            if (title != null) DrawerBar(title, stringResource(R.string.close), close, dark, trailing)
            content()
        }
    }
}
