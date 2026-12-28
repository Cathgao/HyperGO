package com.eggfine.hypergo.ui.screens.modules

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.tribute.FlymeAges
import kotlin.math.min

private enum class Show { AGES, COIN }

/** Remembers on this phone that the generations have been opened, and that their material should not be offered again. */
internal class AgesSeen(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("flyme_topic", Context.MODE_PRIVATE)
    var seen: Boolean
        get() = prefs.getBoolean("ages_seen", false)
        set(value) = prefs.edit().putBoolean("ages_seen", value).apply()
    var later: Boolean
        get() = prefs.getBoolean("fetch_later", false)
        set(value) = prefs.edit().putBoolean("fetch_later", value).apply()
}

/** The generations in front of a page that nobody has seen yet. */
@Composable
internal fun FirstAges(closed: () -> Unit) {
    val context = LocalContext.current
    var covered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { AgesSeen(context).seen = true }
    // The page comes in dark, so that nothing of it is seen before its time.
    if (!covered) Box(Modifier.fillMaxSize().background(Color.Black))
    TributeShow(Show.AGES, darken = 180, dark = { covered = true }, closed)
}

@Composable
internal fun FlymeTributeCard() {
    var show by remember { mutableStateOf<Show?>(null) }
    val dark = LocalIsDarkTheme.current
    val ink = if (dark) Color.White else Color(0xFF103A71)
    val tint = if (dark) Color(0xFF92DFFF) else Color(0xFF0877E6)
    val ages = stringResource(R.string.fly_ages)
    val coin = stringResource(R.string.fly_coin)
    val context = LocalContext.current
    val missing = missingPacks()
    var fetching by remember { mutableStateOf(false) }
    val open = {
        AgesSeen(context).seen = true
        show = Show.AGES
    }
    val launch = { if (missing.isEmpty()) open() else fetching = true }
    val backdrop = if (dark) listOf(Color(0xFF101D40), Color(0xFF18457F), Color(0xFF0B78BE))
        else listOf(Color(0xFFF0FAFF), Color(0xFFCDEEFF), Color(0xFF79C4FF))
    Box(
        Modifier.fillMaxWidth()
            .padding(horizontal = 16.dp).padding(bottom = 16.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.linearGradient(backdrop))
    ) {
        // The upper area is a single large target, separate from the two buttons.
        Column(Modifier.fillMaxWidth().clickable(onClickLabel = ages, onClick = launch)) {
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 16.dp, top = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1.35f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.fly_tribute), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = ink)
                    Wordmark(tint, Modifier.widthIn(max = 114.dp).fillMaxWidth())
                }
                Box(Modifier.weight(1f).height(92.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val r = 45.dp.toPx()
                        drawCircle(Brush.radialGradient(listOf(Color.White.copy(.72f), Color.Transparent),
                            center, r * 1.95f), r * 1.95f)
                        for (i in 0..2) drawCircle(Color.White.copy(.46f - i * .12f),
                            r * (1.04f + .42f * i), style = Stroke(.8.dp.toPx()))
                        glint(center + Offset(-r * .94f, -r * .44f), r * .11f, .94f)
                        glint(center + Offset(r * .92f, r * .45f), r * .15f, .90f)
                    }
                    Image(painterResource(R.drawable.flyme_balloon), null, Modifier.height(74.dp).aspectRatio(.85f))
                }
            }
            Spacer(Modifier.height(59.dp))
        }
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 14.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TributeAction(ages, ink, dark, launch) {
                Canvas(Modifier.size(18.dp)) {
                    drawCircle(tint.copy(.22f), size.width / 2)
                    drawCircle(tint, size.width * .24f)
                }
            }
            TributeAction(coin, ink, dark, { show = Show.COIN }) {
                Image(painterResource(R.drawable.flyme_coin_icon), null, Modifier.size(18.dp).clip(CircleShape))
            }
        }
    }
    if (fetching) FlymeFetchWindow(missing, stringResource(R.string.fly_fetch_title), stringResource(R.string.fly_fetch_text), back = { fetching = false })
    LaunchedEffect(missing.isEmpty()) {
        if (!fetching || missing.isNotEmpty()) return@LaunchedEffect
        fetching = false
        open()
    }
    show?.let { TributeShow(it, darken = if (it == Show.AGES) 420 else 160, dark = {}) { show = null } }
}

/** One of the two over everything else. It takes [darken] milliseconds until nothing of the page is left: [dark]. */
@Composable
private fun TributeShow(scene: Show, darken: Int, dark: () -> Unit, closed: () -> Unit) {
    var closing by remember(scene) { mutableStateOf(false) }
    Dialog(onDismissRequest = { closing = true }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val black = remember { Animatable(0f) }
        val reveal = remember { Animatable(0f) }
        var mounted by remember { mutableStateOf(false) }
        // Both draw into a surface of their own. It never comes or goes over a translucent window, and a black veil
        // also covers its very first picture.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        DisposableEffect(window) {
            window?.setWindowAnimations(0)
            window?.setDimAmount(0f)
            if (window != null) WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
            onDispose { }
        }
        LaunchedEffect(closing) {
            if (!closing) {
                black.animateTo(1f, tween(darken))
                dark()
                // Not before, or the page would move up in plain sight. Without the navigation bar the system would
                // explain the full screen first.
                if (scene == Show.AGES && window != null) WindowCompat.getInsetsController(window, window.decorView).run {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.statusBars())
                }
                mounted = true
                withFrameNanos { }
                reveal.animateTo(1f, tween(410))
            } else {
                // The line on top comes back while everything is still black, or the page would move down in plain sight.
                window?.let { WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.statusBars()) }
                if (mounted) {
                    reveal.animateTo(0f, tween(185))
                    mounted = false
                    withFrameNanos { }
                }
                black.animateTo(0f, tween(165, if (scene == Show.AGES) 180 else 0))
                closed()
            }
        }
        Box(Modifier.fillMaxSize()) {
            Canvas(Modifier.matchParentSize()) { drawRect(Color.Black, alpha = black.value) }
            if (!mounted) return@Box
            if (scene == Show.COIN) {
                FlymeCoin(closing)
                Box(
                    Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(12.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button) { closing = true },
                    contentAlignment = Alignment.Center
                ) { Icon(painterResource(R.drawable.flyme_ic_cancel), stringResource(R.string.close), Modifier.size(22.dp), Color.White) }
            } else FlymeAges { closing = true }
            Canvas(Modifier.matchParentSize()) { if (reveal.value < 1f) drawRect(Color.Black, alpha = 1f - reveal.value) }
        }
    }
}

@Composable
private fun TributeAction(label: String, ink: Color, dark: Boolean, action: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = action),
        contentAlignment = Alignment.Center) {
        Row(
            Modifier.background(Color.White.copy(if (dark) .14f else .72f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            icon()
            Text(label, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun Wordmark(tint: Color, modifier: Modifier) {
    Icon(painterResource(R.drawable.flyme_wordmark), "Flyme", modifier.aspectRatio(136f / 51), tint)
}

private fun DrawScope.glint(point: Offset, radius: Float, opacity: Float) {
    val light = Color.White.copy(opacity)
    drawLine(light, point - Offset(radius, 0f), point + Offset(radius, 0f), radius * .17f)
    drawLine(light, point - Offset(0f, radius), point + Offset(0f, radius), radius * .17f)
    drawCircle(light, radius * .24f, point)
}
