package com.eggfine.flymeui

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Short messages in the look of Flyme. [done] shows the tick in the middle of the screen. */
@Stable
class FlymeToasts {
    class Note(@StringRes val text: Int, val done: Boolean, val long: Boolean)

    var note by mutableStateOf<Note?>(null)
    fun show(@StringRes text: Int, done: Boolean = false, long: Boolean = false) { note = Note(text, done, long) }
}

val LocalFlymeToasts = staticCompositionLocalOf<FlymeToasts?> { null }

/** Falls back to the message of the system outside of a [FlymeScaffold]. */
@Composable
fun flymeToast(): (text: Int, done: Boolean) -> Unit {
    val toasts = LocalFlymeToasts.current
    val context = LocalContext.current
    return remember(toasts, context) {
        { text, done ->
            if (toasts != null) toasts.show(text, done, context.getText(text).length > 24)
            else Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }
}

private val Fade = CubicBezierEasing(.65f, 0f, .35f, 1f)
private val Grow = CubicBezierEasing(.3f, 1.15f, .3f, 1f)

@Composable
internal fun BoxScope.FlymeToastHost(toasts: FlymeToasts) {
    val note = toasts.note ?: return
    val c = LocalFlymeColors.current
    val fade = remember(note) { Animatable(0f) }
    val grow = remember(note) { Animatable(.8f) }
    LaunchedEffect(note) {
        val fading = if (note.done) 500 else 150
        coroutineScope {
            launch { fade.animateTo(1f, tween(fading, easing = Fade)) }
            launch { grow.animateTo(1f, tween(if (note.done) 0 else 200, easing = Grow)) }
        }
        delay(if (note.long) 3500 else 2000)
        fade.animateTo(0f, tween(fading, easing = Fade))
        if (toasts.note === note) toasts.note = null
    }
    val shape = RoundedCornerShape(if (note.done) 16.dp else 8.dp)
    val panel = Modifier.graphicsLayer {
        alpha = fade.value
        scaleX = grow.value
        scaleY = grow.value
        clip = false
    }.shadow(24.dp, shape, ambientColor = Color.Black.copy(.35f), spotColor = Color.Black.copy(.35f))
        .background(c.cardSurface, shape).border(.5.dp, c.divider, shape).semantics { liveRegion = LiveRegionMode.Polite }
    if (note.done) {
        val brand = LocalFlymeTones.current.onBrand
        Column(Modifier.align(Alignment.Center).then(panel).widthIn(min = 144.dp).padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(30.dp)) {
                drawCircle(c.accent)
                drawTick(brand)
            }
            Text(stringResource(note.text), Modifier.widthIn(max = 142.dp), color = c.primaryText, fontSize = 14.sp, lineHeight = 19.sp,
                fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
    } else {
        var single by remember(note) { mutableStateOf(true) }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 54.dp).then(panel)
            .widthIn(min = 128.dp).padding(horizontal = 18.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(note.text), Modifier.widthIn(max = 284.dp),
                color = if (c.isDark) Color.White else Color.Black, fontSize = 14.sp, lineHeight = 20.sp,
                fontWeight = FontWeight.Medium, textAlign = if (single) TextAlign.Center else TextAlign.Start,
                maxLines = 3, overflow = TextOverflow.Ellipsis, onTextLayout = { single = it.lineCount <= 1 })
        }
    }
}
