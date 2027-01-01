package com.eggfine.hypergo.ui.screens.modules

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.flymex.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.PhotoTune
import com.eggfine.hypergo.data.Packs
import com.eggfine.hypergo.ui.designsystem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal fun photoTabs(): List<WorkshopTab> = listOf(
    WorkshopTab(R.string.alive_effects) { bench, _, _ -> Effects(bench) },
    WorkshopTab(R.string.alive_photo) { bench, _, _ -> Pictures(bench) }
)

/** What the shown screen makes of the photo, and how strongly. */
@Composable
private fun Effects(bench: Bench) {
    val setup = bench.photo ?: return
    // Only what changes the colours. A slider must not have them counted again.
    val shown = setup.files.home ?: setup.files.lock
    LaunchedEffect(shown) { bench.photoColors = withContext(Dispatchers.IO) { runCatching { photoColors(shown) }.getOrNull() } }
    HyperGoFlymeSection(stringResource(listOf(R.string.alive_scene_aod, R.string.alive_scene_lock, R.string.alive_scene_home)[bench.scene.ordinal]))
    FlymeGroup {
        EffectStrip(bench, setup)
        key(bench.scene) { EffectSettings(bench, setup) }
    }
}

private fun photoColors(file: File?): IntArray = AlivePhotos.load(file, 120, 260).let { photo -> AlivePhotos.colors(photo).also { photo.recycle() } }

/** [color] is the one that the user picks for this effect. */
private class EffectItem(val name: Int, val chosen: Boolean, val setup: PhotoSetup, val values: Array<Pair<String, Number>>, val color: String? = null)

@Composable
private fun EffectStrip(bench: Bench, setup: PhotoSetup) {
    val context = LocalContext.current
    val packs by Packs.states.collectAsState()
    val fetch = packs[AlivePack.CLIPS]
    val clips = remember(fetch == null) { OriginalFiles.hasClips(context) }
    // The stills show what an effect is, not how it is set.
    fun flat(key: String) = bench.color(AliveKnobs.colors(AliveSeries.PHOTO).first { it.key == key })
    // While a finger moves the photo they wait, as each of them is drawn anew.
    val calm = bench.calm
    val plain = remember(calm, setup.aod) { PhotoSetup.of(context, calm).copy(tune = PhotoTune()) }
    val own = PhotoTune(lockFlat = calm.colors["flat_lock"] ?: flat("flat_lock"), homeFlat = calm.colors["flat_home"] ?: flat("flat_home"))
    val items = when (bench.scene) {
        AliveScene.AOD -> AOD_CHOICES.filter { clips || it.first !in PhotoSetup.AOD_CLIPS }.map { (value, name) ->
            EffectItem(name, setup.aod == value, plain.copy(aod = value), arrayOf(PhotoSetup.AOD to value))
        }
        AliveScene.KEYGUARD -> LOCK_CHOICES.filter { it.first != PhotoSetup.LOCK_FLAT }.map { (value, name) ->
            EffectItem(name, setup.lock == value, plain.copy(lock = value), arrayOf(PhotoSetup.LOCK to value))
        } + FLAT_CHOICES.mapIndexed { i, name ->
            EffectItem(name, setup.lock == PhotoSetup.LOCK_FLAT && setup.lockColor == i, plain.copy(lock = PhotoSetup.LOCK_FLAT, lockColor = i, tune = if (i == PhotoSetup.OWN_COLOR) own else plain.tune),
                arrayOf(PhotoSetup.LOCK to PhotoSetup.LOCK_FLAT, PhotoSetup.LOCK_COLOR to i), "flat_lock".takeIf { i == PhotoSetup.OWN_COLOR })
        }
        AliveScene.UNLOCKED -> HOME_CHOICES.filter { it.first != PhotoSetup.HOME_FLAT }.map { (value, name) ->
            EffectItem(name, setup.home == value, plain.copy(home = value), arrayOf(PhotoSetup.HOME to value))
        } + FLAT_CHOICES.mapIndexed { i, name ->
            EffectItem(name, setup.home == PhotoSetup.HOME_FLAT && setup.homeColor == i, plain.copy(home = PhotoSetup.HOME_FLAT, homeColor = i, tune = if (i == PhotoSetup.OWN_COLOR) own else plain.tune),
                arrayOf(PhotoSetup.HOME to PhotoSetup.HOME_FLAT, PhotoSetup.HOME_COLOR to i), "flat_home".takeIf { i == PhotoSetup.OWN_COLOR })
        }
    }
    val state = remember(bench.scene) { LazyListState((items.indexOfFirst { it.chosen } - 1).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp).selectableGroup(), state, contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(items.size) { i ->
            val item = items[i]
            EffectTile(stringResource(item.name), item.chosen, {
                // A colour of one's own starts with that of the photo.
                if (!item.chosen) bench.choose(*item.values, color = item.color?.let { it to flat(it) })
            }) {
                EffectStill(item.setup, bench.scene, bench.night, 0, TILE)
            }
        }
        if (bench.scene == AliveScene.AOD && !clips) item("more") {
            EffectTile(stringResource(R.string.alive_pack_clips) + "\n" + fetchText(AlivePack.CLIPS, fetch), false, {
                if (fetch is Packs.State.Running) Packs.stop(AlivePack.CLIPS) else Packs.start(context, AlivePack.CLIPS)
            }) { FetchMark(AlivePack.CLIPS, fetch, Modifier) }
        }
    }
}

@Composable
private fun EffectTile(name: String, chosen: Boolean, click: () -> Unit, content: @Composable () -> Unit) {
    val c = LocalHyperGoColors.current
    val shape = RoundedCornerShape(10.dp)
    Column(Modifier.width(TILE).flymePressLayer().selectable(chosen, remember { MutableInteractionSource() }, FlymeIconPress, role = Role.RadioButton, onClick = click),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(TILE).clip(shape).background(LocalFlymeTones.current.track), contentAlignment = Alignment.Center) {
            content()
            Spacer(Modifier.matchParentSize().border(if (chosen) 2.dp else 1.dp, if (chosen) c.accent else c.divider, shape))
        }
        Text(name, Modifier.padding(top = 6.dp), color = if (chosen) c.accent else c.secondaryText, fontSize = 12.sp, lineHeight = 16.sp,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** What an effect makes of a photo. */
@Composable
internal fun EffectStill(setup: PhotoSetup, scene: AliveScene, dark: Boolean, version: Int, size: androidx.compose.ui.unit.Dp) {
    val context = LocalContext.current
    val window = LocalWindowInfo.current.containerSize
    val width = with(LocalDensity.current) { size.roundToPx() }
    val height = (width * (window.height.toFloat() / window.width.coerceAtLeast(1)).coerceIn(1f, 2.4f)).toInt()
    val picture by produceState<Bitmap?>(null, setup, scene, dark, version, width) {
        value = AliveSnapshots.effect(context, setup, scene, dark, width, height)
    }
    // The shapes of the always-on display lie in the upper part of the screen.
    val place = if (scene != AliveScene.AOD) Alignment.Center else androidx.compose.ui.BiasAlignment(0f, if (setup.aod in PhotoSetup.AOD_CLIPS) -.68f else -1f)
    StillImage(picture, size, size, 10.dp, place)
}

/** The numbers and colours that belong to the chosen effect. */
@Composable
private fun EffectSettings(bench: Bench, setup: PhotoSetup) {
    @Composable
    fun flat(key: String, name: String) {
        val knob = AliveKnobs.colors(AliveSeries.PHOTO).first { it.key == key }
        Spacer(Modifier.height(8.dp))
        ColorBars(bench, knob, name)
    }
    val own = stringResource(R.string.alive_make_own_color)
    when (bench.scene) {
        AliveScene.AOD -> when (setup.aod) {
            PhotoSetup.AOD_LENS -> {
                Number(bench, AliveKnobs.LENS_SIZE, R.string.alive_make_size)
                Number(bench, AliveKnobs.LENS_BLUR, R.string.alive_make_blur)
                Number(bench, AliveKnobs.LENS_SPIN, R.string.alive_make_spin)
            }
            PhotoSetup.AOD_DIM -> Number(bench, AliveKnobs.DIM, R.string.color_brightness)
        }
        AliveScene.KEYGUARD -> {
            when (setup.lock) {
                PhotoSetup.LOCK_RODS, PhotoSetup.LOCK_WAVES -> {
                    Number(bench, AliveKnobs.ROD_WIDTH, R.string.alive_make_rod_width)
                    Number(bench, AliveKnobs.ROD_FORCE, R.string.alive_make_rod_force)
                    if (setup.lock == PhotoSetup.LOCK_WAVES) Number(bench, AliveKnobs.WAVE, R.string.alive_make_waves)
                }
                PhotoSetup.LOCK_FROST -> {
                    Number(bench, AliveKnobs.FROST, R.string.alive_make_frost)
                    Number(bench, AliveKnobs.GRAIN, R.string.alive_make_grain)
                }
                PhotoSetup.LOCK_FLAT -> if (setup.lockColor == PhotoSetup.OWN_COLOR) flat("flat_lock", own)
            }
            if (setup.lock != PhotoSetup.LOCK_FLAT) Number(bench, AliveKnobs.LIGHT, R.string.color_brightness)
        }
        AliveScene.UNLOCKED -> {
            when (setup.home) {
                PhotoSetup.HOME_BLUR -> Number(bench, AliveKnobs.BLUR, R.string.alive_make_blur)
                PhotoSetup.HOME_FLAT -> if (setup.homeColor == PhotoSetup.OWN_COLOR) flat("flat_home", own)
                in PhotoSetup.HOME_MOVING -> Number(bench, AliveKnobs.SPEED, R.string.light_speed)
            }
            if (setup.home != PhotoSetup.HOME_FLAT) Number(bench, AliveKnobs.LIGHT, R.string.color_brightness)
        }
    }
    if (bench.scene == AliveScene.UNLOCKED && setup.home in PhotoSetup.HOME_MOVING)
        PlainColorRows(bench, listOf(stringResource(R.string.alive_make_play) to bench.colors(listOf("play1", "play2", "play3"))))
}

/** The photos themselves. */
@Composable
private fun Pictures(bench: Bench) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = flymeToast()
    var home by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val second = home
        if (uri != null) scope.launch {
            val token = withContext(Dispatchers.IO) { runCatching { AliveFiles.addPhoto(context, uri) }.getOrNull() }
            if (token == null) return@launch toast(R.string.alive_photo_failed, false)
            bench.scene = if (second) AliveScene.UNLOCKED else AliveScene.KEYGUARD
            bench.placePhoto(token, second)
        }
    }
    fun pick(second: Boolean) {
        home = second
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    FlymeGroup {
        Hint(R.string.alive_photo_drag)
        FlymeCommand(stringResource(R.string.alive_make_change_photo)) { pick(false) }
        FlymeToggle(stringResource(R.string.alive_make_home_photo), stringResource(R.string.alive_make_home_photo_hint), bench.ownHome) {
            if (it) pick(true) else bench.write(PhotoSetup.HOME_PHOTO to null)
        }
        if (bench.ownHome) FlymeCommand(stringResource(R.string.alive_make_change_home_photo)) { pick(true) }
    }
}

private val TILE = 76.dp
