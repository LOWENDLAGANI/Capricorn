package com.minetallest.capri.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import kotlinx.coroutines.launch
import com.minetallest.capri.data.Device
import com.minetallest.capri.data.Settings

/** The saved settings, provided once at the root. */
val LocalS = compositionLocalOf { Settings() }

/** Material window width classes, from the window the app actually has. */
enum class WidthClass { COMPACT, MEDIUM, EXPANDED; val wide get() = this != COMPACT }
fun widthClassOf(w: Dp) = when { w < 600.dp -> WidthClass.COMPACT; w < 840.dp -> WidthClass.MEDIUM; else -> WidthClass.EXPANDED }
val LocalWidthClass = compositionLocalOf { WidthClass.COMPACT }

/** Centres a single column and stops it at [max], so wide windows never stretch text into a ribbon. */
fun Modifier.adaptiveContentWidth(max: Dp = 840.dp) = fillMaxWidth().wrapContentWidth().widthIn(max = max).fillMaxWidth()
fun Modifier.readableWidth() = adaptiveContentWidth()

val Pill = CircleShape

/** The built-in palette by id, else the first one. */
fun palette(id: String): Palette = PALETTES.firstOrNull { it.id == id } ?: PALETTES[0]

/** A primary ring around whatever has D-pad or keyboard focus, so a TV remote always shows where it is. */
@Composable
fun Modifier.focusRing(src: InteractionSource, shape: Shape): Modifier {
    if (LocalS.current.perf == "lite" && !Device.isTv) return this
    val focused by src.collectIsFocusedAsState()
    if (!focused) return this
    val w by animateDpAsState(3.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "ring")
    return border(w, MaterialTheme.colorScheme.primary, shape)
}

/** Squash-on-press with an expressive spatial spring, plus ripple, clipped to [shape]. */
@Composable
fun Modifier.springClick(shape: Shape = RoundedCornerShape(20.dp), onLongClick: (() -> Unit)? = null,
                         src: MutableInteractionSource = remember { MutableInteractionSource() }, onClick: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val base = if (LocalS.current.calm) this else {
        val pressed by src.collectIsPressedAsState()
        // D-pad and keyboard focus (TV remotes) lifts the card a little; touch phones skip the focus observer altogether
        val focused = if (Device.isTv) src.collectIsFocusedAsState().value else false
        val k by animateFloatAsState(if (pressed) .94f else if (focused) 1.04f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "press")
        this.graphicsLayer { scaleX = k; scaleY = k }
    }
    return base.focusRing(src, shape).clip(shape).combinedClickable(src, ripple(), onLongClick = onLongClick, onClick = {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress); onClick()
    })
}

/** Segmented list corners: 20dp outer, 4dp inner. */
fun colShape(i: Int, n: Int) = RoundedCornerShape(if (i == 0) 20.dp else 4.dp, if (i == 0) 20.dp else 4.dp,
    if (i == n - 1) 20.dp else 4.dp, if (i == n - 1) 20.dp else 4.dp)

/** Medium (56dp) M3E button: the screen's completion action. */
@Composable
fun CtaButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
              enabled: Boolean = true, tonal: Boolean = false, loading: Boolean = false) {
    val h = ButtonDefaults.MediumContainerHeight
    val content: @Composable RowScope.() -> Unit = {
        if (loading) LoadingIndicator(Modifier.size(ButtonDefaults.iconSizeFor(h) + 8.dp), color = LocalContentColor.current)
        else icon?.let { Icon(it, null, Modifier.size(ButtonDefaults.iconSizeFor(h))) }
        if (loading || icon != null) Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(h)))
        Text(text, style = ButtonDefaults.textStyleFor(h), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    val m = modifier.fillMaxWidth().heightIn(min = h)
    if (tonal) FilledTonalButton(onClick, modifier = m, enabled = enabled && !loading, shapes = ButtonDefaults.shapesFor(h), contentPadding = ButtonDefaults.contentPaddingFor(h), content = content)
    else Button(onClick, modifier = m, enabled = enabled && !loading, shapes = ButtonDefaults.shapesFor(h), contentPadding = ButtonDefaults.contentPaddingFor(h), content = content)
}

@Composable
fun SheetTitle(title: String, icon: ImageVector? = null, subtitle: String? = null) =
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        icon?.let {
            Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie6Sided.toShape()), contentAlignment = Alignment.Center) {
                Icon(it, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.width(14.dp))
        }
        Column {
            Text(title, style = MaterialTheme.typography.headlineSmallEmphasized)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }

/** Animated close for in-sheet buttons: slides the sheet down, then runs the sheet's onDismiss. */
val LocalSheetClose = staticCompositionLocalOf<() -> Unit> { {} }

/** Standard sheet: skip partial state, edge-to-edge, scrollable content supplied by caller. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapriSheet(onDismiss: () -> Unit, dismissible: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val canHide by rememberUpdatedState(dismissible)
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { it != SheetValue.Hidden || canHide })
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val close: () -> Unit = remember { { scope.launch { state.hide() }.invokeOnCompletion { dismiss() } } }
    ModalBottomSheet(onDismiss, sheetState = state, sheetMaxWidth = 640.dp, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        CompositionLocalProvider(LocalSheetClose provides close) { content() }
    }
}

/** Live morph between two normalized MaterialShapes polygons. */
class MorphShape(private val morph: Morph, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val p = morph.toPath(progress); p.transform(android.graphics.Matrix().apply { setScale(size.width, size.height) })
        return Outline.Generic(p.asComposePath())
    }
}

/** Hero blob: morphs to shapes[index] with the expressive slow spatial spring and a quarter turn. */
@Composable
fun MorphBlob(shapes: List<RoundedPolygon>, index: Int, size: Dp, color: Color, modifier: Modifier = Modifier,
              surfaceModifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    var from by remember { mutableIntStateOf(index) }; var to by remember { mutableIntStateOf(index) }
    val prog = remember { Animatable(1f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(index) { if (index != to) { from = to; to = index; prog.snapTo(0f); prog.animateTo(1f, spec) } }
    val morph = remember(from, to) { Morph(shapes[from % shapes.size], shapes[to % shapes.size]) }
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val mShape = MorphShape(morph, prog.value)
        Box(Modifier.matchParentSize().graphicsLayer {
            rotationZ = (to + prog.value - 1) * 90f
            clip = surfaceModifier !== Modifier
            shape = mShape
        }.background(color, mShape).then(surfaceModifier))
        content()
    }
}
