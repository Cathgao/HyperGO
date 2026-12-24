package com.eggfine.hypergo.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon as M3Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.SystemModuleCatalog
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.Release
import com.eggfine.hypergo.ui.VersionHistory
import com.eggfine.hypergo.ui.designsystem.HighlightedRow
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoMiuixIcons
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.light.VersionLight
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** After this time without a tap the edges of the logo go out again, one after the other. */
private const val TAP_PAUSE_MS = 1_500L
private const val FADE_STEP_MS = 150L

/** From this tap on a screen reader says how many are left. */
private const val FIRST_ANNOUNCED_TAP = 3

/** Taps on the version number open the version menu. */
@Composable
internal fun Modifier.opensVersions(version: VersionLight): Modifier {
    val haptic = LocalHapticFeedback.current
    var tapped by remember { mutableIntStateOf(0) }
    LaunchedEffect(tapped) {
        // Without taps there is nothing to take back, and a wait that began when the page opened
        // must not end on the first tap.
        if (version.taps == 0) return@LaunchedEffect
        delay(TAP_PAUSE_MS)
        while (version.taps > 0 && !version.isOpen) {
            version.fade()
            delay(FADE_STEP_MS)
        }
    }
    val left = VersionLight.TAPS_TO_OPEN - version.taps
    val announcement = when {
        version.isOpen || version.taps < FIRST_ANNOUNCED_TAP -> null
        else -> stringResource(R.string.version_taps_left, left)
    }
    return this
        .clip(CircleShape)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            val opened = version.tap()
            tapped++
            haptic.performHapticFeedback(if (opened) HapticFeedbackType.Confirm else HapticFeedbackType.SegmentTick)
        }
        .semantics {
            if (announcement != null) {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announcement
            }
        }
        .heightIn(min = 40.dp)
        .wrapContentHeight()
        .padding(horizontal = 16.dp)
}

/** Lets a swipe go through the versions, and the digits follow the finger. */
@Composable
internal fun Modifier.turnsVersions(version: VersionLight): Modifier {
    val haptic = LocalHapticFeedback.current
    return pointerInput(version) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            version.lean(down.position.x / size.width, down.position.y / size.height)
            var moved = 0f
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                change.consume()
                moved = over
            }
            if (start != null) {
                horizontalDrag(start.id) { change ->
                    moved += change.positionChange().x
                    change.consume()
                    version.lean(change.position.x / size.width, change.position.y / size.height)
                    version.hold(moved / size.width)
                }
                val part = moved / size.width
                // Older versions are on the left, so they come in with a swipe to the right.
                if (abs(part) > 0.08f && version.turn(if (part > 0) -1 else 1)) {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
            version.letGo()
        }
    }
}

/** Shows [about], or [menu] once the logo is open. */
@Composable
internal fun AboutOrVersion(
    isVersion: Boolean,
    about: @Composable ColumnScope.() -> Unit,
    menu: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    AnimatedContent(
        targetState = isVersion,
        contentAlignment = Alignment.TopCenter,
        transitionSpec = {
            // What comes in waits until the logo has opened or closed.
            val wait = if (targetState) 380 else 220
            val way = with(density) { (if (targetState) 36.dp else 28.dp).roundToPx() }
            (fadeIn(tween(320, wait)) + slideInVertically(tween(550, wait, CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f))) { way })
                .togetherWith(fadeOut(tween(220)) + slideOutVertically(tween(320)) { way })
                .using(SizeTransform(clip = false))
        },
        label = "version_menu",
        modifier = Modifier.fillMaxWidth()
    ) { showsMenu ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (showsMenu) menu() else about()
        }
    }
}

/** The bar above the version menu. */
internal val VersionLight.titleRes: Int
    get() = if (selected == VersionHistory.releases.lastIndex) R.string.version_current else R.string.version_older

/** What the shown version brought, between the ways to an older and a newer one. */
@Composable
internal fun VersionStepper(version: VersionLight) {
    val release = VersionHistory.releases[version.selected]
    // A line of time runs from left to right in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StepButton(version, by = -1)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val notes = release.notesRes?.let { stringResource(it) }
                when (LocalUiStyle.current) {
                    UiStyle.MIUIX -> {
                        MiuixText(
                            text = notes ?: release.name,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                        if (notes != null) {
                            MiuixText(
                                text = release.nameAndDate,
                                fontSize = 14.sp,
                                color = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    UiStyle.NATIVE -> {
                        M3Text(
                            text = notes ?: release.name,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        if (notes != null) {
                            M3Text(
                                text = release.nameAndDate,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
            StepButton(version, by = 1)
        }
    }
}

private val Release.nameAndDate: String
    @Composable get() {
        val locale = LocalConfiguration.current.locales[0]
        if (date == null) return name
        val day = remember(date, locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(date) }
        return stringResource(R.string.version_and_date, name, day)
    }

@Composable
private fun StepButton(version: VersionLight, by: Int) {
    val haptic = LocalHapticFeedback.current
    val canTurn = version.canTurn(by)
    val description = stringResource(if (by < 0) R.string.version_previous else R.string.version_next)
    val alpha by animateFloatAsState(if (canTurn) 1f else 0.28f, label = "step")
    val onClick: () -> Unit = {
        if (version.turn(by)) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> MiuixIconButton(
            onClick = onClick,
            enabled = canTurn,
            minWidth = 48.dp,
            minHeight = 48.dp,
            modifier = Modifier.alpha(alpha)
        ) {
            MiuixIcon(
                imageVector = if (by < 0) HyperGoMiuixIcons.Backward else HyperGoMiuixIcons.Forward,
                contentDescription = description,
                tint = MiuixTheme.colorScheme.onSurface
            )
        }

        UiStyle.NATIVE -> M3IconButton(onClick = onClick, enabled = canTurn) {
            M3Icon(if (by < 0) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight, description)
        }
    }
}

/** What is only useful when something goes wrong, a tap away for those who found the menu. */
@Composable
internal fun HiddenTools(
    state: HyperGoUiState,
    onOpenSubPage: (HyperGoSubPage) -> Unit,
    onOpenSubPageAt: (HyperGoSubPage, HighlightedRow) -> Unit
) {
    val resources = LocalResources.current
    val declared = SystemModuleCatalog.declaredScopes.size
    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.size(8.dp))
        HyperGoSectionTitle(stringResource(R.string.hidden_tools))
        HyperGoCard {
            HyperGoActionItem(
                title = stringResource(R.string.scopes_and_hot_reload),
                trailingText = if (state.framework.isBound) {
                    "${declared - missingScopes(state.framework.scopes).size}/$declared"
                } else {
                    stringResource(R.string.framework_unbound)
                },
                onClick = { onOpenSubPage(HyperGoSubPage.SCOPE_HOT_RELOAD) }
            )
            HyperGoDivider()
            HyperGoActionItem(
                title = stringResource(R.string.double_crash_fuse),
                trailingText = when {
                    !state.system.engineering.safeModeFuseEnabled -> stringResource(R.string.state_off_closed)
                    state.trippedCount > 0 -> stringResource(R.string.status_tripped, state.trippedCount)
                    else -> stringResource(R.string.fuse_normal)
                },
                onClick = { onOpenSubPageAt(HyperGoSubPage.DIAGNOSTICS_LOGS, state.trippedRow(resources)) }
            )
            HyperGoDivider()
            HyperGoActionItem(
                title = stringResource(R.string.root_diagnostic_terminal),
                onClick = {
                    onOpenSubPageAt(
                        HyperGoSubPage.DIAGNOSTICS_LOGS,
                        HighlightedRow(resources.getString(R.string.current_view))
                    )
                }
            )
        }
    }
}

// ---- Material 3: the digits stand on shapes in the colours of the wallpaper. ----

private val SHAPE_TURN = CubicBezierEasing(0.2f, 1.3f, 0.4f, 1f)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MaterialVersionDigits(version: VersionLight, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val digits = VersionHistory.releases[version.selected].digits.map { it.toInt() }
    val turn by animateFloatAsState(
        targetValue = (version.selected - VersionHistory.releases.lastIndex) * 90f,
        animationSpec = tween(700, easing = SHAPE_TURN),
        label = "turn"
    )
    val shapes = listOf(
        MaterialShapes.Clover4Leaf,
        MaterialShapes.Circle,
        MaterialShapes.SoftBurst,
        MaterialShapes.Cookie12Sided
    ).map { it.toShape() }
    // A picture of the version, which the text below names: always in this order and size.
    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Ltr,
        LocalDensity provides Density(LocalDensity.current.density, 1f)
    ) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .turnsVersions(version)
                .clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.Bottom
        ) {
            digits.forEachIndexed { index, digit ->
                val (container, content) = when (index) {
                    0 -> colors.primaryContainer to colors.onPrimaryContainer
                    1 -> colors.primary to colors.onPrimary
                    else -> colors.tertiaryContainer to colors.onTertiaryContainer
                }
                // The middle number tells the versions apart, so its shape changes with it.
                val shape = if (index == 1) shapes[digit % shapes.size] else shapes[0]
                Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .graphicsLayer { rotationZ = turn }
                            .clip(shape)
                            .background(container)
                    )
                    M3Text(
                        text = digit.toString(),
                        fontSize = 68.sp,
                        fontWeight = FontWeight.Bold,
                        color = content
                    )
                }
                if (index < digits.lastIndex) {
                    Box(
                        Modifier
                            .padding(bottom = 16.dp)
                            .size(9.dp)
                            .background(colors.onSurface, CircleShape)
                    )
                }
            }
        }
    }
}
