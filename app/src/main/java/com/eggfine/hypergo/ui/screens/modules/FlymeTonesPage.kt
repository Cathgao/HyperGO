package com.eggfine.hypergo.ui.screens.modules

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.flymeui.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.rules.telecom.RingBridge
import com.eggfine.hypergo.ring.FlymeRing
import com.eggfine.hypergo.ring.FlymeRings
import com.eggfine.hypergo.ring.RingKind
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.designsystem.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The page with the sounds of each kind of notification. */
internal val RingKind.page: HyperGoSubPage
    get() = when (this) {
        RingKind.CALL -> HyperGoSubPage.FLYME_RINGS
        RingKind.MESSAGE -> HyperGoSubPage.FLYME_TONE_MESSAGE
        RingKind.MAIL -> HyperGoSubPage.FLYME_TONE_MAIL
        RingKind.CALENDAR -> HyperGoSubPage.FLYME_TONE_CALENDAR
        RingKind.NOTICE -> HyperGoSubPage.FLYME_TONE_OTHER
    }

/** Which sound each kind of notification has, as Flyme parts them in its settings. */
@Composable
internal fun FlymeTonesPage(contentPadding: PaddingValues, modifier: Modifier, open: (HyperGoSubPage) -> Unit) {
    val context = LocalContext.current
    val missing = missingPacks(RingKind.NOTICE.pack)
    if (missing.isNotEmpty()) {
        Box(modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.TopCenter) {
            FlymeFetch(missing, stringResource(RingKind.NOTICE.fetchTitle), stringResource(RingKind.NOTICE.fetchText), Modifier.widthIn(max = 480.dp))
        }
        return
    }
    val scope = rememberCoroutineScope()
    val toast = flymeToast()
    val sounds = remember { FlymeRings.all(context, RingKind.NOTICE) }
    var isAsked by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var vibrates by remember { mutableStateOf(true) }
    // Empty when the system has not loaded this part of HyperGO yet.
    var now by remember { mutableStateOf<Map<RingKind, RingBridge.Current>>(emptyMap()) }

    suspend fun ask() {
        now = withContext(Dispatchers.IO) { RingKind.TONES.mapNotNull { kind -> RingBridge.current(kind.place)?.let { kind to it } }.toMap() }
        isAsked = true
    }

    /** For all kinds, one after the other. [change] says whether it worked. */
    fun all(done: Int, change: (RingKind, RingBridge.Current) -> Boolean) {
        if (isBusy) return
        isBusy = true
        scope.launch {
            // The others may take after this one.
            val order = listOf(RingKind.NOTICE) + (RingKind.TONES - RingKind.NOTICE)
            val isDone = withContext(Dispatchers.IO) { order.map { kind -> now[kind]?.let { runCatching { change(kind, it) }.getOrDefault(false) } ?: false }.all { it } }
            ask()
            isBusy = false
            toast(if (isDone) done else R.string.fly_rings_failed, isDone)
        }
    }

    LifecycleResumeEffect(Unit) {
        vibrates = RingKind.NOTICE.vibrates(context)
        scope.launch { ask() }
        onPauseOrDispose { }
    }

    HyperGoPageList(contentPadding, modifier) {
        item("kinds") {
            if (!vibrates) FlymeGroup {
                FlymeAction(stringResource(R.string.fly_tones_still), stringResource(R.string.fly_tones_still_hint)) {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }
                }
            }
            FlymeSection(stringResource(if (isAsked && now.isEmpty()) R.string.fly_tones_reboot else R.string.fly_tones_own))
            FlymeGroup {
                for (kind in RingKind.TONES) FlymeAction(stringResource(kind.title), now[kind]?.let { nameOf(kind, it, sounds) }) { open(kind.page) }
            }
        }
        if (now.isNotEmpty()) item("all") {
            FlymeGroup {
                FlymeCommand(stringResource(R.string.fly_tones_standard), stringResource(R.string.fly_tones_standard_hint), enabled = !isBusy) {
                    all(R.string.fly_tones_standard_done) { kind, current ->
                        current.names(kind).first() == kind.standard || FlymeRings.use(context, FlymeRings.all(context, kind).first { it.name == kind.standard }, ALL, current)
                    }
                }
                FlymeCommand(stringResource(R.string.fly_rings_back), stringResource(R.string.fly_tones_back_hint),
                    enabled = !isBusy && now.any { (kind, current) -> FlymeRings.canGoBack(context, kind, current) }) {
                    all(R.string.fly_rings_back_done) { kind, current -> !FlymeRings.canGoBack(context, kind, current) || FlymeRings.goBack(context, kind, current) }
                }
            }
        }
    }
}

/** What stands below the name of a kind. */
@Composable
private fun nameOf(kind: RingKind, current: RingBridge.Current, sounds: List<FlymeRing>): String {
    val name = current.names(kind).first()
    return sounds.find { it.name == name }?.title
        ?: stringResource(if (kind == RingKind.MAIL && current.uris[0].isNullOrEmpty()) R.string.fly_tone_follow else R.string.fly_tone_system)
}
