package com.eggfine.hypergo.ui.screens.modules

import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.flymeui.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.rules.telecom.RingBridge
import com.eggfine.hypergo.hook.rules.telecom.RingBridge.Card
import com.eggfine.hypergo.ring.FlymeRing
import com.eggfine.hypergo.ring.FlymeRings
import com.eggfine.hypergo.ring.RingKind
import com.eggfine.hypergo.ring.RingPreview
import com.eggfine.hypergo.ui.designsystem.*
import kotlin.math.PI
import kotlin.math.cos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The sounds of [kind] as in the settings of Flyme: a touch chooses one, and it is heard and felt at once. [more] comes first. */
@Composable
internal fun FlymeRingsPage(kind: RingKind, contentPadding: PaddingValues, modifier: Modifier, more: @Composable () -> Unit = {}) {
    val context = LocalContext.current
    val missing = missingPacks(kind.pack)
    if (missing.isNotEmpty()) {
        Box(modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.TopCenter) {
            FlymeFetch(missing, stringResource(kind.fetchTitle), stringResource(kind.fetchText), Modifier.widthIn(max = 480.dp))
        }
        return
    }
    val scope = rememberCoroutineScope()
    val toast = flymeToast()
    val rings = remember { FlymeRings.all(context, kind) }
    // Without an answer the system has not loaded this part of HyperGO yet.
    var isAsked by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf<RingBridge.Current?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    var vibrates by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf<FlymeRing?>(null) }
    var picked by remember { mutableStateOf<FlymeRing?>(null) }
    var forCard by remember { mutableStateOf<FlymeRing?>(null) }
    val preview = remember { RingPreview(context, kind) { playing = it } }
    val order = remember { Mutex() }

    suspend fun ask() {
        val answer = withContext(Dispatchers.IO) { RingBridge.current(kind.place) }
        now = answer
        canGoBack = answer != null && FlymeRings.canGoBack(context, kind, answer)
        isAsked = true
    }

    val activity = LocalActivity.current
    LifecycleResumeEffect(Unit) {
        // The volume keys belong to what is heard here. It may also have been changed in the settings meanwhile.
        activity?.volumeControlStream = kind.stream
        vibrates = kind.vibrates(context)
        scope.launch { ask() }
        onPauseOrDispose {
            activity?.volumeControlStream = AudioManager.USE_DEFAULT_STREAM_TYPE
            preview.stop()
        }
    }

    fun use(ring: FlymeRing, keys: Int) {
        picked = ring
        scope.launch {
            order.withLock {
                // Only the last one of a quick row of touches counts.
                val before = now?.takeIf { picked == ring } ?: return@launch
                val isDone = withContext(Dispatchers.IO) { runCatching { FlymeRings.use(context, ring, keys, before) }.getOrDefault(false) }
                ask()
                if (picked == ring) picked = null
                if (!isDone) toast(R.string.fly_rings_failed, false)
            }
        }
    }

    fun touch(ring: FlymeRing) {
        val current = now
        if (ring == playing) return preview.stop()
        preview.play(ring)
        val coming = picked
        when {
            current == null || ring == coming -> Unit
            // Another one may still be on its way, and then this one has to follow it.
            coming == null && current.names(kind).all { it == ring.name } -> Unit
            // Messages have a sound for each card, too, but Flyme only has one for both.
            kind != RingKind.CALL || current.isShared -> use(ring, ALL)
            else -> forCard = ring
        }
    }

    /** Mail without a sound of its own. */
    fun follow() {
        preview.stop()
        scope.launch {
            order.withLock {
                val isDone = withContext(Dispatchers.IO) { RingBridge.set(kind.place, ALL, null) }
                ask()
                if (!isDone) toast(R.string.fly_rings_failed, false)
            }
        }
    }

    HyperGoPageList(contentPadding, modifier) {
        if (kind == RingKind.CALL || !vibrates) item("more") {
            FlymeGroup {
                if (!vibrates) FlymeAction(stringResource(kind.still), stringResource(kind.stillHint)) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                }
                more()
                // Always there, or the list would move away under the finger that chooses.
                if (now != null && kind == RingKind.CALL) FlymeCommand(stringResource(R.string.fly_rings_back), stringResource(R.string.fly_rings_back_hint), enabled = canGoBack) {
                    preview.stop()
                    scope.launch {
                        order.withLock {
                            val current = now ?: return@launch
                            val isDone = withContext(Dispatchers.IO) { FlymeRings.goBack(context, kind, current) }
                            ask()
                            toast(if (isDone) R.string.fly_rings_back_done else R.string.fly_rings_failed, isDone)
                        }
                    }
                }
            }
        }
        item("rings") {
            FlymeSection(stringResource(if (isAsked && now == null) kind.reboot else kind.tap))
            FlymeGroup {
                Column(Modifier.selectableGroup()) {
                    val current = now
                    if (kind == RingKind.MAIL && current != null) {
                        val isUsed = picked == null && current.uris[0].isNullOrEmpty()
                        RingRow(stringResource(R.string.fly_tone_follow), isUsed, false, isUsed, null) { if (!isUsed) follow() }
                    }
                    rings.forEach { ring ->
                        val names = current?.names(kind).orEmpty()
                        val isUsed = if (picked != null) ring == picked else ring.name in names
                        val card = if (current == null || current.isShared || names.toSet().size < 2) null
                            else if (names[0] == ring.name) R.string.fly_rings_card_1 else if (names[1] == ring.name) R.string.fly_rings_card_2 else null
                        RingRow(ring.title, isUsed || now == null && ring == playing, ring == playing, isUsed, card?.let { stringResource(it) }) { touch(ring) }
                    }
                }
            }
        }
    }
    // Keeps its words while it goes away.
    var last by remember { mutableStateOf<FlymeRing?>(null) }
    SideEffect { if (forCard != null) last = forCard }
    FlymeActionSheet(forCard != null, last?.title.orEmpty(), listOf(
        R.string.fly_rings_card_1 to Card.FIRST, R.string.fly_rings_card_2 to Card.SECOND, R.string.fly_rings_card_both to Card.BOTH
    ).map { (text, card) -> FlymeMenuItem(stringResource(text)) { last?.let { use(it, card.keys) } } }) { forCard = null }
}

/** By card, or one for both. */
internal fun RingBridge.Current.names(kind: RingKind): List<String?> =
    (if (isShared || kind != RingKind.CALL) files.take(1) else files.drop(1)).map { it?.let(kind.place::nameOf) }

/** A bit for each key that there may be. */
internal const val ALL = 0b111

/** CheckTextPreference with the bars of RingtoneInfoPreference behind the name. */
@Composable
private fun RingRow(title: String, lit: Boolean, playing: Boolean, used: Boolean, note: String?, click: () -> Unit) {
    val c = LocalHyperGoColors.current
    val ink = if (lit) c.accent else c.primaryText
    Row(Modifier.fillMaxWidth().selectable(used, role = Role.RadioButton, onClick = click).heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false), color = ink, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
                if (playing) RingBars(ink, Modifier.padding(start = 6.dp).size(12.dp))
            }
            if (note != null) Text(note, color = c.secondaryText, fontSize = 14.sp, lineHeight = 20.sp)
        }
        // The place stays free, so that no name breaks anew when it is chosen.
        Box(Modifier.padding(start = 12.dp).size(24.dp)) { if (used) Icon(painterResource(R.drawable.flyme_single_choice), null, tint = ink) }
    }
}

/** ringtone_play_indicator of Flyme: three bars that go up and down one after the other. */
@Composable
private fun RingBars(color: Color, modifier: Modifier) {
    val turn by rememberInfiniteTransition(label = "bars").animateFloat(0f, 1f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "turn")
    Canvas(modifier) {
        val unit = size.height / 44f
        BARS.forEachIndexed { i, lowest ->
            val high = (26f - 18f * cos(2f * PI.toFloat() * (turn - lowest))) * unit
            drawRect(color, Offset(center.x + ((i - 1) * 16f - 4f) * unit, size.height - high), Size(8f * unit, high))
        }
    }
}

/** When each bar is at its lowest, as a part of the turn. */
private val BARS = floatArrayOf(.2f, .88f, .5f)
