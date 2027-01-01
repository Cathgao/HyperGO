package com.eggfine.hypergo.ui.designsystem

import android.os.SystemClock
import android.text.BidiFormatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator as M3CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton as M3OutlinedButton
import androidx.compose.material3.OutlinedTextField as M3OutlinedTextField
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider as M3Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eggfine.flymex.FlymeAction
import com.eggfine.flymex.FlymeDialogText
import com.eggfine.flymex.FlymePanelButton
import com.eggfine.flymex.FlymePanelInput
import com.eggfine.flymex.FlymeSeekBar
import com.eggfine.flymex.FlymeSheet
import com.eggfine.flymex.LocalFlymeTones
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.data.UiStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.InputField as MiuixInputField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SearchBar as MiuixSearchBar
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.basic.TextField as MiuixTextField
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.basic.VerticalDivider as MiuixVerticalDivider
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.squircle.SquircleDefaults
import top.yukonga.miuix.kmp.squircle.addSquircleRect
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import androidx.compose.runtime.saveable.rememberSaveable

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

@Composable
internal fun MiuixTopBarRestartMenu(
    restartTargets: List<RestartTarget>,
    onSelectRestartTarget: (RestartTarget) -> Unit
) {
    val entries = restartMenuEntries(restartTargets, onSelectRestartTarget)
    if (entries.isEmpty()) return
    if (LocalRestartRunning.current) {
        MiuixIconButton(onClick = rememberRestartNote(), modifier = Modifier.padding(end = 12.dp)) { RestartProgress() }
        return
    }

    OverlayIconDropdownMenu(
        entries = entries,
        modifier = Modifier.padding(end = 12.dp),
        // With more than one group miuix keeps the menu open unless told otherwise.
        collapseOnSelection = true
    ) {
        MiuixIcon(
            imageVector = HyperGoMiuixIcons.Refresh,
            contentDescription = stringResource(R.string.quick_restart),
            tint = MiuixTheme.colorScheme.onSurface
        )
    }
}

/** In the place of the restart icon while a restart is running. */
@Composable
internal fun RestartProgress() {
    val description = stringResource(R.string.restart_in_progress)
    val modifier = Modifier.semantics { contentDescription = description }
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> InfiniteProgressIndicator(modifier, color = MiuixTheme.colorScheme.onSurface)
        UiStyle.NATIVE -> M3CircularProgressIndicator(modifier.size(20.dp), strokeWidth = 2.dp)
    }
}

/** Says that a restart is running already. */
@Composable
internal fun rememberRestartNote(): () -> Unit {
    val say = LocalHyperGoFeedback.current
    val text = stringResource(R.string.restart_in_progress)
    return remember(say, text) { { say(text) } }
}

/** Apps to restart, and in a group of their own the ways to reboot. */
@Composable
internal fun restartMenuEntries(
    restartTargets: List<RestartTarget>,
    onSelectRestartTarget: (RestartTarget) -> Unit
): List<DropdownEntry> {
    val resources = LocalResources.current
    return remember(restartTargets, onSelectRestartTarget, resources) {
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
}

@Composable
internal fun NativeTopBarRestartMenu(
    restartTargets: List<RestartTarget>,
    onSelectRestartTarget: (RestartTarget) -> Unit
) {
    if (restartTargets.isEmpty()) return
    if (LocalRestartRunning.current) {
        M3IconButton(onClick = rememberRestartNote()) { RestartProgress() }
        return
    }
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

/** Makes a bar the heading of its page. Its buttons stay on their own, and the large and the small title are read as one. */
internal fun Modifier.pageHeading(title: String) = semantics(mergeDescendants = true) {
    heading()
    contentDescription = title
}

/** Puts [floatingBar] above the navigation bar, or right above the keyboard while that is open. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BottomBarWithFloatingBar(
    floatingBar: (@Composable () -> Unit)?,
    navigationBar: @Composable () -> Unit
) {
    Column(Modifier.fillMaxWidth().imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        floatingBar?.invoke()
        if (!WindowInsets.isImeVisible) navigationBar()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HyperGoSubPageScaffold(
    title: String,
    onBack: () -> Unit,
    flymeStyle: Boolean = false,
    restartTargets: List<RestartTarget> = emptyList(),
    onSelectRestartTarget: ((RestartTarget) -> Unit)? = null,
    onResetPage: (() -> Unit)? = null,
    onPin: (() -> Unit)? = null,
    /** Whether something of this page is on the home page. */
    isPinned: Boolean = false,
    onShare: (() -> Unit)? = null,
    /** For a page whose changes have to be saved. Only the Miuix themes have one. */
    onSave: (() -> Unit)? = null,
    bottomFloatingBar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues, Modifier) -> Unit
) {
    if (flymeStyle) {
        HyperGoFlymeScaffold(title, onBack, onPin, isPinned, onShare, onResetPage, restartTargets, onSelectRestartTarget, bottomFloatingBar, content)
        return
    }
    val hasRestartAction = restartTargets.isNotEmpty() && onSelectRestartTarget != null
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val topAppBarState = key(title) { rememberTopAppBarState() }
            val scrollBehavior = MiuixScrollBehavior(topAppBarState)
            MiuixScaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    MiuixTopAppBar(
                        title = title,
                        modifier = Modifier.pageHeading(title),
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
                            if (onSave != null) {
                                MiuixTextButton(
                                    text = stringResource(R.string.light_save),
                                    onClick = onSave,
                                    minWidth = 0.dp,
                                    minHeight = 36.dp,
                                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                    modifier = Modifier.padding(end = 16.dp)
                                )
                            }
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
                            if (onShare != null) {
                                MiuixIconButton(
                                    onClick = onShare,
                                    modifier = Modifier.padding(end = 4.dp)
                                ) {
                                    MiuixIcon(
                                        imageVector = HyperGoMiuixIcons.Share,
                                        contentDescription = stringResource(R.string.share_page),
                                        tint = MiuixTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (onResetPage != null) {
                                MiuixIconButton(
                                    onClick = onResetPage,
                                    modifier = Modifier.padding(end = if (hasRestartAction) 4.dp else 12.dp)
                                ) {
                                    MiuixIcon(
                                        imageVector = LineIcons.Restore,
                                        contentDescription = stringResource(R.string.restore_defaults),
                                        tint = MiuixTheme.colorScheme.onSurface
                                    )
                                }
                            }
                            if (restartTargets.isNotEmpty() && onSelectRestartTarget != null) {
                                MiuixTopBarRestartMenu(
                                    restartTargets = restartTargets,
                                    onSelectRestartTarget = onSelectRestartTarget
                                )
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
                        title = { M3Text(text = title, modifier = Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
                            if (onShare != null) {
                                M3IconButton(onClick = onShare) {
                                    M3Icon(imageVector = Icons.Rounded.Share, contentDescription = stringResource(R.string.share_page))
                                }
                            }
                            if (onResetPage != null) {
                                M3IconButton(onClick = onResetPage) {
                                    M3Icon(imageVector = Icons.Rounded.Restore, contentDescription = stringResource(R.string.restore_defaults))
                                }
                            }
                            if (restartTargets.isNotEmpty() && onSelectRestartTarget != null) {
                                NativeTopBarRestartMenu(
                                    restartTargets = restartTargets,
                                    onSelectRestartTarget = onSelectRestartTarget
                                )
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
                    // Nobody would see why the list below is still a short one.
                    if (!next) onQueryChange("")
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
                            .clip(HyperGoSquircleShape(6.dp))
                            .clickable {
                                setActiveExpanded(false)
                                onQueryChange("")
                                focusManager.clearFocus()
                            }
                    )
                }
            ) {
                // Miuix would lay its children on top of each other.
                if (expandedContent != null) Column(content = expandedContent)
            }
        }

        UiStyle.NATIVE -> {
            val focusRequester = remember { FocusRequester() }
            LaunchedEffect(expanded) {
                if (expanded) focusRequester.requestFocus()
            }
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
                    .focusRequester(focusRequester)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
@Suppress("UNUSED_PARAMETER")
fun HyperGoCategoryRow(
    icon: ImageVector,
    title: String,
    trailingText: String? = null,
    accentTrailing: Boolean = false,
    summary: String? = null,
    onClick: () -> Unit
) {
    val currentHighlighted = LocalHighlightedItemTitle.current
    val effectiveHighlight = currentHighlighted == title

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            ArrowPreference(
                title = title,
                summary = summary,
                modifier = Modifier.hyperGoSearchHighlight(effectiveHighlight),
                startAction = {
                    MiuixIcon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurface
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
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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
    trailingText: String? = null,
    accentTrailing: Boolean = false,
    summary: String? = null,
    onClick: () -> Unit
) {
    HyperGoCategoryRow(
        icon = icon,
        title = title,
        trailingText = trailingText,
        accentTrailing = accentTrailing,
        summary = summary,
        onClick = onClick
    )
}

@Composable
fun HyperGoSectionTitle(
    text: String,
    modifier: Modifier = Modifier
) {
    // A setting can be all that is below a title, without a row of its own.
    val highlight = Modifier
        .hyperGoSearchHighlight(LocalHighlightedItemTitle.current == text)
        .semantics(mergeDescendants = true) { heading() }
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            SmallTitle(
                text = text,
                modifier = modifier.then(highlight)
            )
        }

        UiStyle.NATIVE -> {
            M3Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = modifier.then(highlight).padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 8.dp)
            )
        }
    }
}

@Composable
fun HyperGoCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val cardModifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 6.dp)
            if (LocalIsOnLight.current && LocalAppearance.current.theme == AppTheme.GLASS) {
                GlassCard(modifier = cardModifier, content = content)
            } else {
                MiuixCard(modifier = cardModifier, content = content)
            }
        }

        UiStyle.NATIVE -> {
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 8.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(content = content)
            }
        }
    }
}

/** Says what does not work on this phone, with a button where something can be done about it. */
@Composable
fun HyperGoNotice(title: String, summary: String?, buttonText: String? = null, onClick: () -> Unit = {}) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> MiuixCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            colors = MiuixCardDefaults.defaultColors(color = MiuixTheme.colorScheme.errorContainer)
        ) {
            if (buttonText == null) BasicComponent(title = title, summary = summary)
            else HyperGoButtonItem(title = title, summary = summary, buttonText = buttonText, onButtonClick = onClick)
        }

        UiStyle.NATIVE -> Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.errorContainer
        ) {
            if (buttonText != null) {
                HyperGoButtonItem(title = title, summary = summary, buttonText = buttonText, onButtonClick = onClick)
            } else {
                Column(Modifier.padding(16.dp)) {
                    M3Text(title, style = MaterialTheme.typography.titleMedium)
                    if (summary != null) M3Text(summary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * In Miuix, preference items inside a Card never draw horizontal divider lines.
 */
@Composable
fun HyperGoDivider() {
    if (LocalUiStyle.current == UiStyle.NATIVE) {
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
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
    onCheckedChange: (Boolean) -> Unit
) = RuledRow(title) {
    @Suppress("NAME_SHADOWING")
    val summary = notedSummary(title, summary)
    val currentHighlighted = LocalHighlightedItemTitle.current
    val effectiveHighlight = currentHighlighted == title

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            // SwitchPreference is two stops for a screen reader: a name without a state and a state without a name.
            BasicComponent(
                title = title,
                summary = summary,
                modifier = Modifier
                    .hyperGoSearchHighlight(effectiveHighlight)
                    .semantics(mergeDescendants = true) {
                        role = Role.Switch
                        toggleableState = ToggleableState(checked)
                        if (!enabled) disabled()
                    },
                endActions = {
                    // Still there to be dragged.
                    MiuixSwitch(
                        checked = checked,
                        onCheckedChange = onCheckedChange,
                        modifier = Modifier.clearAndSetSemantics {},
                        enabled = enabled
                    )
                },
                onClick = { onCheckedChange(!checked) },
                enabled = enabled
            )
        }

        UiStyle.NATIVE -> {
            val haptics = rememberHyperGoHaptics()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .hyperGoSearchHighlight(effectiveHighlight)
                    .toggleable(value = checked, enabled = enabled, role = Role.Switch) {
                        haptics.switch(it)
                        onCheckedChange(it)
                    }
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
                // The row is the switch; this one only shows it, as tall as one that can be tapped.
                M3Switch(
                    checked = checked,
                    onCheckedChange = null,
                    modifier = Modifier.minimumInteractiveComponentSize(),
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
    /** A small picture in front of the title. */
    leading: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) = RuledRow(title) {
    @Suppress("NAME_SHADOWING")
    val summary = notedSummary(title, summary)
    if (LocalFlymeControls.current) {
        FlymeAction(title, trailingText?.ifEmpty { null } ?: summary, trailingContent, onClick = onClick)
        return@RuledRow
    }
    val currentHighlighted = LocalHighlightedItemTitle.current
    val effectiveHighlight = currentHighlighted == title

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
            val startSlot: (@Composable () -> Unit)? = leading?.let { picture -> { Box(Modifier.padding(end = 6.dp)) { picture() } } }

            if (onClick != null) {
                ArrowPreference(
                    title = title,
                    summary = summary,
                    modifier = Modifier.hyperGoSearchHighlight(effectiveHighlight),
                    startAction = startSlot,
                    endActions = endSlot ?: {},
                    onClick = onClick
                )
            } else {
                BasicComponent(
                    title = title,
                    summary = summary,
                    modifier = Modifier.hyperGoSearchHighlight(effectiveHighlight),
                    startAction = startSlot,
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
                if (leading != null) {
                    leading()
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

/** Opens and closes the rows below it, which are [content]. For settings that few people need, within a card. */
@Composable
fun ColumnScope.HyperGoFold(
    title: String,
    summary: String? = null,
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val turn by animateFloatAsState(if (isOpen) -HyperGoMiuixIcons.MOVE_ROTATION else HyperGoMiuixIcons.MOVE_ROTATION, label = "fold")
    val rowModifier = Modifier
        .hyperGoSearchHighlight(LocalHighlightedItemTitle.current == title)
        .semantics {
            if (isOpen) collapse { onOpenChange(false); true } else expand { onOpenChange(true); true }
        }
    val arrowModifier = Modifier.padding(start = 8.dp).size(18.dp).graphicsLayer { rotationZ = turn }
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> BasicComponent(
            title = title,
            summary = summary,
            modifier = rowModifier,
            endActions = {
                MiuixIcon(HyperGoMiuixIcons.Forward, contentDescription = null, tint = MiuixTheme.colorScheme.onSurfaceVariantActions, modifier = arrowModifier)
            },
            onClick = { onOpenChange(!isOpen) }
        )

        UiStyle.NATIVE -> Row(
            modifier = rowModifier
                .fillMaxWidth()
                .clickable { onOpenChange(!isOpen) }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                M3Text(text = title, style = MaterialTheme.typography.bodyLarge)
                if (!summary.isNullOrBlank()) {
                    M3Text(text = summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            M3Icon(HyperGoMiuixIcons.Forward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = arrowModifier)
        }
    }
    AnimatedVisibility(isOpen) { Column(content = content) }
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
            maxWidth = 400.dp,
            // In the color of the page, the choices that are not selected look like plain text.
            colors = MiuixTheme.colorScheme.run {
                if (LocalIsDarkTheme.current) TabRowDefaults.tabRowColors(backgroundColor = surfaceContainer, selectedBackgroundColor = secondaryContainer)
                else TabRowDefaults.tabRowColors(backgroundColor = onSurface.copy(alpha = 0.06f), selectedBackgroundColor = surfaceContainer)
            }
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
    icon: ImageVector?,
    title: String,
    summary: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onOpen: () -> Unit
) = RuledRow(title) {
    TwoTargetRow(title = title, summary = summary, icon = icon, onClick = onOpen) {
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
                val haptics = rememberHyperGoHaptics()
                M3Switch(
                    checked = checked,
                    onCheckedChange = {
                        haptics.switch(it)
                        onCheckedChange(it)
                    },
                    modifier = switchModifier
                )
            }
        }
    }
}

@Composable
private fun TwoTargetRow(
    title: String,
    summary: String?,
    icon: ImageVector? = null,
    onClick: (() -> Unit)?,
    end: @Composable RowScope.() -> Unit
) {
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> BasicComponent(
            title = title,
            summary = summary,
            startAction = icon?.let {
                { MiuixIcon(imageVector = it, contentDescription = null, tint = MiuixTheme.colorScheme.onSurface) }
            },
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
                M3Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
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
    onSelectedIndexChange: (Int) -> Unit
) = RuledRow(title) {
    @Suppress("NAME_SHADOWING")
    val summary = notedSummary(title, summary)
    val safeIndex = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0))
    val currentHighlighted = LocalHighlightedItemTitle.current
    val effectiveHighlight = currentHighlighted == title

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
    if (LocalFlymeControls.current) {
        FlymeSheet(show, title, onDismissRequest) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                if (!summary.isNullOrBlank()) {
                    FlymeDialogText(summary, Modifier.padding(horizontal = 4.dp), LocalHyperGoColors.current.secondaryText, 15.sp, 23.sp)
                    if (content != null) Spacer(Modifier.height(24.dp))
                }
                content?.invoke(this)
                if (actions != null) {
                    Spacer(Modifier.height(if (content != null) 24.dp else 38.dp))
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), content = actions)
                }
            }
        }
        return
    }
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
    if (LocalFlymeControls.current) {
        FlymePanelButton(text, onClick, modifier, isPrimary, isDestructive, enabled)
        return
    }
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
    if (LocalFlymeControls.current) {
        FlymePanelInput(value, onValueChange, placeholder, keyboardOptions, keyboardActions, singleLine, modifier)
        return
    }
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

/** A line under the input box of a dialog. */
@Composable
private fun DialogInputNote(text: String, isError: Boolean = false) = M3Text(
    text = text,
    fontSize = 13.sp,
    color = when {
        !isError -> LocalHyperGoColors.current.secondaryText
        LocalFlymeControls.current -> LocalFlymeTones.current.error
        else -> MaterialTheme.colorScheme.error
    },
    modifier = Modifier
        .padding(start = 12.dp, top = 6.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }
)

/**
 * [step] and [displayScale] decide how the value is shown, typed and rounded, see [SliderNumbers].
 * [valueLabel] is for values that are more than a number with its unit. The slider itself says which one is the default.
 * A [defaultValue] below [valueRange] takes no place on the slider, as the system decides: the thumb waits at [unsetPosition].
 * If it is not the system that does, [unsetLabel] says so.
 */
@Composable
fun HyperGoSliderItem(
    title: String,
    summary: String? = null,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: (@Composable (Float) -> String)? = null,
    enabled: Boolean = true,
    defaultValue: Float? = null,
    unitSuffix: String = "",
    isInteger: Boolean = false,
    step: Float = if (isInteger) 1f else 0.01f,
    displayScale: Float = 1f,
    unsetPosition: Float = valueRange.start,
    unsetLabel: String? = null,
    liveUpdateWhileDragging: Boolean = true,
    onLiveValueChange: ((Float) -> Unit)? = null,
    onValueChangeFinished: (Float) -> Unit
) = RuledRow(title) {
    val currentUiStyle = LocalUiStyle.current
    val flyme = LocalFlymeControls.current
    val haptics = rememberHyperGoHaptics()

    val numbers = remember(valueRange, step, displayScale, defaultValue, unitSuffix) {
        SliderNumbers(valueRange, step, displayScale, defaultValue, unitSuffix)
    }

    var sliderPos by remember { mutableFloatStateOf(numbers.place(value)) }
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticStep by remember { mutableIntStateOf(sliderPos.roundToInt()) }
    var lastLiveDispatchMs by remember { mutableLongStateOf(0L) }
    var showExactInputDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(value) {
        if (!isDragging) {
            val clamped = numbers.place(value)
            sliderPos = clamped
            lastHapticStep = clamped.roundToInt()
        }
    }

    val currentHighlighted = LocalHighlightedItemTitle.current
    val effectiveHighlight = currentHighlighted == title

    val resetTarget = defaultValue ?: valueRange.start.takeIf { it == 0f }
    val canReset = resetTarget != null && abs(numbers.snap(sliderPos) - numbers.snap(resetTarget)) > 0.005f

    // A screen reader cannot choose the value the slider is at, so the thumb waits a hair above the first one.
    val thumbPos = if (numbers.isUnset(sliderPos)) {
        unsetPosition.coerceIn(valueRange.start + (valueRange.endInclusive - valueRange.start) / 1000f, valueRange.endInclusive)
    } else {
        sliderPos
    }
    @Composable
    fun label(at: Float): String {
        if (numbers.isUnset(at)) return unsetLabel ?: stringResource(R.string.system_default)
        val value = valueLabel?.invoke(at) ?: numbers.withUnit(at)
        return if (numbers.isDefault(at)) stringResource(R.string.value_default, value) else value
    }
    val valueText = keepValueOrder(label(numbers.snap(sliderPos)))

    var exactInputDraft by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue("")) }
    var exactInputFailed by remember { mutableStateOf(false) }

    val openExactInput = {
        val initStr = numbers.text(sliderPos)
        exactInputDraft = TextFieldValue(initStr, TextRange(0, initStr.length))
        exactInputFailed = false
        showExactInputDialog = true
    }

    val handleDragChange: (Float) -> Unit = { rawNext ->
        isDragging = true
        val clamped = rawNext.coerceIn(valueRange.start, valueRange.endInclusive)
        sliderPos = clamped
        val stepNow = clamped.roundToInt()
        if (stepNow != lastHapticStep && currentUiStyle == UiStyle.NATIVE && !flyme) {
            lastHapticStep = stepNow
            haptics.step()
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
        // Not every slider reports a touch right where the thumb waits. It still ends the default.
        val finalVal = numbers.snap(if (numbers.isUnset(sliderPos)) thumbPos else sliderPos)
        sliderPos = finalVal
        onLiveValueChange?.invoke(finalVal)
        onValueChangeFinished(finalVal)
    }

    val setTo: (Float) -> Unit = { next ->
        sliderPos = next
        onLiveValueChange?.invoke(next)
        onValueChangeFinished(next)
    }

    val zero = remember(valueRange) { zeroOf(valueRange) }
    if (LocalFlymeControls.current) {
        FlymeSeekBar(
            title, thumbPos, valueRange, valueText,
            enabled, handleDragChange, handleDragFinished, openExactInput,
            if (enabled && canReset && resetTarget != null) ({ setTo(numbers.place(resetTarget)) }) else null,
            Modifier.hyperGoSearchHighlight(effectiveHighlight)
        )
    } else when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            val reset: (@Composable RowScope.() -> Unit)? = if (resetTarget != null && canReset && enabled) {
                {
                    Box(Modifier.padding(start = 6.dp).size(18.dp), contentAlignment = Alignment.Center) {
                        // The circle that shows the press is larger than the room the icon takes in the row.
                        Box(
                            modifier = Modifier
                                .requiredSize(30.dp)
                                .clip(CircleShape)
                                .clickable { setTo(numbers.place(resetTarget)) },
                            contentAlignment = Alignment.Center
                        ) {
                            MiuixIcon(
                                imageVector = LineIcons.Restore,
                                contentDescription = stringResource(R.string.restore_defaults),
                                tint = MiuixTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            } else {
                null
            }
            if (zero != null) BasicSliderRow(title, summary, valueText, reset, if (enabled) openExactInput else null, enabled, Modifier.hyperGoSearchHighlight(effectiveHighlight)) {
                MiuixZeroSlider(zero, thumbPos, valueRange, enabled, isDragging, handleDragChange, handleDragFinished)
            } else SliderPreference(
                value = thumbPos,
                onValueChange = handleDragChange,
                modifier = Modifier.hyperGoSearchHighlight(effectiveHighlight),
                title = title,
                summary = summary,
                valueText = valueText,
                endActions = reset,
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
                            onClick = { setTo(numbers.place(resetTarget)) },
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
                        text = valueText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .let { base -> if (enabled) base.clickable(onClick = openExactInput) else base }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                if (zero != null) MaterialZeroSlider(zero, thumbPos, valueRange, enabled, handleDragChange, handleDragFinished)
                else @Suppress("DEPRECATION") M3Slider(
                    value = thumbPos,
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
        when (val entered = numbers.confirm(sliderPos, exactInputDraft.text)) {
            null -> exactInputFailed = true
            sliderPos -> showExactInputDialog = false
            else -> {
                setTo(entered)
                showExactInputDialog = false
            }
        }
    }

    val rangeText = numbers.rangeText()
    val rangeHint = stringResource(
        R.string.valid_range,
        if (unitSuffix.isNotBlank()) "$rangeText $unitSuffix" else rangeText
    )
    val adjusted = exactInputDraft.text.takeIf(numbers::changes)?.let(numbers::enter)

    HyperGoModalDialog(
        show = showExactInputDialog,
        title = title,
        summary = rangeHint,
        onDismissRequest = { showExactInputDialog = false },
        content = {
            HyperGoDialogTextField(
                value = exactInputDraft,
                onValueChange = {
                    if (it.text != exactInputDraft.text) exactInputFailed = false
                    exactInputDraft = it
                },
                placeholder = numbers.text(sliderPos).ifEmpty { valueText },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (isInteger) KeyboardType.Number else KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { commitExactInput() }),
                singleLine = true,
                modifier = Modifier.focusRequester(focusRequester)
            )
            if (exactInputFailed) {
                DialogInputNote(stringResource(R.string.slider_input_invalid), isError = true)
            } else if (adjusted != null) {
                DialogInputNote(stringResource(R.string.slider_input_adjusted, keepValueOrder(label(adjusted))))
            }
        },
        actions = {
            if (resetTarget != null) {
                HyperGoDialogButton(
                    text = stringResource(R.string.default_value),
                    isPrimary = false,
                    onClick = {
                        setTo(numbers.place(resetTarget))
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

/** Looks like a [SliderPreference], with a [slider] of its own. */
@Composable
private fun BasicSliderRow(
    title: String, summary: String?, valueText: String, reset: (@Composable RowScope.() -> Unit)?,
    onClick: (() -> Unit)?, enabled: Boolean, modifier: Modifier, slider: @Composable () -> Unit
) {
    val value: @Composable RowScope.() -> Unit = {
        MiuixText(
            text = valueText,
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = MiuixTheme.colorScheme.run { if (enabled) onSurfaceVariantActions else disabledOnSecondaryVariant }
        )
        reset?.invoke(this)
    }
    if (onClick != null) {
        ArrowPreference(
            title = title, modifier = modifier, summary = summary, endActions = value, bottomAction = slider, onClick = onClick, enabled = enabled
        )
    } else {
        BasicComponent(title = title, modifier = modifier, summary = summary, endActions = value, bottomAction = slider, enabled = enabled)
    }
}

@Composable
fun HyperGoTextInputItem(
    title: String,
    summary: String? = null,
    value: String,
    /** What an empty text stands for. */
    placeholder: String = "",
    /** How to fill it in, for the line below the title and the empty field. */
    hint: String? = null,
    /** What a text comes to, shown below the title and, while typing, below the field. */
    result: (@Composable (String) -> String?)? = null,
    onValueConfirm: (String) -> Unit
) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(value, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(value, TextRange(value.length)))
    }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(showDialog) {
        if (showDialog) runCatching { focusRequester.requestFocus() }
    }

    HyperGoActionItem(
        title = title,
        summary = result?.invoke(value) ?: summary ?: hint,
        trailingText = value.ifBlank { placeholder.ifBlank { stringResource(R.string.not_set) } },
        onClick = {
            draft = TextFieldValue(value, TextRange(value.length))
            showDialog = true
        }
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
                placeholder = placeholder.ifEmpty { hint.orEmpty() },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { commit() }),
                singleLine = true,
                modifier = Modifier.focusRequester(focusRequester)
            )
            if (result != null) {
                // Keeps its line while the field is empty, so that the buttons stay where they are.
                BasicText(
                    result(draft.text).orEmpty(),
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    style = TextStyle(color = LocalHyperGoColors.current.secondaryText, fontSize = 14.sp)
                )
            }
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

