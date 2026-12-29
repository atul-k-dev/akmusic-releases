package com.music.bitchord.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import dev.chrisbanes.haze.HazeState

@Composable
internal fun IosDialogWindow(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        content()
    }
}

/** Shared bounds, material and dismissal for both in-tree and window-hosted alerts. */
@Composable
internal fun AlertScaffold(
    hazeState: HazeState?,
    onDismiss: () -> Unit,
    frosted: Boolean = true,
    modifier: Modifier = Modifier,
    width: Dp = IosSurface.alertWidth,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = darkSurface()
    val reduced = LocalReduceMotion.current
    val solid by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val progress = remember { Animatable(0f) }
    val dismiss by rememberUpdatedState(onDismiss)
    var closing by remember { mutableStateOf(false) }
    val close = { closing = true }
    BackHandler(onBack = close)
    LaunchedEffect(closing, reduced) {
        if (closing) {
            progress.animateTo(0f, tween(if (reduced) 90 else 155))
            dismiss()
            // Busy editors may reject dismissal. Restore their card in that case.
            closing = false
        } else {
            progress.animateTo(1f, if (reduced) tween(100) else spring(.91f, 550f))
        }
    }
    val fill = IosSurface.glass(dark)
    val shape = IosSurface.card
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.matchParentSize().graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
            .background(IosSurface.scrim(dark))
            .clickable(remember { MutableInteractionSource() }, null, onClick = close))
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Column(
                Modifier.safeDrawingPadding().imePadding().padding(16.dp).width(width)
                    .graphicsLayer {
                        val p = progress.value
                        alpha = (p * 1.6f).coerceIn(0f, 1f)
                        if (!reduced) {
                            scaleX = .94f + .06f * p
                            scaleY = scaleX
                        }
                    }
                    .iosDepth(shape, dark).clip(shape)
                    .then(if (solid || !frosted || hazeState == null) Modifier.background(fill)
                        else Modifier.optimizedHazeEffect(hazeState, menuFrost(fill, if (dark) .82f else .86f)))
                    .pointerInput(Unit) {}.semantics { dialog() }
                    .verticalScroll(rememberScrollState()).padding(vertical = 14.dp),
                content = content,
            )
        }
    }
}

private enum class ActionRole { Primary, Secondary, Destructive }
private val LocalActionRole = compositionLocalOf { ActionRole.Secondary }

@Composable
internal fun IosAlertButton(
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val role = LocalActionRole.current
    val dark = darkSurface()
    val source = remember { MutableInteractionSource() }
    val primary = role == ActionRole.Primary && enabled
    val fill = if (primary) MaterialTheme.colorScheme.primary else IosSurface.secondary(dark)
    val ink = when {
        !enabled -> MaterialTheme.colorScheme.onSurface.copy(.36f)
        primary -> if (fill.luminance() > .55f) Color.Black else Color.White
        role == ActionRole.Destructive -> IosSurface.destructive(dark)
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        Modifier.iosPress(source).heightIn(min = 48.dp).clip(CircleShape)
            .background(fill).clickable(source, null, enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides ink) {
            ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(
                fontSize = 17.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
                fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            ), content)
        }
    }
}

/** Short actions share the line. Longer translations stack with confirm first. */
@Composable
internal fun AlertActions(
    confirm: @Composable () -> Unit,
    cancel: @Composable () -> Unit,
    destructive: Boolean = false,
) {
    Layout(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
        content = {
            CompositionLocalProvider(LocalActionRole provides ActionRole.Secondary, content = cancel)
            CompositionLocalProvider(LocalActionRole provides
                if (destructive) ActionRole.Destructive else ActionRole.Primary, content = confirm)
        },
    ) { children, constraints ->
        val w = constraints.maxWidth
        val gap = 8.dp.roundToPx()
        val side = ((w - gap) / 2).coerceAtLeast(0)
        val stacked = children.any { it.maxIntrinsicWidth(Constraints.Infinity) > side }
        val (cancelButton, confirmButton) = children.map {
            it.measure(Constraints.fixedWidth(if (stacked) w else side))
        }
        val vGap = 12.dp.roundToPx()
        val height = if (stacked) confirmButton.height + cancelButton.height + vGap
            else maxOf(confirmButton.height, cancelButton.height)
        layout(w, height) {
            cancelButton.placeRelative(0, if (stacked) confirmButton.height + vGap else 0)
            confirmButton.placeRelative(if (stacked) 0 else w - side, 0)
        }
    }
}

@Composable
internal fun AlertAction(
    label: String,
    emphasised: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val role = when {
        destructive -> ActionRole.Destructive
        emphasised -> ActionRole.Primary
        else -> ActionRole.Secondary
    }
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp), propagateMinConstraints = true) {
        CompositionLocalProvider(LocalActionRole provides role) {
            IosAlertButton(onClick, enabled) { Text(label) }
        }
    }
}

@Composable
internal fun IosAlertDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    text: (@Composable () -> Unit)? = null,
    destructive: Boolean = false,
) {
    IosDialogWindow(onDismissRequest) {
        AlertScaffold(null, onDismissRequest) {
            Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp,
                    lineHeight = 22.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold), title)
                if (text != null) {
                    Spacer(Modifier.height(10.dp))
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface.copy(.72f)) {
                        ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 22.sp, textAlign = TextAlign.Center), text)
                    }
                }
            }
            AlertActions(confirmButton, dismissButton, destructive)
        }
    }
}

@Composable
internal fun DeleteActionSheet(
    message: String,
    label: String,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    IosDialogWindow(onDismiss) {
        AlertScaffold(null, onDismiss, width = 260.dp) {
            Text(
                message, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 22.sp),
            )
            AlertAction(label, emphasised = false, onClick = onDelete, destructive = true)
            AlertAction(stringResource(R.string.cancel), emphasised = false, onClick = onDismiss)
        }
    }
}
