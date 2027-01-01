package com.eggfine.hypergo.ui.catalog

import android.content.res.Resources
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.withStackedTypeFont
import com.eggfine.hypergo.hook.rules.gesture.GestureAndNavHookStrategy
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationLines
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusBarFontHelper

/*
 * What a setting comes to that the user has left alone, where HyperGO or another setting decides that.
 * All of them are null as long as it is up to the system.
 */

private fun Resources.asDefault(value: String): String = getString(R.string.value_default, value)

/** Of the texts that take the font of the status bar even if they have no weight of their own. */
internal fun Resources.unsetFontWeight(config: StatusBarConfig): String? =
    if (config.fontMode != 0) asDefault("${StatusBarFontHelper.USUAL_WEIGHT}") else null

internal fun Resources.unsetTypeFont(config: StatusBarConfig): String? = when {
    config.stackedSignalEnabled ->
        asDefault(getString(MobileTypeFontStyle.fromCode(config.copy(mobileTypeFontMode = 0).withStackedTypeFont().mobileTypeFontMode).labelRes))
    config.fontEnabled && config.copy(mobileTypeFontMode = 0).typeFontIsOurs -> getString(R.string.same_as_status_bar_font)
    else -> null
}

internal fun Resources.unsetTypeWeight(config: StatusBarConfig): String? {
    val drawn = (if (config.stackedSignalEnabled) config.withStackedTypeFont() else config).withTypeFontWeight(0)
    return when {
        drawn.mobileTypeFontMode == MobileTypeFontStyle.CUSTOM_FILE.code -> getString(R.string.same_as_font_file)
        !drawn.typeFontIsOurs || (drawn.mobileTypeFontMode == MobileTypeFontStyle.DEFAULT.code && !drawn.fontEnabled) -> null
        else -> asDefault("${StatusBarFontHelper.USUAL_TYPE_WEIGHT}")
    }
}

internal fun Resources.unsetNotificationIcons(config: StatusBarConfig): String? =
    NotificationLines.wanted(config.copy(notifMaxIcons = 0)).takeIf { it > 0 }?.let { asDefault(getString(R.string.value_count, it.toString())) }

internal fun Resources.unsetNavBarHeight(config: GestureNavConfig): String? =
    if (config.mBackEnabled) asDefault("${GestureAndNavHookStrategy.MBACK_BAR_DP} dp") else null

internal fun Resources.unsetMBackTime(config: GestureNavConfig): String =
    asDefault("${config.copy(mBackHoldMs = 0).mBackTimeout} ms")
