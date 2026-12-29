package com.eggfine.hypergo.ui.designsystem

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.AdaptiveIconDrawable
import android.icu.text.AlphabeticIndex
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.core.graphics.drawable.toBitmap
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.FlymePack
import com.eggfine.hypergo.data.InstalledApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.zip.ZipFile
import kotlin.math.min

/**
 * The LitePopup of Flyme Settings: a control title bar over an indexed list, rounded at the top. A pull at the
 * top of the list or on the title takes the window along.
 */
@Composable
internal fun FlymePickerWindow(show: Boolean, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val tones = LocalFlymeTones.current
    val scope = rememberCoroutineScope()
    val away = remember { Animatable(1f) }
    val shade = remember { Animatable(0f) }
    var height by remember { mutableIntStateOf(1) }
    val limit = with(LocalDensity.current) { 60.dp.toPx() }
    val close by rememberUpdatedState(dismiss)
    val pull = remember(limit) {
        object : NestedScrollConnection {
            fun move(y: Float) { scope.launch { away.snapTo((away.value + y / height).coerceAtLeast(0f)) } }
            fun settle(speed: Float) {
                if (away.value * height > limit || speed > limit * 10f) close()
                else scope.launch { away.animateTo(0f, spring(.88f, 340f), -speed / height) }
            }
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y >= 0f || away.value <= 0f) return Offset.Zero
                val back = available.y.coerceAtLeast(-away.value * height)
                move(back)
                return Offset(0f, back)
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                move(available.y)
                return Offset(0f, available.y)
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (away.value <= 0f) return Velocity.Zero
                settle(available.y)
                return available
            }
        }
    }
    FlymeWindow(show, dismiss,
        enter = {
            coroutineScope {
                launch { shade.animateTo(1f, tween(100, easing = ShadeCurve)) }
                away.animateTo(0f, spring(.88f, 340f))
            }
        },
        leave = {
            coroutineScope {
                launch { shade.animateTo(0f, tween(300, easing = ShadeCurve)) }
                away.animateTo(1f, spring(.93f, 400f, .002f))
            }
        }
    ) {
        FlymeScrim(tones.pickerDim, { shade.value }, dismiss)
        Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 16.dp), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .widthIn(max = 580.dp).fillMaxSize().onSizeChanged { height = it.height.coerceAtLeast(1) }
                    .graphicsLayer { translationY = size.height * away.value }
                    .background(tones.picker, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                    .nestedScroll(pull)
                    .draggable(rememberDraggableState { pull.move(it) }, Orientation.Vertical, onDragStopped = { pull.settle(it) })
                    .pointerInput(Unit) {}.navigationBarsPadding().imePadding(),
                content = content
            )
        }
    }
}

private val ShadeCurve = CubicBezierEasing(.33f, 0f, .67f, 1f)

/** Several may be ticked: a ring that fills with the accent. */
@Composable
internal fun FlymeCheck(checked: Boolean, modifier: Modifier = Modifier) {
    val c = LocalHyperGoColors.current
    val tones = LocalFlymeTones.current
    Canvas(modifier.size(24.dp)) {
        if (checked) {
            drawCircle(c.accent, size.minDimension * 11 / 24)
            drawTick(tones.onBrand)
        } else drawCircle(tones.ring, size.minDimension * 10 / 24, style = Stroke(size.minDimension / 12))
    }
}

/** The tick of Flyme inside a round mark that fills the canvas. */
internal fun DrawScope.drawTick(ink: Color) {
    val unit = size.minDimension / 24f
    drawPath(Path().apply { moveTo(6.6f * unit, 12.2f * unit); lineTo(10.2f * unit, 15.8f * unit); lineTo(17.4f * unit, 8.6f * unit) },
        ink, style = Stroke(1.7f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private data class AppGroup(val name: String, val apps: List<InstalledApp>)

private fun groupApps(apps: List<InstalledApp>, current: List<String>): List<AppGroup> {
    val alphabet = AlphabeticIndex<Any>(Locale.SIMPLIFIED_CHINESE).addLabels(Locale.ENGLISH).buildImmutableIndex()
    val pinned = current.toSet()
    return apps.groupBy { app ->
        if (app.packageName in pinned) "★"
        else {
            val index = alphabet.getBucketIndex(app.label)
            alphabet.getBucket(index)?.label?.takeIf { it.length == 1 && it[0] in 'A'..'Z' } ?: "#"
        }
    }.map { AppGroup(it.key, it.value) }.sortedBy { when (it.name) { "★" -> 0; "#" -> 99; else -> it.name[0].code } }
}

/** The icons that Flyme drew for these packages, still compressed. There are none before they have been downloaded. */
internal fun themeIcons(context: Context, wanted: Set<String>): Map<String, ByteArray> {
    if (!FlymePack.ICONS.isHere(context)) return emptyMap()
    return ZipFile(FlymePack.ICONS.home(context)).use { zip ->
        wanted.mapNotNull(zip::getEntry).associate { entry -> entry.name to zip.getInputStream(entry).use { it.readBytes() } }
    }
}

@Composable
internal fun ColumnScope.FlymePickerContent(
    title: String, initial: List<String>, loading: Boolean, apps: List<InstalledApp>, multiple: Boolean,
    onManual: (List<String>) -> Unit, cancel: () -> Unit, confirm: (List<String>) -> Unit
) {
    val c = LocalHyperGoColors.current
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    var selected by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    val list = rememberLazyListState()
    val grouped by produceState<List<AppGroup>?>(null, apps, loading) {
        if (!loading) value = withContext(Dispatchers.Default) { groupApps(apps, initial) }
    }
    val icons by produceState(emptyMap<String, ByteArray>(), apps) {
        if (apps.isNotEmpty()) value = withContext(Dispatchers.IO) {
            runCatching { themeIcons(ctx, apps.mapTo(hashSetOf()) { it.packageName }) }.getOrDefault(emptyMap())
        }
    }
    val filtered = remember(grouped, query) {
        val key = query.trim()
        if (key.isEmpty()) grouped.orEmpty() else grouped.orEmpty().mapNotNull { group ->
            val hits = group.apps.filter { it.label.contains(key, true) || it.packageName.contains(key, true) }
            if (hits.isEmpty()) null else AppGroup(group.name, hits)
        }
    }
    val duplicates = remember(apps) { apps.groupingBy { it.label }.eachCount().filterValues { it > 1 }.keys }
    LaunchedEffect(query) { list.scrollToItem(0) }
    val tones = LocalFlymeTones.current
    FlymePickerBar(if (multiple && selected.isNotEmpty()) stringResource(R.string.apps_selected, selected.size) else title,
        cancel, multiple || selected.isNotEmpty() || initial.isNotEmpty()) { confirm(selected) }
    FlymeSearchField(query, { query = it }, { focus.clearFocus() })
    val rail = query.isBlank() && filtered.size > 1
    Box(Modifier.fillMaxWidth().weight(1f)) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 64.dp)) {
            filtered.forEach { group ->
                item(key = "letter:${group.name}") {
                    Box(Modifier.padding(start = 16.dp, top = 16.dp, bottom = 16.dp)
                        .size(18.dp).background(tones.mark, CircleShape), contentAlignment = Alignment.Center) {
                        Text(group.name, fontSize = 11.sp, lineHeight = 13.sp, color = Color.White)
                    }
                }
                items(group.apps, key = { it.packageName }) { app ->
                    val pkg = app.packageName
                    val checked = pkg in selected
                    val choose = {
                        selected = when {
                            checked -> selected - pkg
                            multiple -> selected + pkg
                            else -> listOf(pkg)
                        }
                    }
                    val interaction = if (multiple) Modifier.toggleable(checked, role = Role.Checkbox) { choose() }
                        else Modifier.selectable(checked, role = Role.RadioButton, onClick = choose)
                    Row(Modifier.fillMaxWidth().heightIn(min = 74.dp).then(interaction)
                        .padding(start = 16.dp, end = 28.dp, top = 16.dp, bottom = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        FlymeAppIcon(pkg, icons[pkg])
                        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                            Text(app.label, color = c.primaryText, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (app.label in duplicates || query.isNotBlank() || app.label == stringResource(R.string.app_not_found_on_phone)) {
                                Text(pkg, color = c.secondaryText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (multiple) FlymeCheck(checked)
                        else Box(Modifier.size(24.dp)) {
                            if (checked) Icon(painterResource(R.drawable.flyme_single_choice), null, tint = c.accent)
                        }
                    }
                }
            }
            if (!loading && grouped != null) item(key = "manual") {
                FlymeCommand(stringResource(R.string.enter_package_name)) { onManual(selected) }
            }
        }
        if (loading || grouped == null) FlymeLoading(Modifier.align(Alignment.Center))
        else if (filtered.isEmpty()) BoxWithConstraints(Modifier.matchParentSize()) {
            Text(stringResource(R.string.no_matching_apps), Modifier.align(Alignment.TopCenter).padding(top = maxHeight * .48f).widthIn(max = 256.dp),
                color = c.primaryText, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
        }
        if (rail) AlphabetRail(filtered, list)
    }
}

/** The control title bar of a LitePopup. */
@Composable
internal fun FlymePickerBar(
    title: String, cancel: () -> Unit, enabled: Boolean, ok: String = stringResource(R.string.ok), confirm: () -> Unit
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        PickerBarText(stringResource(R.string.cancel), true, cancel)
        Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium,
            color = LocalHyperGoColors.current.primaryText, maxLines = 2, overflow = TextOverflow.Ellipsis)
        PickerBarText(ok, enabled, confirm)
    }
}

@Composable
private fun PickerBarText(text: String, enabled: Boolean, click: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hold by rememberFlymeHold(source)
    Text(text, Modifier.graphicsLayer { alpha = 1f - .12f * hold }
        .clickable(source, null, enabled, role = Role.Button, onClick = click).padding(horizontal = 12.dp, vertical = 14.dp),
        fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium,
        color = if (enabled) LocalHyperGoColors.current.accent else LocalFlymeTones.current.hint)
}

/** mc_search_layout: a 38 dp field in a 64 dp strip. */
@Composable
internal fun FlymeSearchField(query: String, change: (String) -> Unit, search: () -> Unit) {
    val c = LocalHyperGoColors.current
    val tones = LocalFlymeTones.current
    Box(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth().heightIn(min = 38.dp).background(tones.track, RoundedCornerShape(8.dp))
            .padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.flyme_ic_search), null, Modifier.size(18.dp), tones.strong)
            Spacer(Modifier.width(5.dp))
            BasicTextField(query, change, Modifier.weight(1f).padding(vertical = 8.dp),
                textStyle = TextStyle(color = c.primaryText, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium),
                singleLine = true, cursorBrush = SolidColor(c.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onSearch = { search() }),
                decorationBox = { field ->
                    Box {
                        if (query.isEmpty()) Text(stringResource(R.string.search_apps), fontSize = 15.sp, lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = tones.strong)
                        field()
                    }
                })
            if (query.isEmpty()) Spacer(Modifier.width(31.dp))
            else Box(Modifier.size(38.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { change("") },
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.flyme_ic_cancel), stringResource(R.string.clear),
                    Modifier.size(16.dp).background(tones.strong, CircleShape).padding(3.dp), Color.White)
            }
        }
    }
}

/** Letters at the edge. While they are touched the letter under the finger shows large beside them. */
@Composable
private fun BoxScope.AlphabetRail(groups: List<AppGroup>, list: LazyListState) {
    val c = LocalHyperGoColors.current
    val tones = LocalFlymeTones.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val starts = remember(groups) { groups.runningFold(0) { n, group -> n + group.apps.size + 1 }.dropLast(1) }
    val first by remember(starts) { derivedStateOf { starts.indexOfLast { it <= list.firstVisibleItemIndex } } }
    var chosen by remember(starts) { mutableIntStateOf(-1) }
    var held by remember { mutableStateOf(false) }
    var bubble by remember { mutableStateOf(false) }
    var finger by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(held) {
        if (!held) delay(50)
        bubble = held
    }
    val ink by animateColorAsState(if (held) c.primaryText else tones.strong, tween(if (held) 150 else 250), label = "letters")
    // A group near the end of the list may never reach the top, so the touched letter counts until the list moves again.
    LaunchedEffect(list, starts) { snapshotFlow { list.isScrollInProgress }.collect { if (it && !held) chosen = -1 } }
    val active = if (chosen in starts.indices) chosen else first
    Column(Modifier.align(Alignment.CenterEnd).width(25.dp).heightIn(max = (16 * groups.size).dp).pointerInput(starts) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            var last = -1
            fun jump(y: Float) {
                finger = y.coerceIn(0f, size.height.toFloat())
                val index = (y * starts.size / size.height.coerceAtLeast(1)).toInt().coerceIn(starts.indices)
                if (index != last) {
                    last = index
                    chosen = index
                    view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)
                    scope.launch { list.scrollToItem(starts[index]) }
                }
            }
            held = true
            jump(down.position.y)
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                change.consume()
                if (!change.pressed) break
                jump(change.position.y)
            }
            held = false
        }
    }, horizontalAlignment = Alignment.CenterHorizontally) {
        groups.forEachIndexed { i, group ->
            Box(Modifier.weight(1f).fillMaxWidth()
                .drawBehind { if (i == active) drawCircle(tones.strong, min(7.dp.toPx(), size.height / 2)) },
                contentAlignment = Alignment.Center) {
                Text(group.name, color = if (i == active) Color.White else ink,
                    fontSize = 12.dp.asText(), lineHeight = 14.dp.asText(), fontWeight = FontWeight.Medium)
            }
        }
    }
    if (bubble && active in groups.indices) BoxWithConstraints(Modifier.matchParentSize()) {
        val rail = min((16 * groups.size).toFloat(), maxHeight.value).dp
        Box(Modifier.align(Alignment.TopEnd).padding(end = 69.dp)
            .graphicsLayer { translationY = ((maxHeight - rail) / 2).toPx() + (finger - 29.5.dp.toPx()).coerceIn(0f, (rail - 59.dp).toPx().coerceAtLeast(0f)) }
            .size(59.dp).background(Color(0xFFCCCCCC), CircleShape), contentAlignment = Alignment.Center) {
            Text(groups[active].name, color = Color.White, fontSize = 32.5.dp.asText(), lineHeight = 38.dp.asText())
        }
    }
}

/** Letters inside fixed shapes do not follow the font size of the phone. */
@Composable
private fun Dp.asText() = with(LocalDensity.current) { toSp() }

/** The default desktop radius is 20 percent, with continuous tangent transitions at each corner. */
private object FlymeIconMask : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = size.minDimension * .2f
        val path = Path()
        fun corner(x: Float, y: Float, dx: Float, dy: Float) {
            fun point(u: Float, v: Float) = androidx.compose.ui.geometry.Offset(
                x + r * (u * dx - v * dy), y + r * (v * dx + u * dy))
            val a = point(0f, 1.2f)
            val b = point(0f, .73205f)
            val d = point(.1166f, .4692f)
            val mid = point(.29289f, .29289f)
            val e = point(.4692f, .1166f)
            val f = point(.73205f, 0f)
            val g = point(1.2f, 0f)
            if (path.isEmpty) path.moveTo(a.x, a.y) else path.lineTo(a.x, a.y)
            path.cubicTo(b.x, b.y, d.x, d.y, mid.x, mid.y)
            path.cubicTo(e.x, e.y, f.x, f.y, g.x, g.y)
        }
        corner(0f, 0f, 1f, 0f)
        corner(size.width, 0f, 0f, 1f)
        corner(size.width, size.height, -1f, 0f)
        corner(0f, size.height, 0f, -1f)
        path.close()
        return Outline.Generic(path)
    }
}

@Composable
internal fun FlymeAppIcon(pkg: String, themed: ByteArray?, size: Dp = 42.dp) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, pkg, themed) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val packaged = themed?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                packaged ?: run {
                    val drawable = context.packageManager.getApplicationIcon(pkg)
                    if (drawable is AdaptiveIconDrawable) {
                        val bitmap = android.graphics.Bitmap.createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888)
                        val canvas = android.graphics.Canvas(bitmap)
                        listOfNotNull(drawable.background, drawable.foreground).forEach {
                            it.setBounds(-36, -36, 180, 180)
                            it.draw(canvas)
                        }
                        bitmap
                    } else drawable.toBitmap(144, 144)
                }
            }.getOrNull()?.asImageBitmap()
        }
    }
    Box(Modifier.size(size).clip(FlymeIconMask).background(LocalHyperGoColors.current.elevatedSurface)) {
        icon?.let { Image(it, null, Modifier.fillMaxSize()) }
    }
}
