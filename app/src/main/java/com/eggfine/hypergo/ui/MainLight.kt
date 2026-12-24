package com.eggfine.hypergo.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.eggfine.hypergo.ui.designsystem.LocalAppearance
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.light.Light
import com.eggfine.hypergo.ui.light.LightLook
import com.eggfine.hypergo.ui.light.LightPlace
import com.eggfine.hypergo.ui.light.LightScene
import com.eggfine.hypergo.ui.light.VersionLight

/** The light behind the main pages. One picture for all of them, so that it changes shape with the tab. */
@Composable
internal fun MainLight(
    tab: HyperGoTab,
    status: ModuleStatus,
    version: VersionLight? = null,
    scrolled: () -> Float = { 0f }
) {
    val isDark = LocalIsDarkTheme.current
    val effect = LocalAppearance.current.effect
    val custom = LocalAppearance.current.custom
    val look = remember(effect, custom, tab, status, isDark) {
        when (tab) {
            HyperGoTab.HOME -> LightLook.of(effect, LightPlace.PAGE, LightScene.STATUS, status, isDark, custom)
            HyperGoTab.FEATURES, HyperGoTab.SETTINGS ->
                LightLook.of(effect, LightPlace.PAGE, LightScene.PLAIN, status, isDark, custom)
            // The logo is not about the status, so it keeps the colours of the app.
            HyperGoTab.ABOUT -> LightLook.of(effect, LightPlace.PAGE, LightScene.LOGO, ModuleStatus.ACTIVE, isDark, custom)
        }
    }
    if (version != null) SideEffect { version.showOn(LightPlace.PAGE) }
    Light(look, Modifier.fillMaxSize(), isPage = true, version = version, scrolled = scrolled)
}
