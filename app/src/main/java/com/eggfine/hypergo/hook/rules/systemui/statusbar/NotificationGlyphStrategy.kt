package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Animatable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.DrawableContainer
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.service.notification.StatusBarNotification
import android.util.DisplayMetrics
import android.util.LruCache
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.packageList
import com.eggfine.hypergo.hook.rules.systemui.HostIds
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Notification icons of one colour in the status bar: those that apps draw for it, or glyphs in the manner of Flyme.
 *
 * `NotifImageUtil.shouldUseAospSmallIconForCts` decides both whether `IconManager` takes the small icon of a notification
 * instead of the app icon, and whether `StatusBarIconView` tints it. `IconManager.getIconDescriptor` keeps what it returns,
 * so a glyph is put in there. The notification itself stays as it is, since the island reads its small icon.
 *
 * Glyphs start with the icons that Flyme itself has, see [FlymeDrawings]. Without those they stay off.
 *
 * They are made on a thread of their own. An icon that is not known yet shows as the app drew it until its glyph is ready.
 */
class NotificationGlyphStrategy : HookStrategy {
    override val id: String = "statusbar_notif_glyph"
    override val targetPackage: String = "com.android.systemui"

    /** The settings that matter here. Those of glyphs count for nothing while these are off. */
    private data class Choice(val glyphs: Boolean, val plain: Boolean, val ownFirst: Boolean, val skipped: Set<String>) {
        fun isInOneColour(packageName: String?): Boolean = if (glyphs) packageName == null || packageName !in skipped else plain

        companion object {
            fun of(sb: StatusBarConfig, hasDrawings: Boolean): Choice {
                val glyphs = sb.notifGlyphs && hasDrawings
                return Choice(
                    glyphs = glyphs,
                    plain = sb.notifPlainIcons && !glyphs,
                    ownFirst = !glyphs || sb.notifGlyphOwnFirst,
                    skipped = if (glyphs) packageList(sb.notifGlyphSkip).toHashSet() else emptySet()
                )
            }
        }
    }

    /** The icon to show, or null to leave the one of the app. */
    private class Glyph(val icon: Icon?, val size: Int)

    /** [version] is where the app lies, which changes with every update. Icons that come as pictures have their hash for [resId]. */
    private data class Key(val packageName: String, val resPackage: String, val resId: Int, val version: String?, val size: Int)

    private val mainHandler = Handler(Looper.getMainLooper())
    private val worker by lazy { Handler(HandlerThread("HyperGO-glyphs", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }.looper) }

    private lateinit var module: XposedModule
    private lateinit var drawings: FlymeDrawings

    @Volatile
    private var choice = Choice.of(StatusBarConfig(), false)

    @Volatile
    private var manager: WeakReference<Any>? = null

    /** Guards all of the following. */
    private val lock = Any()
    private val glyphs = LruCache<Key, Glyph>(MAX_GLYPHS)

    /** What became of the icons of the notifications that are there. SystemUI asks again for the same ones. */
    private val known = WeakHashMap<Icon, Glyph>()

    /** Our own icons, to tell them from those of apps. */
    private val drawn: MutableSet<Icon> = Collections.newSetFromMap(WeakHashMap())

    /** The last glyph of each channel whose icons come as pictures, which only the worker can compare. */
    private val latest = LruCache<String, Glyph>(MAX_GLYPHS)
    private val waiting = HashSet<Icon>()

    /** Goes up with the settings, so that work for the old ones is dropped. */
    private var era = 0

    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        this.module = module
        choice = Choice.of(config.statusBar, false)
        drawings = FlymeDrawings(config, { worker }, { config.moduleEnabled && config.statusBar.notifGlyphs }) { startAnew(Choice.of(config.statusBar, true)) }
        if (config.statusBar.notifGlyphs) drawings.look()
        val handles = mutableListOf<XposedInterface.HookHandle>()

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.utils.NotifImageUtil",
            module
        )?.let { utils ->
            ReflectHelper.findMethodByNameOrR8(utils, "shouldUseAospSmallIconForCts", 1)?.let { m ->
                // Runs for every icon while the colour of the status bar changes, so it only looks things up.
                ReflectHelper.hookSafe(module, "${id}_one_colour", m) { chain ->
                    val now = choice
                    val isOurs = (now.glyphs || now.plain) && config.moduleEnabled &&
                        now.isInOneColour((chain.args.getOrNull(0) as? StatusBarNotification)?.packageName)
                    if (isOurs) true else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.statusbar.notification.icon.IconManager",
            module
        )?.let { cls ->
            ReflectHelper.findConstructors(cls).forEachIndexed { index, constructor ->
                ReflectHelper.hookAfter(module, "${id}_manager_$index", constructor) { chain, _ -> remember(chain.thisObject) }
                    ?.let { handles.add(it) }
            }
            ReflectHelper.findMethodByNameOrR8(cls, "getIconDescriptor", 2)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_descriptor", m) { chain, descriptor ->
                    remember(chain.thisObject)
                    if (config.moduleEnabled) redraw(chain.args.getOrNull(0), descriptor)
                }?.let { handles.add(it) }
            }
        }

        // Paused, HyperGO passes on the defaults, which turn both off.
        config.addOnChangeListener { sb ->
            if (sb.notifGlyphs) drawings.look()
            val next = Choice.of(sb, drawings.areHere)
            if (next == choice) return@addOnChangeListener
            startAnew(next)
        }
        return handles
    }

    /** Forgets all glyphs and has those that are needed made again. */
    private fun startAnew(next: Choice) {
        synchronized(lock) {
            choice = next
            era++
            glyphs.evictAll()
            latest.evictAll()
            known.clear()
            waiting.clear()
        }
        mainHandler.post { refresh(null) }
    }

    private fun remember(iconManager: Any?) {
        if (iconManager != null && manager?.get() !== iconManager) manager = WeakReference(iconManager)
    }

    /** Puts the glyph into [descriptor], a `StatusBarIcon`, or has it made. */
    private fun redraw(entry: Any?, descriptor: Any?) {
        val now = choice
        if (!now.glyphs || descriptor == null) return
        val sbn = notificationOf(entry) ?: return
        if (sbn.packageName in now.skipped) return
        // The picture of somebody who writes.
        if (ReflectHelper.getFieldValue<Any>(descriptor, "type").toString() == "PeopleAvatar") return
        val icon = ReflectHelper.getFieldValue<Any>(descriptor, "icon") as? Icon ?: return
        val isResource = icon.type == Icon.TYPE_RESOURCE
        if (isResource && icon.resPackage in SYSTEM_DRAWINGS) return
        val glyph = glyphFor(icon, isResource, sbn)?.icon ?: return
        ReflectHelper.setFieldValue(descriptor, "icon", glyph)
    }

    private fun notificationOf(entry: Any?): StatusBarNotification? =
        ReflectHelper.getFieldValue<Any>(entry, "mSbn") as? StatusBarNotification

    /** What is known at once, as this is the main thread. */
    private fun glyphFor(icon: Icon, isResource: Boolean, sbn: StatusBarNotification): Glyph? {
        val context = ReflectHelper.currentApplication() ?: return null
        val size = iconSize(context)
        // Put there by the app, which may have put anything.
        val info = runCatching { sbn.notification.extras.getParcelable(APP_INFO, ApplicationInfo::class.java) }.getOrNull()
        val key = if (isResource) Key(sbn.packageName, icon.resPackage, icon.resId, info?.sourceDir, size) else null
        val channel = if (isResource) null else "${sbn.packageName}/${sbn.notification.channelId}"
        return synchronized(lock) {
            if (icon in drawn) return null
            val glyph = known[icon]?.takeIf { it.size == size } ?: key?.let { glyphs.get(it) }
            if (glyph != null) return glyph
            val shown = channel?.let { latest.get(it) }?.takeIf { it.size == size }
            if (waiting.size < MAX_WAITING && waiting.add(icon)) {
                worker.post(Work(context, icon, key, channel, sbn, info, shown, size, choice, era))
            }
            shown
        }
    }

    /** The size that HyperOS gives these icons, so that glyphs are drawn pixel by pixel. */
    private fun iconSize(context: Context): Int {
        val resources = context.resources
        val id = HostIds.dimen(resources, targetPackage, "status_bar_icon_size")
        val size = if (id != 0) resources.getDimensionPixelSize(id) else (13f * resources.displayMetrics.density).roundToInt()
        return size.coerceIn(16, 160)
    }

    /** Has SystemUI ask again for the icon of [sbn], unless it has been replaced since, or for those of all notifications. */
    private fun refresh(sbn: StatusBarNotification?) {
        try {
            val iconManager = manager?.get() ?: return
            val entries = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(iconManager, "notifCollection"), "getAllNotifs") as? Collection<*>
            for (entry in entries.orEmpty().toList()) {
                if (sbn != null && notificationOf(entry) !== sbn) continue
                ReflectHelper.invokeMethod(iconManager, "updateIconsSafe", entry)
            }
        } catch (t: Throwable) {
            HookLogger.warn(module, "glyph_refresh_failed", "reason=${t.javaClass.simpleName}", t)
        }
    }

    /** Makes the glyph of one icon, on the worker. */
    private inner class Work(
        private val context: Context,
        private val icon: Icon,
        private val key: Key?,
        private val channel: String?,
        private val sbn: StatusBarNotification,
        private val info: ApplicationInfo?,
        /** What stands in for it. */
        private val shown: Glyph?,
        private val size: Int,
        private val settings: Choice,
        private val startedIn: Int
    ) : Runnable {
        private val packageName: String = sbn.packageName

        override fun run() {
            val glyph = try {
                find()
            } catch (t: Throwable) {
                // Also when there is no memory left: the icon of the app does it, too.
                HookLogger.warn(module, "glyph_failed", "package=$packageName reason=${t.javaClass.simpleName}", t)
                Glyph(null, size)
            }
            synchronized(lock) {
                if (startedIn != era) return
                waiting.remove(icon)
                known[icon] = glyph
                if (key != null) glyphs.put(key, glyph)
                if (channel != null) latest.put(channel, glyph)
            }
            if (glyph.icon !== shown?.icon) mainHandler.post { refresh(sbn) }
        }

        private fun find(): Glyph {
            if (key != null) cached(key)?.let { return it }
            val drawable = smallIcon()
            val picture = drawable?.let { pictureOf(it) }
            val hashed = if (key == null && picture != null) Key(packageName, "", picture.pixels.contentHashCode(), info?.sourceDir, size) else null
            hashed?.let { cached(it) }?.let { return it }

            val worth = picture?.let(NotificationGlyphs::judge) ?: NotificationGlyphs.Worth.BLANK
            val isEmpty = worth == NotificationGlyphs.Worth.PLATE || worth == NotificationGlyphs.Worth.MARKED_PLATE ||
                worth == NotificationGlyphs.Worth.BLANK
            // Such as the arrow of a download, which would stand still.
            val moves = drawable is Animatable || drawable is DrawableContainer
            val glyph = if (moves && !isEmpty) Glyph(null, size) else iconOf(draw(picture, worth))
            if (hashed != null) synchronized(lock) { if (startedIn == era) glyphs.put(hashed, glyph) }
            return glyph
        }

        private fun cached(key: Key): Glyph? = synchronized(lock) { if (startedIn == era) glyphs.get(key) else null }

        private fun iconOf(alpha: FloatArray): Glyph {
            val bitmap = Bitmap.createBitmap(
                context.resources.displayMetrics, NotificationGlyphs.white(alpha), size, size, Bitmap.Config.ARGB_8888
            )
            val made = Icon.createWithBitmap(bitmap)
            synchronized(lock) { drawn.add(made) }
            return Glyph(made, size)
        }

        /** As the view of the system loads it. */
        private fun smallIcon(): Drawable? {
            val home = ReflectHelper.invokeMethod(sbn, "getPackageContext", context) as? Context ?: context
            val user = (ReflectHelper.invokeMethod(sbn.user, "getIdentifier") as? Int ?: 0).coerceAtLeast(0)
            val drawable = ReflectHelper.invokeMethod(icon, "loadDrawableAsUser", home, user) as? Drawable ?: icon.loadDrawable(home) ?: return null
            drawable.level = sbn.notification.iconLevel
            return (drawable as? AdaptiveIconDrawable)?.monochrome ?: drawable
        }

        /** The best there is, from the drawing of the app down to the first letter of its name. */
        private fun draw(picture: GlyphPicture?, worth: NotificationGlyphs.Worth): FloatArray {
            fun own() = picture?.takeIf { worth == NotificationGlyphs.Worth.GOOD }?.let { NotificationGlyphs.own(it, size) }
            fun outOfOwn() = picture
                ?.takeIf { worth == NotificationGlyphs.Worth.MARKED_PLATE || worth == NotificationGlyphs.Worth.COLOURED }
                ?.let(NotificationGlyphs::mark)?.let { NotificationGlyphs.draw(it, size) }
            // As in Flyme, these come before everything else.
            drawings.of(packageName)?.let { NotificationGlyphs.drawn(it, size) }?.let { return it }
            val app = appInfo()
            val glyph = if (settings.ownFirst) {
                own() ?: outOfOwn() ?: outOfLauncherIcon(app)
            } else {
                outOfLauncherIcon(app) ?: own() ?: outOfOwn()
            }
            return glyph ?: initial(app) ?: NotificationGlyphs.bubble(size)
        }

        /** The notification may come from somebody else, like the push service. */
        private fun appInfo(): ApplicationInfo? = info?.takeIf { it.packageName == packageName } ?: runCatching {
            context.packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
        }.getOrNull()

        private fun outOfLauncherIcon(app: ApplicationInfo?): FloatArray? {
            if (app == null) return null
            val packages = context.packageManager
            // The one of the app itself, without the shape and the theme of the system.
            val launcher = runCatching {
                packages.getResourcesForApplication(app).getDrawableForDensity(app.icon, DisplayMetrics.DENSITY_XXHIGH, null)
            }.getOrNull() ?: packages.getApplicationIcon(app)
            val mark = if (launcher is AdaptiveIconDrawable) {
                launcher.monochrome?.let { NotificationGlyphs.markOfLayer(pictureOfLayers(it)) }
                    ?: launcher.foreground?.let { NotificationGlyphs.markOfLayer(pictureOfLayers(it)) }
                    ?: NotificationGlyphs.mark(pictureOfLayers(launcher.background, launcher.foreground))
            } else {
                NotificationGlyphs.mark(pictureOf(launcher))
            }
            return mark?.let { NotificationGlyphs.draw(it, size) }
        }

        private fun initial(app: ApplicationInfo?): FloatArray? {
            val name = app?.let { context.packageManager.getApplicationLabel(it).toString() }
                ?: ReflectHelper.getFieldValue<Any>(sbn, "mAppName") as? String ?: return null
            val letter = NotificationGlyphs.letterOf(name) ?: return null
            val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = LETTER_SIDE * .7f
                textAlign = Paint.Align.CENTER
                typeface = Typeface.DEFAULT_BOLD
            }
            val picture = painted(LETTER_SIDE, LETTER_SIDE) {
                it.drawText(letter, LETTER_SIDE / 2f, (LETTER_SIDE - brush.ascent() - brush.descent()) / 2f, brush)
            }
            return NotificationGlyphs.cutOut(picture, size)
        }
    }

    private companion object {
        const val MAX_GLYPHS = 96
        const val MAX_WAITING = 128

        /** Which app built a notification, `Notification.EXTRA_BUILDER_APPLICATION_INFO`. */
        const val APP_INFO = "android.appInfo"

        /** What the system draws is of one colour already. */
        val SYSTEM_DRAWINGS = setOf("android", "com.android.systemui")

        const val DRAWN_SIDE = 192
        const val MAX_BITMAP_SIDE = 512
        const val LETTER_SIDE = 160

        /** Pictures keep their pixels, unless there are far too many. The rest is drawn large enough to be shrunk. */
        fun pictureOf(drawable: Drawable): GlyphPicture {
            val bitmap = (drawable as? BitmapDrawable)?.bitmap
            val width = bitmap?.width ?: drawable.intrinsicWidth
            val height = bitmap?.height ?: drawable.intrinsicHeight
            if (width <= 0 || height <= 0) return painted(DRAWN_SIDE, DRAWN_SIDE) { draw(drawable, it, 0, 0, DRAWN_SIDE, DRAWN_SIDE) }
            val longSide = max(width, height)
            val scale = when {
                bitmap == null -> DRAWN_SIDE / longSide.toFloat()
                longSide > MAX_BITMAP_SIDE -> MAX_BITMAP_SIDE / longSide.toFloat()
                else -> 1f
            }
            val outWidth = max(1, (width * scale).roundToInt())
            val outHeight = max(1, (height * scale).roundToInt())
            // A canvas in memory cannot draw one that only the GPU has.
            if (bitmap != null && bitmap.config == Bitmap.Config.HARDWARE) {
                val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                return painted(outWidth, outHeight) { it.drawBitmap(copy, null, Rect(0, 0, outWidth, outHeight), Paint(Paint.FILTER_BITMAP_FLAG)) }
            }
            return painted(outWidth, outHeight) { draw(drawable, it, 0, 0, outWidth, outHeight) }
        }

        /** The part of [layers] that launchers show, which is two thirds of them. */
        fun pictureOfLayers(vararg layers: Drawable?): GlyphPicture = painted(DRAWN_SIDE, DRAWN_SIDE) { canvas ->
            val rim = DRAWN_SIDE / 4
            for (layer in layers) if (layer != null) draw(layer, canvas, -rim, -rim, DRAWN_SIDE + rim, DRAWN_SIDE + rim)
        }

        private fun draw(drawable: Drawable, canvas: Canvas, left: Int, top: Int, right: Int, bottom: Int) {
            drawable.setBounds(left, top, right, bottom)
            drawable.draw(canvas)
        }

        inline fun painted(width: Int, height: Int, content: (Canvas) -> Unit): GlyphPicture {
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            content(Canvas(bitmap))
            val pixels = IntArray(width * height)
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            bitmap.recycle()
            return GlyphPicture(width, height, pixels)
        }
    }
}
