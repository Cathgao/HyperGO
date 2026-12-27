package com.eggfine.hypergo.ui.screens.modules

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.scene.PhotoSetup
import com.eggfine.hypergo.alive.scene.WordBook
import com.eggfine.hypergo.alive.scene.WordSetup
import com.eggfine.hypergo.ui.designsystem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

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

/** [changed] tells which screen shows the effect of the last change. */
@Composable
internal fun AlivePhotoSettings(settings: AliveSettings, version: Int, changed: (AliveScene?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var home by remember { mutableStateOf(false) }
    val toast = flymeToast()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val second = home
        scope.launch {
            val done = withContext(Dispatchers.IO) { runCatching { AlivePhotos.import(context, uri, second) }.isSuccess }
            if (done) changed(if (second) AliveScene.UNLOCKED else AliveScene.KEYGUARD)
            else toast(R.string.alive_photo_failed, false)
        }
    }
    fun choose(second: Boolean) {
        home = second
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    fun put(key: String, value: Int, scene: AliveScene) {
        settings.change { putInt(key, value) }
        changed(scene)
    }
    val setup = remember(version) { PhotoSetup.of(context) }
    val clips = remember(version) { OriginalFiles.hasClips(context) }
    val own = remember(version) { AlivePhotos.has(context, false) }
    val ownHome = remember(version) { AlivePhotos.has(context, true) }
    FlymeGroup {
        FlymeAction(stringResource(R.string.alive_photo_choose),
            stringResource(if (own) R.string.alive_photo_choose_hint else R.string.alive_photo_none), onClick = { choose(false) })
        if (own) Position(stringResource(R.string.alive_photo_position), settings.int(PhotoSetup.SHIFT, 50), version) {
            put(PhotoSetup.SHIFT, it, AliveScene.KEYGUARD)
        }
        Pick(stringResource(R.string.alive_photo_home), listOf(0 to R.string.alive_photo_same, 1 to R.string.alive_photo_other), if (ownHome) 1 else 0) {
            if (it == 1) choose(true) else scope.launch {
                withContext(Dispatchers.IO) { AlivePhotos.forgetHome(context) }
                changed(AliveScene.UNLOCKED)
            }
        }
        if (ownHome) Position(stringResource(R.string.alive_photo_home_position), settings.int(PhotoSetup.HOME_SHIFT, 50), version) {
            put(PhotoSetup.HOME_SHIFT, it, AliveScene.UNLOCKED)
        }
    }
    FlymeGroup {
        Pick(stringResource(R.string.alive_effect_aod), if (clips) AOD_CHOICES else AOD_CHOICES.filter { it.first !in PhotoSetup.AOD_CLIPS }, setup.aod) {
            put(PhotoSetup.AOD, it, AliveScene.AOD)
        }
        Pick(stringResource(R.string.alive_effect_lock), LOCK_CHOICES, setup.lock) { put(PhotoSetup.LOCK, it, AliveScene.KEYGUARD) }
        if (setup.lock == PhotoSetup.LOCK_FLAT) Pick(stringResource(R.string.alive_lock_color), COLOR_CHOICES.withIndex().map { it.index to it.value }, setup.lockColor) {
            put(PhotoSetup.LOCK_COLOR, it, AliveScene.KEYGUARD)
        }
        Pick(stringResource(R.string.alive_effect_home), HOME_CHOICES, setup.home) { put(PhotoSetup.HOME, it, AliveScene.UNLOCKED) }
        if (setup.home == PhotoSetup.HOME_FLAT) Pick(stringResource(R.string.alive_home_color), COLOR_CHOICES.withIndex().map { it.index to it.value }, setup.homeColor) {
            put(PhotoSetup.HOME_COLOR, it, AliveScene.UNLOCKED)
        }
    }
}

@Composable
private fun Pick(title: String, choices: List<Pair<Int, Int>>, value: Int, select: (Int) -> Unit) {
    FlymeChoice(title, choices.map { stringResource(it.second) }, choices.indexOfFirst { it.first == value }.coerceAtLeast(0)) {
        select(choices[it].first)
    }
}

@Composable
private fun Position(title: String, value: Int, version: Int, set: (Int) -> Unit) {
    var now by remember(version) { mutableFloatStateOf(value.toFloat()) }
    FlymeSeekBar(title, now, 0f..100f, "${now.roundToInt()}%", enabled = true, highlighted = false,
        change = { now = it }, finish = { if (now.roundToInt() != value) set(now.roundToInt()) }, exact = {},
        reset = if (value == 50) null else ({ set(50) }))
}

@Composable
internal fun AliveWordSettings(settings: AliveSettings, version: Int, changed: (AliveScene?) -> Unit) {
    val context = LocalContext.current
    var editing by rememberSaveable { mutableStateOf(false) }
    val text = remember(version) { settings.text(WordSetup.TEXT, WordSetup.DEFAULT_TEXT) }
    FlymeGroup {
        FlymeAction(stringResource(R.string.alive_word_text), text.replace('\n', ' '), onClick = { editing = true })
        Pick(stringResource(R.string.alive_word_direction),
            listOf(1 to R.string.alive_word_vertical, 0 to R.string.alive_word_horizontal), settings.int(WordSetup.VERTICAL, 1)) {
            settings.change { putInt(WordSetup.VERTICAL, it) }
            changed(AliveScene.AOD)
        }
        FlymeCommand(stringResource(R.string.alive_word_shuffle), stringResource(R.string.alive_word_shuffle_hint)) {
            settings.change { putInt(WordSetup.LAYOUT, settings.int(WordSetup.LAYOUT) + 1) }
            changed(AliveScene.KEYGUARD)
        }
        val c = LocalHyperGoColors.current
        Text(stringResource(R.string.alive_word_style), Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
            color = c.primaryText, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        WordStyles(settings.int(WordSetup.STYLE)) {
            settings.change { putInt(WordSetup.STYLE, it) }
            changed(null)
        }
    }
    WordEditor(editing, text, { editing = false }) {
        editing = false
        settings.change { putString(WordSetup.TEXT, it) }
        changed(AliveScene.AOD)
    }
}

@Composable
private fun WordStyles(selected: Int, select: (Int) -> Unit) {
    val context = LocalContext.current
    val styles = remember { WordBook.of(context).styles }
    val accent = LocalHyperGoColors.current.accent
    val name = stringResource(R.string.alive_word_style)
    LazyRow(Modifier.fillMaxWidth().padding(bottom = 16.dp).selectableGroup(), rememberLazyListState((selected - 2).coerceAtLeast(0)),
        contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(styles) { i, style ->
            val ring by animateColorAsState(if (i == selected) accent else Color.Transparent, label = "style")
            Box(Modifier.size(44.dp).selectable(i == selected, role = Role.RadioButton) { select(i) }
                .semantics { contentDescription = "$name ${i + 1}" }.border(2.dp, ring, CircleShape).padding(4.dp)
                .background(Brush.verticalGradient(style.back.map { Color(0xff000000.toInt() or it) }), CircleShape))
        }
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
