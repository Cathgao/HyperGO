package com.eggfine.hypergo.ui.designsystem

import android.os.SystemClock
import android.text.BidiFormatter
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar as M3NavigationBar
import androidx.compose.material3.NavigationBarItem as M3NavigationBarItem
import androidx.compose.material3.OutlinedButton as M3OutlinedButton
import androidx.compose.material3.OutlinedTextField as M3OutlinedTextField
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider as M3Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch as M3Switch
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TextButton as M3TextButton
import androidx.compose.material3.TopAppBar as M3TopAppBar
import androidx.compose.material3.VerticalDivider as M3VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.HyperGoTab
import kotlin.math.abs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.InputField as MiuixInputField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar as MiuixNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiuixNavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SearchBar as MiuixSearchBar
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.basic.VerticalDivider as MiuixVerticalDivider
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.squircle.SquircleDefaults
import top.yukonga.miuix.kmp.squircle.addSquircleRect
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType
import top.yukonga.miuix.kmp.utils.overScrollVertical

/**
 * HyperOS G2 continuous-curvature squircle Shape powered by Miuix `addSquircleRect`.
 */
class HyperGoSquircleShape(val cornerRadius: Dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val maxRadius = minOf(size.width, size.height) * 0.5f
        val radiusPx = with(density) { cornerRadius.toPx() }.coerceIn(0f, maxRadius)
        val path = Path().apply {
            addSquircleRect(
                size.width,
                size.height,
                radiusPx,
                SquircleDefaults.Extension,
                false
            )
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        return other is HyperGoSquircleShape && other.cornerRadius == cornerRadius
    }

    override fun hashCode(): Int = cornerRadius.hashCode()
}

/**
 * Tactile press feedback modifier retained for Material fallback and custom canvases.
 */
@Composable
fun Modifier.hyperGoPressable(
    enabled: Boolean = true,
    pressedScale: Float = 0.988f,
    cornerRadius: Dp = 14.dp,
    onClick: (() -> Unit)? = null
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 700f),
        label = "hypergo_press_scale"
    )
    val highlightAlpha by animateFloatAsState(
        targetValue = if (isPressed && enabled) 1f else 0f,
        animationSpec = tween(durationMillis = if (isPressed) 65 else 160),
        label = "hypergo_press_alpha"
    )
    val pressColor = LocalHyperGoColors.current.pressOverlay

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
    } else {
        Modifier
    }

    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .then(clickMod)
        .drawWithContent {
            drawContent()
            if (highlightAlpha > 0.005f) {
                val r = cornerRadius.toPx()
                drawRoundRect(
                    color = pressColor.copy(alpha = pressColor.alpha * highlightAlpha),
                    cornerRadius = CornerRadius(r, r)
                )
            }
        }
}

@Composable
internal fun Modifier.hyperGoSearchHighlight(highlighted: Boolean): Modifier {
    val accent = if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val highlightBg by animateColorAsState(
        targetValue = if (highlighted) accent.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(durationMillis = 320),
        label = "search_item_highlight"
    )
    val tracker = LocalHighlightTracker.current
    val tracked = if (highlighted && tracker != null) this.onGloballyPositioned(tracker::report) else this
    return if (highlighted || highlightBg.alpha > 0.005f) {
        tracked.background(highlightBg)
    } else {
        tracked
    }
}

private fun miuixTabIcon(tab: HyperGoTab): ImageVector = when (tab) {
    HyperGoTab.MODULES -> HyperGoMiuixIcons.GridView
    HyperGoTab.SETTINGS -> HyperGoMiuixIcons.Settings
    HyperGoTab.ABOUT -> HyperGoMiuixIcons.Info
}

private fun m3TabIcon(tab: HyperGoTab, selected: Boolean): ImageVector = when (tab) {
    HyperGoTab.MODULES -> if (selected) Icons.Rounded.Extension else Icons.Outlined.Extension
    HyperGoTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
    HyperGoTab.ABOUT -> if (selected) Icons.Rounded.Info else Icons.Outlined.Info
}

/**
 * Renders a clean frameless Miuix icon without colored background blocks.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun HyperGoIconBadge(
    icon: ImageVector,
    iconTint: Color = Color.Unspecified,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    cornerRadius: Dp = 0.dp,
    iconSize: Dp = 24.dp,
    gradient: HyperGoIconGradient? = null
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixIcon(
                imageVector = icon,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurface,
                modifier = modifier.size(iconSize)
            )
        }

        UiStyle.NATIVE -> {
            M3Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = modifier.size(iconSize)
            )
        }
    }
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun HyperGoBentoTile(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    isHighlighted: Boolean = false,
    iconGradient: HyperGoIconGradient? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixCard(
                modifier = modifier,
                pressFeedbackType = PressFeedbackType.Sink,
                showIndication = true,
                onClick = onClick
            ) {
                ArrowPreference(
                    title = title,
                    summary = subtitle,
                    startAction = {
                        MiuixIcon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurface
                        )
                    },
                    endActions = {
                        if (!badgeText.isNullOrBlank()) {
                            MiuixText(
                                text = badgeText,
                                fontSize = MiuixTheme.textStyles.body2.fontSize,
                                color = MiuixTheme.colorScheme.onSurfaceVariantActions
                            )
                        }
                    },
                    onClick = onClick
                )
            }
        }

        UiStyle.NATIVE -> {
            Surface(
                onClick = onClick,
                modifier = modifier,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    M3Icon(imageVector = icon, contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        M3Text(text = title, style = MaterialTheme.typography.titleSmall)
                        if (!subtitle.isNullOrBlank()) {
                            M3Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (!badgeText.isNullOrBlank()) {
                        M3Text(
                            text = badgeText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixTopBarRestartMenu(
    restartTargets: List<RestartTarget>,
    onSelectRestartTarget: (RestartTarget) -> Unit
) {
    val resources = LocalResources.current
    val entries = remember(restartTargets, onSelectRestartTarget, resources) {
        val hostItems = restartTargets.filter { !it.needsConfirm }.map { target ->
            DropdownItem(
                text = resources.getString(target.labelRes),
                onClick = { onSelectRestartTarget(target) }
            )
        }
        val rebootItems = restartTargets.filter { it.needsConfirm }.map { target ->
            DropdownItem(
                text = resources.getString(target.labelRes),
                onClick = { onSelectRestartTarget(target) }
            )
        }
        buildList {
            if (hostItems.isNotEmpty()) add(DropdownEntry(items = hostItems))
            if (rebootItems.isNotEmpty()) add(DropdownEntry(items = rebootItems))
        }
    }
    if (entries.isEmpty()) return

    OverlayIconDropdownMenu(
        entries = entries,
        modifier = Modifier.padding(end = 12.dp)
    ) {
        MiuixIcon(
            imageVector = HyperGoMiuixIcons.Refresh,
            contentDescription = stringResource(R.string.quick_restart),
            tint = MiuixTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun NativeTopBarRestartMenu(
    restartTargets: List<RestartTarget>,
    onSelectRestartTarget: (RestartTarget) -> Unit
) {
    if (restartTargets.isEmpty()) return
    var menuExpanded by remember { mutableStateOf(false) }
    val hostTargets = remember(restartTargets) { restartTargets.filter { !it.needsConfirm } }
    val rebootTargets = remember(restartTargets) { restartTargets.filter { it.needsConfirm } }

    Box {
        M3IconButton(onClick = { menuExpanded = true }) {
            M3Icon(imageVector = Icons.Rounded.Refresh, contentDescription = stringResource(R.string.quick_restart))
        }
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false }
        ) {
            hostTargets.forEach { target ->
                DropdownMenuItem(
                    text = { M3Text(stringResource(target.labelRes)) },
                    onClick = {
                        menuExpanded = false
                        onSelectRestartTarget(target)
                    }
                )
            }
            if (hostTargets.isNotEmpty() && rebootTargets.isNotEmpty()) {
                HorizontalDivider()
            }
            rebootTargets.forEach { target ->
                DropdownMenuItem(
                    text = {
                        M3Text(
                            text = stringResource(target.labelRes),
                            color = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onSelectRestartTarget(target)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HyperGoScaffold(
    title: String,
    selectedTab: HyperGoTab,
    onTabSelected: (HyperGoTab) -> Unit,
    showTopBar: Boolean = true,
    onPresetsClick: (() -> Unit)? = null,
    onRestartClick: (() -> Unit)? = null,
    restartTargets: List<RestartTarget> = emptyList(),
    onSelectRestartTarget: ((RestartTarget) -> Unit)? = null,
    topBarActions: (@Composable RowScope.() -> Unit)? = null,
    bottomFloatingBar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues, Modifier) -> Unit
) {
    val hasRestartAction = (restartTargets.isNotEmpty() && onSelectRestartTarget != null) || onRestartClick != null
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val topAppBarState = key(selectedTab) { rememberTopAppBarState() }
            val scrollBehavior = MiuixScrollBehavior(topAppBarState)
            MiuixScaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    if (showTopBar) {
                        MiuixTopAppBar(
                            title = title,
                            scrollBehavior = scrollBehavior,
                            actions = {
                                topBarActions?.invoke(this)
                                if (onPresetsClick != null) {
                                    MiuixIconButton(
                                        onClick = onPresetsClick,
                                        modifier = Modifier.padding(end = if (hasRestartAction) 4.dp else 12.dp)
                                    ) {
                                        MiuixIcon(
                                            imageVector = HyperGoMiuixIcons.Tune,
                                            contentDescription = stringResource(R.string.presets),
                                            tint = MiuixTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                                if (restartTargets.isNotEmpty() && onSelectRestartTarget != null) {
                                    MiuixTopBarRestartMenu(
                                        restartTargets = restartTargets,
                                        onSelectRestartTarget = onSelectRestartTarget
                                    )
                                } else if (onRestartClick != null) {
                                    MiuixIconButton(
                                        onClick = onRestartClick,
                                        modifier = Modifier.padding(end = 12.dp)
                                    ) {
                                        MiuixIcon(
                                            imageVector = HyperGoMiuixIcons.Refresh,
                                            contentDescription = stringResource(R.string.quick_restart),
                                            tint = MiuixTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    BottomBarWithFloatingBar(bottomFloatingBar) {
                        MiuixNavigationBar {
                            HyperGoTab.entries.forEach { tab ->
                                val selected = tab == selectedTab
                                MiuixNavigationBarItem(
                                    selected = selected,
                                    onClick = { onTabSelected(tab) },
                                    icon = miuixTabIcon(tab),
                                    label = stringResource(tab.labelRes)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                val contentModifier = if (showTopBar) {
                    Modifier
                        .fillMaxSize()
                        .overScrollVertical()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                } else {
                    Modifier
                        .fillMaxSize()
                        .overScrollVertical()
                }
                content(innerPadding, contentModifier)
            }
        }

        UiStyle.NATIVE -> {
            M3Scaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    if (showTopBar) {
                        M3TopAppBar(
                            title = { M3Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            actions = {
                                topBarActions?.invoke(this)
                                if (onPresetsClick != null) {
                                    M3IconButton(onClick = onPresetsClick) {
                                        M3Icon(imageVector = Icons.Rounded.Tune, contentDescription = stringResource(R.string.presets))
                                    }
                                }
                                if (restartTargets.isNotEmpty() && onSelectRestartTarget != null) {
                                    NativeTopBarRestartMenu(
                                        restartTargets = restartTargets,
                                        onSelectRestartTarget = onSelectRestartTarget
                                    )
                                } else if (onRestartClick != null) {
                                    M3IconButton(onClick = onRestartClick) {
                                        M3Icon(imageVector = Icons.Rounded.Refresh, contentDescription = stringResource(R.string.quick_restart))
                                    }
                                }
                            }
                        )
                    }
                },
                bottomBar = {
                    BottomBarWithFloatingBar(bottomFloatingBar) {
                        M3NavigationBar {
                            HyperGoTab.entries.forEach { tab ->
                                val selected = tab == selectedTab
                                M3NavigationBarItem(
                                    selected = selected,
                                    onClick = { onTabSelected(tab) },
                                    icon = {
                                        M3Icon(
                                            imageVector = m3TabIcon(tab, selected),
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { M3Text(stringResource(tab.labelRes)) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                content(innerPadding, Modifier.fillMaxSize())
            }
        }
    }
}

/** Puts [floatingBar] above the navigation bar, or right above the keyboard while that is open. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BottomBarWithFloatingBar(
    floatingBar: (@Composable () -> Unit)?,
    navigationBar: @Composable () -> Unit
) {
    Column(Modifier.imePadding()) {
        floatingBar?.invoke()
        if (!WindowInsets.isImeVisible) navigationBar()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HyperGoSubPageScaffold(
    title: String,
    onBack: () -> Unit,
    onRestartClick: (() -> Unit)? = null,
    restartTargets: List<RestartTarget> = emptyList(),
    onSelectRestartTarget: ((RestartTarget) -> Unit)? = null,
    onResetPage: (() -> Unit)? = null,
    onPin: (() -> Unit)? = null,
    /** Whether something of this page is on the home page. */
    isPinned: Boolean = false,
    bottomFloatingBar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues, Modifier) -> Unit
) {
    val hasRestartAction = (restartTargets.isNotEmpty() && onSelectRestartTarget != null) || onRestartClick != null
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val topAppBarState = key(title) { rememberTopAppBarState() }
            val scrollBehavior = MiuixScrollBehavior(topAppBarState)
            MiuixScaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    MiuixTopAppBar(
                        title = title,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = {
                            MiuixIconButton(
                                onClick = onBack,
                                modifier = Modifier.padding(start = 16.dp)
                            ) {
                                MiuixIcon(
                                    imageVector = HyperGoMiuixIcons.Back,
                                    contentDescription = stringResource(R.string.back),
                                    tint = MiuixTheme.colorScheme.onSurface,
                                    // Unlike the Material icon, this one does not mirror itself.
                                    modifier = Modifier.scale(
                                        scaleX = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f,
                                        scaleY = 1f
                                    )
                                )
                            }
                        },
                        actions = {
                            if (onPin != null) {
                                MiuixIconButton(
                                    onClick = onPin,
                                    modifier = Modifier.padding(end = 4.dp)
                                ) {
                                    MiuixIcon(
                                        imageVector = HyperGoMiuixIcons.Pin,
                                        contentDescription = stringResource(R.string.pin_to_home),
                                        tint = if (isPinned) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (onResetPage != null) {
                                MiuixIconButton(
                                    onClick = onResetPage,
                                    modifier = Modifier.padding(end = if (hasRestartAction) 4.dp else 12.dp)
                                ) {
                                    MiuixIcon(
                                        imageVector = HyperGoMiuixIcons.Reset,
                                        contentDescription = stringResource(R.string.reset_page),
                                        tint = MiuixTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (restartTargets.isNotEmpty() && onSelectRestartTarget != null) {
                                MiuixTopBarRestartMenu(
                                    restartTargets = restartTargets,
                                    onSelectRestartTarget = onSelectRestartTarget
                                )
                            } else if (onRestartClick != null) {
                                MiuixIconButton(
                                    onClick = onRestartClick,
                                    modifier = Modifier.padding(end = 12.dp)
                                ) {
                                    MiuixIcon(
                                        imageVector = HyperGoMiuixIcons.Refresh,
                                        contentDescription = stringResource(R.string.quick_restart),
                                        tint = MiuixTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (bottomFloatingBar != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .imePadding()
                        ) {
                            bottomFloatingBar()
                        }
                    }
                }
            ) { innerPadding ->
                val contentModifier = Modifier
                    .fillMaxSize()
                    .overScrollVertical()
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                content(innerPadding, contentModifier)
            }
        }

        UiStyle.NATIVE -> {
            M3Scaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    M3TopAppBar(
                        title = { M3Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = {
                            M3IconButton(onClick = onBack) {
                                M3Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.back)
                                )
                            }
                        },
                        actions = {
                            if (onPin != null) {
                                M3IconButton(onClick = onPin) {
                                    M3Icon(
                                        imageVector = if (isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                        contentDescription = stringResource(R.string.pin_to_home),
                                        tint = if (isPinned) MaterialTheme.colorScheme.primary else LocalContentColor.current
                                    )
                                }
                            }
                            if (onResetPage != null) {
                                M3IconButton(onClick = onResetPage) {
                                    M3Icon(imageVector = Icons.Rounded.Restore, contentDescription = stringResource(R.string.reset_page))
                                }
                            }
                            if (restartTargets.isNotEmpty() && onSelectRestartTarget != null) {
                                NativeTopBarRestartMenu(
                                    restartTargets = restartTargets,
                                    onSelectRestartTarget = onSelectRestartTarget
                                )
                            } else if (onRestartClick != null) {
                                M3IconButton(onClick = onRestartClick) {
                                    M3Icon(imageVector = Icons.Rounded.Refresh, contentDescription = stringResource(R.string.quick_restart))
                                }
                            }
                        }
                    )
                },
                bottomBar = {
                    if (bottomFloatingBar != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .imePadding()
                        ) {
                            bottomFloatingBar()
                        }
                    }
                }
            ) { innerPadding ->
                content(innerPadding, Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
fun HyperGoSearchBar(
    query: String,
    placeholder: String = stringResource(R.string.search_features_and_settings),
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    expanded: Boolean = false,
    onExpandedChange: ((Boolean) -> Unit)? = null,
    expandedContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    val focusManager = LocalFocusManager.current
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            var internalExpanded by remember { mutableStateOf(query.isNotEmpty()) }
            val activeExpanded = if (onExpandedChange != null) expanded else internalExpanded
            val setActiveExpanded: (Boolean) -> Unit = { next ->
                if (onExpandedChange != null) {
                    onExpandedChange(next)
                } else {
                    internalExpanded = next
                }
            }
            LaunchedEffect(query) {
                if (query.isNotEmpty() && !activeExpanded) {
                    setActiveExpanded(true)
                }
            }
            MiuixSearchBar(
                inputField = {
                    MiuixInputField(
                        query = query,
                        onQueryChange = onQueryChange,
                        onSearch = { focusManager.clearFocus() },
                        expanded = activeExpanded,
                        onExpandedChange = setActiveExpanded,
                        label = placeholder
                    )
                },
                onExpandedChange = setActiveExpanded,
                modifier = modifier.fillMaxWidth(),
                insideMargin = DpSize(12.dp, 6.dp),
                expanded = activeExpanded,
                outsideEndAction = {
                    MiuixText(
                        text = stringResource(R.string.cancel),
                        color = MiuixTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .padding(end = 16.dp, top = 4.dp, bottom = 4.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                setActiveExpanded(false)
                                onQueryChange("")
                                focusManager.clearFocus()
                            }
                    )
                }
            ) {
                expandedContent?.invoke(this)
            }
        }

        UiStyle.NATIVE -> {
            M3OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { M3Text(placeholder) },
                leadingIcon = { M3Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        M3IconButton(onClick = { onQueryChange("") }) {
                            M3Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.clear))
                        }
                    }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                shape = RoundedCornerShape(28.dp),
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun HyperGoCompactStatusPill(
    isActive: Boolean,
    text: String,
    trailingText: String? = null,
    onClick: () -> Unit
) {
    HyperGoCard {
        HyperGoActionItem(
            title = text,
            trailingText = trailingText,
            onClick = onClick
        )
    }
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun HyperGoCategoryRow(
    icon: ImageVector,
    iconTint: Color = Color.Unspecified,
    title: String,
    trailingText: String? = null,
    accentTrailing: Boolean = false,
    summary: String? = null,
    iconGradient: HyperGoIconGradient? = null,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val currentHighlighted = LocalHighlightedItemTitle.current
    val effectiveHighlight = highlighted || (currentHighlighted != null && currentHighlighted == title)

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val resolvedTint = if (iconTint != Color.Unspecified) {
                iconTint
            } else {
                MiuixTheme.colorScheme.onSurface
            }
            ArrowPreference(
                title = title,
                summary = summary,
                modifier = Modifier.hyperGoSearchHighlight(effectiveHighlight),
                startAction = {
                    MiuixIcon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = resolvedTint
                    )
                },
                endActions = {
                    if (!trailingText.isNullOrBlank()) {
                        MiuixText(
                            text = keepValueOrder(trailingText),
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            color = if (accentTrailing) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantActions,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                onClick = onClick
            )
        }

        UiStyle.NATIVE -> {
            val resolvedTint = if (iconTint != Color.Unspecified) {
                iconTint
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .hyperGoSearchHighlight(effectiveHighlight)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                M3Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = resolvedTint,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    M3Text(text = title, style = MaterialTheme.typography.bodyLarge)
                    if (!summary.isNullOrBlank()) {
                        M3Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!trailingText.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    M3Text(
                        text = keepValueOrder(trailingText),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (accentTrailing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(4.dp))
                M3Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun HyperGoNavEntryItem(
    icon: ImageVector,
    title: String,
    iconTint: Color = Color.Unspecified,
    trailingText: String? = null,
    accentTrailing: Boolean = false,
    summary: String? = null,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    HyperGoCategoryRow(
        icon = icon,
        iconTint = iconTint,
        title = title,
        trailingText = trailingText,
        accentTrailing = accentTrailing,
        summary = summary,
        highlighted = highlighted,
        onClick = onClick
    )
}

@Composable
fun HyperGoSectionTitle(
    text: String,
    modifier: Modifier = Modifier
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            SmallTitle(
                text = text,
                modifier = modifier
            )
        }

        UiStyle.NATIVE -> {
            M3Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)
            )
        }
    }
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun HyperGoCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixCard(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 6.dp),
                content = content
            )
        }

        UiStyle.NATIVE -> {
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(cornerRadius),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(content = content)
            }
        }
    }
}

/**
 * In Miuix, preference items inside a Card never draw horizontal divider lines.
 */
@Composable
@Suppress("UNUSED_PARAMETER")
fun HyperGoDivider(
    insetStart: Dp = 16.dp,
    insetEnd: Dp = 16.dp,
    forceInMiuix: Boolean = false
) {
    if (LocalUiStyle.current == UiStyle.NATIVE) {
        HorizontalDivider(
            modifier = Modifier.padding(start = insetStart, end = insetEnd),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
fun HyperGoSwitchItem(
    title: String,
    summary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    highlighted: Boolean = false,
    onCheckedChange: (Boolean) -> Unit
) {
    val currentHighlighted = LocalHighlightedItemTitle.current
    val effectiveHighlight = highlighted || (currentHighlighted != null && currentHighlighted == title)

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            SwitchPreference(
                checked = checked,
                onCheckedChange = onCheckedChange,
                title = title,
                summary = summary,
                modifier = Modifier.hyperGoSearchHighlight(effectiveHighlight),
                enabled = enabled
            )
        }

        UiStyle.NATIVE -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .hyperGoSearchHighlight(effectiveHighlight)
                    .clickable(enabled = enabled) { onCheckedChange(!checked) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    M3Text(text = title, style = MaterialTheme.typography.bodyLarge)
                    if (!summary.isNullOrBlank()) {
                        M3Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                M3Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    enabled = enabled
                )
            }
        }
    }
}

@Composable
fun HyperGoActionItem(
    title: String,
    summary: String? = null,
    trailingText: String? = null,
    trailingContent: (@Composable RowScope.() -> Unit)? = null,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val currentHighlighted = LocalHighlightedItemTitle.current
    val effectiveHighlight = highlighted || (currentHighlighted != null && currentHighlighted == title)

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val endSlot: (@Composable RowScope.() -> Unit)? = if (!trailingText.isNullOrBlank() || trailingContent != null) {
                {
                    if (!trailingText.isNullOrBlank()) {
                        MiuixText(
                            text = keepValueOrder(trailingText),
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterVertically)
                        )
                    }
                    trailingContent?.invoke(this)
                }
            } else {
                null
            }

            if (onClick != null) {
                ArrowPreference(
                    title = title,
                    summary = summary,
                    modifier = Modifier.hyperGoSearchHighlight(effectiveHighlight),
                    endActions = endSlot ?: {},
                    onClick = onClick
                )
            } else {
                BasicComponent(
                    title = title,
                    summary = summary,
                    modifier = Modifier.hyperGoSearchHighlight(effectiveHighlight),
                    endActions = endSlot
                )
            }
        }

        UiStyle.NATIVE -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .hyperGoSearchHighlight(effectiveHighlight)
                    .let { base -> if (onClick != null) base.clickable(onClick = onClick) else base }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    M3Text(text = title, style = MaterialTheme.typography.bodyLarge)
                    if (!summary.isNullOrBlank()) {
                        M3Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!trailingText.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    M3Text(
                        text = keepValueOrder(trailingText),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 180.dp)
                    )
                }
                trailingContent?.invoke(this)
                if (onClick != null) {
                    Spacer(Modifier.width(4.dp))
                    M3Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** Switches between a few views of the same page. */
@Composable
fun HyperGoSegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> TabRowWithContour(
            tabs = options,
            selectedTabIndex = selectedIndex,
            onTabSelected = onSelect,
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            maxWidth = 400.dp
        )

        UiStyle.NATIVE -> SingleChoiceSegmentedButtonRow(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            options.forEachIndexed { index, label ->
                SegmentedButton(
                    selected = index == selectedIndex,
                    onClick = { onSelect(index) },
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    label = { M3Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    }
}

/** A row with its own small button; tapping the rest of the row runs [onClick], if there is one. */
@Composable
fun HyperGoButtonItem(
    title: String,
    summary: String? = null,
    buttonText: String,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onButtonClick: () -> Unit
) {
    TwoTargetRow(title = title, summary = summary, onClick = onClick) {
        when (LocalUiStyle.current) {
            UiStyle.MIUIX -> MiuixTextButton(
                text = buttonText,
                onClick = onButtonClick,
                enabled = enabled,
                minHeight = 34.dp,
                minWidth = 0.dp,
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                textStyle = MiuixTheme.textStyles.footnote1,
                colors = ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.primary)
            )

            UiStyle.NATIVE -> M3TextButton(onClick = onButtonClick, enabled = enabled) {
                M3Text(buttonText)
            }
        }
    }
}

/** A switch for a setting that lives on another page: the switch toggles, the text opens the page. */
@Composable
fun HyperGoLinkedSwitchItem(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    summary: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onOpen: () -> Unit
) {
    TwoTargetRow(title = title, summary = summary, icon = icon, iconTint = iconTint, onClick = onOpen) {
        // The line shows that the switch is a target of its own.
        val dividerModifier = Modifier
            .padding(end = 14.dp)
            .height(26.dp)
        val switchModifier = Modifier.semantics { contentDescription = title }
        when (LocalUiStyle.current) {
            UiStyle.MIUIX -> {
                MiuixVerticalDivider(dividerModifier)
                MiuixSwitch(checked = checked, onCheckedChange = onCheckedChange, modifier = switchModifier)
            }

            UiStyle.NATIVE -> {
                M3VerticalDivider(dividerModifier)
                M3Switch(checked = checked, onCheckedChange = onCheckedChange, modifier = switchModifier)
            }
        }
    }
}

@Composable
private fun TwoTargetRow(
    title: String,
    summary: String?,
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    onClick: (() -> Unit)?,
    end: @Composable RowScope.() -> Unit
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> BasicComponent(
            title = title,
            summary = summary,
            startAction = icon?.let { { MiuixIcon(imageVector = it, contentDescription = null, tint = iconTint) } },
            endActions = end,
            onClick = onClick
        )

        UiStyle.NATIVE -> Row(
            modifier = Modifier
                .fillMaxWidth()
                .let { base -> if (onClick != null) base.clickable(onClick = onClick) else base }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                M3Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(14.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                M3Text(text = title, style = MaterialTheme.typography.bodyLarge)
                if (!summary.isNullOrBlank()) {
                    M3Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            end()
        }
    }
}

/** Keeps a value such as "-5 dp" from being reordered when the interface runs right to left. */
@Composable
internal fun keepValueOrder(value: String): String =
    if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
        BidiFormatter.getInstance(true).unicodeWrap(value)
    } else {
        value
    }

@Composable
fun HyperGoInfoRow(
    title: String,
    value: String
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            BasicComponent(
                title = title,
                endActions = {
                    MiuixText(
                        text = keepValueOrder(value),
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        }

        UiStyle.NATIVE -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                M3Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
                M3Text(
                    text = keepValueOrder(value),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier.widthIn(max = 180.dp)
                )
            }
        }
    }
}

@Composable
fun HyperGoDropdownItem(
    title: String,
    summary: String? = null,
    options: List<String>,
    selectedIndex: Int,
    highlighted: Boolean = false,
    onSelectedIndexChange: (Int) -> Unit
) {
    val safeIndex = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    val currentHighlighted = LocalHighlightedItemTitle.current
    val effectiveHighlight = highlighted || (currentHighlighted != null && currentHighlighted == title)

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            OverlayDropdownPreference(
                items = options.map { keepValueOrder(it) },
                selectedIndex = safeIndex,
                title = title,
                summary = summary,
                modifier = Modifier.hyperGoSearchHighlight(effectiveHighlight),
                onSelectedIndexChange = onSelectedIndexChange
            )
        }

        UiStyle.NATIVE -> {
            var expanded by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .hyperGoSearchHighlight(effectiveHighlight)
            ) {
                HyperGoActionItem(
                    title = title,
                    summary = summary,
                    trailingText = options.getOrElse(safeIndex) { "" },
                    onClick = { expanded = true }
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 16.dp)
                ) {
                    DropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        options.forEachIndexed { idx, opt ->
                            val isSelected = idx == safeIndex
                            DropdownMenuItem(
                                text = {
                                    M3Text(
                                        text = opt,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        M3Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else {
                                    null
                                },
                                modifier = if (isSelected) {
                                    Modifier.background(
                                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                    )
                                } else {
                                    Modifier
                                },
                                onClick = {
                                    expanded = false
                                    onSelectedIndexChange(idx)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HyperGoModalDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    onDismissRequest: () -> Unit,
    content: (@Composable ColumnScope.() -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            OverlayDialog(
                show = show,
                title = title,
                summary = summary,
                onDismissRequest = onDismissRequest
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (content != null) {
                        content()
                        if (actions != null) {
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                    if (actions != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            content = actions
                        )
                    }
                }
            }
        }

        UiStyle.NATIVE -> {
            if (!show) return
            Dialog(
                onDismissRequest = onDismissRequest,
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .widthIn(max = 420.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Column(modifier = Modifier.padding(24.dp)) {
                        M3Text(text = title, style = MaterialTheme.typography.titleMedium)
                        if (!summary.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            M3Text(
                                text = summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (content != null) {
                            Spacer(Modifier.height(16.dp))
                            content()
                        }
                        if (actions != null) {
                            Spacer(Modifier.height(20.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                content = actions
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HyperGoDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    isDestructive: Boolean = false,
    enabled: Boolean = true
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val colors = when {
                isDestructive && isPrimary -> ButtonDefaults.textButtonColors(
                    color = MiuixTheme.colorScheme.error,
                    textColor = MiuixTheme.colorScheme.onError
                )
                isDestructive -> ButtonDefaults.textButtonColors(
                    textColor = MiuixTheme.colorScheme.error
                )
                isPrimary -> ButtonDefaults.textButtonColorsPrimary()
                else -> ButtonDefaults.textButtonColors()
            }
            MiuixTextButton(
                text = text,
                onClick = onClick,
                modifier = modifier,
                enabled = enabled,
                colors = colors
            )
        }

        UiStyle.NATIVE -> {
            if (isPrimary) {
                val btnColors = if (isDestructive) {
                    M3ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    M3ButtonDefaults.buttonColors()
                }
                M3Button(
                    onClick = onClick,
                    modifier = modifier,
                    enabled = enabled,
                    colors = btnColors
                ) {
                    M3Text(text)
                }
            } else {
                M3OutlinedButton(
                    onClick = onClick,
                    modifier = modifier,
                    enabled = enabled
                ) {
                    M3Text(
                        text = text,
                        color = if (isDestructive) {
                            MaterialTheme.colorScheme.error
                        } else {
                            Color.Unspecified
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun HyperGoDialogTextField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    placeholder: String = "",
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    modifier: Modifier = Modifier
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            MiuixTextField(
                value = value,
                onValueChange = onValueChange,
                label = placeholder,
                useLabelAsPlaceholder = true,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = modifier.fillMaxWidth()
            )
        }

        UiStyle.NATIVE -> {
            M3OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = if (placeholder.isNotEmpty()) ({ M3Text(placeholder) }) else null,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun HyperGoConfirmDialog(
    show: Boolean,
    title: String,
    message: String,
    confirmText: String = stringResource(R.string.ok),
    dismissText: String = stringResource(R.string.cancel),
    isDestructive: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    HyperGoModalDialog(
        show = show,
        title = title,
        summary = message,
        onDismissRequest = onDismiss,
        actions = {
            HyperGoDialogButton(
                text = dismissText,
                isPrimary = false,
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            )
            HyperGoDialogButton(
                text = confirmText,
                isPrimary = true,
                isDestructive = isDestructive,
                onClick = onConfirm,
                modifier = Modifier.weight(1f)
            )
        }
    )
}

@Composable
fun HyperGoSliderItem(
    title: String,
    summary: String? = null,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: @Composable (Float) -> String,
    enabled: Boolean = true,
    defaultValue: Float? = null,
    unitSuffix: String = "",
    isInteger: Boolean = false,
    liveUpdateWhileDragging: Boolean = true,
    highlighted: Boolean = false,
    onLiveValueChange: ((Float) -> Unit)? = null,
    onValueChangeFinished: (Float) -> Unit
) {
    val currentUiStyle = LocalUiStyle.current
    val haptic = LocalHapticFeedback.current

    var sliderPos by remember {
        mutableFloatStateOf(value.coerceIn(valueRange.start, valueRange.endInclusive))
    }
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticStep by remember { mutableIntStateOf(sliderPos.roundToInt()) }
    var lastLiveDispatchMs by remember { mutableLongStateOf(0L) }
    var showExactInputDialog by remember { mutableStateOf(false) }

    LaunchedEffect(value) {
        if (!isDragging) {
            val clamped = value.coerceIn(valueRange.start, valueRange.endInclusive)
            sliderPos = clamped
            lastHapticStep = clamped.roundToInt()
        }
    }

    val currentHighlighted = LocalHighlightedItemTitle.current
    val effectiveHighlight = highlighted || (currentHighlighted != null && currentHighlighted == title)

    val resetTarget = defaultValue ?: valueRange.start.takeIf { it == 0f }
    val canReset = resetTarget != null && abs(sliderPos - resetTarget) > 0.005f

    val formatEditableNumber: (Float) -> String = { v ->
        if (isInteger || (valueRange.endInclusive - valueRange.start) >= 12f) {
            v.roundToInt().toString()
        } else {
            val rounded = (v * 100f).roundToInt() / 100f
            if (abs(rounded - rounded.roundToInt()) < 0.001f) {
                rounded.roundToInt().toString()
            } else {
                rounded.toString()
            }
        }
    }

    var exactInputDraft by remember { mutableStateOf(TextFieldValue("")) }

    val openExactInput = {
        val initStr = formatEditableNumber(sliderPos)
        exactInputDraft = TextFieldValue(initStr, TextRange(0, initStr.length))
        showExactInputDialog = true
    }

    val handleDragChange: (Float) -> Unit = { rawNext ->
        isDragging = true
        val clamped = rawNext.coerceIn(valueRange.start, valueRange.endInclusive)
        sliderPos = clamped
        val stepNow = clamped.roundToInt()
        if (stepNow != lastHapticStep && currentUiStyle == UiStyle.NATIVE) {
            lastHapticStep = stepNow
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        val nowMs = SystemClock.uptimeMillis()
        if (nowMs - lastLiveDispatchMs >= 32L) {
            lastLiveDispatchMs = nowMs
            if (onLiveValueChange != null) {
                onLiveValueChange(clamped)
            } else if (liveUpdateWhileDragging) {
                onValueChangeFinished(clamped)
            }
        }
    }

    val handleDragFinished: () -> Unit = {
        isDragging = false
        val finalVal = sliderPos.coerceIn(valueRange.start, valueRange.endInclusive)
        onLiveValueChange?.invoke(finalVal)
        onValueChangeFinished(finalVal)
    }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            SliderPreference(
                value = sliderPos,
                onValueChange = handleDragChange,
                modifier = Modifier.hyperGoSearchHighlight(effectiveHighlight),
                title = title,
                summary = summary,
                valueText = keepValueOrder(valueLabel(sliderPos)),
                endActions = if (resetTarget != null && canReset && enabled) {
                    {
                        MiuixIcon(
                            imageVector = HyperGoMiuixIcons.Reset,
                            contentDescription = stringResource(R.string.restore_defaults),
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .size(18.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    val clamped = resetTarget.coerceIn(valueRange.start, valueRange.endInclusive)
                                    sliderPos = clamped
                                    onLiveValueChange?.invoke(clamped)
                                    onValueChangeFinished(clamped)
                                }
                        )
                    }
                } else {
                    null
                },
                onClick = if (enabled) openExactInput else null,
                enabled = enabled,
                valueRange = valueRange,
                onValueChangeFinished = handleDragFinished,
                hapticEffect = SliderDefaults.SliderHapticEffect.Step
            )
        }

        UiStyle.NATIVE -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hyperGoSearchHighlight(effectiveHighlight)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        M3Text(text = title, style = MaterialTheme.typography.bodyLarge)
                        if (!summary.isNullOrBlank()) {
                            M3Text(
                                text = summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (resetTarget != null && canReset && enabled) {
                        M3IconButton(
                            onClick = {
                                val clamped = resetTarget.coerceIn(valueRange.start, valueRange.endInclusive)
                                sliderPos = clamped
                                onLiveValueChange?.invoke(clamped)
                                onValueChangeFinished(clamped)
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            M3Icon(
                                imageVector = Icons.Rounded.Restore,
                                contentDescription = stringResource(R.string.restore_defaults),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    M3Text(
                        text = keepValueOrder(valueLabel(sliderPos)),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .let { base -> if (enabled) base.clickable(onClick = openExactInput) else base }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                @Suppress("DEPRECATION")
                M3Slider(
                    value = sliderPos,
                    onValueChange = handleDragChange,
                    valueRange = valueRange,
                    enabled = enabled,
                    onValueChangeFinished = handleDragFinished
                )
            }
        }
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(showExactInputDialog) {
        if (showExactInputDialog) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val commitExactInput = {
        val parsed = exactInputDraft.text.trim().toFloatOrNull()
        if (parsed != null) {
            val clamped = parsed.coerceIn(valueRange.start, valueRange.endInclusive)
            val normalized = if (isInteger) clamped.roundToInt().toFloat() else clamped
            sliderPos = normalized
            onLiveValueChange?.invoke(normalized)
            onValueChangeFinished(normalized)
        }
        showExactInputDialog = false
    }

    val rangeText = "${formatEditableNumber(valueRange.start)} ~ ${formatEditableNumber(valueRange.endInclusive)}"
    val rangeHint = stringResource(
        R.string.valid_range,
        if (unitSuffix.isNotBlank()) "$rangeText $unitSuffix" else rangeText
    )

    HyperGoModalDialog(
        show = showExactInputDialog,
        title = title,
        summary = rangeHint,
        onDismissRequest = { showExactInputDialog = false },
        content = {
            HyperGoDialogTextField(
                value = exactInputDraft,
                onValueChange = { exactInputDraft = it },
                placeholder = formatEditableNumber(sliderPos),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isInteger) KeyboardType.Number else KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { commitExactInput() }),
                singleLine = true,
                modifier = Modifier.focusRequester(focusRequester)
            )
        },
        actions = {
            if (resetTarget != null) {
                HyperGoDialogButton(
                    text = stringResource(R.string.default_value),
                    isPrimary = false,
                    onClick = {
                        val clamped = resetTarget.coerceIn(valueRange.start, valueRange.endInclusive)
                        sliderPos = clamped
                        onLiveValueChange?.invoke(clamped)
                        onValueChangeFinished(clamped)
                        showExactInputDialog = false
                    },
                    modifier = Modifier.weight(1f)
                )
            } else {
                HyperGoDialogButton(
                    text = stringResource(R.string.cancel),
                    isPrimary = false,
                    onClick = { showExactInputDialog = false },
                    modifier = Modifier.weight(1f)
                )
            }
            HyperGoDialogButton(
                text = stringResource(R.string.ok),
                isPrimary = true,
                onClick = commitExactInput,
                modifier = Modifier.weight(1f)
            )
        }
    )
}

@Composable
fun HyperGoTextInputItem(
    title: String,
    summary: String? = null,
    value: String,
    placeholder: String = "",
    highlighted: Boolean = false,
    onValueConfirm: (String) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }
    var draft by remember(value) {
        mutableStateOf(TextFieldValue(value, TextRange(value.length)))
    }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(showDialog) {
        if (showDialog) {
            draft = TextFieldValue(value, TextRange(value.length))
            runCatching { focusRequester.requestFocus() }
        }
    }

    HyperGoActionItem(
        title = title,
        summary = summary,
        trailingText = value.ifBlank { placeholder.ifBlank { stringResource(R.string.default_value) } },
        highlighted = highlighted,
        onClick = { showDialog = true }
    )

    val commit = {
        onValueConfirm(draft.text)
        showDialog = false
    }

    HyperGoModalDialog(
        show = showDialog,
        title = title,
        summary = summary,
        onDismissRequest = { showDialog = false },
        content = {
            HyperGoDialogTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = placeholder,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit() }),
                singleLine = true,
                modifier = Modifier.focusRequester(focusRequester)
            )
        },
        actions = {
            HyperGoDialogButton(
                text = stringResource(R.string.cancel),
                isPrimary = false,
                onClick = { showDialog = false },
                modifier = Modifier.weight(1f)
            )
            HyperGoDialogButton(
                text = stringResource(R.string.ok),
                isPrimary = true,
                onClick = commit,
                modifier = Modifier.weight(1f)
            )
        }
    )
}

@Composable
fun HyperGoReorderRow(
    index: Int,
    total: Int,
    title: String,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            BasicComponent(
                title = "${index + 1}. $title",
                endActions = {
                    MiuixIconButton(
                        onClick = onMoveUp,
                        enabled = index > 0
                    ) {
                        MiuixIcon(
                            imageVector = HyperGoMiuixIcons.MoveUp,
                            contentDescription = stringResource(R.string.move_up),
                            tint = if (index > 0) {
                                MiuixTheme.colorScheme.onSurface
                            } else {
                                MiuixTheme.colorScheme.disabledOnSurface
                            },
                            modifier = Modifier.rotate(HyperGoMiuixIcons.MOVE_ROTATION)
                        )
                    }
                    MiuixIconButton(
                        onClick = onMoveDown,
                        enabled = index < total - 1
                    ) {
                        MiuixIcon(
                            imageVector = HyperGoMiuixIcons.MoveDown,
                            contentDescription = stringResource(R.string.move_down),
                            tint = if (index < total - 1) {
                                MiuixTheme.colorScheme.onSurface
                            } else {
                                MiuixTheme.colorScheme.disabledOnSurface
                            },
                            modifier = Modifier.rotate(HyperGoMiuixIcons.MOVE_ROTATION)
                        )
                    }
                }
            )
        }

        UiStyle.NATIVE -> {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                M3Text(
                    text = "${index + 1}. $title",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f)
                )
                M3IconButton(onClick = onMoveUp, enabled = index > 0) {
                    M3Icon(imageVector = Icons.Rounded.ArrowUpward, contentDescription = stringResource(R.string.move_up))
                }
                M3IconButton(onClick = onMoveDown, enabled = index < total - 1) {
                    M3Icon(imageVector = Icons.Rounded.ArrowDownward, contentDescription = stringResource(R.string.move_down))
                }
            }
        }
    }
}
