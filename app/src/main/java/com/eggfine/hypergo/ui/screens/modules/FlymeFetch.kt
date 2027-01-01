package com.eggfine.hypergo.ui.screens.modules

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.eggfine.flymex.FlymeFootButton
import com.eggfine.flymex.LocalFlymeTones
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.FlymePack
import com.eggfine.hypergo.data.Packs
import com.eggfine.hypergo.ui.designsystem.HyperGoFlymeTheme
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.flymeToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Those of [packs] that are not on this phone, up to date at any time. */
@Composable
internal fun missingPacks(vararg packs: FlymePack = FlymePack.BASICS): List<FlymePack> {
    val context = LocalContext.current
    val arrivals by Packs.arrivals.collectAsState()
    return remember(arrivals) { packs.filter { !it.isHere(context) } }
}

/** Below this height there is no room for the large ring and the gaps around it, and from this width on it can stand beside the text. */
private val LOW_WINDOW = 640.dp
private val WIDE_WINDOW = 560.dp

/**
 * Stands where [packs] are needed, and says how much there is to fetch and how far it has come. Whoever shows it takes
 * it away once they are there. [more] comes below the button.
 */
@Composable
internal fun FlymeFetch(packs: List<FlymePack>, title: String, text: String, modifier: Modifier, more: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val c = LocalHyperGoColors.current
    val tones = LocalFlymeTones.current
    val states by Packs.states.collectAsState()
    // What was there at first stays in the sum, or the ring would jump back when one of two has arrived.
    val all = remember { packs }
    val whole = all.sumOf { it.size }
    val running = packs.any { states[it] is Packs.State.Running }
    val problem = packs.firstNotNullOfOrNull { states[it] as? Packs.State.Failed }.takeIf { !running }
    val done = all.sumOf { pack ->
        if (pack !in packs) pack.size else (states[pack] as? Packs.State.Running)?.done ?: remember(problem, running) { pack.part(context).length() }
    }
    val far by animateFloatAsState(done.toFloat() / whole, label = "far")
    val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }
    // All choices have to be in view at once, or nobody would know that there are more below.
    val isLow = window.height < LOW_WINDOW
    val isBeside = isLow && window.width >= WIDE_WINDOW
    val picture = @Composable {
        Box(Modifier.size(if (isLow) 96.dp else 156.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val line = 4.dp.toPx()
                val at = Offset(line, line) / 2f
                val ring = Size(size.width - line, size.height - line)
                drawArc(tones.soft, 0f, 360f, false, at, ring, style = Stroke(line))
                if (far > 0f) drawArc(c.accent, -90f, 360f * far, false, at, ring, style = Stroke(line, cap = StrokeCap.Round))
            }
            Image(painterResource(R.drawable.flyme_balloon), null, Modifier.height(if (isLow) 50.dp else 82.dp).aspectRatio(.85f))
        }
    }
    val rest = @Composable {
        Text(title, Modifier.padding(top = if (isBeside) 0.dp else if (isLow) 14.dp else 30.dp), color = c.primaryText, fontSize = 22.sp, lineHeight = 29.sp,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        Text(text, Modifier.padding(top = if (isLow) 6.dp else 10.dp).widthIn(max = 320.dp), color = c.secondaryText,
            style = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, lineBreak = LineBreak.Heading))
        val status = when {
            running -> stringResource(R.string.alive_pack_running, (done * 100 / whole).toInt())
            problem != null -> stringResource(problem.reason)
            else -> ""
        }
        Text(status, Modifier.padding(top = if (isLow) 6.dp else 18.dp).widthIn(max = 320.dp).semantics { liveRegion = LiveRegionMode.Polite },
            color = if (problem != null) tones.error else c.accent, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
        if (problem != null) Text(stringResource(R.string.alive_import_hint), Modifier.padding(top = 6.dp).widthIn(max = 320.dp),
            color = c.secondaryText, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(if (isLow) 8.dp else 34.dp))
        val go = when {
            running -> stringResource(R.string.fly_fetch_stop)
            done > 0 -> stringResource(R.string.fly_fetch_on)
            else -> stringResource(R.string.fly_fetch, Formatter.formatShortFileSize(context, whole))
        }
        FlymeFootButton(go, true) {
            if (running) packs.forEach(Packs::stop) else packs.forEach { Packs.start(context, it) }
        }
        Spacer(Modifier.height(if (isLow) 2.dp else 6.dp))
        val import = rememberPackImport(packs)
        // Its place stays, or everything would move when the download starts.
        FlymeTextButton(stringResource(R.string.alive_import), !running, import)
        more()
    }
    if (isBeside) Row(modifier.widthIn(max = 720.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(.6f), contentAlignment = Alignment.Center) { picture() }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { rest() }
    } else Column(modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(if (isLow) 8.dp else 56.dp))
        picture()
        rest()
        Spacer(Modifier.height(if (isLow) 8.dp else 28.dp))
    }
}

/** A quiet choice below the button. */
@Composable
internal fun FlymeTextButton(text: String, shown: Boolean = true, click: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).alpha(if (shown) 1f else 0f).then(if (shown) Modifier else Modifier.clearAndSetSemantics { })
        .clip(RoundedCornerShape(12.dp)).clickable(shown, role = Role.Button, onClick = click).padding(horizontal = 20.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center
) {
    Text(text, color = LocalHyperGoColors.current.accent, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
}

/** Takes them from files, for those who cannot reach GitHub. */
@Composable
private fun rememberPackImport(packs: List<FlymePack>): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val toast = flymeToast()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val found = withContext(Dispatchers.IO) { files.count { runCatching { Packs.import(context, it, packs) }.getOrNull() == true } }
            toast(if (found > 0) R.string.alive_import_done else R.string.alive_import_none, found > 0)
        }
    }
    return { picker.launch(arrayOf("*/*")) }
}

/** The same over everything, for something that cannot be opened without them. [back] is the gesture, [later] the choice. */
@Composable
internal fun FlymeFetchWindow(packs: List<FlymePack>, title: String, text: String, back: () -> Unit, later: () -> Unit = back) =
    Dialog(back, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        val dark = LocalIsDarkTheme.current
        DisposableEffect(window, dark) {
            if (window != null) WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
            onDispose { }
        }
        // The first visit asks before the page with its colours is there.
        HyperGoFlymeTheme {
            Box(Modifier.fillMaxSize().background(LocalHyperGoColors.current.pageBackground).windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.Center) {
                FlymeFetch(packs, title, text, Modifier) { FlymeTextButton(stringResource(R.string.fly_fetch_later), click = later) }
            }
        }
    }
