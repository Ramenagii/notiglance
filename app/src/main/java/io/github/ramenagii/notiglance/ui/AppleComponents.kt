package io.github.ramenagii.notiglance.ui

import android.os.Build
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.res.vectorResource
import io.github.ramenagii.notiglance.R
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.ramenagii.notiglance.ui.theme.Apple
import io.github.ramenagii.notiglance.ui.theme.AppleType

/** Cards float with a soft blue glow, as on the asset sheet. No hard edges or outlines. */
val CardShape = RoundedCornerShape(28.dp)

/** The rounded tile behind icons. */
val TileShape = RoundedCornerShape(40)

@Composable
fun Modifier.card(): Modifier {
    val c = Apple.colors
    return shadow(if (c.isDark) 0.dp else 10.dp, CardShape, clip = false, ambientColor = c.cardShadow, spotColor = c.cardShadow)
        .clip(CardShape)
        .background(c.cell)
}

@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier) {
    Box(modifier.size(44.dp).background(Apple.colors.tile, TileShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(24.dp), tint = Apple.colors.tint)
    }
}

/** Critically damped spring, about 0.35s response: settles without overshoot and can be interrupted. */
fun <T> appleSpring() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 320f)

// ---- Glass ----------------------------------------------------------------------------------

/** Holds the scrolling content that floating glass controls blur. */
class GlassBackdrop internal constructor(internal val layer: GraphicsLayer?) {
    internal var origin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassBackdrop(): GlassBackdrop {
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && LocalView.current.isHardwareAccelerated
    val layer = if (supportsBlur) rememberGraphicsLayer() else null
    return remember(layer) { GlassBackdrop(layer) }
}

fun Modifier.glassSource(backdrop: GlassBackdrop): Modifier = if (backdrop.layer == null) this else this
    .onGloballyPositioned { backdrop.origin = it.positionInRoot() }
    .drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
    }

/** Real backdrop blur on Android 12+. Older versions get a nearly solid fill so text stays readable. */
@Composable
fun Modifier.glass(backdrop: GlassBackdrop, shape: Shape): Modifier {
    val c = Apple.colors
    val rim = Brush.verticalGradient(listOf(c.glassRimTop, c.glassRimBottom))
    val lifted = this.shadow(if (c.isDark) 0.dp else 6.dp, shape, clip = true, ambientColor = Color(0x33000000), spotColor = Color(0x33000000))
    if (backdrop.layer == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        return lifted.background(c.glassFallback).border(1.dp, rim, shape)
    }
    val blurLayer = rememberGraphicsLayer()
    val radius = with(LocalDensity.current) { 18.dp.toPx() }
    val blur = remember(radius) { BlurEffect(radius, radius, TileMode.Clamp) }
    var position by remember { mutableStateOf(Offset.Zero) }
    return lifted
        .onGloballyPositioned { position = it.positionInRoot() }
        .drawBehind {
            val shift = backdrop.origin - position
            blurLayer.renderEffect = blur
            blurLayer.record {
                drawRect(c.background)
                translate(shift.x, shift.y) { drawLayer(backdrop.layer) }
            }
            drawLayer(blurLayer)
            drawRect(c.glassFill)
        }
        .border(1.dp, rim, shape)
}

@Composable
fun TileIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    PressableBox(
        onClick = onClick,
        modifier = Modifier.size(48.dp).clip(TileShape).background(Apple.colors.tile)
    ) {
        Icon(icon, contentDescription, tint = Apple.colors.tint, modifier = Modifier.size(24.dp))
    }
}

/** Responds on touch-down by scaling slightly instead of showing a ripple. */
@Composable
fun PressableBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, spring(stiffness = 1200f), label = "press")
    Box(
        modifier = Modifier
            .scale(scale)
            .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
            .then(modifier),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
fun PrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Apple.colors
    PressableBox(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 54.dp)
            .shadow(if (c.isDark) 0.dp else 8.dp, CircleShape, clip = false, ambientColor = c.cardShadow, spotColor = c.cardShadow)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(c.buttonTop, c.buttonBottom)))
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(label, style = AppleType.headline.copy(fontSize = 18.sp), color = c.onTint, textAlign = TextAlign.Center)
    }
}

@Composable
fun PlainButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    PressableBox(onClick = onClick, modifier = modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, style = AppleType.headline, color = Apple.colors.tint, textAlign = TextAlign.Center)
    }
}

// ---- Screen ---------------------------------------------------------------------------------

/** Large title that collapses into the bar. Controls float on glass; content fades under them. */
@Composable
fun AppleScreen(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.(GlassBackdrop) -> Unit = {},
    bottomBar: (@Composable (GlassBackdrop) -> Unit)? = null,
    listState: LazyListState = rememberLazyListState(),
    leading: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit
) {
    val c = Apple.colors
    val backdrop = rememberGlassBackdrop()
    val collapsePx = with(LocalDensity.current) { AppleType.largeTitle.lineHeight.roundToPx() }
    val collapsed by remember(listState, collapsePx) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > collapsePx }
    }
    val barTitleAlpha by animateFloatAsState(if (collapsed) 1f else 0f, appleSpring(), label = "barTitle")
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize().background(c.background)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding().glassSource(backdrop).background(c.background),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = top + 60.dp,
                bottom = bottom + if (bottomBar != null) 96.dp else 32.dp
            )
        ) {
            item(key = "largeTitle") {
                Row(
                    Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    leading?.invoke()
                    Column {
                        Text(title, style = AppleType.largeTitle, color = c.label, modifier = Modifier.semantics { heading() })
                        if (subtitle != null) Text(subtitle, style = AppleType.subhead, color = c.secondaryLabel)
                    }
                }
            }
            content()
        }

        // Scroll-edge fade instead of a hard bar border
        Box(
            Modifier
                .fillMaxWidth()
                .height(top + 72.dp)
                .background(
                    Brush.verticalGradient(
                        0f to c.background,
                        0.72f to c.background.copy(alpha = 0.96f),
                        1f to c.background.copy(alpha = 0f)
                    )
                )
        )
        // Allocate the title only the space left between the actual controls. A fixed
        // inset clips long app names and overlaps Caught up at larger font sizes.
        Row(
            Modifier.fillMaxWidth().padding(top = top + 4.dp, start = 16.dp, end = 16.dp).height(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) TileIconButton(ImageVector.vectorResource(R.drawable.ic_back), "Back", onBack)
            Box(Modifier.weight(1f).padding(start = if (onBack != null) 10.dp else 4.dp, end = 8.dp)) {
                if (barTitleAlpha > 0.01f) {
                    Text(
                        title, style = AppleType.headline, color = c.label,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.alpha(barTitleAlpha)
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { actions(backdrop) }
        }
        if (bottomBar != null) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(bottom + 88.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to c.background.copy(alpha = 0f),
                            1f to c.background.copy(alpha = 0.9f)
                        )
                    )
            )
            Box(Modifier.align(Alignment.BottomCenter)) { bottomBar(backdrop) }
        }
    }
}

// ---- Grouped lists --------------------------------------------------------------------------

@Composable
fun SectionHeader(text: String) {
    Text(
        text,
        style = AppleType.footnote.copy(fontWeight = FontWeight.SemiBold),
        color = Apple.colors.secondaryLabel,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 8.dp).semantics { heading() }
    )
}

@Composable
fun SectionFooter(text: String) {
    Text(
        text,
        style = AppleType.footnote,
        color = Apple.colors.secondaryLabel,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)
    )
}

@Composable
fun InsetGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().card(), content = content)
}

@Composable
fun Separator(inset: Dp = 16.dp) {
    Box(Modifier.fillMaxWidth().padding(horizontal = inset).height(1.dp).background(Apple.colors.separator))
}

/** Highlights on touch-down like a UIKit table cell. */
@Composable
fun Cell(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(if (pressed) Apple.colors.cellPressed else Color.Transparent)
            .then(
                if (onClick != null) Modifier.clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
                else Modifier
            )
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
fun Chevron() {
    Icon(
        ImageVector.vectorResource(R.drawable.ic_chevron_right),
        contentDescription = null,
        tint = Apple.colors.secondaryLabel.copy(alpha = 0.6f),
        modifier = Modifier.size(20.dp)
    )
}

@Composable
fun SettingRow(
    title: String,
    value: String? = null,
    titleColor: Color = Apple.colors.label,
    showChevron: Boolean = false,
    onClick: () -> Unit
) {
    Cell(onClick = onClick) {
        Text(title, style = AppleType.body, color = titleColor, modifier = Modifier.weight(1f))
        if (value != null) Text(value, style = AppleType.body, color = Apple.colors.secondaryLabel)
        if (showChevron) Chevron()
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val c = Apple.colors
    val track by animateColorAsState(if (checked) c.tint else c.fill, appleSpring(), label = "track")
    val x by animateDpAsState(if (checked) 22.dp else 2.dp, appleSpring(), label = "thumb")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = AppleType.body, color = c.label, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Box(Modifier.size(51.dp, 31.dp).clip(CircleShape).background(track)) {
            Box(
                Modifier
                    .offset { IntOffset(x.roundToPx(), 2.dp.roundToPx()) }
                    .size(27.dp)
                    .shadow(2.dp, CircleShape)
                    .background(if (checked) c.onTint else c.secondaryLabel, CircleShape)
            )
        }
    }
}

@Composable
fun <T> SegmentedControl(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = Apple.colors
    if (options.isEmpty()) return
    val scale = LocalDensity.current.fontScale
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val segmentWidth = maxWidth / options.size
        val stack = segmentWidth < 48.dp || segmentWidth < 40.dp * scale
        val group = Modifier.fillMaxWidth().selectableGroup()
            .background(c.fill, RoundedCornerShape(26.dp)).padding(2.dp)
        val choice: @Composable (T, Modifier) -> Unit = { option, itemModifier ->
            val active = selected == option
            Box(
                itemModifier
                    .heightIn(min = 48.dp)
                    .clip(CircleShape)
                    .then(if (active) Modifier.background(c.segmentThumb).border(1.dp, c.tint, CircleShape) else Modifier)
                    .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(option) })
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label(option),
                    style = AppleType.subhead.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                    textAlign = TextAlign.Center,
                    color = if (active) c.tint else c.label
                )
            }
        }
        if (stack) {
            Column(group) { options.forEach { choice(it, Modifier.fillMaxWidth()) } }
        } else {
            Row(group, verticalAlignment = Alignment.CenterVertically) {
                options.forEach { choice(it, Modifier.weight(1f)) }
            }
        }
    }
}

// ---- Alert ----------------------------------------------------------------------------------

data class AlertAction(
    val label: String,
    val destructive: Boolean = false,
    val bold: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun AppleAlert(title: String, message: String?, actions: List<AlertAction>, onDismiss: () -> Unit) {
    val c = Apple.colors
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .width(300.dp)
                .clip(RoundedCornerShape(32.dp))
                .background(c.cell)
                .verticalScroll(rememberScrollState())
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = AppleType.headline, color = c.label, textAlign = TextAlign.Center)
                if (message != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(message, style = AppleType.footnote, color = c.secondaryLabel, textAlign = TextAlign.Center)
                }
            }
            Column(
                Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                actions.forEach { action ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(if (action.bold) Color.Transparent else c.tile)
                            .clickable(role = Role.Button, onClick = action.onClick)
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            action.label, style = AppleType.headline, textAlign = TextAlign.Center,
                            color = if (action.destructive) c.red else c.tint
                        )
                    }
                }
            }
        }
    }
}
