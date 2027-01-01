package com.eggfine.hypergo.ui.screens.modules

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.flymex.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.data.Packs
import com.eggfine.hypergo.ui.designsystem.*
import com.eggfine.hypergo.ui.nameSaver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** Keeps what is being made over a turn of the phone. */
internal val AliveDesignSaver = Saver<AliveDesign?, String>({ it?.let(AliveDesignText::write).orEmpty() }, { AliveDesignText.readOne(it) })

/** The last steps, so that they can also be taken back after a turn of the phone. */
private val PastSaver = Saver<SnapshotStateList<AliveDesign>, ArrayList<String>>(
    { past -> past.takeLast(20).mapTo(ArrayList(), AliveDesignText::write) },
    { texts -> mutableStateListOf<AliveDesign>().apply { addAll(texts.mapNotNull(AliveDesignText::readOne)) } }
)

/**
 * Where the user makes a wallpaper of their own: the picture above, what can be changed below. Flyme has no such page,
 * so only its parts are those of Flyme. [stored] tells whether [start] is already among the saved ones.
 */
@Composable
internal fun AliveWorkshop(start: AliveDesign?, stored: Boolean, dismiss: () -> Unit, save: (AliveDesign) -> Unit) {
    var last by remember { mutableStateOf(start) }
    SideEffect { if (start != null) last = start }
    val shown = start ?: last ?: return
    val away = remember { Animatable(1f) }
    // The page itself knows whether there is something to lose.
    var closing by remember(start != null) { mutableStateOf(false) }
    FlymeWindow(start != null, { if (start != null) closing = true }, enter = { away.animateTo(0f, spring(.88f, 340f)) }, leave = { away.animateTo(1f, spring(.93f, 400f, .002f)) },
        toasts = true) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = size.height * away.value }.background(LocalHyperGoColors.current.pageBackground)
            .pointerInput(Unit) {}
            // Not the keyboard, which only ever belongs to a sheet above.
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
            key(shown.id) { Workshop(shown, stored, closing, { closing = it }, dismiss, save) }
        }
    }
}

/** One panel of the workshop. With [places], a finger on the picture moves what lies in it. */
internal class WorkshopTab(val name: Int, val places: Boolean = false, val content: @Composable (Bench, Int, (Int) -> Unit) -> Unit)

private fun tabsOf(series: AliveSeries): List<WorkshopTab> = when (series) {
    AliveSeries.PHOTO -> photoTabs()
    AliveSeries.WORD -> wordTabs()
    else -> numberTabs()
}

@Composable
private fun Workshop(
    start: AliveDesign, stored: Boolean, closing: Boolean, setClosing: (Boolean) -> Unit, dismiss: () -> Unit, save: (AliveDesign) -> Unit
) {
    val context = LocalContext.current
    val dark = LocalIsDarkTheme.current
    val state = rememberSaveable(stateSaver = AliveDesignSaver) { mutableStateOf(start) }
    val scene = rememberSaveable(stateSaver = nameSaver(AliveScene.KEYGUARD)) { mutableStateOf(AliveScene.KEYGUARD) }
    val night = rememberSaveable { mutableStateOf(dark) }
    val past = rememberSaveable(saver = PastSaver) { mutableStateListOf() }
    val bench = remember { Bench(context, state, scene, night, past, start) }
    val tabs = remember { tabsOf(start.series) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var ball by rememberSaveable { mutableIntStateOf(1) }
    val changed = bench.design != start
    val leave = { if (changed) setClosing(true) else { setClosing(false); dismiss() } }
    LaunchedEffect(closing) { if (closing && !changed) leave() }

    val bar = @Composable { FlymePickerBar(start.name, leave, changed || !stored, stringResource(R.string.light_save)) { save(bench.design) } }
    val picture = @Composable { modifier: Modifier -> Picture(bench, tabs[tab].places, ball, { ball = it }, modifier) }
    val panel = @Composable { modifier: Modifier ->
        Column(modifier) {
            FlymeTabs(tabs.map { stringResource(it.name) }, tab) { tab = it }
            key(tab) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 16.dp)) {
                    tabs[tab].content(bench, ball) { ball = it }
                }
            }
        }
    }
    Column {
        bar()
        // The same calls for both shapes of the screen, or what they remember would be lost on a turn.
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth > maxHeight
            val above = (maxHeight * .5f).coerceIn(240.dp, 480.dp)
            picture(if (wide) Modifier.align(Alignment.TopStart).fillMaxWidth(.5f).fillMaxHeight() else Modifier.align(Alignment.TopStart).fillMaxWidth().height(above))
            panel(if (wide) Modifier.align(Alignment.TopEnd).fillMaxWidth(.5f).fillMaxHeight()
                else Modifier.align(Alignment.BottomStart).fillMaxWidth().height((maxHeight - above).coerceAtLeast(0.dp)))
        }
    }
    HyperGoModalDialog(show = closing && changed, title = stringResource(R.string.light_discard_title), summary = stringResource(R.string.alive_make_unsaved),
        onDismissRequest = { setClosing(false) }, actions = {
            HyperGoDialogButton(stringResource(R.string.light_discard), { setClosing(false); dismiss() }, Modifier.weight(1f))
            HyperGoDialogButton(stringResource(R.string.light_save), { setClosing(false); save(bench.design) }, Modifier.weight(1f), isPrimary = true)
        })
}

/** The wallpaper on a small phone, with the tools on both sides and the names of its screens below. */
@Composable
private fun Picture(bench: Bench, placing: Boolean, ball: Int, select: (Int) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = flymeToast()
    val isPhoto = bench.series == AliveSeries.PHOTO
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            // The photo wallpaper takes the photo itself, the others only its colours.
            val done = if (isPhoto) withContext(Dispatchers.IO) { runCatching { AliveFiles.addPhoto(context, uri) }.getOrNull() }?.let { bench.placePhoto(it) }
                else withContext(Dispatchers.IO) { runCatching { AlivePhotos.colors(context, uri) }.getOrNull() }?.let { bench.change(AliveIdeas.paint(bench.design, it)) }
            if (done == null) toast(R.string.alive_photo_failed, false)
        }
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            Tools {
                Tool(stringResource(R.string.undo), bench.canUndo, bench::undo) { undoSign(it) }
                Tool(stringResource(if (bench.night) R.string.alive_make_night else R.string.alive_make_day), true, { bench.night = !bench.night }) {
                    if (bench.night) moonSign(it) else sunSign(it)
                }
            }
            Phone(bench, placing, ball, select, Modifier.fillMaxHeight())
            Tools {
                Tool(stringResource(R.string.alive_make_random), true, { bench.change(AliveIdeas.surprise(bench.design, bench.base, clips = isPhoto && OriginalFiles.hasClips(context))) }) { shuffleSign(it) }
                Tool(stringResource(if (isPhoto) R.string.alive_make_change_photo else R.string.alive_make_photo), true, { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { photoSign(it) }
            }
        }
        val c = LocalHyperGoColors.current
        Row(Modifier.padding(top = 4.dp).selectableGroup()) {
            listOf(R.string.alive_scene_aod, R.string.alive_scene_lock, R.string.alive_scene_home).forEachIndexed { i, name ->
                val on = i == bench.scene.ordinal
                Text(stringResource(name), Modifier.widthIn(min = 72.dp).selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab) { bench.scene = AliveScene.entries[i] }
                    .padding(horizontal = 8.dp, vertical = 9.dp), color = if (on) c.accent else c.secondaryText, fontSize = 15.sp, lineHeight = 20.sp,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Tools(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.width(84.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally, content)

@Composable
private fun Tool(name: String, enabled: Boolean, click: () -> Unit, sign: DrawScope.(Color) -> Unit) {
    val c = LocalHyperGoColors.current
    val ink = if (enabled) c.primaryText else LocalFlymeTones.current.offText
    val source = remember { MutableInteractionSource() }
    val hold by rememberFlymeHold(source)
    Column(Modifier.graphicsLayer { alpha = 1f - .4f * hold }.clickable(source, null, enabled, role = Role.Button, onClick = click),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).background(c.cardSurface, CircleShape), contentAlignment = Alignment.Center) { Canvas(Modifier.size(22.dp)) { sign(ink) } }
        Text(name, Modifier.padding(top = 5.dp), color = if (enabled) c.secondaryText else ink, fontSize = 12.sp, lineHeight = 16.sp,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Everything on it is as large in relation to it as on the real one. */
@Composable
private fun Phone(bench: Bench, placing: Boolean, ball: Int, select: (Int) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val screen = LocalWindowInfo.current.containerSize
    val long = max(screen.width, screen.height).coerceAtLeast(1)
    val short = min(screen.width, screen.height).coerceAtLeast(1)
    val shape = RoundedCornerShape(16.dp)
    val stage = remember { AliveStage(context, endless = true) }
    val wallpaper = remember(bench.design) { bench.design.wallpaper() }
    if (bench.series == AliveSeries.WORD) {
        val packs by Packs.states.collectAsState()
        // The words are taken apart anew once the strokes have arrived.
        LaunchedEffect(packs[AlivePack.STROKES] == null) { stage.refresh() }
    }
    val movable = placing && AliveKnobs.hasScenes(bench.series)
    val chosen by rememberUpdatedState(ball)
    val choose by rememberUpdatedState(select)
    val slides = bench.series == AliveSeries.PHOTO || bench.series == AliveSeries.WORD && bench.scene == AliveScene.AOD
    BoxWithConstraints(modifier.aspectRatio(short.toFloat() / long, matchHeightConstraintsFirst = true).clip(shape).background(Color.Black)
        .then(if (movable) Modifier.pointerInput(bench, true) { detectPlacing(bench, { chosen }) { choose(it) } } else Modifier.pointerInput(bench, false) {
            detectTapGestures { bench.scene = AliveScene.entries[(bench.scene.ordinal + 1) % 3] }
        }).then(if (slides) Modifier.pointerInput(bench) { detectSliding(bench) } else Modifier)) {
        val scale = with(density) { maxHeight.toPx() } / long
        AliveStageSurface(stage, wallpaper, bench.scene, bench.night)
        // Drawn by the wallpaper itself, a moment after the last change.
        val light by produceState(false, bench.design, bench.night) {
            delay(250)
            value = AliveSnapshots.take(context, wallpaper, AliveScene.UNLOCKED, bench.night, 60, 130)?.isLight() == true
        }
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale)) {
            LockClock(alphaOf(bench.scene == AliveScene.KEYGUARD))
            AodClock(alphaOf(bench.scene == AliveScene.AOD), wallpaper, bench.photo?.aod, with(density) { long.toDp() })
            HomeIcons(alphaOf(bench.scene == AliveScene.UNLOCKED), light)
        }
        Spacer(Modifier.matchParentSize().border(1.dp, LocalHyperGoColors.current.divider, shape))
    }
}

/** A finger moves the photo behind the screen, or the text up and down. */
private suspend fun PointerInputScope.detectSliding(bench: Bench) {
    var spare = Offset.Zero
    detectDragGestures(
        onDragStart = { spare = bench.photoFiles?.let { spare(AlivePhotos.aspect(if (bench.scene == AliveScene.UNLOCKED && it.home != null) it.home else it.lock), size) } ?: Offset.Zero },
        onDragEnd = bench::settle, onDragCancel = bench::settle
    ) { change, by ->
        change.consume()
        if (bench.series == AliveSeries.WORD) return@detectDragGestures bench.move(AliveKnobs.TEXT_Y, by.y / size.height)
        val key = if (bench.scene == AliveScene.UNLOCKED && bench.photoFiles?.home != null) PhotoSetup.HOME_SHIFT else PhotoSetup.SHIFT
        if (spare.x > 1f) bench.move(key, -by.x / spare.x) else if (spare.y > 1f) bench.move(key, -by.y / spare.y)
    }
}

/** One finger moves the planet or the ball it lands on, and two change the size. */
private suspend fun PointerInputScope.detectPlacing(bench: Bench, chosen: () -> Int, select: (Int) -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    val bubble = bench.series == AliveSeries.BUBBLE
    // Balls and the face lie in a space that is 1080 wide on every screen.
    val wide = bubble || bench.series == AliveSeries.PHOENIX
    val tall = size.height.toFloat() / size.width * 1080f / 2340f
    fun knob(ball: Int, key: String) = AliveKnobs.number(bench.series, if (bubble) AliveKnobs.ofBall(ball, key) else key)
    var ball = chosen()
    if (bubble) {
        val x = down.position.x / size.width - .5f
        val y = (.5f - down.position.y / size.height) * tall
        // The last one lies on top.
        val hit = (AliveKnobs.BALLS - 1 downTo 0).firstOrNull {
            bench.number(knob(it, AliveKnobs.OPACITY)) > .02f && hypot(bench.number(knob(it, AliveKnobs.X)) - x,
                (bench.number(knob(it, AliveKnobs.Y)) - y) * 2340f / 1080f) < bench.number(knob(it, AliveKnobs.SIZE))
        }
        if (hit != null) { ball = hit; select(hit) }
    }
    val x = knob(ball, AliveKnobs.X)
    val y = knob(ball, AliveKnobs.Y)
    val width = knob(ball, AliveKnobs.SIZE)
    var way = Offset.Zero
    var moving = false
    do {
        val event = awaitPointerEvent()
        val pan = event.calculatePan()
        val zoom = event.calculateZoom()
        way += pan
        if (!moving && (way.getDistance() > viewConfiguration.touchSlop || zoom != 1f)) moving = true
        if (moving) {
            bench.set(x, bench.number(x) + pan.x / size.width, near = false)
            bench.set(y, bench.number(y) - pan.y / size.height * if (wide) tall else 1f, near = false)
            if (zoom != 1f) bench.set(width, bench.number(width) * zoom, near = false)
            event.changes.forEach { if (it.positionChanged()) it.consume() }
        }
    } while (event.changes.any { it.pressed })
    if (moving) bench.settle()
}
