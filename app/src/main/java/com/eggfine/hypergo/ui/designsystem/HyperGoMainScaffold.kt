package com.eggfine.hypergo.ui.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.NavigationBar as M3NavigationBar
import androidx.compose.material3.NavigationBarItem as M3NavigationBarItem
import androidx.compose.material3.Scaffold as M3Scaffold
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.TopAppBar as M3TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.AppTheme
import com.eggfine.hypergo.data.RestartTarget
import com.eggfine.hypergo.ui.HyperGoTab
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar as MiuixNavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem as MiuixNavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar as MiuixSmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.basic.TopAppBar as MiuixTopAppBar
import top.yukonga.miuix.kmp.basic.TopAppBarState
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.glass.GlassPopupSizing
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/** What the bar at the top of a main page offers. */
@Immutable
data class MainTopBar(
    val title: String,
    /** The page has its own large title, so the bar only names the app. */
    val isCompact: Boolean = false,
    val onBack: (() -> Unit)? = null,
    val onSearch: (() -> Unit)? = null,
    val onPresets: (() -> Unit)? = null,
    val restartTargets: List<RestartTarget> = emptyList(),
    val onRestart: (RestartTarget) -> Unit = {}
)

private fun miuixTabIcon(tab: HyperGoTab, selected: Boolean): ImageVector = when (tab) {
    HyperGoTab.HOME -> if (selected) HyperGoMiuixIcons.HomeFilled else HyperGoMiuixIcons.Home
    HyperGoTab.FEATURES -> if (selected) HyperGoMiuixIcons.All else HyperGoMiuixIcons.GridView
    HyperGoTab.SETTINGS -> if (selected) HyperGoMiuixIcons.SettingsFilled else HyperGoMiuixIcons.Settings
    HyperGoTab.ABOUT -> if (selected) HyperGoMiuixIcons.InfoFilled else HyperGoMiuixIcons.Info
}

private fun m3TabIcon(tab: HyperGoTab, selected: Boolean): ImageVector = when (tab) {
    HyperGoTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    HyperGoTab.FEATURES -> if (selected) Icons.Rounded.Extension else Icons.Outlined.Extension
    HyperGoTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
    HyperGoTab.ABOUT -> if (selected) Icons.Rounded.Info else Icons.Outlined.Info
}

/**
 * The frame of the main pages, in the form of the current theme.
 *
 * [background] is drawn behind the whole page, bars included. Without a [topBar] the page starts at
 * the top of the screen.
 */
@Composable
fun HyperGoScaffold(
    topBar: MainTopBar?,
    selectedTab: HyperGoTab,
    onTabSelected: (HyperGoTab) -> Unit,
    onSearch: () -> Unit,
    showNavigation: Boolean = true,
    background: (@Composable () -> Unit)? = null,
    bottomFloatingBar: (@Composable () -> Unit)? = null,
    content: @Composable (PaddingValues, Modifier) -> Unit
) {
    when (LocalAppearance.current.theme) {
        AppTheme.GLASS -> GlassMainScaffold(
            topBar, selectedTab, onTabSelected, onSearch, showNavigation, background, bottomFloatingBar, content
        )

        AppTheme.CLASSIC -> ClassicMainScaffold(
            topBar, selectedTab, onTabSelected, showNavigation, background, bottomFloatingBar, content
        )

        AppTheme.MATERIAL -> MaterialMainScaffold(
            topBar, selectedTab, onTabSelected, showNavigation, bottomFloatingBar, content
        )
    }
}

@Composable
private fun GlassMainScaffold(
    topBar: MainTopBar?,
    selectedTab: HyperGoTab,
    onTabSelected: (HyperGoTab) -> Unit,
    onSearch: () -> Unit,
    showNavigation: Boolean,
    background: (@Composable () -> Unit)?,
    bottomFloatingBar: (@Composable () -> Unit)?,
    content: @Composable (PaddingValues, Modifier) -> Unit
) {
    val backdrop = rememberLayerBackdrop()
    val topAppBarState = topAppBarState(topBar, selectedTab)
    // Without a bar nothing says how far it collapses, and it would take every scroll for itself.
    val scrollBehavior = MiuixScrollBehavior(topAppBarState, canScroll = { topBar != null })
    LocalHighlightTracker.current?.let { tracker ->
        SideEffect { tracker.collapseTitle = { if (topBar != null) topAppBarState.heightOffset = topAppBarState.heightOffsetLimit } }
    }
    val restartAnchor = rememberGlassPopupAnchor()
    var isRestartMenuOpen by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        MiuixScaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                if (topBar != null) {
                    GlassTopAppBar(
                        title = if (topBar.isCompact) "" else topBar.title,
                        modifier = Modifier.pageHeading(topBar.title),
                        backdrop = backdrop,
                        progressiveBlur = true,
                        expandable = !topBar.isCompact && topBar.onBack == null,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = {
                            when {
                                topBar.onBack != null -> GlassIconButton(onClick = topBar.onBack) { BackIcon() }
                                topBar.isCompact -> CompactTitle(topBar.title)
                            }
                        },
                        actions = {
                            if (topBar.onPresets != null) {
                                GlassIconButton(onClick = topBar.onPresets, modifier = Modifier.padding(end = 10.dp)) {
                                    BarIcon(HyperGoMiuixIcons.Tune, stringResource(R.string.presets))
                                }
                            }
                            if (topBar.restartTargets.isNotEmpty()) {
                                val isRestarting = LocalRestartRunning.current
                                val sayRestarting = rememberRestartNote()
                                GlassIconButton(
                                    onClick = { if (isRestarting) sayRestarting() else isRestartMenuOpen = true },
                                    modifier = Modifier.glassPopupAnchor(restartAnchor, GlassTopAppBarDefaults.ButtonSize / 2)
                                ) {
                                    Box(Modifier.glassPopupAnchorContent(restartAnchor)) {
                                        if (isRestarting) RestartProgress()
                                        else BarIcon(HyperGoMiuixIcons.Refresh, stringResource(R.string.quick_restart))
                                    }
                                }
                            }
                        }
                    )
                }
            },
            bottomBar = {
                BottomBarWithFloatingBar(bottomFloatingBar) {
                    if (showNavigation) {
                        GlassNavigationBar(
                            items = HyperGoTab.entries.map { tab ->
                                GlassNavigationItem(
                                    icon = miuixTabIcon(tab, tab == selectedTab),
                                    label = stringResource(tab.labelRes)
                                )
                            },
                            selectedIndex = selectedTab.ordinal,
                            onSelect = { index -> onTabSelected(HyperGoTab.entries[index]) },
                            backdrop = backdrop,
                            modifier = Modifier.widthIn(max = 480.dp).padding(horizontal = 12.dp),
                            trailingAction = {
                                GlassIconButton(
                                    onClick = onSearch,
                                    backdrop = backdrop,
                                    size = GlassNavigationBarDefaults.Height
                                ) {
                                    BarIcon(HyperGoMiuixIcons.Search, stringResource(R.string.search_placeholder))
                                }
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                background?.invoke()
                CompositionLocalProvider(LocalIsOnLight provides true) {
                    content(
                        innerPadding,
                        Modifier
                            .fillMaxSize()
                            .overScrollVertical()
                            .nestedScroll(scrollBehavior.nestedScrollConnection)
                    )
                }
            }
        }
        if (topBar != null && topBar.restartTargets.isNotEmpty()) {
            GlassIconDropdownMenu(
                show = isRestartMenuOpen,
                onDismissRequest = { isRestartMenuOpen = false },
                anchor = restartAnchor,
                anchorContent = { BarIcon(HyperGoMiuixIcons.Refresh, null) },
                entries = restartMenuEntries(topBar.restartTargets) { target ->
                    isRestartMenuOpen = false
                    topBar.onRestart(target)
                },
                backdrop = backdrop,
                // Its rows are cut after one line, and the names are long in many languages.
                sizing = GlassPopupSizing(maxWidth = 380.dp)
            )
        }
    }
}

@Composable
private fun ClassicMainScaffold(
    topBar: MainTopBar?,
    selectedTab: HyperGoTab,
    onTabSelected: (HyperGoTab) -> Unit,
    showNavigation: Boolean,
    background: (@Composable () -> Unit)?,
    bottomFloatingBar: (@Composable () -> Unit)?,
    content: @Composable (PaddingValues, Modifier) -> Unit
) {
    val topAppBarState = topAppBarState(topBar, selectedTab)
    // Without a bar nothing says how far it collapses, and it would take every scroll for itself.
    val scrollBehavior = MiuixScrollBehavior(topAppBarState, canScroll = { topBar != null })
    LocalHighlightTracker.current?.let { tracker ->
        SideEffect { tracker.collapseTitle = { if (topBar != null) topAppBarState.heightOffset = topAppBarState.heightOffsetLimit } }
    }
    MiuixScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            if (topBar != null) {
                val surface = MiuixTheme.colorScheme.surface
                val fadeOver = with(LocalDensity.current) { 40.dp.toPx() }
                val covered by remember(topAppBarState, fadeOver) {
                    derivedStateOf { (-topAppBarState.contentOffset / fadeOver).coerceIn(0f, 1f) }
                }
                // The light shows through until something scrolls underneath.
                val color = if (background == null) surface else surface.copy(alpha = 0.94f * covered)
                val actions: @Composable RowScope.() -> Unit = {
                    if (topBar.onSearch != null) {
                        MiuixIconButton(onClick = topBar.onSearch, modifier = Modifier.padding(end = 4.dp)) {
                            BarIcon(HyperGoMiuixIcons.Search, stringResource(R.string.search_placeholder))
                        }
                    }
                    if (topBar.onPresets != null) {
                        MiuixIconButton(onClick = topBar.onPresets, modifier = Modifier.padding(end = 4.dp)) {
                            BarIcon(HyperGoMiuixIcons.Tune, stringResource(R.string.presets))
                        }
                    }
                    MiuixTopBarRestartMenu(topBar.restartTargets, topBar.onRestart)
                }
                if (topBar.isCompact || topBar.onBack != null) {
                    MiuixSmallTopAppBar(
                        title = if (topBar.isCompact) "" else topBar.title,
                        modifier = Modifier.pageHeading(topBar.title),
                        color = color,
                        scrollBehavior = scrollBehavior,
                        navigationIcon = {
                            if (topBar.onBack != null) {
                                MiuixIconButton(onClick = topBar.onBack, modifier = Modifier.padding(start = 16.dp)) { BackIcon() }
                            } else {
                                CompactTitle(topBar.title)
                            }
                        },
                        actions = actions
                    )
                } else {
                    MiuixTopAppBar(title = topBar.title, modifier = Modifier.pageHeading(topBar.title), color = color, scrollBehavior = scrollBehavior, actions = actions)
                }
            }
        },
        bottomBar = {
            BottomBarWithFloatingBar(bottomFloatingBar) {
                if (showNavigation) {
                    MiuixNavigationBar {
                        HyperGoTab.entries.forEach { tab ->
                            val isSelected = tab == selectedTab
                            MiuixNavigationBarItem(
                                selected = isSelected,
                                onClick = { onTabSelected(tab) },
                                icon = miuixTabIcon(tab, isSelected),
                                label = stringResource(tab.labelRes)
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            background?.invoke()
            CompositionLocalProvider(LocalIsOnLight provides (background != null)) {
                content(
                    innerPadding,
                    Modifier
                        .fillMaxSize()
                        .overScrollVertical()
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaterialMainScaffold(
    topBar: MainTopBar?,
    selectedTab: HyperGoTab,
    onTabSelected: (HyperGoTab) -> Unit,
    showNavigation: Boolean,
    bottomFloatingBar: (@Composable () -> Unit)?,
    content: @Composable (PaddingValues, Modifier) -> Unit
) {
    M3Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            if (topBar != null) {
                M3TopAppBar(
                    title = { M3Text(text = topBar.title, modifier = Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        if (topBar.onBack != null) {
                            M3IconButton(onClick = topBar.onBack) {
                                M3Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                            }
                        }
                    },
                    actions = {
                        if (topBar.onSearch != null) {
                            M3IconButton(onClick = topBar.onSearch) {
                                M3Icon(Icons.Rounded.Search, stringResource(R.string.search_placeholder))
                            }
                        }
                        if (topBar.onPresets != null) {
                            M3IconButton(onClick = topBar.onPresets) {
                                M3Icon(Icons.Rounded.Tune, stringResource(R.string.presets))
                            }
                        }
                        NativeTopBarRestartMenu(topBar.restartTargets, topBar.onRestart)
                    }
                )
            }
        },
        bottomBar = {
            BottomBarWithFloatingBar(bottomFloatingBar) {
                if (showNavigation) {
                    M3NavigationBar {
                        HyperGoTab.entries.forEach { tab ->
                            val isSelected = tab == selectedTab
                            M3NavigationBarItem(
                                selected = isSelected,
                                onClick = { onTabSelected(tab) },
                                icon = { M3Icon(m3TabIcon(tab, isSelected), contentDescription = null) },
                                label = { M3Text(stringResource(tab.labelRes)) }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        content(innerPadding, Modifier.fillMaxSize())
    }
}

@Composable
private fun BarIcon(icon: ImageVector, description: String?) {
    MiuixIcon(imageVector = icon, contentDescription = description, tint = MiuixTheme.colorScheme.onSurface)
}

@Composable
private fun BackIcon() {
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

@Composable
private fun CompactTitle(title: String) {
    MiuixText(
        text = title,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 12.dp)
    )
}

/** Each tab remembers whether its title is collapsed, just as it remembers how far it is scrolled. */
@Composable
private fun topAppBarState(topBar: MainTopBar?, selectedTab: HyperGoTab): TopAppBarState {
    val states = HyperGoTab.entries.map { key(it) { rememberTopAppBarState() } }
    // A page that is opened on top of a tab starts anew.
    return if (topBar?.onBack != null) rememberTopAppBarState() else states[selectedTab.ordinal]
}
