package com.eggfine.hypergo.ui.tribute

import android.animation.ValueAnimator
import android.graphics.BitmapFactory
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.AndroidEmbeddedExternalSurface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.AliveStage
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.designsystem.themeIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * All generations of Flyme. Each one opens like the first start of a Flyme phone, then the picture draws together into
 * a small phone on which its features can be tried out. A blue finger, as in the guides of Flyme, shows how.
 */
@Composable
internal fun FlymeAges(close: () -> Unit) {
    if (ValueAnimator.areAnimatorsEnabled()) AgesPlay(close) else AgesAtRest(close)
}

/** The page behind the phone, as the guides of Flyme have it by day and by night. */
private class Paper(val page: Color, val rim: Color, val ink: Color, val soft: Color)

private val DAY = Paper(Color(0xFFF7F8FA), Color(0xFFDDDEE4), Color(0xE6000000), Color(0x80000000))
private val NIGHT = Paper(Color(0xFF17171A), Color(0xFF3A3A40), Color(0xE6FFFFFF), Color(0x80FFFFFF))
private val ACCENT = Color(0xFF206CFF)

/** Where the small phone stands, in dp of the screen. */
private class Place(val wide: Boolean, val width: Float, val height: Float) {
    /** How many dp one length unit of the phone is. Large screens get a larger phone, not one with more on it. */
    val unit = if (wide) height * .94f / 817f else max(1f, width / 430f)
    val w = if (wide) 375f else width / unit
    val h = if (wide) 817f else height / unit
    val small = if (wide) .94f else min(.68f, (height - FOOT - HEAD) / height)
    val down = if (wide) 0f else height * (1 - small) / 2 - FOOT
    val middle get() = height / 2 + down

    companion object {
        const val FOOT = 72f
        const val HEAD = 186f
        const val CORNER = 38f
    }
}

@Composable
private fun AgesPlay(close: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current.density
    val paper = if (LocalIsDarkTheme.current) NIGHT else DAY
    val scope = rememberCoroutineScope()
    val stage = remember { AliveStage(context, endless = true) }
    val sound = remember { AgeSound(context) }
    val size = remember { mutableStateOf(IntSize.Zero) }
    val backdrop = remember {
        AliveBackdrop(stage, scope) { era ->
            // Three quarters of the screen's own points are enough for soft pictures.
            val wide = size.value.width * 3 / 4
            val high = size.value.height * 3 / 4
            if (wide <= 0 || high <= 0) null else withContext(Dispatchers.Default) { Stills.paint(era, wide, high, 375f, 375f * high / wide) }
        }
    }
    val show = remember {
        AgeShow(scope, backdrop, { sound.play(it) }) { view.performHapticFeedback(it.haptic) }
    }
    val icons by produceState(emptyMap<String, ImageBitmap>()) { value = withContext(Dispatchers.IO) { runCatching { ageIcons(context) }.getOrDefault(emptyMap()) } }
    show.icons = icons
    show.texts = mapOf(R.string.fly_aicy to stringResource(R.string.fly_aicy))
    var resumed by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            sound.release()
            stage.release()
        }
    }
    LifecycleResumeEffect(Unit) {
        resumed = true
        backdrop.awake(true)
        sound.resume()
        onPauseOrDispose {
            resumed = false
            backdrop.awake(false)
            sound.pause()
        }
    }
    LaunchedEffect(resumed) { if (resumed) show.run() }
    val shown = (show.cue as? Cue.Open)?.age ?: (show.cue as? Cue.Try)?.age
    LaunchedEffect(shown) {
        // While one generation is on the screen, the icons of the next one are made ready.
        if (shown != null) withContext(Dispatchers.Default) { for (i in listOf(shown, shown + 1)) AGES.getOrNull(i)?.era?.number?.takeIf { it > 0 }?.let(AgeIcons::warm) }
    }
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(resumed) {
        var last = 0L
        while (resumed) withFrameNanos {
            // Only what moves on its own is drawn again.
            if (last != 0L && (show.dot.value > 0f || show.flow.value > 0f || show.trick?.breathes == true)) clock.floatValue += ((it - last) / 1e9f).coerceAtMost(.05f)
            last = it
        }
    }
    val large = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(large.density, large.fontScale.coerceAtMost(1.15f))) {
        BoxWithConstraints(Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { show.next() } }) {
            val place = remember(maxWidth, maxHeight) { Place(maxWidth.value > maxHeight.value * .72f, maxWidth.value, maxHeight.value) }
            show.width = place.w
            show.height = place.h
            Canvas(Modifier.matchParentSize()) {
                val t = show.phone.value
                // A whole screen of picture hides the page, so it is there as soon as the picture draws back.
                drawRect(if (place.wide) lerp(Color.Black, paper.page, t) else paper.page)
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Phone(show, place, stage, backdrop, size, clock, Modifier.align(Alignment.Center))
                Canvas(Modifier.matchParentSize()) { if (show.phone.value > 0f) rim(place, show.phone.value, paper.rim) }
                AgeIndex(show, place, paper, { sound.play(Tone.WHEEL) }, Modifier.align(AbsoluteAlignment.TopRight))
            }
            Titles(show, place, paper)
            Steps(show, place, paper)
            Farewell(show, place)
            CloseButton(Modifier.align(Alignment.TopEnd), { lerp(if (show.dark) Color.Black.copy(.5f) else Color.White.copy(.55f), paper.soft, show.phone.value) }, close)
        }
    }
}

private val Feel.haptic get() = when (this) {
    Feel.TICK -> HapticFeedbackConstants.CLOCK_TICK
    Feel.TAP -> HapticFeedbackConstants.VIRTUAL_KEY
    Feel.PRESS -> HapticFeedbackConstants.LONG_PRESS
    Feel.DONE -> HapticFeedbackConstants.CONFIRM
}

private fun ageIcons(context: android.content.Context): Map<String, ImageBitmap> {
    AgeIcons.load(context)
    AgeIcons.warm(1)
    return themeIcons(context, Eras.bundled.toSet())
        .mapNotNull { (name, data) -> BitmapFactory.decodeByteArray(data, 0, data.size)?.let { name to it.asImageBitmap() } }.toMap()
}

/** The flat grey edge that every phone has in the guides of Flyme. */
private fun DrawScope.rim(place: Place, t: Float, color: Color) {
    val scale = 1f + (place.small - 1f) * t
    val size = Size(place.w, place.h) * (place.unit * scale * density)
    val line = 6.dp.toPx()
    val grow = line / 2 - 1.5.dp.toPx()
    val mid = Offset(center.x, center.y + place.down * t * density)
    drawRoundRect(color, mid - Offset(size.width / 2 + grow, size.height / 2 + grow), Size(size.width + 2 * grow, size.height + 2 * grow),
        CornerRadius((Place.CORNER * t).dp.toPx() + grow), Stroke(line), t)
}

@Composable
private fun Phone(show: AgeShow, place: Place, stage: AliveStage, backdrop: AliveBackdrop, pixels: MutableState<IntSize>, clock: FloatState, modifier: Modifier) {
    val density = LocalDensity.current.density
    val flyme = painterResource(R.drawable.flyme_wordmark)
    val aios = painterResource(R.drawable.flyme_aios)
    val round = remember(place) { derivedStateOf { RoundedCornerShape((Place.CORNER * show.phone.value / (1f + (place.small - 1f) * show.phone.value)).dp) } }
    val cue = show.cue
    val about = when (cue) {
        Cue.Dot -> stringResource(R.string.fly_dot_touch)
        Cue.Rest -> stringResource(R.string.fly_dot_again)
        is Cue.Open -> AGES[cue.age].name
        is Cue.Try -> AGES[cue.age].asks[cue.step].let { stringResource(it.title) + ", " + stringResource(it.more) }
        Cue.Back -> "Flyme"
    }
    Box(modifier.requiredSize((place.w * place.unit).dp, (place.h * place.unit).dp).onSizeChanged { pixels.value = it }.graphicsLayer {
        val t = show.phone.value
        scaleX = 1f + (place.small - 1f) * t
        scaleY = scaleX
        translationY = place.down * t * density
        clip = t > 0f || place.wide
        shape = round.value
    }.background(Color.Black).pointerInput(place) {
        val one = density * place.unit
        awaitEachGesture {
            val first = awaitFirstDown()
            first.consume()
            val played = show.down(first.position.x / one, first.position.y / one)
            var apart = 0f
            while (true) {
                val changes = awaitPointerEvent().changes
                val held = changes.filter { it.pressed }
                if (held.size >= 2 || apart > 0f) {
                    // From the second finger on it is a pinch, until one of them leaves.
                    changes.forEach { it.consume() }
                    val now = if (held.size >= 2) (held[0].position - held[1].position).getDistance() else 0f
                    if (apart == 0f) apart = now.coerceAtLeast(1f)
                    if (held.size >= 2) { if (played) show.pinch(now / apart); continue }
                    if (played) show.release()
                    while (awaitPointerEvent().changes.also { all -> all.forEach { it.consume() } }.any { it.pressed }) Unit
                    break
                }
                val change = changes.firstOrNull { it.id == first.id }
                if (change == null) { if (played) show.up(first.position.x / one, first.position.y / one); break }
                val x = change.position.x / one
                val y = change.position.y / one
                val lifted = change.changedToUp()
                change.consume()
                if (lifted) { if (played) show.up(x, y); break }
                if (played) show.move(x, y)
            }
        }
    }.semantics {
        contentDescription = about
        onClick { show.next(); true }
    }) {
        AndroidEmbeddedExternalSurface(Modifier.fillMaxSize(), isOpaque = true) {
            onSurface { surface, width, height ->
                stage.attach(surface, width, height)
                surface.onChanged { w, h -> stage.resize(w, h) }
                surface.onDestroyed { stage.detach() }
            }
        }
        backdrop.stills?.let { stills ->
            Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black) }
            Canvas(Modifier.fillMaxSize().graphicsLayer {
                alpha = backdrop.light.value
                scaleX = backdrop.near.value
                scaleY = scaleX
            }) {
                val all = IntSize(size.width.roundToInt(), size.height.roundToInt())
                val open = backdrop.home.value
                if (open < 1f) drawImage(stills.lock, dstSize = all, filterQuality = FilterQuality.Medium)
                if (open > 0f) drawImage(stills.home, dstSize = all, alpha = open, filterQuality = FilterQuality.Medium)
            }
        }
        Canvas(Modifier.fillMaxSize()) { withTransform({ scale(density * place.unit, density * place.unit, Offset.Zero) }) { colours(show, place, clock.floatValue) } }
        Canvas(Modifier.fillMaxSize()) { drawRect(Color.Black, alpha = show.veil.value) }
        Canvas(Modifier.fillMaxSize()) { withTransform({ scale(density * place.unit, density * place.unit, Offset.Zero) }) { opening(show, place, flyme, aios, backdrop.stills != null) } }
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            alpha = show.content.value
            scaleX = .97f + .03f * show.content.value
            scaleY = scaleX
        }) {
            val trick = show.trick ?: return@Canvas
            withTransform({ scale(density * place.unit, density * place.unit, Offset.Zero) }) {
                with(trick) { draw(if (breathes) clock.floatValue else 0f) }
                finger(show.hand)
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            if (show.dot.value > 0f) withTransform({ scale(density * place.unit, density * place.unit, Offset.Zero) }) {
                breathingDot(Offset(place.w / 2, place.h - 92f), clock.floatValue, show.dot.value, show.press.value)
            }
        }
    }
}

/** The blue finger of the guides: a dot, a pale ring, and where it came from. */
private fun DrawScope.finger(hand: Hand) {
    val v = hand.shown.value
    if (v <= 0f) return
    val at = hand.following ?: hand.place.value
    hand.twin?.let { middle ->
        for (p in listOf(at, middle * 2f - at)) touch(p, v)
        return
    }
    val back = hand.start - at
    val length = back.getDistance()
    if (hand.following == null && length > 6f) {
        val reach = min(length, 128f)
        val turn = Math.toDegrees(kotlin.math.atan2(back.y, back.x).toDouble()).toFloat()
        withTransform({ rotate(turn, at) }) {
            drawRoundRect(Brush.horizontalGradient(listOf(FINGER.copy(.30f * v), FINGER.copy(0f)), at.x, at.x + reach + 22f), at - Offset(22f, 22f), Size(reach + 44f, 44f), CornerRadius(22f))
        }
    }
    touch(at, v)
}

private fun DrawScope.touch(at: Offset, v: Float) {
    drawCircle(FINGER.copy(.22f * v), 24f - 2f * v, at)
    drawCircle(Color.White.copy(.9f * v), 16.5f, at)
    drawCircle(FINGER.copy(v), 14.5f, at)
}

/** Two colours of a generation, melting into those of the next. */
private fun DrawScope.colours(show: AgeShow, place: Place, clock: Float) {
    val v = show.flow.value
    if (v <= 0f) return
    val at = show.count.value.coerceIn(0f, AGES.lastIndex.toFloat())
    val i = floor(at).toInt().coerceAtMost(AGES.lastIndex - 1)
    val from = lerp(Color(AGES[i].from), Color(AGES[i + 1].from), at - i)
    val to = lerp(Color(AGES[i].to), Color(AGES[i + 1].to), at - i)
    val size = Size(place.w, place.h)
    drawRect(Brush.linearGradient(listOf(from, lerp(from, to, .45f)), Offset.Zero, Offset(place.w, place.h)), Offset.Zero, size, v)
    val turn = clock * .5f + at * .8f
    val one = Offset(place.w * (.72f + .34f * kotlin.math.cos(turn)), place.h * (.80f + .16f * kotlin.math.sin(turn * 1.3f)))
    drawRect(Brush.radialGradient(listOf(to.copy(.95f), to.copy(.5f), to.copy(0f)), one, place.h * .52f), Offset.Zero, size, v)
    val two = Offset(place.w * (.16f - .3f * kotlin.math.sin(turn)), place.h * (.18f + .12f * kotlin.math.cos(turn)))
    drawRect(Brush.radialGradient(listOf(lerp(from, Color.Black, .35f).copy(.7f), Color.Transparent), two, place.h * .45f), Offset.Zero, size, v)
}

/** The numeral over the name. Both have the sizes and places of the opening film. */
private fun DrawScope.opening(show: AgeShow, place: Place, flyme: Painter, aios: Painter, still: Boolean) {
    val v = show.mark.value
    if (v <= 0f) return
    val w = place.w
    // On the light picture the writing keeps to the part without circles, where its clock was.
    val lifted = AGES[show.count.value.toInt().coerceIn(AGES.indices)].era.dark && show.flow.value <= 0f
    val h = place.h
    val rise = show.rise.value
    val at = show.count.value
    val running = show.flow.value > 0f
    val age = AGES[at.toInt().coerceIn(AGES.indices)]
    val name = if (age.aios && !running) aios else flyme
    val ink = if (age.era.dark && !running) Color(0xFF1C2A3A) else Color.White
    // The writing stands on pictures that were not made for it.
    if (still && !running && !age.era.dark) drawRect(Color.Black, Offset.Zero, Size(w, h), alpha = .20f * v)
    val ratio = name.intrinsicSize.width / name.intrinsicSize.height
    // The room for the star lies above the letters.
    val lift = if (age.aios && !running) .11f else 0f
    val large = if (age.aios) w * .65f else w * .36f
    val small = if (age.aios && !running) w * .41f else w * .25f
    val width = large + (small - large) * rise
    val middle = h * (.489f + (.575f - .489f) * rise)
    val height = width / ratio
    // In real pixels, or the letters would be drawn small and then stretched.
    val one = density * place.unit
    withTransform({ if (lifted) translate(0f, -h * .235f); translate(w / 2 - width / 2, middle - height * (.5f + lift)); scale(1f / one, 1f / one, Offset.Zero) }) {
        with(name) { draw(Size(width * one, height * one), v, ColorFilter.tint(ink)) }
    }
    val digits = w * .315f / .72f
    fun numeral(text: String, shift: Float, alpha: Float) {
        if (alpha <= .01f) return
        drawIntoCanvas { it.nativeCanvas.drawText(text, w / 2, h * (if (lifted) .259f else .494f) + shift, Pens.of(Pens.light, digits, ink.copy(alpha.coerceIn(0f, 1f)))) }
    }
    if (running) {
        for (i in floor(at).toInt()..floor(at).toInt() + 1) if (i in AGES.indices) {
            val off = i - at
            numeral((i + 1).toString(), off * digits * .62f, v * (1f - abs(off) * 1.25f))
        }
    } else age.mark?.let { numeral(it, (1f - rise) * h * .02f, v * ((rise - .35f) / .65f).coerceIn(0f, 1f)) }
    val year = AGES[Math.round(at).coerceIn(AGES.indices)].year.toString()
    drawIntoCanvas { it.nativeCanvas.drawText(if (running) year else show.caption(age), w / 2, middle + height * .5f + 34f - if (lifted) h * .235f else 0f,
        Pens.of(Pens.medium, 15f, ink.copy(.76f * v * (if (age.mark == null) 1f else ((rise - .5f) * 2f).coerceIn(0f, 1f))))) }
}

/** The year, and the idea behind that generation where it had a name. */
private fun AgeShow.caption(age: Age) = age.year.toString() + (age.word?.let { "\u2003" + captions[it].orEmpty() } ?: "")

@Composable
private fun BoxScope.Titles(show: AgeShow, place: Place, paper: Paper) {
    val now = show.cue as? Cue.Try
    var kept by remember { mutableStateOf(now) }
    if (now != null) kept = now
    show.captions = AGES.mapNotNull { it.word }.associateWith { stringResource(it) }
    val top = with(LocalDensity.current) { WindowInsets.displayCutout.getTop(this).toDp() }.coerceAtLeast(20.dp)
    // In between the cutout and the phone, or beside the phone where there is more room.
    val room = place.middle - place.h * place.unit * place.small / 2
    val beside = (place.width - place.w * place.unit * place.small) / 2
    val box = if (place.wide) Modifier.align(Alignment.CenterStart).width((beside - 24f).coerceAtLeast(60f).dp).padding(start = 32.dp)
        else Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = top).height((room - top.value - 10f).coerceAtLeast(60f).dp)
    Box(box.graphicsLayer { alpha = ((show.phone.value - .4f) / .6f).coerceIn(0f, 1f) * (if (show.cue is Cue.Try) 1f else show.content.value) },
        contentAlignment = Alignment.Center) {
        AnimatedContent(kept, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, transitionSpec = {
            (fadeIn(tween(360, 160, Even)) + slideInVertically(tween(520, 160, Arrive)) { it / 7 }) togetherWith fadeOut(tween(180, easing = Even))
        }, contentAlignment = Alignment.Center, label = "title") { at ->
            if (at == null) return@AnimatedContent
            val age = AGES[at.age]
            val ask = age.asks[at.step]
            Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(age.name + "\u2003" + age.year, color = ACCENT, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                Text(stringResource(ask.title), Modifier.padding(top = 6.dp), color = paper.ink, fontSize = 21.sp, lineHeight = 28.sp,
                    fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                Text(stringResource(ask.more), Modifier.padding(top = 5.dp), color = paper.soft, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

/** How many features this generation shows, and which one it is at. */
@Composable
private fun BoxScope.Steps(show: AgeShow, place: Place, paper: Paper) {
    val now = show.cue as? Cue.Try ?: return
    val count = AGES[now.age].asks.size
    // A low screen has no room for them under the phone.
    if (count < 2 || place.wide) return
    Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp).graphicsLayer { alpha = show.phone.value },
        horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        repeat(count) {
            val on by animateFloatAsState(if (it == now.step) 1f else 0f, tween(280, easing = Even), label = "step")
            Box(Modifier.size((6 + 10 * on).dp, 6.dp).background(lerp(paper.soft.copy(.22f), ACCENT, on), CircleShape))
        }
    }
}

/** The side index of Flyme, with generations in place of letters. A tick for each, and the chosen one in large. */
@Composable
private fun AgeIndex(show: AgeShow, place: Place, paper: Paper, step: () -> Unit, modifier: Modifier) {
    val view = LocalView.current
    val pitch = min(30f, place.h * place.unit * place.small / (AGES.size + 4))
    val length = pitch * AGES.size
    val now = when (val cue = show.cue) {
        is Cue.Open -> cue.age
        is Cue.Try -> cue.age
        else -> -1
    }
    var chosen by remember { mutableIntStateOf(-1) }
    val drag by animateFloatAsState(if (chosen >= 0) 1f else 0f, tween(180, easing = Even), label = "bubble")
    var seen by remember { mutableIntStateOf(0) }
    if (chosen >= 0) seen = chosen
    val top = place.middle - length / 2 - 12f
    if (show.phone.value < .5f && now < 0) return
    Canvas(modifier.padding(top = top.coerceAtLeast(0f).dp).size(168.dp, (length + 24f).dp).graphicsLayer { alpha = ((show.phone.value - .5f) * 2f).coerceIn(0f, 1f) }) {
        val x = size.width - 24.dp.toPx()
        AGES.indices.forEach { i ->
            val y = (12f + (i + .5f) * pitch).dp.toPx()
            val on = i == if (chosen >= 0) chosen else now
            drawIntoCanvas {
                val pen = Pens.of(Pens.medium, (if (on) 14f else 12f).dp.toPx(), if (on) ACCENT else paper.soft.copy(.42f))
                it.nativeCanvas.drawText((i + 1).toString(), x, y - (pen.ascent() + pen.descent()) / 2, pen)
            }
        }
        if (drag > 0f) {
            val at = Offset(x - 74.dp.toPx(), (12f + (seen + .5f) * pitch).dp.toPx())
            drawCircle(Color.Black, 27.dp.toPx() * (.8f + .2f * drag), at, .62f * drag)
            drawIntoCanvas {
                val pen = Pens.of(Pens.medium, 28.dp.toPx(), Color.White.copy(drag))
                it.nativeCanvas.drawText((seen + 1).toString(), at.x, at.y - (pen.ascent() + pen.descent()) / 2, pen)
            }
        }
    }
    Box(modifier.padding(top = top.coerceAtLeast(0f).dp).size(48.dp, (length + 24f).dp).systemGestureExclusion().pointerInput(pitch) {
        awaitEachGesture {
            fun at(y: Float) = ageAt(y / density, size.height / density / 2, pitch)
            val first = awaitFirstDown()
            first.consume()
            if (show.phone.value < .5f) return@awaitEachGesture
            chosen = at(first.position.y)
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            step()
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == first.id }
                if (change == null) { chosen = -1; break }
                if (change.changedToUp()) {
                    change.consume()
                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    show.go(Cue.Open(chosen))
                    chosen = -1
                    break
                }
                change.consume()
                val i = at(change.position.y)
                if (i != chosen) { chosen = i; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); step() }
            }
        }
    })
}

/** The two halves of the last sentence: one while the years run back, one beside the dot. */
@Composable
private fun BoxScope.Farewell(show: AgeShow, place: Place) {
    val message = stringResource(R.string.fly_tribute_message)
    val cut = message.indexOfFirst { it == '，' || it == '\n' }
    val first = if (cut < 0) "" else message.substring(0, cut).trimEnd(',', '،', '、')
    val second = message.substring(cut + 1).trim()
    val inside = Modifier.widthIn(max = (place.w * place.unit).dp).padding(horizontal = 32.dp)
    Text(first, inside.align(Alignment.TopCenter).padding(top = (place.height * .70f).dp).graphicsLayer { alpha = show.words.value }, color = Color.White, fontSize = 20.sp, lineHeight = 30.sp,
        fontWeight = FontWeight.Medium, letterSpacing = 1.sp, textAlign = TextAlign.Center)
    Column(inside.align(Alignment.TopCenter).padding(top = (place.height * .36f).dp).graphicsLayer {
        alpha = show.last.value
        translationY = (1f - show.last.value) * 14.dp.toPx()
    }, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(painterResource(R.drawable.flyme_wordmark), null, Modifier.width(150.dp).aspectRatio(136f / 51), Color.White)
        Text(second, Modifier.padding(top = 30.dp), color = Color.White, fontSize = 20.sp, lineHeight = 30.sp,
            fontWeight = FontWeight.Medium, letterSpacing = 1.sp, textAlign = TextAlign.Center)
    }
    val ask = if (show.cue == Cue.Rest) R.string.fly_dot_again else R.string.fly_dot_touch
    val asking by animateFloatAsState(if (show.hint) 1f else 0f, tween(if (show.hint) 900 else 200, if (show.hint) 1500 else 0, Even), label = "hint")
    Text(stringResource(ask), inside.align(Alignment.BottomCenter).padding(bottom = 146.dp).alpha(asking), color = Color.White.copy(.6f),
        fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center)
}

@Composable
private fun CloseButton(modifier: Modifier, tint: () -> Color, close: () -> Unit) {
    Box(modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(top = 14.dp, end = 6.dp).size(48.dp).clip(CircleShape)
        .clickable(role = Role.Button, onClick = close), contentAlignment = Alignment.Center) {
        Icon(painterResource(R.drawable.flyme_ic_cancel), stringResource(R.string.close), Modifier.size(20.dp), tint())
    }
}

/** For phones without animations: everything to read at once. */
@Composable
private fun AgesAtRest(close: () -> Unit) {
    val paper = if (LocalIsDarkTheme.current) NIGHT else DAY
    Box(Modifier.fillMaxSize().background(paper.page)) {
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 28.dp, vertical = 56.dp)) {
            Icon(painterResource(R.drawable.flyme_wordmark), "Flyme", Modifier.width(128.dp).aspectRatio(136f / 51), ACCENT)
            AGES.forEach { age ->
                Text(age.name + "\u2003" + age.year, Modifier.padding(top = 30.dp), color = ACCENT, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium)
                age.asks.forEach { ask ->
                    Text(stringResource(ask.title), Modifier.padding(top = 10.dp), color = paper.ink, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium)
                    Text(stringResource(ask.more), Modifier.padding(top = 2.dp), color = paper.soft, fontSize = 14.sp, lineHeight = 20.sp)
                }
            }
            Text(stringResource(R.string.fly_tribute_message), Modifier.padding(top = 40.dp), color = paper.ink, fontSize = 17.sp, lineHeight = 27.sp, fontWeight = FontWeight.Medium)
        }
        CloseButton(Modifier.align(Alignment.TopEnd), { paper.soft }, close)
    }
}
