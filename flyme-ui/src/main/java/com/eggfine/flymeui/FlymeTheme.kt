package com.eggfine.flymeui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** The colours of Flyme 12.7 Settings: its primary blue and the matching surfaces. */
@Immutable
class FlymeColors(
    val isDark: Boolean,
    val pageBackground: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val divider: Color
) {
    /** The accent as the ground of something that is on. */
    val activeContainer: Color = accent.copy(.1f)

    companion object {
        val Light = FlymeColors(
            isDark = false, pageBackground = Color(0xFFF5F5F5), cardSurface = Color.White, elevatedSurface = Color(0xFFF1F5F9),
            primaryText = Color.Black, secondaryText = Color(0x993C3C43), accent = Color(0xFF206CFF), divider = Color(0x0D000000)
        )
        val Dark = FlymeColors(
            isDark = true, pageBackground = Color(0xFF0B0B0C), cardSurface = Color(0xFF1C1C1E), elevatedSurface = Color(0xFF292C33),
            primaryText = Color(0xFFEEEEEE), secondaryText = Color(0x73EBEBF5), accent = Color(0xFF1564ED), divider = Color(0x0DFFFFFF)
        )
    }
}

/** The icons that the components show. They belong to the app, as this library brings no pictures of its own. */
@Immutable
class FlymeIcons(
    @DrawableRes val back: Int,
    /** The three dots of the title bar, 12 dp wide and 24 dp high. */
    @DrawableRes val more: Int,
    /** Behind a row that leads on. */
    @DrawableRes val next: Int,
    /** Behind a row that opens a choice. */
    @DrawableRes val choice: Int,
    /** Behind the chosen line. */
    @DrawableRes val chosen: Int,
    @DrawableRes val search: Int,
    @DrawableRes val clear: Int
)

/** What the components say by themselves, in the language of the app. */
@Immutable
class FlymeTexts(
    val ok: String = "OK",
    val cancel: String = "Cancel",
    val back: String = "Back",
    val more: String = "More options",
    val reset: String = "Reset",
    val clear: String = "Clear",
    val search: String = "Search",
    val loading: String = "Loading…",
    val nothingFound: String = "Nothing found",
    /** The title of a picker once [Int] things are chosen. */
    val selected: (Int) -> String = { "$it selected" },
    val moveUp: String = "Move up",
    val moveDown: String = "Move down",
    /** Short, as they stand beside the wheels. */
    val hour: String = "h",
    val minute: String = "min",
    val customColor: String = "Custom",
    val hue: String = "Hue",
    val saturation: String = "Saturation",
    val brightness: String = "Brightness",
    val colorCode: String = "Color code",
    /** Below a code that is none, with one that is. */
    val invalidColorCode: (String) -> String = { "Enter 6 or 8 digits, for example $it" }
)

val LocalFlymeColors = staticCompositionLocalOf { FlymeColors.Light }
internal val LocalFlymeTexts = staticCompositionLocalOf { FlymeTexts() }
internal val LocalFlymeIcons = staticCompositionLocalOf<FlymeIcons> { error("Flyme components belong inside of FlymeTheme") }

/** Lets the app mark a row by its title, for example the one that a search has led to. */
internal val LocalFlymeRowModifier = staticCompositionLocalOf<@Composable (title: String) -> Modifier> { { Modifier } }

/** Everything below it looks like Flyme, whatever the colours of the wallpaper are. */
@Composable
fun FlymeTheme(
    isDark: Boolean,
    icons: FlymeIcons,
    texts: FlymeTexts = LocalFlymeTexts.current,
    rowModifier: @Composable (title: String) -> Modifier = LocalFlymeRowModifier.current,
    content: @Composable () -> Unit
) {
    val colors = if (isDark) FlymeColors.Dark else FlymeColors.Light
    val tones = if (isDark) FlymeTones.Dark else FlymeTones.Light
    val palette = (if (isDark) darkColorScheme() else lightColorScheme()).copy(
        primary = colors.accent, onPrimary = Color.White, secondary = colors.accent,
        background = colors.pageBackground, surface = colors.cardSurface, onSurface = colors.primaryText,
        onSurfaceVariant = colors.secondaryText, surfaceContainer = colors.cardSurface,
        surfaceContainerHigh = colors.cardSurface, secondaryContainer = colors.activeContainer,
        primaryContainer = colors.activeContainer, onPrimaryContainer = colors.accent,
        surfaceVariant = colors.elevatedSurface, outlineVariant = colors.divider, surfaceTint = Color.Transparent
    )
    MaterialTheme(colorScheme = palette) {
        CompositionLocalProvider(
            LocalFlymeColors provides colors, LocalFlymeTones provides tones, LocalFlymeTexts provides texts,
            LocalFlymeIcons provides icons, LocalFlymeRowModifier provides rowModifier,
            LocalIndication provides remember(tones) { FlymePress(tones.pressed) }, content = content
        )
    }
}
