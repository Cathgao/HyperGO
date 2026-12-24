package com.eggfine.hypergo.data

import androidx.annotation.StringRes
import com.eggfine.hypergo.R

/** The component family the interface is built from. */
enum class UiStyle { MIUIX, NATIVE }

/** The look of the whole app, as offered on the appearance page. */
enum class AppTheme(@StringRes val labelRes: Int, val uiStyle: UiStyle) {
    GLASS(R.string.theme_glass, UiStyle.MIUIX),
    CLASSIC(R.string.theme_classic, UiStyle.MIUIX),
    MATERIAL(R.string.theme_material, UiStyle.NATIVE)
}

/** The light behind the module status. Material 3 shows a shape in the wallpaper's colours instead. */
enum class LightEffect(@StringRes val labelRes: Int, @StringRes val summaryRes: Int) {
    REFRACTION(R.string.light_refraction, R.string.light_refraction_summary),
    FLOW(R.string.light_flow, R.string.light_flow_summary)
}

enum class LightArea(@StringRes val labelRes: Int) {
    CARD(R.string.light_area_card),
    PAGE(R.string.light_area_page)
}

data class Appearance(
    val theme: AppTheme = AppTheme.GLASS,
    val effect: LightEffect = LightEffect.REFRACTION,
    val area: LightArea = LightArea.PAGE,
    /** A light of the user in place of the built-in one. [effect] is what it is based on. */
    val custom: CustomLight? = null
) {
    fun with(light: CustomLight): Appearance = copy(effect = light.base, custom = light)

    /** Whether light fills the whole page behind the cards. */
    val hasPageLight: Boolean get() = theme != AppTheme.MATERIAL && area == LightArea.PAGE

    companion object {
        fun defaultFor(theme: AppTheme): Appearance = when (theme) {
            AppTheme.GLASS, AppTheme.MATERIAL -> Appearance(theme)
            AppTheme.CLASSIC -> Appearance(theme, LightEffect.FLOW, LightArea.CARD)
        }
    }
}

enum class ThemeMode(@StringRes val labelRes: Int) {
    SYSTEM(R.string.follow_system),
    LIGHT(R.string.light),
    DARK(R.string.dark)
}
