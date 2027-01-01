package com.eggfine.hypergo.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.data.ModuleScopes
import com.eggfine.hypergo.data.OsVersion
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.HyperGoUiState
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.REQUIRED_API
import com.eggfine.hypergo.ui.designsystem.LocalAppearance
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.LocalIsOnLight
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.festive.Festivity
import com.eggfine.hypergo.ui.festive.LocalFestivity
import com.eggfine.hypergo.ui.festive.LocalSnowField
import com.eggfine.hypergo.ui.festive.festivalTouch
import com.eggfine.hypergo.ui.isFrameworkOutdated
import com.eggfine.hypergo.ui.light.Light
import com.eggfine.hypergo.ui.light.LightLook
import com.eggfine.hypergo.ui.light.LightPlace
import com.eggfine.hypergo.ui.light.LightScene
import com.eggfine.hypergo.ui.light.LocalLightCovered
import com.eggfine.hypergo.ui.light.canMove
import com.eggfine.hypergo.ui.light.customInk
import com.eggfine.hypergo.ui.light.everyFrame
import com.eggfine.hypergo.ui.light.statusInk
import com.eggfine.hypergo.ui.isSystemNewer
import com.eggfine.hypergo.ui.setupStepsDone
import com.eggfine.hypergo.ui.status
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** What the button next to a status does, if the status has one. */
internal class StatusActions(
    val onShowReason: () -> Unit,
    val onResume: () -> Unit,
    val onCheckAgain: () -> Unit,
    val onAddScopes: () -> Unit,
    val onRebootPhone: () -> Unit
)

private class StatusText(
    val title: String,
    val details: String,
    /** Good wishes, on a holiday. */
    val wish: String? = null,
    val action: String? = null,
    val onAction: () -> Unit = {}
)

@Composable
private fun statusText(state: HyperGoUiState, actions: StatusActions): StatusText = when (state.status) {
    ModuleStatus.CONNECTING -> StatusText(
        title = stringResource(R.string.app_name),
        details = stringResource(R.string.connecting_to_framework)
    )

    ModuleStatus.ACTIVE -> {
        val framework = state.framework
        val (selected, all) = remember(framework.scopes) { ModuleScopes.ratio(framework.scopes) }
        StatusText(
            title = stringResource(R.string.status_active),
            details = stringResource(
                R.string.status_active_details,
                framework.frameworkName.ifBlank { "LSPosed" },
                framework.apiVersion,
                stringResource(R.string.scopes_ratio, selected, all)
            ),
            wish = LocalFestivity.current?.festival?.greetingRes?.takeIf { it != 0 }?.let {
                stringResource(if (state.yearEnd) R.string.festive_year_end else it)
            },
            action = if (selected < all) stringResource(R.string.status_add_scopes) else null,
            onAction = actions.onAddScopes
        )
    }

    ModuleStatus.TRIPPED -> notWorkingText(state, actions)

    ModuleStatus.WAITING -> if (state.setupStepsDone != null) {
        // The step that is left is explained below.
        StatusText(
            title = stringResource(R.string.status_waiting),
            details = stringResource(R.string.status_waiting_details)
        )
    } else {
        StatusText(
            title = stringResource(R.string.status_waiting),
            details = stringResource(R.string.status_waiting_system_details),
            action = stringResource(R.string.reboot_phone_with_confirm),
            onAction = actions.onRebootPhone
        )
    }

    ModuleStatus.OUTDATED -> StatusText(
        title = stringResource(if (state.isSystemNewer) R.string.status_other_version else R.string.status_old_version),
        details = stringResource(
            if (state.isSystemNewer) R.string.status_other_version_details else R.string.status_old_version_details
        ),
        action = stringResource(R.string.reboot_phone_with_confirm),
        onAction = actions.onRebootPhone
    )

    ModuleStatus.SILENT -> StatusText(
        title = stringResource(R.string.status_silent),
        details = stringResource(R.string.status_silent_details),
        action = stringResource(R.string.reboot_phone_with_confirm),
        onAction = actions.onRebootPhone
    )

    ModuleStatus.STOPPED -> StatusText(
        title = stringResource(R.string.status_stopped),
        details = stringResource(R.string.status_stopped_details),
        action = stringResource(R.string.status_show_reason),
        onAction = actions.onShowReason
    )

    ModuleStatus.PAUSED -> StatusText(
        title = stringResource(R.string.status_paused),
        details = stringResource(R.string.status_paused_details),
        action = stringResource(R.string.status_resume),
        onAction = actions.onResume
    )

    ModuleStatus.INACTIVE -> StatusText(
        title = stringResource(R.string.status_inactive),
        details = if (state.isFrameworkOutdated) {
            stringResource(R.string.status_outdated_details, state.framework.apiVersion, REQUIRED_API)
        } else {
            stringResource(R.string.status_inactive_details)
        },
        action = stringResource(R.string.check_again),
        onAction = actions.onCheckAgain
    )
}

@Composable
private fun notWorkingText(state: HyperGoUiState, actions: StatusActions) = StatusText(
    title = notWorkingTitle(state),
    details = stringResource(
        if (state.notWorkingCount == state.trippedCount) R.string.status_tripped_details else R.string.status_not_working_details
    ),
    action = stringResource(R.string.status_show_reason),
    onAction = actions.onShowReason
)

/** The same words on the home page, in the settings and in the run record. */
@Composable
internal fun notWorkingTitle(state: HyperGoUiState): String = stringResource(
    if (state.notWorkingCount == state.trippedCount) R.string.status_tripped else R.string.status_not_working,
    state.notWorkingCount
)

/**
 * The module status at the top of the home page. Its graphic is recognisable without the words:
 * running, warning, paused or crossed out.
 */
@Composable
internal fun StatusHero(state: HyperGoUiState, actions: StatusActions) {
    val text = statusText(state, actions)
    val os = remember { OsVersion.read() }
    val warning = if (os.isHyperOs4) null else stringResource(R.string.unsupported_system_version_summary, os.name)
    val season = LocalFestivity.current?.takeIf { state.status == ModuleStatus.ACTIVE }
    Box(Modifier.fillMaxWidth().festivalTouch(season)) {
        StatusContent(state, text, warning)
    }
}

@Composable
private fun StatusContent(state: HyperGoUiState, text: StatusText, warning: String?) {
    when {
        LocalUiStyle.current == UiStyle.NATIVE -> MaterialStatus(state.status, text, warning)
        // The graphic is part of the light behind the page.
        LocalIsOnLight.current -> Column(Modifier.padding(horizontal = 24.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 172.dp)
                    .padding(bottom = 16.dp)
            ) {
                MiuixStatusText(state.status, text, titleSize = 44.sp, detailSize = 15.sp, cornerRadius = 20)
            }
            if (warning != null) SystemWarning(warning, 15.sp, Modifier.padding(bottom = 16.dp))
        }

        // The words lie on the card and not in it: a button that a new status brings into a card
        // stays invisible until the card is drawn again, and still light never draws it again.
        else -> Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            val isDark = LocalIsDarkTheme.current
            val effect = LocalAppearance.current.effect
            val custom = LocalAppearance.current.custom
            val festivity = LocalFestivity.current
            val look = remember(effect, custom, state.status, isDark, festivity?.festival, festivity?.isRaised) {
                LightLook.of(
                    effect, LightPlace.CARD, LightScene.STATUS, state.status, isDark, custom,
                    festivity, festivity?.isRaised == true
                )
            }
            val field = LocalSnowField.current
            val tree = remember(look) { look.tree()?.takeIf { look.holiday?.isTree == true } }
            Card(
                Modifier
                    .matchParentSize()
                    .onGloballyPositioned { if (tree != null) field?.placeTree(tree, it) }
            ) { Light(look, Modifier.fillMaxSize(), festivity = festivity) }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 174.dp)
                        .padding(vertical = 20.dp)
                ) {
                    MiuixStatusText(state.status, text, titleSize = 30.sp, detailSize = 14.sp, cornerRadius = 16)
                }
                if (warning != null) SystemWarning(warning, 14.sp, Modifier.padding(bottom = 20.dp))
            }
        }
    }
}

/** Below the graphic, as it is too long to stand next to it. */
@Composable
private fun SystemWarning(text: String, size: TextUnit, modifier: Modifier) = Text(
    text = text,
    fontSize = size,
    lineHeight = size * 1.4f,
    fontWeight = FontWeight.Medium,
    color = MiuixTheme.colorScheme.onSurface,
    modifier = modifier.fillMaxWidth()
)

/** A part of the line stays free for the graphic at its end. */
private const val TEXT_WIDTH = 0.8f

@Composable
private fun ColumnScope.MiuixStatusText(
    status: ModuleStatus,
    text: StatusText,
    titleSize: TextUnit,
    detailSize: TextUnit,
    cornerRadius: Int
) {
    val colors = MiuixTheme.colorScheme
    val festive = status == ModuleStatus.ACTIVE && LocalFestivity.current != null
    val textWidth = if (festive) .58f else TEXT_WIDTH
    StatusTitle(
        text.title, LightTitleStyle(status).copy(fontSize = titleSize, lineHeight = titleSize * 1.27f),
        Modifier.fillMaxWidth(textWidth)
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = text.details,
        fontSize = detailSize,
        lineHeight = detailSize * 1.4f,
        color = colors.onSurface.copy(alpha = if (LocalIsDarkTheme.current) 0.8f else 0.7f),
        modifier = Modifier.fillMaxWidth(textWidth)
    )
    if (text.wish != null) {
        val tint = LocalFestivity.current?.art?.sky?.first
        val dark = LocalIsDarkTheme.current
        val ink = remember(tint, dark) {
            if (tint == null) {
                if (dark) Color(0xFFFFD98A) else Color(0xFF895807)
            } else {
                val source = Color(tint)
                (0..20).map { lerp(source, if (dark) Color.White else Color.Black, it / 20f) }
                    .first { if (dark) it.luminance() > .64f else it.luminance() < .11f }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = text.wish,
            fontSize = detailSize,
            modifier = Modifier.fillMaxWidth(0.54f),
            fontWeight = FontWeight.SemiBold,
            color = ink
        )
    }
    if (text.action != null) {
        Spacer(Modifier.height(16.dp))
        TextButton(
            modifier = if (festive) Modifier.fillMaxWidth(.55f) else Modifier,
            text = text.action,
            onClick = text.onAction,
            cornerRadius = cornerRadius.dp,
            minHeight = 40.dp,
            insideMargin = PaddingValues(horizontal = if (festive) 10.dp else 20.dp),
            colors = if (status == ModuleStatus.INACTIVE) {
                ButtonDefaults.textButtonColors(color = colors.surfaceContainer, textColor = colors.onSurface)
            } else {
                ButtonDefaults.textButtonColorsPrimary()
            }
        )
    }
}

/** Large text on light: in the colours of the light where that flows, plain on refracted light. */
@Composable
internal fun LightTitleStyle(status: ModuleStatus): TextStyle {
    val colors = MiuixTheme.colorScheme
    val isDark = LocalIsDarkTheme.current
    val appearance = LocalAppearance.current
    val custom = appearance.custom?.takeIf { status == ModuleStatus.ACTIVE || status == ModuleStatus.CONNECTING }
    return when {
        custom != null -> titleStyleOn(custom, isDark, plain = colors.onSurface)
        appearance.effect == LightEffect.FLOW -> TextStyle(
            brush = Brush.horizontalGradient(statusInk(status, isDark)),
            fontWeight = FontWeight.Bold
        )
        else -> TextStyle(color = colors.onSurface, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun titleStyleOn(light: CustomLight, isDark: Boolean, plain: Color): TextStyle = when (light.base) {
    LightEffect.REFRACTION -> TextStyle(color = plain, fontWeight = FontWeight.SemiBold)
    LightEffect.FLOW -> TextStyle(
        brush = Brush.horizontalGradient(remember(light, isDark) { customInk(light, isDark) }),
        fontWeight = FontWeight.Bold
    )
}

/** Becomes smaller where the words are longer than in Chinese. */
@Composable
private fun StatusTitle(text: String, style: TextStyle, modifier: Modifier = Modifier.fillMaxWidth(TEXT_WIDTH)) {
    BasicText(
        text = text,
        style = style,
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize * 0.5f, maxFontSize = style.fontSize, stepSize = 1.sp),
        modifier = modifier.semantics { heading() }
    )
}

// ---- Material 3: a shape in the colours of the wallpaper takes the place of the light. ----

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MaterialStatus(status: ModuleStatus, text: StatusText, warning: String?) {
    val colors = MaterialTheme.colorScheme
    val container: Color
    val onContainer: Color
    val accent: Color
    val onAccent: Color
    when (status) {
        ModuleStatus.CONNECTING, ModuleStatus.ACTIVE -> {
            container = colors.primaryContainer; onContainer = colors.onPrimaryContainer
            accent = colors.primary; onAccent = colors.onPrimary
        }

        ModuleStatus.TRIPPED, ModuleStatus.WAITING, ModuleStatus.OUTDATED, ModuleStatus.SILENT, ModuleStatus.STOPPED -> {
            container = colors.errorContainer; onContainer = colors.onErrorContainer
            accent = colors.error; onAccent = colors.onError
        }

        ModuleStatus.PAUSED -> {
            container = colors.surfaceContainerHighest; onContainer = colors.onSurface
            accent = colors.outline; onAccent = colors.surface
        }

        ModuleStatus.INACTIVE -> {
            container = colors.error; onContainer = colors.onError
            accent = colors.errorContainer; onAccent = colors.onErrorContainer
        }
    }
    val shape = when (status) {
        ModuleStatus.CONNECTING, ModuleStatus.ACTIVE -> MaterialShapes.Cookie12Sided
        ModuleStatus.TRIPPED, ModuleStatus.WAITING, ModuleStatus.OUTDATED, ModuleStatus.SILENT, ModuleStatus.STOPPED -> MaterialShapes.SoftBurst
        ModuleStatus.PAUSED -> MaterialShapes.Circle
        ModuleStatus.INACTIVE -> MaterialShapes.Clover4Leaf
    }.toShape()

    Surface(
        shape = RoundedCornerShape(32.dp),
        color = container,
        contentColor = onContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Box(contentAlignment = Alignment.CenterStart) {
            val season = LocalFestivity.current?.takeIf { status == ModuleStatus.ACTIVE }
            MaterialWeather(season)
            StatusShape(
                status = status,
                shape = shape,
                color = accent,
                markColor = onAccent,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = 26.dp)
                    .size(172.dp)
            )
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 188.dp)
                    .padding(start = 24.dp, end = 150.dp, top = 20.dp, bottom = 20.dp)
            ) {
                val size = if (status == ModuleStatus.ACTIVE) 40.sp else 34.sp
                StatusTitle(
                    text = text.title,
                    style = TextStyle(
                        color = onContainer,
                        fontSize = size,
                        lineHeight = size * 1.27f,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(4.dp))
                M3Text(text = text.details, style = MaterialTheme.typography.bodyMedium)
                if (text.wish != null) {
                    Spacer(Modifier.height(6.dp))
                    M3Text(text = text.wish, style = MaterialTheme.typography.titleSmall)
                }
                if (warning != null) {
                    Spacer(Modifier.height(6.dp))
                    M3Text(text = warning, style = MaterialTheme.typography.titleSmall)
                }
                if (text.action != null) {
                    Spacer(Modifier.height(14.dp))
                    M3Button(
                        onClick = text.onAction,
                        colors = M3ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent),
                        contentPadding = PaddingValues(horizontal = 18.dp)
                    ) { M3Text(text.action) }
                }
            }
        }
    }
}

@Composable
internal fun BoxScope.MaterialWeather(season: Festivity?) {
    if (season == null || season.festival.isTree) return
    val dark = LocalIsDarkTheme.current
    val moving = canMove(LocalContext.current)
    val clock = slowTurn(moving)
    val plane = if (season.festival.isShower) Modifier.onGloballyPositioned {
        season.target.plane = it
        season.target.mirrored = false
    } else Modifier
    Canvas(plane.matchParentSize().graphicsLayer()) {
        if (moving) drawIntoCanvas {
            val canvas = it.nativeCanvas
            canvas.save()
            canvas.scale(density, density)
            season.weather.draw(canvas, size.width / density, size.height / density, clock.value / 9f, dark, 1f)
            canvas.restore()
        }
    }
}

/** [shape] with the mark of [status] on it. While the module works, the shape turns slowly. */
@Composable
internal fun StatusShape(
    status: ModuleStatus, shape: Shape, color: Color, markColor: Color, modifier: Modifier, about: Boolean = false
) {
    val turn = slowTurn(isRunning = status == ModuleStatus.ACTIVE)
    val festivity = LocalFestivity.current?.takeIf {
        status == ModuleStatus.ACTIVE && it.festival.changesMark && (!about || it.festival.hasCapy)
    }
    val dark = LocalIsDarkTheme.current
    val motion = remember(festivity) { mutableFloatStateOf(0f) }
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val covered = LocalLightCovered.current
    LaunchedEffect(festivity, festivity?.isRaised, covered) {
        if (festivity?.art == null || !festivity.isRaised || covered) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!canMove(context) || festivity.isPreview) {
                motion.floatValue = 1f
                return@repeatOnLifecycle
            }
            everyFrame(24) {
                val dt = it.coerceAtMost(.1f)
                festivity.scenery.advance(dt, null, winter = false)
                motion.floatValue += dt
            }
        }
    }
    val surface = if (about || festivity?.art == null) modifier else modifier.onGloballyPositioned {
        festivity.target.plane = it
        festivity.target.mirrored = false
    }
    Box(surface) {
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { rotationZ = turn.value }
                .clip(shape)
                .background(color)
        )
        Canvas(Modifier.matchParentSize()) {
            if (festivity?.art != null) {
                drawIntoCanvas {
                    val canvas = it.nativeCanvas
                    canvas.save()
                    if (!about) {
                        festivity.target.x = size.width * .5f / density
                        festivity.target.y = size.height * .5f / density
                        festivity.target.radius = size.width * .44f / density
                    }
                    canvas.translate(size.width * .5f, size.height * .5f)
                    canvas.scale(size.width * .94f, size.width * .94f)
                    festivity.art.draw(
                        canvas, motion.floatValue.coerceAtMost(1f), false, dark, markColor.toArgb(),
                        festivity.scenery.time, festivity.scenery.pulse, festivity.number, festivity.opened, color.toArgb()
                    )
                    canvas.restore()
                }
                return@Canvas
            }
            val lines = when (status) {
                ModuleStatus.CONNECTING, ModuleStatus.ACTIVE -> if (festivity != null) TREE_MARK else RUNNING_MARK
                ModuleStatus.TRIPPED, ModuleStatus.WAITING, ModuleStatus.OUTDATED, ModuleStatus.SILENT, ModuleStatus.STOPPED -> WARNING_MARK
                ModuleStatus.PAUSED -> PAUSED_MARK
                ModuleStatus.INACTIVE -> CROSS_MARK
            }
            for (line in lines) {
                for (i in 0 until line.size - 2 step 2) {
                    drawLine(
                        color = markColor,
                        start = Offset(line[i] * size.width, line[i + 1] * size.height),
                        end = Offset(line[i + 2] * size.width, line[i + 3] * size.height),
                        strokeWidth = size.width * 0.062f,
                        cap = StrokeCap.Round
                    )
                }
            }
            if (festivity != null) drawIntoCanvas {
                festivity.paint.star(it.nativeCanvas, size.width * 0.5f, size.height * 0.215f, size.width * 0.055f)
            }
        }
    }
}

// Points of each line, as parts of the shape's size.
private val RUNNING_MARK = listOf(
    floatArrayOf(0.433f, 0.396f, 0.521f, 0.485f, 0.433f, 0.573f),
    floatArrayOf(0.552f, 0.396f, 0.641f, 0.485f, 0.552f, 0.573f)
)
private val TREE_MARK = listOf(
    floatArrayOf(0.325f, 0.755f, 0.5f, 0.58f, 0.675f, 0.755f),
    floatArrayOf(0.36f, 0.58f, 0.5f, 0.44f, 0.64f, 0.58f),
    floatArrayOf(0.40f, 0.40f, 0.5f, 0.30f, 0.60f, 0.40f)
)
private val WARNING_MARK = listOf(
    floatArrayOf(0.498f, 0.374f, 0.498f, 0.522f),
    floatArrayOf(0.498f, 0.615f, 0.498f, 0.616f)
)
private val PAUSED_MARK = listOf(
    floatArrayOf(0.436f, 0.405f, 0.436f, 0.591f),
    floatArrayOf(0.560f, 0.405f, 0.560f, 0.591f)
)
private val CROSS_MARK = listOf(
    floatArrayOf(0.411f, 0.411f, 0.584f, 0.584f),
    floatArrayOf(0.584f, 0.411f, 0.411f, 0.584f)
)

/** Degrees of a turn that takes 40 seconds. Rests like the light does, see [Light]. */
@Composable
private fun slowTurn(isRunning: Boolean): State<Float> {
    val angle = remember { mutableFloatStateOf(0f) }
    val isCovered = LocalLightCovered.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(isRunning, isCovered) {
        if (!isRunning || isCovered) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!canMove(context)) return@repeatOnLifecycle
            everyFrame(24) { angle.floatValue = (angle.floatValue + it * 9f) % 360f }
        }
    }
    return angle
}
