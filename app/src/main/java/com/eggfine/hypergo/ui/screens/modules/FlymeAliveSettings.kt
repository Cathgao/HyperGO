package com.eggfine.hypergo.ui.screens.modules

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.WordBook
import com.eggfine.hypergo.alive.scene.WordSetup
import com.eggfine.hypergo.data.Packs
import com.eggfine.hypergo.ui.designsystem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val AOD_CHOICES = listOf(
    PhotoSetup.AOD_LENS to R.string.alive_aod_lens, 1 to R.string.alive_aod_card, 2 to R.string.alive_aod_arc,
    3 to R.string.alive_aod_door, 4 to R.string.alive_aod_hills, 5 to R.string.alive_aod_galaxy,
    PhotoSetup.AOD_DIM to R.string.alive_aod_dim, PhotoSetup.AOD_BLACK to R.string.alive_black
)
private val LOCK_CHOICES = listOf(
    PhotoSetup.LOCK_PLAIN to R.string.alive_effect_plain, PhotoSetup.LOCK_RODS to R.string.alive_lock_rods,
    PhotoSetup.LOCK_WAVES to R.string.alive_lock_waves, PhotoSetup.LOCK_FROST to R.string.alive_lock_frost,
    PhotoSetup.LOCK_FLAT to R.string.alive_effect_flat
)
private val HOME_CHOICES = listOf(
    PhotoSetup.HOME_PLAIN to R.string.alive_effect_plain, PhotoSetup.HOME_BLUR to R.string.alive_home_blur,
    0 to R.string.alive_home_folds, 1 to R.string.alive_home_glow, 2 to R.string.alive_home_drift, 3 to R.string.alive_home_melt,
    4 to R.string.alive_home_fog, 5 to R.string.alive_home_flow, PhotoSetup.HOME_FLAT to R.string.alive_effect_flat
)
private val COLOR_CHOICES = listOf(R.string.alive_black, R.string.alive_white, R.string.alive_color_1, R.string.alive_color_2, R.string.alive_color_3)

/** One tile of the strip over the preview. [draw] fills it. */
private class Look(val name: String, val chosen: Boolean?, val click: () -> Unit, val draw: @Composable BoxScope.() -> Unit)

/** The strip of the preview: what the shown screen can look like. */
@Composable
private fun Looks(scene: AliveScene, looks: List<Look>) {
    val state = remember(scene) { androidx.compose.foundation.lazy.LazyListState() }
    val chosen = looks.indexOfFirst { it.chosen == true }
    val middle = with(LocalDensity.current) { (LocalWindowInfo.current.containerSize.width - LOOK.roundToPx()) / 2 - 18.dp.roundToPx() }
    LaunchedEffect(scene, chosen) { if (chosen >= 0) state.animateScrollToItem(chosen, -middle) }
    LazyRow(Modifier.fillMaxWidth().height(LOOK), state, contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(looks.size) { i ->
            val look = looks[i]
            val shape = RoundedCornerShape(10.dp)
            Box(Modifier.size(LOOK).clip(shape)
                .then(if (look.chosen == null) Modifier.clickable(role = Role.Button, onClick = look.click)
                    else Modifier.selectable(look.chosen, role = Role.RadioButton, onClick = look.click))
                .semantics { contentDescription = look.name }.background(Color(0x52464646)), contentAlignment = Alignment.Center) {
                look.draw(this)
                Spacer(Modifier.matchParentSize().border(if (look.chosen == true) 2.dp else 1.dp, Color.White.copy(if (look.chosen == true) 1f else .4f), shape))
            }
        }
    }
}

/** A tile that does something instead of being a look. */
@Composable
private fun LookLabel(text: String, sign: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        sign()
        Text(text, Modifier.padding(top = 6.dp), color = Color.White.copy(.9f), fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun AlivePhotoLooks(
    settings: AliveSettings, version: Int, scene: AliveScene, dark: Boolean, pickPhoto: (Boolean) -> Unit, changed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val setup = remember(version) { PhotoSetup.of(context) }
    val clips = remember(version) { OriginalFiles.hasClips(context) }
    val packs by Packs.states.collectAsState()
    val fetch = packs[AlivePack.CLIPS]
    LaunchedEffect(fetch == null) { if (fetch == null && !clips && OriginalFiles.hasClips(context)) changed() }
    val ownHome = remember(version) { AlivePhotos.has(context, true) }
    fun put(vararg values: Pair<String, Int>) {
        settings.change { values.forEach { (key, value) -> putInt(key, value) } }
        changed()
    }
    val pick = stringResource(R.string.alive_photo_pick)
    val same = stringResource(R.string.alive_photo_same)
    val more = stringResource(R.string.alive_pack_clips)
    val names = (AOD_CHOICES + LOCK_CHOICES + HOME_CHOICES).associate { it.second to stringResource(it.second) } +
        COLOR_CHOICES.associateWith { stringResource(it) }
    fun plus(home: Boolean) = Look(pick, null, { pickPhoto(home) }) { LookLabel(pick) { PlusSign(Color.White.copy(.9f)) } }
    fun look(name: Int, chosen: Boolean, with: PhotoSetup, vararg values: Pair<String, Int>) =
        Look(names.getValue(name), chosen, { if (!chosen) put(*values) }) { EffectStill(with, scene, dark, version) }

    Looks(scene, when (scene) {
        AliveScene.AOD -> AOD_CHOICES.filter { clips || it.first !in PhotoSetup.AOD_CLIPS }.map { (value, name) ->
            look(name, setup.aod == value, setup.with(aod = value), PhotoSetup.AOD to value)
        } + if (clips) emptyList() else listOf(Look(more, null, {
            if (fetch is Packs.State.Running) Packs.stop(AlivePack.CLIPS) else Packs.start(context, AlivePack.CLIPS)
        }) { LookLabel(more + "\n" + fetchText(AlivePack.CLIPS, fetch)) { FetchMark(AlivePack.CLIPS, fetch, Modifier) } })
        AliveScene.KEYGUARD -> listOf(plus(false)) + LOCK_CHOICES.filter { it.first != PhotoSetup.LOCK_FLAT }.map { (value, name) ->
            look(name, setup.lock == value, setup.with(lock = value), PhotoSetup.LOCK to value)
        } + COLOR_CHOICES.mapIndexed { i, name ->
            look(name, setup.lock == PhotoSetup.LOCK_FLAT && setup.lockColor == i, setup.with(lock = PhotoSetup.LOCK_FLAT, lockColor = i),
                PhotoSetup.LOCK to PhotoSetup.LOCK_FLAT, PhotoSetup.LOCK_COLOR to i)
        }
        AliveScene.UNLOCKED -> listOfNotNull(plus(true), if (!ownHome) null else Look(same, null, {
            scope.launch {
                withContext(Dispatchers.IO) { AlivePhotos.forgetHome(context) }
                changed()
            }
        }) { LookLabel(same) { EqualSign() } }) + HOME_CHOICES.filter { it.first != PhotoSetup.HOME_FLAT }.map { (value, name) ->
            look(name, setup.home == value, setup.with(home = value), PhotoSetup.HOME to value)
        } + COLOR_CHOICES.mapIndexed { i, name ->
            look(name, setup.home == PhotoSetup.HOME_FLAT && setup.homeColor == i, setup.with(home = PhotoSetup.HOME_FLAT, homeColor = i),
                PhotoSetup.HOME to PhotoSetup.HOME_FLAT, PhotoSetup.HOME_COLOR to i)
        }
    })
}

@Composable
private fun EqualSign() = Column(Modifier.size(24.dp), Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    repeat(2) { Spacer(Modifier.size(17.dp, 2.dp).background(Color.White.copy(.9f))) }
}

/** What an effect makes of the user's photo. */
@Composable
private fun EffectStill(setup: PhotoSetup, scene: AliveScene, dark: Boolean, version: Int) {
    val context = LocalContext.current
    val window = LocalWindowInfo.current.containerSize
    val width = with(LocalDensity.current) { LOOK.roundToPx() }
    val height = (width * (window.height.toFloat() / window.width.coerceAtLeast(1)).coerceIn(1f, 2.4f)).toInt()
    val picture by produceState<Bitmap?>(null, setup.aod, setup.lock, setup.home, setup.lockColor, setup.homeColor, scene, dark, version, width) {
        value = AliveSnapshots.effect(context, setup, scene, dark, width, height)
    }
    // The shapes of the always-on display lie in the upper part of the screen.
    val place = if (scene != AliveScene.AOD) Alignment.Center else BiasAlignment(0f, if (setup.aod in PhotoSetup.AOD_CLIPS) -.68f else -1f)
    StillImage(picture, LOOK, LOOK, 10.dp, place)
}

@Composable
internal fun AliveWordLooks(settings: AliveSettings, version: Int, scene: AliveScene, changed: () -> Unit) {
    val context = LocalContext.current
    var editing by rememberSaveable { mutableStateOf(false) }
    val text = remember(version) { settings.text(WordSetup.TEXT, WordSetup.DEFAULT_TEXT) }
    val styles = remember { WordBook.of(context).styles }
    fun put(key: String, value: Int) {
        settings.change { putInt(key, value) }
        changed()
    }
    val edit = stringResource(R.string.alive_word_edit)
    val shuffle = stringResource(R.string.alive_word_shuffle)
    val style = stringResource(R.string.alive_word_style)
    val directions = listOf(1 to stringResource(R.string.alive_word_vertical), 0 to stringResource(R.string.alive_word_horizontal))
    val colors = styles.mapIndexed { i, one ->
        val now = settings.int(WordSetup.STYLE)
        Look("$style ${i + 1}", i == now, { put(WordSetup.STYLE, i) }) {
            Spacer(Modifier.fillMaxSize().background(Brush.verticalGradient(one.back.map { Color(0xff000000.toInt() or it) })))
        }
    }
    Looks(scene, when (scene) {
        AliveScene.AOD -> {
            val first = WordGlyphs.characters(text).filter { it.isNotBlank() }.take(2)
            listOf(Look(edit, null, { editing = true }) { LookLabel(edit) { PlusSign(Color.White.copy(.9f)) } }) + directions.map { (value, name) ->
                Look(name, settings.int(WordSetup.VERTICAL, 1) == value, { put(WordSetup.VERTICAL, value) }) {
                    LookLabel(name) {
                        val part: @Composable (String) -> Unit = { Text(it, color = Color.White, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium) }
                        if (value == 1) Column { first.forEach { part(it) } } else Row { first.forEach { part(it) } }
                    }
                }
            }
        }
        AliveScene.KEYGUARD -> listOf(Look(shuffle, null, { put(WordSetup.LAYOUT, settings.int(WordSetup.LAYOUT) + 1) }) {
            LookLabel(shuffle) { ShuffleSign() }
        }) + colors
        AliveScene.UNLOCKED -> colors
    })
    WordEditor(editing, text, { editing = false }) {
        editing = false
        settings.change { putString(WordSetup.TEXT, it) }
        changed()
    }
}

/** Four pieces in disorder. */
@Composable
private fun ShuffleSign() = androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
    val s = size.width / 24
    val piece = androidx.compose.ui.geometry.Size(8 * s, 8 * s)
    listOf(3f to 5f, 13f to 3f, 5f to 14f, 14f to 13f).forEachIndexed { i, (x, y) ->
        drawRoundRect(Color.White.copy(.9f), androidx.compose.ui.geometry.Offset(x * s, y * s), piece, androidx.compose.ui.geometry.CornerRadius(if (i % 2 == 0) 2 * s else 4 * s))
    }
}

@Composable
private fun WordEditor(show: Boolean, text: String, dismiss: () -> Unit, save: (String) -> Unit) {
    var value by rememberSaveable(show, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    val length = WordGlyphs.characters(value.text).size
    FlymeSheet(show, stringResource(R.string.alive_word_text), dismiss) {
        FlymePanelInput(value, { next -> if (WordGlyphs.characters(next.text).size <= WordSetup.MAX_LENGTH || next.text.length < value.text.length) value = next },
            WordSetup.DEFAULT_TEXT, KeyboardOptions.Default, KeyboardActions.Default, singleLine = false, modifier = Modifier.padding(horizontal = 20.dp))
        Text("$length/${WordSetup.MAX_LENGTH}", Modifier.align(Alignment.End).padding(horizontal = 24.dp).padding(top = 6.dp, bottom = 16.dp),
            color = LocalHyperGoColors.current.secondaryText, fontSize = 12.sp, lineHeight = 17.sp)
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FlymePanelButton(stringResource(R.string.cancel), dismiss, Modifier.weight(1f), primary = false, destructive = false, enabled = true)
            FlymePanelButton(stringResource(R.string.ok), { save(value.text.trim()) }, Modifier.weight(1f), primary = true, destructive = false,
                enabled = value.text.isNotBlank())
        }
    }
}

private val LOOK = 97.dp
