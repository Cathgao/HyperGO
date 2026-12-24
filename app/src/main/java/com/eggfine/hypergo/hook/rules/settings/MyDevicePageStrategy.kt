package com.eggfine.hypergo.hook.rules.settings

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Changes how the "My device" page of the system settings looks.
 *
 * Verified against HyperOS 4.0.6.0 `com.android.settings`, package `com.android.settings.device`:
 * - `MiuiMyDeviceSettings` puts the page together: `mBgEffectView` behind everything, the header
 *   `MiuiVersionCard`, a card with one view per row (`device_basic_layout`), the specifications
 *   (`device_params`) and a list of preferences.
 * - `MiuiVersionCard.initView` runs again whenever an update is found. Its logo is the background of an
 *   `ImageView` that `enableTextBlur` blends with what is behind it; a text drawn in its place is blended too.
 * - `BgEffectPainter` moves four lights, whose colours come from `BgEffectDataManager.BgEffectData`.
 *
 * Everything is read when the page is opened, so a change shows the next time.
 */
class MyDevicePageStrategy : HookStrategy {
    override val id: String = "settings_my_device"
    override val targetPackage: String = "com.android.settings"
    override val matchAllSubProcesses: Boolean = true

    /** Kept enabled with the module, so that the page can be switched on without restarting the settings. */
    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        fun active(): MyDeviceConfig? = config.system.myDevice.takeIf { config.moduleEnabled && it.enabled }

        fun after(className: String, methodName: String, action: (Any, List<Any?>, MyDeviceConfig) -> Unit) {
            val method = methodOf(classLoader, module, className, methodName) ?: return
            ReflectHelper.hookAfter(module, "${id}_${className.substringAfterLast('$')}_$methodName", method) { chain, _ ->
                action(chain.thisObject ?: return@hookAfter, chain.args, active() ?: return@hookAfter)
            }?.let { handles.add(it) }
        }

        // Header
        after("MiuiVersionCard", "enableTextBlur") { _, args, _ ->
            (args[0] as? View)?.setTag(TAG_BLENDED, args[1] == true)
        }
        after("MiuiVersionCard", "initView") { card, _, style -> styleHeader(card as View, style, config) }
        for (name in listOf("refreshVersionName", "refreshBetaView")) {
            after("MiuiVersionCard", name) { card, _, style -> styleVersion(card, style) }
        }

        // Rows
        after("MiuiDeviceNameCard", "refreshDeviceName") { card, _, style ->
            setText(ReflectHelper.getFieldValue<TextView>(card, "mDeviceNameText"), style.deviceName)
        }
        after("MiuiVersionNameCard", "setVersionCode") { card, _, style ->
            setText(ReflectHelper.getFieldValue<TextView>(card, "mValue"), style.osVersion)
        }
        after("MiuiMemoryCard\$MemoryInfoCallback", "handleTaskResult") { callback, _, style ->
            val card = ReflectHelper.getFieldValue<WeakReference<*>>(callback, "mOuterRef")?.get()
            setText(ReflectHelper.getFieldValue<TextView>(card, "totalText"), style.storage)
        }
        after("DeviceInfoAdapter", "onBindViewHolder") { adapter, args, style -> styleSpecification(adapter, args, style) }

        // Page
        after("MiuiMyDeviceSettings", "onCreateView") { page, _, style -> arrangeCards(page, style) }
        after("MiuiMyDeviceSettings", "onStart") { page, _, style -> styleCards(page, style) }

        // Background
        methodOf(classLoader, module, "MiuiMyDeviceSettings", "startRuntimeShader")?.let { method ->
            ReflectHelper.hookSafe(module, "${id}_background", method) { chain ->
                val style = active()
                if (style == null || !replaceBackground(chain.thisObject, style, config)) chain.proceed() else null
            }?.let { handles.add(it) }
        }
        after("BgEffectPainter", "setType") { painter, args, style -> recolor(painter, isDark = args[1].toString() == "DARK", style) }
        methodOf(classLoader, module, "BgEffectPainter", "updateMaterials")?.let { method ->
            ReflectHelper.hookSafe(module, "${id}_speed", method) { chain ->
                val style = active()?.takeIf { it.backgroundMode == MyDeviceConfig.BACKGROUND_COLORS && it.backgroundSpeed != 1f }
                val seconds = chain.getArg(0) as? Float
                if (style == null || seconds == null) chain.proceed() else chain.proceed(arrayOf<Any?>(seconds * style.backgroundSpeed))
            }?.let { handles.add(it) }
        }
        return handles
    }

    private fun methodOf(classLoader: ClassLoader, module: XposedModule, className: String, name: String): Method? {
        val cls = ReflectHelper.loadClassOrNull(classLoader, "com.android.settings.device.$className", module) ?: return null
        // The adapter also has the generic method of its base class, which only calls the real one.
        return cls.declaredMethods.firstOrNull { it.name == name && !it.isBridge && !it.isSynthetic }?.apply { isAccessible = true }
    }

    private fun setText(view: TextView?, text: String) {
        if (view != null && text.isNotEmpty()) view.text = text
    }

    // region Header

    private fun styleHeader(card: View, style: MyDeviceConfig, config: HookConfigStore) {
        styleVersion(card, style)
        ReflectHelper.getFieldValue<ViewGroup>(card, "mUpdateText")?.let { button ->
            if (style.hideUpdateButton) button.visibility = View.GONE
            setText(firstText(button), style.updateButtonText)
        }

        val logo = ReflectHelper.getFieldValue<ImageView>(card, "mIconImageView") ?: return
        val isBlended = logo.getTag(TAG_BLENDED) == true
        val params = logo.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val title: Drawable = when (style.titleMode) {
            MyDeviceConfig.TITLE_TEXT -> {
                if (style.titleText.isBlank()) return
                TitleDrawable(card.context, style, blend = isBlended && !style.titleGradient, maxWidth = maxTitleWidth(card.context))
            }

            MyDeviceConfig.TITLE_IMAGE -> {
                val picture = images.get(MyDeviceConfig.REMOTE_FILE_TITLE, style, config) ?: return
                val height = params.height * 1.6f * style.titleScale
                val width = height * picture.width / picture.height
                val fit = (maxTitleWidth(card.context) / width).coerceAtMost(1f)
                PictureDrawable(card.context, picture, (width * fit).roundToInt(), (height * fit).roundToInt())
            }

            MyDeviceConfig.TITLE_HIDDEN -> {
                logo.background = null
                endBlending(card, logo)
                return
            }

            else -> return
        }
        // Around the middle of the logo it replaces.
        params.topMargin += (params.height - title.intrinsicHeight) / 2
        params.width = title.intrinsicWidth
        params.height = title.intrinsicHeight
        logo.layoutParams = params
        if (style.titleMode == MyDeviceConfig.TITLE_IMAGE || style.titleGradient) endBlending(card, logo)
        logo.background = title
    }

    private fun endBlending(card: View, logo: View) {
        if (logo.getTag(TAG_BLENDED) == true) ReflectHelper.invokeMethod(card, "enableTextBlur", logo, false, null, null)
    }

    private fun styleVersion(card: Any, style: MyDeviceConfig) {
        val view = ReflectHelper.getFieldValue<TextView>(card, "mVersionNameText") ?: return
        setText(view, style.versionText)
        view.visibility = if (style.hideVersion) View.GONE else View.VISIBLE
    }

    private fun firstText(view: View): TextView? = when (view) {
        is TextView -> view
        is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { firstText(view.getChildAt(it)) }
        else -> null
    }

    private fun maxTitleWidth(context: Context): Int =
        context.resources.displayMetrics.run { widthPixels - (48 * density).roundToInt() }

    // endregion

    // region Cards

    private fun arrangeCards(page: Any, style: MyDeviceConfig) {
        if (style.hideWarranty) ReflectHelper.getFieldValue<View>(page, "mGuaranteeCardView")?.visibility = View.GONE

        val card = ReflectHelper.getFieldValue<View>(page, "deviceLyout") as? ViewGroup ?: return
        if (style.rows.isEmpty() || card.findViewWithTag<View>(TAG_ROW) != null) return
        val context = card.context
        val layout = idOf(context, "layout", "my_device_info_item").takeIf { it != 0 } ?: return
        // The last view is an offer of the Mi Store, which is hidden most of the time.
        var index = (card.childCount - 1).coerceAtLeast(0)
        for (row in style.rows) {
            val view = LayoutInflater.from(context).inflate(layout, card, false)
            view.tag = TAG_ROW
            view.findViewById<TextView>(idOf(context, "id", "title"))?.text = row.title
            view.findViewById<TextView>(idOf(context, "id", "summary"))?.text = row.value
            view.findViewById<View>(idOf(context, "id", "arrow_right"))?.visibility = View.GONE
            card.addView(view, index++)
        }
    }

    private fun styleCards(page: Any, style: MyDeviceConfig) {
        val rows = ReflectHelper.getFieldValue<View>(page, "deviceLyout") ?: return
        val specifications = ReflectHelper.getFieldValue<View>(page, "mGridViewRoot")
        val backgrounds = listOf(
            rows.background,
            specifications?.background,
            // The groups of preferences below are drawn by their list.
            ReflectHelper.getFieldValue<Drawable>(ReflectHelper.getFieldValue<Any>(page, "mFrameDecoration"), "mCardGroupBackground")
        )
        for (background in backgrounds) {
            if (background == null) continue
            val own = background.mutate()
            own.alpha = style.cardOpacity * 255 / 100
            if (style.cardCorner != MyDeviceConfig.CORNER_SYSTEM && own is GradientDrawable) {
                own.cornerRadius = style.cardCorner * rows.resources.displayMetrics.density
            }
        }
        // It becomes visible once its content is loaded, so without a height it stays away for good.
        if (style.hideSpecs && specifications != null) {
            specifications.layoutParams = specifications.layoutParams.also {
                it.height = 0
                (it as? ViewGroup.MarginLayoutParams)?.topMargin = 0
            }
        }
    }

    private fun styleSpecification(adapter: Any, args: List<Any?>, style: MyDeviceConfig) {
        if (style.specsName.isEmpty() && style.specsProcessor.isEmpty()) return
        val items = ReflectHelper.getFieldValue<Array<*>>(adapter, "cardInfos") ?: return
        val item = items.getOrNull(args[1] as? Int ?: return) ?: return
        val view = ReflectHelper.getFieldValue<View>(args[0], "card") ?: return
        when {
            ReflectHelper.invokeMethod(item, "getIndex") == INDEX_MODEL ->
                setText(view.findViewById(idOf(view.context, "id", "card_big_title")), style.specsName)

            ReflectHelper.invokeMethod(item, "getKey") == KEY_PROCESSOR ->
                setText(ReflectHelper.getFieldValue<TextView>(view, "mValueView"), style.specsProcessor)
        }
    }

    // endregion

    // region Background

    /** @return whether there is a background of the user's that the system must not draw over */
    private fun replaceBackground(page: Any?, style: MyDeviceConfig, config: HookConfigStore): Boolean {
        val view = ReflectHelper.getFieldValue<View>(page, "mBgEffectView") ?: return false
        when (style.backgroundMode) {
            MyDeviceConfig.BACKGROUND_IMAGE -> {
                val picture = images.get(MyDeviceConfig.REMOTE_FILE_BACKGROUND, style, config) ?: return false
                view.background = CoverDrawable(picture, style.backgroundDim)
                return true
            }

            MyDeviceConfig.BACKGROUND_COLORS -> {
                // Slower phones get a picture instead of moving lights.
                val utils = page?.javaClass?.classLoader?.let { ReflectHelper.loadClassOrNull(it, "com.android.settings.MiuiUtils") }
                if (utils == null || ReflectHelper.invokeStaticMethod(utils, "isLiteOrLowDevice") != true) return false
                val colors = MyDeviceConfig.lightColors(style.backgroundColors, isDark(view.context), turn = 0)
                view.background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    IntArray(4) { Color.argb(colors[it * 4 + 3], colors[it * 4], colors[it * 4 + 1], colors[it * 4 + 2]) }
                )
                return true
            }
        }
        return false
    }

    private fun recolor(painter: Any, isDark: Boolean, style: MyDeviceConfig) {
        if (style.backgroundMode != MyDeviceConfig.BACKGROUND_COLORS) return
        val data = ReflectHelper.getFieldValue<Any>(painter, "mBgEffectData") ?: return
        // The page changes from one set to the next and back; the arrays are shared with what it starts with.
        for ((turn, name) in listOf("gradientColors1", "gradientColors2", "gradientColors3").withIndex()) {
            val target = ReflectHelper.getFieldValue<FloatArray>(data, name) ?: continue
            MyDeviceConfig.lightColors(style.backgroundColors, isDark, turn).copyInto(target, endIndex = minOf(16, target.size))
        }
    }

    // endregion

    private val images = Images()

    /** Pictures of the user, read once per import. */
    private class Images {
        private val loaded = HashMap<String, Pair<Int, Bitmap>>()

        fun get(name: String, style: MyDeviceConfig, config: HookConfigStore): Bitmap? {
            loaded[name]?.takeIf { it.first == style.imageRevision }?.let { return it.second }
            val bytes = config.readRemoteFileBytes(name, MyDeviceConfig.MAX_IMAGE_BYTES) ?: return null
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { loaded[name] = style.imageRevision to it }
        }
    }

    private companion object {
        const val TAG_ROW = "hypergo_my_device_row"
        const val TAG_BLENDED = 0x7A060011
        const val INDEX_MODEL = 6
        const val KEY_PROCESSOR = "cpu_item"

        fun idOf(context: Context, type: String, name: String): Int =
            context.resources.getIdentifier(name, type, "com.android.settings")

        fun isDark(context: Context): Boolean =
            context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
}

/** The title as text, as wide as it needs to be but at most [maxWidth]. */
private class TitleDrawable(context: Context, style: MyDeviceConfig, blend: Boolean, maxWidth: Int) : Drawable() {
    private val text = style.titleText
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = Typeface.create(Typeface.DEFAULT, style.titleWeight, false)
        textSize = SIZE_DP * style.titleScale * context.resources.displayMetrics.density
        measureText(text).let { if (it > maxWidth) textSize *= maxWidth / it }
    }
    private val width = ceil(paint.measureText(text)).toInt().coerceAtLeast(1)
    private val height = ceil(paint.fontMetrics.run { descent - ascent }).toInt()

    init {
        val isDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        if (style.titleGradient) {
            paint.shader = LinearGradient(
                0f, 0f, width.toFloat(), 0f,
                style.titleColorStart or OPAQUE, style.titleColorEnd or OPAQUE, Shader.TileMode.CLAMP
            )
        } else {
            // White is what the blending expects; it turns that into the colour of the background.
            paint.color = if (blend || isDark) Color.WHITE else Color.BLACK
        }
    }

    override fun getIntrinsicWidth(): Int = width
    override fun getIntrinsicHeight(): Int = height
    override fun draw(canvas: Canvas) =
        canvas.drawText(text, bounds.left.toFloat(), bounds.top - paint.fontMetrics.ascent, paint)

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val SIZE_DP = 38f
        const val OPAQUE = 0xFF000000.toInt()
    }
}

private class PictureDrawable(context: Context, picture: Bitmap, private val width: Int, private val height: Int) :
    BitmapDrawable(context.resources, picture) {
    init {
        isFilterBitmap = true
    }

    override fun getIntrinsicWidth(): Int = width
    override fun getIntrinsicHeight(): Int = height
}

/** Fills its bounds with [picture], cutting off what is too much. */
private class CoverDrawable(private val picture: Bitmap, dimPercent: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val dim = Color.argb(dimPercent * 255 / 100, 0, 0, 0)

    override fun draw(canvas: Canvas) {
        val scale = max(bounds.width() / picture.width.toFloat(), bounds.height() / picture.height.toFloat())
        val left = bounds.left + (bounds.width() - picture.width * scale) / 2f
        val top = bounds.top + (bounds.height() - picture.height * scale) / 2f
        val count = canvas.save()
        canvas.clipRect(bounds)
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        canvas.drawBitmap(picture, 0f, 0f, paint)
        canvas.restoreToCount(count)
        if (Color.alpha(dim) > 0) canvas.drawColor(dim)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
