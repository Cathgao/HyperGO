package com.eggfine.hypergo.ui.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.data.UiStyle

internal val LocalFlymeControls = staticCompositionLocalOf { false }

/** Local to the Flyme settings. Shared pickers and sliders get the same blue, independent of wallpaper colours. */
@Composable
internal fun FlymeTheme(content: @Composable () -> Unit) {
    if (LocalFlymeControls.current) {
        content()
        return
    }
    val dark = LocalIsDarkTheme.current
    val colors = remember(dark) {
        // Flyme 12.7 Settings, fd_sys_color_primary_blue and the matching system surfaces.
        val accent = if (dark) Color(0xFF1564ED) else Color(0xFF206CFF)
        HyperGoSemanticColors(
            pageBackground = if (dark) Color(0xFF0B0B0C) else Color(0xFFF5F5F5),
            cardSurface = if (dark) Color(0xFF1C1C1E) else Color.White,
            primaryText = if (dark) Color(0xFFEEEEEE) else Color.Black,
            secondaryText = if (dark) Color(0x73EBEBF5) else Color(0x993C3C43),
            accent = accent, onActiveContainer = accent,
            activeContainer = accent.copy(.1f),
            elevatedSurface = if (dark) Color(0xFF292C33) else Color(0xFFF1F5F9),
            divider = if (dark) Color(0x0DFFFFFF) else Color(0x0D000000)
        )
    }
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val palette = base.copy(
        primary = colors.accent, onPrimary = Color.White, secondary = colors.accent,
        background = colors.pageBackground, surface = colors.cardSurface, onSurface = colors.primaryText,
        onSurfaceVariant = colors.secondaryText, surfaceContainer = colors.cardSurface,
        surfaceContainerHigh = colors.cardSurface, secondaryContainer = colors.activeContainer,
        primaryContainer = colors.activeContainer, onPrimaryContainer = colors.accent,
        surfaceVariant = colors.elevatedSurface, outlineVariant = colors.divider, surfaceTint = Color.Transparent
    )
    val tones = if (dark) DarkFlymeTones else LightFlymeTones
    MaterialTheme(colorScheme = palette) {
        CompositionLocalProvider(LocalFlymeControls provides true, LocalHyperGoColors provides colors,
            LocalUiStyle provides UiStyle.NATIVE, LocalFlymeTones provides tones,
            LocalIndication provides remember(tones) { FlymePress(tones.pressed) }, content = content)
    }
}

@Composable
internal fun FlymeScaffold(
    title: String,
    back: () -> Unit,
    pin: (() -> Unit)?,
    pinned: Boolean,
    share: (() -> Unit)?,
    reset: (() -> Unit)?,
    restartTargets: List<RestartTarget>,
    restart: ((RestartTarget) -> Unit)?,
    bottom: (@Composable () -> Unit)?,
    content: @Composable (PaddingValues, Modifier) -> Unit
) = FlymeTheme {
    val c = LocalHyperGoColors.current
    var menu by remember { mutableIntStateOf(0) }
    val close = { menu = 0 }
    val toasts = remember { FlymeToasts() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Scaffold(
        containerColor = c.pageBackground,
        topBar = {
            Row(
                Modifier.fillMaxWidth().background(c.pageBackground).statusBarsPadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .padding(horizontal = 8.dp).heightIn(min = 64.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BarIcon(back) {
                    Icon(painterResource(R.drawable.flyme_back), stringResource(R.string.back),
                        Modifier.size(24.dp).scale(if (rtl) -1f else 1f, 1f), tint = c.primaryText)
                }
                Text(title, Modifier.weight(1f).padding(start = 2.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), color = c.primaryText,
                    fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                val more = listOfNotNull(
                    pin?.let { FlymeMenuItem(stringResource(if (pinned) R.string.unpin_from_home else R.string.pin_to_home), it) },
                    share?.let { FlymeMenuItem(stringResource(R.string.share_page), it) },
                    reset?.let { FlymeMenuItem(stringResource(R.string.reset_page), it) },
                    if (restart == null || restartTargets.isEmpty()) null
                    else FlymeMenuItem(stringResource(R.string.quick_restart)) { menu = 2 }
                )
                if (more.isNotEmpty()) Box {
                    val name = stringResource(R.string.fly_more)
                    BarIcon({ menu = 1 }) {
                        Icon(painterResource(R.drawable.flyme_more), name, Modifier.size(12.dp, 24.dp),
                            tint = if (menu == 1) c.primaryText.copy(.2f) else c.primaryText)
                    }
                    FlymeMenu(menu == 1, name, more, close)
                }
            }
            if (restart != null) FlymeActionSheet(menu == 2, stringResource(R.string.quick_restart),
                restartTargets.map { Triple(stringResource(it.labelRes), it.needsConfirm) { restart(it) } }, close)
        },
        bottomBar = {
            if (bottom != null) Box(Modifier.fillMaxWidth().navigationBarsPadding().imePadding()) { bottom() }
        }
    ) { padding ->
        CompositionLocalProvider(LocalFlymeToasts provides toasts) {
            Box {
                content(padding, Modifier.fillMaxSize())
                FlymeToastHost(toasts)
            }
        }
    }
}

/** 48 dp to touch around an icon that starts 20 dp from the edge. */
@Composable
private fun BarIcon(click: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.size(48.dp).flymeIconLayer().clickable(remember { MutableInteractionSource() }, FlymeIconPress,
        role = Role.Button, onClick = click), contentAlignment = Alignment.Center) { icon() }
}

/** Rows on one card. The next card or header follows after 16 dp. */
@Composable
internal fun FlymeGroup(content: @Composable ColumnScope.() -> Unit) {
    val card = remember { FlymeCard() }
    CompositionLocalProvider(LocalFlymeCard provides card) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 16.dp)
            .clip(RoundedCornerShape(10.dp)).background(LocalHyperGoColors.current.cardSurface)
            .onPlaced { card.place = it }.padding(vertical = FlymeCardEdge), content = content)
    }
}

@Composable
internal fun FlymeSection(label: String) {
    Text(label, modifier = Modifier.padding(start = 32.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)
        .hyperGoSearchHighlight(LocalHighlightedItemTitle.current == label),
        color = LocalHyperGoColors.current.secondaryText, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun FlymeRow(
    title: String,
    summary: String?,
    interaction: Modifier,
    trailing: @Composable () -> Unit
) {
    val c = LocalHyperGoColors.current
    Row(Modifier.fillMaxWidth()
        .hyperGoSearchHighlight(LocalHighlightedItemTitle.current == title)
        .then(interaction).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.primaryText, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            if (!summary.isNullOrBlank()) Text(summary, color = c.secondaryText, fontSize = 14.sp, lineHeight = 20.sp)
        }
        trailing()
    }
}

@Composable
internal fun FlymeToggle(title: String, summary: String? = null, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val c = LocalHyperGoColors.current
    val tones = LocalFlymeTones.current
    val view = LocalView.current
    val travel = with(LocalDensity.current) { 18.dp.toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val slide by animateFloatAsState(if (checked) 1f else 0f,
        spring(dampingRatio = if (checked) .81f else .69f, stiffness = 570f), label = "Flyme switch")
    var drag by remember { mutableStateOf<Float?>(null) }
    val change: (Boolean) -> Unit = { next ->
        if (next != checked) {
            view.performHapticFeedback(if (next) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.TOGGLE_OFF)
            onCheckedChange(next)
        }
    }
    FlymeRow(title, summary, Modifier.toggleable(checked, role = Role.Switch, onValueChange = change)) {
        val position = drag ?: slide
        Box(
            Modifier.size(40.dp, 22.dp).background(androidx.compose.ui.graphics.lerp(
                tones.mark, c.accent, position.coerceIn(0f, 1f)), CircleShape)
                .draggable(
                    state = rememberDraggableState { delta -> drag = ((drag ?: slide) + delta / travel).coerceIn(0f, 1f) },
                    orientation = Orientation.Horizontal, reverseDirection = rtl,
                    onDragStopped = { speed ->
                        val at = drag ?: slide
                        drag = null
                        change(if (kotlin.math.abs(speed) > travel * 8f) speed > 0 else at > .5f)
                    }
                ).padding(4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Spacer(Modifier.offset(x = 18.dp * position).size(14.dp).background(tones.onBrand, CircleShape))
        }
    }
}

/** Leads on to something. The current value, where there is one, stands below the title. */
@Composable
internal fun FlymeAction(
    title: String,
    summary: String? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) = FlymeRow(title, summary, if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (trailingContent != null) trailingContent() else if (onClick != null) FlymeArrow()
    }
}

@Composable
internal fun FlymeArrow() = Icon(
    painterResource(R.drawable.flyme_next), null, Modifier.size(24.dp), LocalFlymeTones.current.strong
)

/** The current value stands below the title, as on every list preference. */
@Composable
internal fun FlymeChoice(
    title: String, options: List<String>, selectedIndex: Int, shown: String? = options.getOrNull(selectedIndex), again: Boolean = false,
    onSelectedIndexChange: (Int) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    FlymeRow(title, shown, Modifier.clickable { open = true }) {
        Icon(painterResource(R.drawable.flyme_choice), null, Modifier.size(24.dp), LocalFlymeTones.current.strong)
    }
    FlymeChoiceSheet(open, title, options, selectedIndex, { open = false }, again, onSelectedIndexChange)
}
