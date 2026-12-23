package com.eggfine.hypergo.ui.designsystem

import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme as m3DarkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme as m3LightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.Hyphens
import com.eggfine.hypergo.data.Appearance
import com.eggfine.hypergo.data.ThemeMode
import com.eggfine.hypergo.data.UiStyle
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.defaultTextStyles

const val TABULAR_FONT_FEATURE = "tnum"

/**
 * Shared TextStyle enforcing OpenType tabular figures (`tnum`) so numeric readouts never jitter.
 */
val TabularNumStyle = TextStyle(fontFeatureSettings = TABULAR_FONT_FEATURE)

val LocalUiStyle = staticCompositionLocalOf { UiStyle.MIUIX }
val LocalAppearance = staticCompositionLocalOf { Appearance() }

/** Whether the content lies on a page of light, as the main pages do in some appearances. */
val LocalIsOnLight = compositionLocalOf { false }

val LocalIsDarkTheme = staticCompositionLocalOf { false }

/** The row a page was opened at: its [title] and, where a page repeats titles, the [group] it is in. */
@Immutable
data class HighlightedRow(val title: String, @StringRes val group: Int? = null)

val LocalHighlightedRow = compositionLocalOf<HighlightedRow?> { null }

/** Title of the highlighted row; `null` where only a row of another group would match. */
val LocalHighlightedItemTitle = compositionLocalOf<String?> { null }

/** Marks [content] as the rows of [group], as named in the settings catalog. */
@Composable
fun HighlightGroup(@StringRes group: Int, content: @Composable () -> Unit) {
    val row = LocalHighlightedRow.current
    CompositionLocalProvider(
        LocalHighlightedItemTitle provides row?.takeIf { it.group == group }?.title,
        content = content
    )
}

/**
 * Unified feedback callback: triggers native Miuix Snackbar in `UiStyle.MIUIX`
 * and falls back to Android Toast only in `UiStyle.NATIVE`.
 */
val LocalHyperGoFeedback = staticCompositionLocalOf<(String) -> Unit> { {} }
val LocalShowFeedback = LocalHyperGoFeedback

@Immutable
data class HyperGoTypography(
    val regularFamily: FontFamily = FontFamily.Default,
    val mediumFamily: FontFamily = FontFamily.Default,
    val semiBoldFamily: FontFamily = FontFamily.Default,
    val tabularStyle: TextStyle = TabularNumStyle
)

val LocalHyperGoTypography = staticCompositionLocalOf { HyperGoTypography() }

@Immutable
data class HyperGoIconGradient(
    val top: Color,
    val bottom: Color
)

object HyperGoIconPalettes {
    private val Neutral = HyperGoIconGradient(Color.Unspecified, Color.Unspecified)
    val StatusBarBlue = Neutral
    val StatusBarCyan = Neutral
    val StatusBarTeal = Neutral
    val StatusBarSky = Neutral
    val AppsAmber = Neutral
    val AppsOrange = Neutral
    val AppsCoral = Neutral
    val PrivacyViolet = Neutral
    val PrivacyCrimson = Neutral
    val PrivacyRose = Neutral
    val SystemEmerald = Neutral
    val SystemIndigo = Neutral

    fun fromSeed(seed: Color): HyperGoIconGradient = HyperGoIconGradient(seed, seed)
}

@Immutable
data class HyperGoSemanticColors(
    val pageBackground: Color = Color(0xFFF7F7F7),
    val primaryText: Color = Color(0xFF000000),
    val secondaryText: Color = Color(0x99000000),
    val monochromeIcon: Color = Color(0xFF000000),
    val accent: Color = Color(0xFF3482FF),
    val onAccent: Color = Color.White,
    val cardSurface: Color = Color(0xFFFFFFFF),
    val cardBorder: Color = Color(0x14000000),
    val elevatedSurface: Color = Color(0xFFF0F0F0),
    val divider: Color = Color(0x14000000),
    val pressOverlay: Color = Color(0x0F000000),
    val activeContainer: Color = Color(0x1A3482FF),
    val onActiveContainer: Color = Color(0xFF3482FF),
    val inactiveContainer: Color = Color(0x1AE53935),
    val onInactiveContainer: Color = Color(0xFFE53935)
)

val LocalHyperGoColors = staticCompositionLocalOf { HyperGoSemanticColors() }

@Composable
fun HyperGoTheme(
    appearance: Appearance,
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val defaultTypography = remember { HyperGoTypography() }
    val uiStyle = appearance.theme.uiStyle

    when (uiStyle) {
        UiStyle.MIUIX -> {
            val mode = when (themeMode) {
                ThemeMode.SYSTEM -> ColorSchemeMode.System
                ThemeMode.LIGHT -> ColorSchemeMode.Light
                ThemeMode.DARK -> ColorSchemeMode.Dark
            }
            val controller = remember(mode) { ThemeController(colorSchemeMode = mode) }
            val outerColors = controller.currentColors()

            val syncedM3Scheme = if (isDark) {
                m3DarkColorScheme(
                    primary = outerColors.primary,
                    onPrimary = outerColors.onPrimary,
                    primaryContainer = outerColors.secondaryContainer,
                    onPrimaryContainer = outerColors.primary,
                    background = outerColors.surface,
                    onBackground = outerColors.onSurface,
                    surface = outerColors.surface,
                    onSurface = outerColors.onSurface,
                    surfaceVariant = outerColors.surfaceContainer,
                    onSurfaceVariant = outerColors.onSurfaceVariantSummary,
                    surfaceContainer = outerColors.surfaceContainer,
                    surfaceContainerHigh = outerColors.surfaceContainerHigh,
                    outline = outerColors.outline,
                    outlineVariant = outerColors.dividerLine,
                    error = outerColors.error,
                    onError = outerColors.onError,
                    errorContainer = outerColors.errorContainer,
                    onErrorContainer = outerColors.onErrorContainer
                )
            } else {
                m3LightColorScheme(
                    primary = outerColors.primary,
                    onPrimary = outerColors.onPrimary,
                    primaryContainer = outerColors.secondaryContainer,
                    onPrimaryContainer = outerColors.primary,
                    background = outerColors.surface,
                    onBackground = outerColors.onSurface,
                    surface = outerColors.surface,
                    onSurface = outerColors.onSurface,
                    surfaceVariant = outerColors.surfaceContainer,
                    onSurfaceVariant = outerColors.onSurfaceVariantSummary,
                    surfaceContainer = outerColors.surfaceContainer,
                    surfaceContainerHigh = outerColors.surfaceContainerHigh,
                    outline = outerColors.outline,
                    outlineVariant = outerColors.dividerLine,
                    error = outerColors.error,
                    onError = outerColors.onError,
                    errorContainer = outerColors.errorContainer,
                    onErrorContainer = outerColors.onErrorContainer
                )
            }

            // IMPORTANT: MaterialTheme MUST be outside MiuixTheme so MiuixTheme's LocalIndication
            // (MiuixIndication) and LocalOverscrollFactory remain innermost without Material ripple leaks.
            MaterialTheme(colorScheme = syncedM3Scheme) {
                // Labels under icons have little room: long words of European languages break with a hyphen.
                val textStyles = defaultTextStyles(
                    footnote1 = MiuixTheme.textStyles.footnote1.copy(hyphens = Hyphens.Auto),
                    footnote2 = MiuixTheme.textStyles.footnote2.copy(hyphens = Hyphens.Auto)
                )
                MiuixTheme(controller = controller, textStyles = textStyles) {
                    val miuixColors = MiuixTheme.colorScheme
                    val semantic = HyperGoSemanticColors(
                        pageBackground = miuixColors.surface,
                        primaryText = miuixColors.onSurface,
                        secondaryText = miuixColors.onSurfaceVariantSummary,
                        monochromeIcon = miuixColors.onSurface,
                        accent = miuixColors.primary,
                        onAccent = miuixColors.onPrimary,
                        cardSurface = miuixColors.surfaceContainer,
                        cardBorder = miuixColors.outline,
                        elevatedSurface = miuixColors.surfaceContainerHigh,
                        divider = miuixColors.dividerLine,
                        pressOverlay = miuixColors.onSurface.copy(alpha = 0.06f),
                        activeContainer = miuixColors.secondaryContainer,
                        onActiveContainer = miuixColors.primary,
                        inactiveContainer = miuixColors.errorContainer,
                        onInactiveContainer = miuixColors.error
                    )
                    CompositionLocalProvider(
                        LocalUiStyle provides uiStyle,
                        LocalAppearance provides appearance,
                        LocalIsDarkTheme provides isDark,
                        LocalHyperGoTypography provides defaultTypography,
                        LocalHyperGoColors provides semantic,
                        content = content
                    )
                }
            }
        }

        UiStyle.NATIVE -> {
            val context = LocalContext.current
            val configuration = LocalConfiguration.current
            // The colours of the wallpaper; a new wallpaper arrives as a change of configuration.
            val nativeM3Scheme = remember(isDark, context, configuration) {
                if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            val semantic = HyperGoSemanticColors(
                pageBackground = nativeM3Scheme.background,
                primaryText = nativeM3Scheme.onSurface,
                secondaryText = nativeM3Scheme.onSurfaceVariant,
                monochromeIcon = nativeM3Scheme.onSurface,
                accent = nativeM3Scheme.primary,
                onAccent = nativeM3Scheme.onPrimary,
                cardSurface = nativeM3Scheme.surfaceContainer,
                cardBorder = nativeM3Scheme.outlineVariant,
                elevatedSurface = nativeM3Scheme.surfaceContainerHigh,
                divider = nativeM3Scheme.outlineVariant,
                pressOverlay = nativeM3Scheme.onSurface.copy(alpha = 0.06f),
                activeContainer = nativeM3Scheme.secondaryContainer,
                onActiveContainer = nativeM3Scheme.onSecondaryContainer,
                inactiveContainer = nativeM3Scheme.errorContainer,
                onInactiveContainer = nativeM3Scheme.error
            )
            MaterialTheme(colorScheme = nativeM3Scheme) {
                CompositionLocalProvider(
                    LocalUiStyle provides uiStyle,
                    LocalAppearance provides appearance,
                    LocalIsDarkTheme provides isDark,
                    LocalHyperGoTypography provides defaultTypography,
                    LocalHyperGoColors provides semantic,
                    content = content
                )
            }
        }
    }
}
