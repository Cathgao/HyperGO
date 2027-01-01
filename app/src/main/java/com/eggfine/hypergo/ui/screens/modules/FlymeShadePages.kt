package com.eggfine.hypergo.ui.screens.modules

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.flymex.*
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.FlymePack
import com.eggfine.hypergo.hook.core.CcEntry
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.CcPlanner
import com.eggfine.hypergo.hook.core.CcSize
import com.eggfine.hypergo.hook.core.NotifAndControlCenterConfig
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.rules.systemui.statusbar.GlyphPack
import com.eggfine.hypergo.hook.rules.systemui.statusbar.GlyphPicture
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationGlyphs
import com.eggfine.hypergo.ui.designsystem.*
import com.eggfine.hypergo.ui.designsystem.RuledRow
import com.eggfine.hypergo.ui.screens.statusbar.NotificationIconsOffItem
import com.eggfine.hypergo.ui.screens.statusbar.rememberNotificationIconsOff
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The notification shade and its icons in the status bar. */
@Composable
internal fun FlymeShadePage(
    config: StatusBarConfig, shade: NotifAndControlCenterConfig, contentPadding: PaddingValues, modifier: Modifier,
    onUpdate: ((StatusBarConfig) -> StatusBarConfig) -> Unit, onUpdateSystem: UpdateSystem
) {
    val missing = missingPacks(FlymePack.GLYPHS)
    var isAsking by remember { mutableStateOf(false) }
    // Nothing works without them, whatever was set before. This also lets System UI know when they arrive.
    if (missing.isNotEmpty() && config.notifGlyphs) LaunchedEffect(Unit) { onUpdate { it.copy(notifGlyphs = false) } }
    // The switch goes on by itself once they are there, unless the page was left before.
    if (isAsking) {
        if (missing.isEmpty()) LaunchedEffect(Unit) {
            onUpdate { it.copy(notifGlyphs = true) }
            isAsking = false
        } else FlymeFetchWindow(
            missing, stringResource(R.string.fly_fetch_glyphs_title), stringResource(R.string.fly_fetch_glyphs_text), back = { isAsking = false }
        )
    }
    HyperGoPageList(contentPadding, modifier) {
        item("wallpaper") {
            FlymeGroup {
                FlymeToggle(stringResource(R.string.fly_shade_wallpaper), stringResource(R.string.fly_shade_wallpaper_hint), shade.shadeWallpaper) { v ->
                    onUpdateSystem.notifCc { it.copy(shadeWallpaper = v) }
                }
                HyperGoReveal(shade.shadeWallpaper) {
                    FlymeChoice(
                        title = stringResource(R.string.fly_shade_way),
                        options = listOf(stringResource(R.string.fly_shade_follow), stringResource(R.string.fly_shade_fade)),
                        selectedIndex = if (shade.shadeWallpaperFade) 1 else 0,
                        onSelectedIndexChange = { v -> onUpdateSystem.notifCc { it.copy(shadeWallpaperFade = v == 1) } }
                    )
                }
            }
        }
        item("cards") {
            FlymeGroup {
                FlymeToggle(stringResource(R.string.fly_shade_cards), stringResource(R.string.fly_shade_cards_hint), shade.shadeCards) { v ->
                    onUpdateSystem.notifCc { it.copy(shadeCards = v) }
                }
            }
        }
        item("glyphs") {
            FlymeGroup {
                val isOn = config.notifGlyphs && missing.isEmpty()
                GlyphPreview(missing.isEmpty())
                if (rememberNotificationIconsOff()) NotificationIconsOffItem()
                RuledRow(stringResource(R.string.fly_glyphs)) {
                    FlymeToggle(
                        stringResource(R.string.fly_glyphs), stringResource(if (missing.isEmpty()) R.string.fly_glyphs_hint else R.string.fly_glyphs_needs), isOn
                    ) { v -> if (v && missing.isNotEmpty()) isAsking = true else onUpdate { it.copy(notifGlyphs = v) } }
                }
                HyperGoReveal(isOn) {
                    FlymeToggle(stringResource(R.string.fly_glyphs_own), stringResource(R.string.fly_glyphs_own_hint), config.notifGlyphOwnFirst) { v ->
                        onUpdate { it.copy(notifGlyphOwnFirst = v) }
                    }
                    HyperGoAppPickerItem(title = stringResource(R.string.fly_glyphs_skip), summary = stringResource(R.string.fly_glyphs_skip_hint),
                        value = config.notifGlyphSkip, multiple = true, onValueConfirm = { v -> onUpdate { it.copy(notifGlyphSkip = v) } })
                }
            }
        }
    }
}

/** The apps of this phone as they will stand in the status bar, on a light and on a dark one. */
@Composable
private fun GlyphPreview(withDrawings: Boolean) {
    val context = LocalContext.current
    val side = with(LocalDensity.current) { 15.dp.roundToPx() }
    val glyphs by produceState(emptyList<ImageBitmap>(), context, side, withDrawings) {
        value = withContext(Dispatchers.Default) { runCatching { glyphs(context, side, withDrawings) }.getOrDefault(emptyList()) }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (light in listOf(true, false)) {
            val ink = if (light) Color.Black else Color.White
            Row(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(10.dp)).background(if (light) Color(0xFFE9EEF6) else Color(0xFF1D2430)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("10:08", color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                for (glyph in glyphs) Image(glyph, null, Modifier.size(15.dp), colorFilter = ColorFilter.tint(ink))
            }
        }
    }
}

private val KNOWN = listOf("com.tencent.mm", "com.tencent.mobileqq", "com.eg.android.AlipayGphone", "com.taobao.taobao", "com.ss.android.ugc.aweme",
    "com.netease.cloudmusic", "com.coolapk.market", "com.zhihu.android", "com.xingin.xhs", "com.sina.weibo", "org.telegram.messenger")

private fun glyphs(context: Context, side: Int, withDrawings: Boolean): List<ImageBitmap> {
    val drawings = if (withDrawings) GlyphPack.unpack(FlymePack.GLYPHS.home(context).readBytes()) else emptyMap()
    fun picture(glyph: FloatArray) = Bitmap.createBitmap(NotificationGlyphs.white(glyph), side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
    val pm = context.packageManager
    val launcher = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.ResolveInfoFlags.of(0L))
        .map { it.activityInfo.packageName }.distinct()
    val order = KNOWN.filter { it in launcher } + launcher.filter { it !in KNOWN && it != context.packageName }
    return order.asSequence().mapNotNull { name ->
        runCatching {
            drawings[name]?.let(GlyphPack::pictureOf)?.let { NotificationGlyphs.drawn(it, side) }?.let { return@runCatching picture(it) }
            val info = pm.getApplicationInfo(name, PackageManager.ApplicationInfoFlags.of(0L))
            // The icon of the app itself, without the shape of the system.
            val icon = pm.getResourcesForApplication(info).getDrawableForDensity(info.icon, 480, null) ?: return@runCatching null
            val mark = if (icon is AdaptiveIconDrawable) {
                icon.monochrome?.let { NotificationGlyphs.markOfLayer(paint(it)) } ?: icon.foreground?.let { NotificationGlyphs.markOfLayer(paint(it)) }
                    ?: NotificationGlyphs.mark(paint(icon.background, icon.foreground))
            } else NotificationGlyphs.mark(paint(icon, rim = 0))
            mark?.let { picture(NotificationGlyphs.draw(it, side)) }
        }.getOrNull()
    }.take(9).toList()
}

private const val PAINTED = 192

private fun paint(vararg layers: Drawable?, rim: Int = PAINTED / 4): GlyphPicture {
    val bitmap = Bitmap.createBitmap(PAINTED, PAINTED, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    for (layer in layers) layer?.apply { setBounds(-rim, -rim, PAINTED + rim, PAINTED + rim); draw(canvas) }
    val pixels = IntArray(PAINTED * PAINTED).also { bitmap.getPixels(it, 0, PAINTED, 0, 0, PAINTED, PAINTED) }
    bitmap.recycle()
    return GlyphPicture(PAINTED, PAINTED, pixels)
}

@Composable
internal fun FlymeControlCenterPage(config: NotifAndControlCenterConfig, contentPadding: PaddingValues, modifier: Modifier, onUpdate: UpdateSystem) {
    val missing = missingPacks(FlymePack.PANEL)
    var isAsking by remember { mutableStateOf(false) }
    fun turn(on: Boolean) = onUpdate.notifCc { it.copy(ccFlyme = on) }
    if (isAsking && missing.isNotEmpty()) FlymeFetchWindow(
        missing, stringResource(R.string.fly_fetch_panel_title), stringResource(R.string.fly_fetch_panel_text), back = { isAsking = false }
    )
    HyperGoPageList(contentPadding, modifier) {
        item("cc") {
            FlymeGroup {
                RuledRow(stringResource(R.string.fly_cc_on)) {
                    FlymeToggle(stringResource(R.string.fly_cc_on), stringResource(R.string.fly_cc_on_hint), config.ccFlyme) { on ->
                        if (on && missing.isNotEmpty()) isAsking = true
                        turn(on)
                    }
                }
            }
            // Without them the icons are those of HyperOS.
            HyperGoReveal(config.ccFlyme && missing.isNotEmpty()) {
                FlymeGroup {
                    FlymeAction(stringResource(R.string.fly_fetch_panel_title), stringResource(R.string.fly_fetch_panel_text)) { isAsking = true }
                }
            }
            HyperGoReveal(config.ccFlyme) {
                FlymeGroup {
                    FlymeToggle(stringResource(R.string.fly_cc_no_labels), stringResource(R.string.fly_cc_no_labels_hint), config.ccFlymeNoLabels) { v ->
                        onUpdate.notifCc { it.copy(ccFlymeNoLabels = v) }
                    }
                }
            }
        }
        item("picture") {
            Box(Modifier.fillMaxWidth().padding(bottom = 24.dp), contentAlignment = Alignment.Center) { FlymePanelPicture(!config.ccFlymeNoLabels, Modifier.width(220.dp)) }
        }
    }
}

private val LAYOUT = CcLayout.FLYME

/** The panel of Flyme, drawn after its measures. */
@Composable
internal fun FlymePanelPicture(labels: Boolean, modifier: Modifier) {
    val dark = LocalIsDarkTheme.current
    BoxWithConstraints(modifier.clearAndSetSemantics {}) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(.44f).clip(RoundedCornerShape(18.dp))) {
            drawRect(Brush.linearGradient(listOf(Color(0xFF7E9BD0), Color(0xFF8C82C8), Color(0xFF58A9AE), Color(0xFFD9C28E)), Offset(size.width, 0f), Offset(0f, size.height)))
            drawRect(if (dark) Color(0x734D4D4D) else Color(0x73CCCCCC))
            val margin = size.width * .065f
            val gap = size.width * .03f
            val width = size.width - 2 * margin + gap
            val cell = width / CcLayout.COLUMNS
            val plan = CcPlanner.plan(
                LAYOUT.cells.map { CcEntry(CcEntry.Place.CARD, cell.roundToInt(), it.key, CcSize(it.w, it.h)) } + List(16) { CcEntry(CcEntry.Place.TILE, cell.roundToInt(), "$it") },
                LAYOUT, width.roundToInt(), cell.roundToInt(), false
            )
            val top = (size.height - plan.height + cell * .5f) / 2
            text(margin, top - cell * .42f, cell * .9f, cell * .22f, Color.White)
            for (i in plan.top.indices) {
                val at = Offset(margin + plan.left[i], top + plan.top[i])
                val box = Size(plan.right[i] - plan.left[i] - gap, plan.bottom[i] - plan.top[i] - gap)
                val key = LAYOUT.cells.getOrNull(i)?.key
                plate(key, i - LAYOUT.cells.size, at, box, cell, dark, labels)
            }
        }
    }
}

private fun DrawScope.text(x: Float, y: Float, w: Float, h: Float, color: Color) = drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(h / 2))

private fun DrawScope.plate(key: String?, tile: Int, at: Offset, box: Size, cell: Float, dark: Boolean, labels: Boolean) {
    val round = CornerRadius(cell * .26f)
    val rest = if (dark) Color(0x4D000000) else Color(0x80FFFFFF)
    val blue = if (dark) Color(0xFF1564ED) else Color(0xFF206CFF)
    val ink = if (dark) Color.White else Color(0xFF3C3C43)
    val soft = ink.copy(.45f)
    when (key) {
        null -> {
            val on = when (tile) { 1, 3 -> blue; 2 -> Color(0xFFFFBE0A); else -> null }
            drawRoundRect(on ?: rest, at, box, round)
            val mark = if (on != null) Color.White else ink.copy(.6f)
            drawCircle(mark, box.width * .15f, at + Offset(box.width / 2, box.height * if (labels) .38f else .5f))
            if (labels) text(at.x + box.width * .25f, at.y + box.height * .7f, box.width * .5f, box.height * .09f, mark.copy(.8f))
        }
        CcLayout.BRIGHTNESS, CcLayout.VOLUME -> {
            drawRoundRect(rest, at, box, round)
            val fill = box.height * if (key == CcLayout.BRIGHTNESS) .55f else .4f
            val path = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(androidx.compose.ui.geometry.Rect(at, box), round)) }
            drawContext.canvas.save()
            drawContext.canvas.clipPath(path)
            drawRect(blue, Offset(at.x, at.y + box.height - fill), Size(box.width, fill))
            drawContext.canvas.restore()
            drawCircle(Color.White, box.width * .13f, at + Offset(box.width / 2, box.height - box.width * .35f))
        }
        else -> {
            drawRoundRect(rest, at, box, round)
            val r = cell * .22f
            val rows = when (key) { CcLayout.NETWORK -> 3; CcLayout.FLYME_MEDIA -> 0; else -> 1 }
            for (i in 0 until rows) {
                val y = at.y + box.height * (i * 2 + 1) / (rows * 2)
                val color = when { rows < 3 || i == 2 -> ink.copy(.12f); i == 0 -> blue; else -> Color(0xFF2EB860) }
                drawCircle(color, r, Offset(at.x + r * 1.75f, y))
                text(at.x + r * 3.2f, y - r * .5f, box.width * .36f, r * .36f, ink)
                text(at.x + r * 3.2f, y + r * .15f, box.width * .24f, r * .3f, soft)
            }
            if (rows == 0) {
                drawRoundRect(ink.copy(.16f), at + Offset(cell * .15f, cell * .15f), Size(box.height * .46f, box.height * .46f), CornerRadius(cell * .08f))
                text(at.x + cell * .15f, at.y + box.height * .6f, box.width * .4f, cell * .09f, ink)
                for (i in 0..2) drawCircle(ink, cell * if (i == 1) .1f else .07f, at + Offset(box.width * (i + .5f) / 3, box.height * .86f))
            }
        }
    }
}
