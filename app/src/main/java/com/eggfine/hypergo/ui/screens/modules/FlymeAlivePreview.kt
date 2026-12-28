package com.eggfine.hypergo.ui.screens.modules

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.AndroidEmbeddedExternalSurface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.ui.designsystem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/** How long one screen stays before the next one comes, as in the preview of Flyme. */
private const val STAY_NANOS = 4_600_000_000f

/**
 * The full screen preview of Flyme. It goes from the always-on display to the lock screen and home by itself, and on
 * with every touch. Photos and words also bring their looks, laid over the picture they change.
 */
@Composable
internal fun AlivePreview(
    open: AliveWallpaper?, settings: AliveSettings, version: Int, active: String?, dismiss: () -> Unit,
    use: (AliveWallpaper) -> Unit, pickPhoto: (Boolean) -> Unit, changed: () -> Unit
) {
    var last by remember { mutableStateOf(open) }
    SideEffect { if (open != null) last = open }
    val wallpaper = open ?: last ?: return
    val shown = remember { Animatable(0f) }
    FlymeWindow(open != null, dismiss, onDark = true,
        enter = { shown.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) },
        leave = { shown.animateTo(0f, tween(220, easing = FastOutSlowInEasing)) }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = shown.value
            scaleX = .94f + .06f * shown.value
            scaleY = scaleX
        }.background(Color.Black)) { Preview(wallpaper, settings, version, active == wallpaper.id, dismiss, use, pickPhoto, changed) }
    }
}

@Composable
private fun BoxScope.Preview(
    wallpaper: AliveWallpaper, settings: AliveSettings, version: Int, used: Boolean, dismiss: () -> Unit,
    use: (AliveWallpaper) -> Unit, pickPhoto: (Boolean) -> Unit, changed: () -> Unit
) {
    val context = LocalContext.current
    val dark = LocalIsDarkTheme.current
    var scene by rememberSaveable { mutableStateOf(AliveScene.AOD) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val photo = wallpaper.series == AliveSeries.PHOTO
    val editable = photo || wallpaper.series == AliveSeries.WORD
    val stage = remember { AliveStage(context, endless = true) }
    // A photo that was dragged is already in place.
    var seen by remember { mutableIntStateOf(version) }
    Stage(stage, wallpaper, scene, dark)
    LaunchedEffect(stage, version) {
        if (seen != version) stage.refresh()
        seen = version
    }

    val progress = remember { mutableFloatStateOf(0f) }
    // How far the last screen had come. Its name fades from there.
    val left = remember { mutableFloatStateOf(1f) }
    fun go(to: AliveScene) {
        if (to == scene) return
        left.floatValue = if (editing) 1f else progress.floatValue
        // At once, or the next name would show up as if its time were already over.
        progress.floatValue = 0f
        scene = to
    }
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    LaunchedEffect(scene, editing, resumed) {
        progress.floatValue = 0f
        if (editing || !resumed) return@LaunchedEffect
        // Counts frames instead of animating, so it does not race when the user turned animations off.
        val start = withFrameNanos { it }
        while (progress.floatValue < 1f) progress.floatValue = (withFrameNanos { it } - start) / STAY_NANOS
        go(scene.step(1))
    }

    val light by produceState(false, wallpaper, dark, version) {
        value = AliveSnapshots.take(context, wallpaper, AliveScene.UNLOCKED, dark, 60, 130)?.isLight() == true
    }
    val drag = if (!photo || !editing || scene == AliveScene.AOD) null else rememberPhotoDrag(stage, settings, version, scene == AliveScene.UNLOCKED) {
        seen = settings.version
        changed()
    }
    val name = stringResource(wallpaper.name)
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { go(scene.step(1)) } }
        // While the finger moves the photo, it cannot turn to another screen.
        .then(if (drag?.movable == true) drag.modifier else Modifier.pointerInput(forward) { detectSwipes { go(scene.step(it * forward)) } })
        .semantics { contentDescription = name })

    LockClock(alphaOf(scene == AliveScene.KEYGUARD))
    AodClock(alphaOf(scene == AliveScene.AOD), wallpaper, if (photo) remember(version) { PhotoSetup.of(context).aod } else null)
    HomeIcons(alphaOf(scene == AliveScene.UNLOCKED && !editing), light)

    BackArrow(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = 4.dp), dismiss)
    // A navigation bar with buttons is taller than the handle that the distances are made for.
    val bar = with(LocalDensity.current) { WindowInsets.navigationBars.getBottom(this).toDp() }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 36.dp + (bar - 24.dp).coerceAtLeast(0.dp)),
        horizontalAlignment = Alignment.CenterHorizontally) {
        if (editing) {
            if (drag?.movable == true) Text(stringResource(R.string.alive_photo_drag), Modifier.padding(horizontal = 24.dp).padding(bottom = 10.dp),
                style = OVERLAY, color = Color.White.copy(.8f), fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
            if (photo) AlivePhotoLooks(settings, version, scene, dark, pickPhoto, changed) else AliveWordLooks(settings, version, scene, changed)
            Spacer(Modifier.height(4.dp))
        }
        SceneButtons(scene, { if (editing) 1f else progress.floatValue }, { left.floatValue }, ::go)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
            val width = if (editable) Modifier.weight(1f).widthIn(max = 180.dp) else Modifier.widthIn(max = 292.dp).fillMaxWidth()
            if (editable) GlassButton(stringResource(R.string.alive_effects), width, on = editing) { editing = !editing }
            GlassButton(stringResource(if (used) R.string.alive_in_use else R.string.alive_apply), width, enabled = !used) { use(wallpaper) }
        }
    }
}

/** The screens go round, forwards and back. */
private fun AliveScene.step(by: Int) = AliveScene.entries[(ordinal + by).mod(AliveScene.entries.size)]

/** Calls [turn] with 1 for a swipe to the left and -1 for one to the right. */
private suspend fun PointerInputScope.detectSwipes(turn: (Int) -> Unit) {
    var way = Offset.Zero
    detectDragGestures(
        onDragStart = { way = Offset.Zero },
        onDragEnd = { if (abs(way.x) > 32.dp.toPx() && abs(way.x) > abs(way.y)) turn(if (way.x < 0f) 1 else -1) }
    ) { change, by ->
        change.consume()
        way += by
    }
}

@Composable
private fun alphaOf(shown: Boolean): Float = animateFloatAsState(if (shown) 1f else 0f, tween(220), label = "overlay").value

@Composable
private fun Stage(stage: AliveStage, wallpaper: AliveWallpaper, scene: AliveScene, dark: Boolean) {
    val context = LocalContext.current
    DisposableEffect(stage) { onDispose { stage.release() } }
    LifecycleResumeEffect(stage) {
        stage.visible(true)
        onPauseOrDispose { stage.visible(false) }
    }
    val leaning = wallpaper.series == AliveSeries.BUBBLE || wallpaper.series == AliveSeries.WORD
    LifecycleResumeEffect(stage, leaning) {
        val tilt = AliveTilt(context, stage)
        if (leaning) tilt.start()
        onPauseOrDispose { tilt.stop() }
    }
    LaunchedEffect(stage, wallpaper) { stage.select(wallpaper) }
    LaunchedEffect(stage, scene) { stage.show(scene) }
    LaunchedEffect(stage, dark) { stage.dark(dark) }
    AndroidEmbeddedExternalSurface(Modifier.fillMaxSize(), isOpaque = true) {
        onSurface { surface, width, height ->
            stage.attach(surface, width, height)
            surface.onChanged { w, h -> stage.resize(w, h) }
            surface.onDestroyed { stage.detach() }
        }
    }
}

/**
 * The names of the three screens. White runs through the one that is shown until its time is over. On a change one
 * name fades while the other lights up. [progress] belongs to the shown name, [left] to the one before.
 */
@Composable
private fun SceneButtons(scene: AliveScene, progress: () -> Float, left: () -> Float, select: (AliveScene) -> Unit) {
    val now by rememberUpdatedState(scene)
    val mirrored = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(Modifier.height(45.dp).selectableGroup()) {
        listOf(R.string.alive_scene_aod, R.string.alive_scene_lock, R.string.alive_scene_home).forEachIndexed { i, label ->
            val on = i == scene.ordinal
            Box(Modifier.width(NAME_WIDTH).fillMaxHeight().selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab) { select(AliveScene.entries[i]) },
                contentAlignment = Alignment.Center) {
                val light = animateFloatAsState(if (on) 1f else 0f, tween(500, easing = CrossFade), label = "name")
                val brush = remember(mirrored) { NameLight(mirrored, light) { if (now.ordinal == i) progress() else left() } }
                Text(stringResource(label), maxLines = 1,
                    style = OVERLAY.merge(TextStyle(brush = brush, alpha = 1f, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)))
            }
        }
    }
}

/** Half white at rest. The [light] whitens as much of the name as [progress] says, with a soft edge. */
private class NameLight(private val mirrored: Boolean, private val light: State<Float>, private val progress: () -> Float) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val x = size.width * progress()
        val edge = x + size.width * .5f
        val colors = listOf(Color.White.copy(.5f + .5f * light.value), Color.White.copy(.5f))
        return if (mirrored) LinearGradientShader(Offset(size.width - x, 0f), Offset(size.width - edge, 0f), colors)
        else LinearGradientShader(Offset(x, 0f), Offset(edge, 0f), colors)
    }
}

/** Even, so that the change can be seen all the way. */
private val CrossFade = CubicBezierEasing(.33f, 0f, .67f, 1f)
private val NAME_WIDTH = 82.dp

/** The floating button of the preview: dark glass, or light while its panel is open. */
@Composable
private fun GlassButton(text: String, modifier: Modifier, on: Boolean = false, enabled: Boolean = true, click: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hold by rememberFlymeHold(source)
    Box(modifier.heightIn(min = 46.dp).graphicsLayer { scaleX = 1f - .05f * hold; scaleY = scaleX }
        .clip(RoundedCornerShape(if (on) 10.dp else 14.dp)).background(if (on) Color(0xdff1f1f1) else Color(0x52464646))
        .clickable(source, null, enabled, role = Role.Button, onClick = click).padding(horizontal = 12.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Text(text, style = if (on) TextStyle.Default else OVERLAY, color = (if (on) Color.Black else Color.White).copy(if (enabled) .9f else .5f),
            fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun BackArrow(modifier: Modifier, click: () -> Unit) {
    val label = stringResource(R.string.back)
    Box(modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = click).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp)) {
            val s = size.width / 24
            val line = 2.2.dp.toPx()
            val tip = Offset(8 * s, 12 * s)
            for (y in listOf(4.5f, 19.5f)) drawLine(Color.White.copy(.9f), tip, Offset(15.5f * s, y * s), line, StrokeCap.Round)
        }
    }
}

@Composable
private fun rememberNow(): LocalDateTime {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1000L * (60 - value.second))
        }
    }
    return now
}

@Composable
private fun rememberDate(now: LocalDateTime): String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(now.toLocalDate(), locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMdEEE"), locale).format(now) }
}

@Composable
private fun BoxScope.LockClock(alpha: Float) {
    val now = rememberNow()
    Column(Modifier.align(Alignment.TopCenter).padding(top = 96.dp).alpha(alpha).clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(DateTimeFormatter.ofPattern("HH:mm").format(now), style = OVERLAY, color = Color.White, fontFamily = NARROW, fontWeight = FontWeight.Medium, fontSize = 80.sp, lineHeight = 84.sp)
        Text(rememberDate(now), style = OVERLAY, color = Color.White, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
    }
}

/** Hours over minutes inside the ball, the date below it. The photo effects lie elsewhere and move both. */
@Composable
private fun BoxScope.AodClock(alpha: Float, wallpaper: AliveWallpaper, photo: Int?) {
    val now = rememberNow()
    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    // Where the clock has its middle, and how far down the date is from there.
    val (middle, date) = when {
        photo != null && photo in PhotoSetup.AOD_CLIPS -> 400.dp to 74.dp
        // Below the words.
        wallpaper.series == AliveSeries.WORD -> 440.dp to 62.dp
        photo == PhotoSetup.AOD_DIM || photo == PhotoSetup.AOD_BLACK -> 239.dp to 74.dp
        photo != null || wallpaper.series == AliveSeries.COSMIC || wallpaper.series == AliveSeries.PHOENIX -> screen * .168f to 100.dp
        else -> 239.dp to 74.dp
    }
    val ink = Color.White.copy(.9f)
    Box(Modifier.align(Alignment.TopCenter).padding(top = middle - 50.dp).alpha(alpha).clearAndSetSemantics {}, contentAlignment = Alignment.TopCenter) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            for (part in listOf("HH", "mm")) Text(DateTimeFormatter.ofPattern(part).format(now), color = ink, fontFamily = NARROW,
                fontWeight = FontWeight.Medium, fontSize = 50.sp, lineHeight = 50.sp)
        }
        Text(rememberDate(now), Modifier.padding(top = 50.dp + date), color = ink, fontSize = 14.sp, lineHeight = 19.sp)
    }
}

private class HomeIcon(val name: String, val picture: ImageBitmap)

/** Three rows of apps from this phone, where the home screen of Flyme has them. */
@Composable
private fun BoxScope.HomeIcons(alpha: Float, light: Boolean) {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { 54.dp.roundToPx() }
    val icons by produceState(emptyList<HomeIcon>()) { value = withContext(Dispatchers.IO) { runCatching { homeIcons(context, pixels) }.getOrDefault(emptyList()) } }
    val ink = if (light) Color.Black.copy(.8f) else Color.White
    Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 250.dp).padding(horizontal = 14.dp).alpha(alpha).clearAndSetSemantics {},
        verticalArrangement = Arrangement.spacedBy(26.dp)) {
        icons.chunked(4).filter { it.size == 4 }.forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { icon ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(icon.picture, null, Modifier.size(54.dp))
                        Text(icon.name, Modifier.padding(top = 6.dp).padding(horizontal = 4.dp), style = if (light) TextStyle.Default else OVERLAY, color = ink,
                            fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

private fun homeIcons(context: Context, pixels: Int): List<HomeIcon> {
    val packages = context.packageManager
    return packages.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .filter { it.activityInfo.packageName != context.packageName }.distinctBy { it.activityInfo.packageName }
        .sortedBy { it.activityInfo.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM == 0 }.take(12)
        .map { HomeIcon(it.loadLabel(packages).toString(), it.loadIcon(packages).toBitmap(pixels, pixels).asImageBitmap()) }
}

private class PhotoDrag(val movable: Boolean, val modifier: Modifier)

/** Moves the photo with the finger and stores its place when the finger lifts. */
@Composable
private fun rememberPhotoDrag(stage: AliveStage, settings: AliveSettings, version: Int, home: Boolean, stored: () -> Unit): PhotoDrag {
    val context = LocalContext.current
    val window = LocalWindowInfo.current.containerSize
    val own = remember(version, home) { home && AlivePhotos.has(context, true) }
    val aspect = remember(version, own) { AlivePhotos.aspect(context, own) }
    val done by rememberUpdatedState(stored)
    // How much of the photo lies outside the screen, sideways or up and down.
    val spare = remember(aspect, window) { spare(aspect, window) }
    val movable = abs(spare.x) + abs(spare.y) >= 8f
    if (!movable) return PhotoDrag(false, Modifier)
    val key = if (own) PhotoSetup.HOME_SHIFT else PhotoSetup.SHIFT
    return PhotoDrag(true, Modifier.pointerInput(stage, key, spare) {
        var place = 0f
        detectDragGestures(
            onDragStart = { place = settings.int(key, 50) / 100f },
            onDragEnd = {
                settings.change { putInt(key, (place * 100).roundToInt()) }
                done()
            }
        ) { change, by ->
            change.consume()
            place = (place - if (spare.x > 0f) by.x / spare.x else by.y / spare.y).coerceIn(0f, 1f)
            val other = settings.int(if (own) PhotoSetup.SHIFT else PhotoSetup.HOME_SHIFT, 50) / 100f
            if (own) stage.place(other, place) else stage.place(place, other)
        }
    })
}

private fun spare(aspect: Float?, window: IntSize): Offset {
    if (aspect == null || window.height <= 0) return Offset.Zero
    val here = window.width.toFloat() / window.height
    return if (aspect > here) Offset(window.height * aspect - window.width, 0f) else Offset(0f, window.width / aspect - window.height)
}

/** Whether black text reads better on it. */
private fun Bitmap.isLight(): Boolean {
    val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
    return pixels.sumOf { p -> (.299 * (p shr 16 and 255) + .587 * (p shr 8 and 255) + .114 * (p and 255)) } / pixels.size > 165
}

/** White text also has to be read on the light wallpapers. */
private val OVERLAY = TextStyle(shadow = Shadow(Color.Black.copy(.22f), Offset.Zero, 10f))
private val NARROW = FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Medium))
