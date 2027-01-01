package com.eggfine.hypergo.ui.screens.modules

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.eggfine.flymex.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.*
import com.eggfine.hypergo.alive.scene.WordBook
import com.eggfine.hypergo.alive.scene.WordSetup
import com.eggfine.hypergo.data.Packs
import com.eggfine.hypergo.ui.designsystem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun wordTabs(): List<WorkshopTab> = listOf(
    WorkshopTab(R.string.alive_word_text) { bench, _, _ -> Words(bench) },
    WorkshopTab(R.string.light_tab_colors) { bench, _, _ -> WordColors(bench) },
    WorkshopTab(R.string.light_tab_shape) { bench, _, _ -> Strokes(bench) }
)

/** What is written, with which font, and where it stands on the always-on display. */
@Composable
private fun Words(bench: Bench) {
    var editing by rememberSaveable { mutableStateOf(false) }
    // This is where the text can be read.
    LaunchedEffect(Unit) { bench.scene = AliveScene.AOD }
    val text = bench.design.texts[WordSetup.TEXT] ?: WordSetup.DEFAULT_TEXT
    FlymeGroup {
        FlymeAction(stringResource(R.string.alive_word_text), text.replace('\n', ' ')) { editing = true }
        FontChoice(bench)
        val directions = listOf(R.string.alive_word_vertical, R.string.alive_word_horizontal).map { stringResource(it) }
        FlymeChoice(stringResource(R.string.alive_make_direction), directions, if (bench.number(WordSetup.VERTICAL) >= .5f) 0 else 1) { bench.choose(WordSetup.VERTICAL to 1 - it) }
    }
    FlymeGroup {
        Hint(R.string.alive_make_text_drag)
        Number(bench, AliveKnobs.TEXT_SIZE, R.string.alive_make_text_size)
        Number(bench, AliveKnobs.SPACING, R.string.alive_make_spacing)
        Number(bench, AliveKnobs.TEXT_Y, R.string.alive_make_y)
    }
    WordEditor(editing, text, { editing = false }) {
        editing = false
        bench.write(WordSetup.TEXT to it)
    }
}

/** The strokes of the original, the fonts of the system, and one that the user brings. */
@Composable
private fun FontChoice(bench: Bench) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = flymeToast()
    val now = bench.design.texts[WordSetup.FONT] ?: WordFont.SANS
    val isFile = !WordFont.isKnown(now)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val font = withContext(Dispatchers.IO) { AliveFiles.addFont(context, uri) } ?: return@launch toast(R.string.alive_make_font_failed, false)
            bench.write(WordSetup.FONT to font.token, WordSetup.FONT_NAME to font.name)
        }
    }
    val packs by Packs.states.collectAsState()
    val fetch = packs[AlivePack.STROKES]
    val waits = remember(fetch == null, now) { bench.needsStrokes() }
    val families = listOf(WordFont.ORIGINAL) + WordFont.FAMILIES
    val names = listOf(R.string.alive_make_font_strokes, R.string.alive_make_font_sans, R.string.alive_make_font_serif, R.string.alive_make_font_mono, R.string.alive_make_font_hand,
        R.string.alive_make_font_file).map { stringResource(it) }
    val shown = when {
        isFile -> bench.design.texts[WordSetup.FONT_NAME] ?: names.last()
        waits -> names[0] + "\n" + fetchText(AlivePack.STROKES, fetch)
        else -> names[families.indexOf(now)]
    }
    // What still has to be fetched says how large it is.
    val options = if (remember(fetch == null) { OriginalFiles.hasStrokes(context) }) names else listOf(names[0] + "  " + fetchText(AlivePack.STROKES, null)) + names.drop(1)
    FlymeChoice(stringResource(R.string.alive_make_font), options, if (isFile) names.lastIndex else families.indexOf(now), shown, again = true) { i ->
        when {
            i > families.lastIndex -> picker.launch(arrayOf("*/*"))
            else -> {
                bench.write(WordSetup.FONT to families[i], WordSetup.FONT_NAME to null)
                if (bench.needsStrokes() && fetch !is Packs.State.Running) Packs.start(context, AlivePack.STROKES)
            }
        }
    }
    val hasWeights by produceState(!isFile, now) { value = !isFile || withContext(Dispatchers.IO) { AliveFiles.hasWeights(context, now) } }
    if (hasWeights && now != WordFont.ORIGINAL) Number(bench, WordSetup.WEIGHT, R.string.alive_make_weight)
}

@Composable
private fun WordColors(bench: Bench) {
    val context = LocalContext.current
    val styles = remember { WordBook.of(context).styles }
    val name = stringResource(R.string.alive_word_style)
    val c = LocalHyperGoColors.current
    val chosen = bench.number(WordSetup.STYLE).toInt()
    FlymeGroup {
        // A set of the original takes the place of all picked colours.
        LazyRow(Modifier.fillMaxWidth().padding(vertical = 10.dp).selectableGroup(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(styles.size) { i ->
                val on = i == chosen && bench.design.colors.isEmpty()
                Box(Modifier.size(40.dp).flymePressLayer().selectable(on, remember { MutableInteractionSource() }, FlymeIconPress, role = Role.RadioButton) {
                    bench.change(bench.design.copy(colors = emptyMap(), numbers = bench.design.numbers + (WordSetup.STYLE to i.toFloat())))
                    if (bench.scene == AliveScene.AOD) bench.scene = AliveScene.KEYGUARD
                }.semantics { contentDescription = "$name ${i + 1}" }.border(2.dp, if (on) c.accent else Color.Transparent, CircleShape).padding(4.dp).clip(CircleShape)
                    .background(Brush.verticalGradient(styles[i].back.map { Color(0xff000000.toInt() or it) })))
            }
        }
    }
    ColorRows(bench, listOf(
        stringResource(R.string.alive_make_back) to bench.colors(listOf("back1", "back2", "back3")),
        stringResource(R.string.alive_make_strokes) to bench.colors(listOf("stroke1", "stroke2", "stroke3")),
        stringResource(R.string.alive_make_ink) to bench.colors(listOf("ink1", "ink2"))
    ), "back1")
    FlymeGroup { NightToggle(bench) }
}

/** The picture that the strokes become when the screen lights up. */
@Composable
private fun Strokes(bench: Bench) {
    LaunchedEffect(Unit) { if (bench.scene == AliveScene.AOD) bench.scene = AliveScene.KEYGUARD }
    FlymeGroup {
        FlymeCommand(stringResource(R.string.alive_word_shuffle)) { bench.choose(WordSetup.LAYOUT to (bench.number(WordSetup.LAYOUT).toInt() + 1) % 10000) }
        Number(bench, AliveKnobs.PIECES, R.string.alive_make_piece_size)
        Number(bench, AliveKnobs.BLUR, R.string.alive_make_piece_blur)
        Number(bench, AliveKnobs.LEAN, R.string.alive_make_lean)
    }
}
