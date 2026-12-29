package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

@Composable
fun IosButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    colors: ButtonColors = ButtonDefaults.buttonColors(contentColor = MaterialTheme.colorScheme.onPrimary),
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick, modifier = modifier.iosPress(source).heightIn(min = 50.dp),
        enabled = enabled, shape = shape,
        colors = colors, contentPadding = contentPadding, interactionSource = source, elevation = null,
    ) {
        ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold)) {
            content()
        }
    }
}

@Composable
fun IosTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = CircleShape,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    TextButton(
        onClick = onClick, modifier = modifier.iosPress(source), enabled = enabled,
        colors = colors, shape = shape, contentPadding = contentPadding, interactionSource = source,
    ) {
        ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium)) {
            content()
        }
    }
}

@Composable
fun IosIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    IconButton(onClick, modifier.iosPress(source, .93f), enabled, colors, source, content)
}

/** Use a focusable popup so that the anchor, keyboard and outside-tap behavior
 * also work inside a scrolling list or a separate modal window. */
@Composable
fun IosSecondaryButton(
    onClick: () -> Unit,
    colors: ButtonColors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    content: @Composable RowScope.() -> Unit,
) {
    IosTextButton(
        onClick, Modifier.background(IosSurface.secondary(darkSurface()), CircleShape),
        colors = colors, content = content,
    )
}

@Composable
fun IosIconToggleButton(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    IconToggleButton(
        checked, onCheckedChange, modifier = Modifier.iosPress(source, .93f), enabled = enabled,
        interactionSource = source, content = content,
    )
}

internal class MenuPosition(private val onPivot: (TransformOrigin) -> Unit) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val w = popupContentSize.width
        val h = popupContentSize.height
        val left = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.left else anchorBounds.right - w
        val x = left.coerceIn(0, (windowSize.width - w).coerceAtLeast(0))
        val below = windowSize.height - anchorBounds.bottom
        val down = below >= h || below >= anchorBounds.top
        val y = (if (down) anchorBounds.bottom else anchorBounds.top - h)
            .coerceIn(0, (windowSize.height - h).coerceAtLeast(0))
        onPivot(TransformOrigin(((anchorBounds.center.x - x).toFloat() / w.coerceAtLeast(1)).coerceIn(0f, 1f),
            if (down) 0f else 1f))
        return IntOffset(x, y)
    }
}

@Composable
fun IosDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val visible = remember { androidx.compose.animation.core.MutableTransitionState(false) }
    visible.targetState = expanded
    if (!visible.currentState && !visible.targetState && visible.isIdle) return
    val reduce = LocalReduceMotion.current
    val transition = rememberTransition(visible, label = "dropdown")
    val progress = transition.animateFloat(transitionSpec = {
        if (reduce) tween(100) else if (targetState) spring(.93f, 675f) else tween(125)
    }, label = "dropdownScale") { if (it) 1f else 0f }
    var pivot by remember { mutableStateOf(TransformOrigin.Center) }
    val position = remember { MenuPosition { pivot = it } }
    Popup(
        popupPositionProvider = position, onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        val dark = darkSurface()
        // Reserve space for the outer shadow inside the popup window.
        Box(Modifier.clickable(remember { MutableInteractionSource() }, null, onClick = onDismissRequest)
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 20.dp)) {
            Column(
                Modifier.widthIn(min = 206.dp, max = IosSurface.menuWidth).width(IntrinsicSize.Max)
                    .graphicsLayer {
                        val p = progress.value
                        transformOrigin = pivot
                        alpha = (p * 1.35f).coerceIn(0f, 1f)
                        if (!reduce) {
                            scaleX = .84f + .16f * p
                            scaleY = scaleX
                        }
                    }
                    .iosDepth(IosSurface.menu, dark)
                .clip(IosSurface.menu)
                .background(IosSurface.glass(dark))
                    .verticalScroll(rememberScrollState()).padding(6.dp),
                content = content,
            )
        }
    }
}

@Composable
fun IosDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val dark = darkSurface()
    val interaction = remember { MutableInteractionSource() }
    val down by interaction.collectIsPressedAsState()
    val ink = if (destructive) IosSurface.destructive(dark) else MaterialTheme.colorScheme.onSurface
    CompositionLocalProvider(LocalContentColor provides ink.copy(alpha = if (enabled) 1f else .38f)) {
        Row(
            Modifier.fillMaxWidth().clip(IosSurface.menuItem)
                .background(if (down) ink.copy(.09f) else Color.Transparent)
                .clickable(interaction, null, enabled, role = Role.Button, onClick = onClick)
                .heightIn(min = 46.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (leadingIcon != null) Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { leadingIcon() }
            Box(Modifier.weight(1f)) {
                ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 22.sp, letterSpacing = (-.25).sp)) { text() }
            }
            if (trailingIcon != null) Box(Modifier.size(20.dp)) { trailingIcon() }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IosSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    activeColor: Color = Color.White.copy(.92f),
    inactiveColor: Color = Color.White.copy(.26f),
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val dragging by interaction.collectIsDraggedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val reduced = LocalReduceMotion.current
    val scale = animateFloatAsState(
        if (!reduced && (dragging || pressed)) 1.16f else 1f,
        spring(.81f, 610f), label = "sliderThumb",
    )
    Slider(
        value = value, onValueChange = onValueChange,
        modifier = modifier.heightIn(min = 48.dp),
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange, steps = steps, interactionSource = interaction,
        thumb = {
            Box(
                Modifier.size(37.dp, 24.dp)
                    .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                    .dropShadow(CircleShape, Shadow(
                        radius = 2.dp, color = Color.Black.copy(.12f), offset = DpOffset(0.dp, 1.dp),
                    ))
                    .background(Color.White, CircleShape),
            )
        },
        track = { state ->
            val extent = (valueRange.endInclusive - valueRange.start).coerceAtLeast(.0001f)
            val fraction = ((state.value - valueRange.start) / extent).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(6.dp).background(inactiveColor, CircleShape)) {
                Box(Modifier.fillMaxWidth(fraction).height(6.dp).background(activeColor, CircleShape))
            }
        },
    )
}
