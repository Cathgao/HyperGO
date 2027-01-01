package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.ui.HyperGoPreset
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.icon
import com.eggfine.hypergo.ui.preview.CompactStatusBar

/** What [preset] does: the status bar as it will be, or the pages on which it changes the most. */
@Composable
internal fun PresetPicture(preset: HyperGoPreset) {
    val after = remember(preset) { preset.applyTo(ConfigSnapshot()) }
    if (after.statusBar != StatusBarConfig()) {
        // The network type would only take up room here, as no preset is about it.
        SmallStatusBar(remember(preset) { after.statusBar.copy(mobileHideType = true) })
        return
    }
    val pages = remember(preset) { mostChangedPages(after) }
    val colors = LocalHyperGoColors.current
    SmallPicture(Modifier.size(PRESET_WIDTH, PRESET_HEIGHT)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (page in pages) Box(
                Modifier.size(28.dp).background(colors.accent.copy(alpha = 0.12f), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center
            ) { Icon(page.icon, null, Modifier.size(18.dp), tint = colors.accent) }
        }
    }
}

internal fun mostChangedPages(config: ConfigSnapshot): List<HyperGoSubPage> =
    SettingCatalog.modified(config).groupBy { it.page }.entries.sortedByDescending { it.value.size }.take(3).map { it.key }

/** The status bar that [config] makes, as the one of this phone would look with it. */
@Composable
internal fun SmallStatusBar(config: StatusBarConfig, modifier: Modifier = Modifier.size(PRESET_WIDTH, PRESET_HEIGHT)) = SmallPicture(modifier) {
    // With an island there is only room for one end of it, or both would be tiny.
    val width = if (config.islandAlwaysOn) Modifier.wrapContentWidth(Alignment.End, unbounded = true).width(ISLAND_BAR_WIDTH) else Modifier
    Box(Modifier.fillMaxWidth().then(width), contentAlignment = Alignment.Center) {
        CompactStatusBar(config, LocalHyperGoColors.current.primaryText, Modifier.fillMaxWidth().padding(horizontal = 8.dp))
        // Black on the phone too, in light and in dark mode.
        if (config.islandAlwaysOn) Spacer(Modifier.size(34.dp, 14.dp).background(Color.Black, CircleShape))
    }
}

private val ISLAND_BAR_WIDTH = 226.dp

private val PRESET_WIDTH = 112.dp
private val PRESET_HEIGHT = 44.dp

@Composable
private fun SmallPicture(modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    // The size of the texts belongs to the picture.
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1f)) {
        Box(
            modifier.clip(RoundedCornerShape(12.dp)).background(LocalHyperGoColors.current.elevatedSurface).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
            content = content
        )
    }
}
