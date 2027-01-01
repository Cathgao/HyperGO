package com.eggfine.hypergo.hook.rules.settings

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.PowerManager
import android.os.SystemClock
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import com.eggfine.hypergo.hook.core.DeviceTitle
import com.eggfine.hypergo.hook.core.DeviceTokens
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import com.eggfine.hypergo.ui.light.DeviceSceneRenderer
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Method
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
    override val id: String = ID
    override val targetPackage: String = "com.android.settings"
    override val helpers: List<Class<*>> get() = listOf(MovingDrawable::class.java)
    override val matchAllSubProcesses: Boolean = true

    /** Kept enabled with the module, so that the page can be switched on without restarting the settings. */
    override fun isEnabled(config: HookConfigStore): Boolean = config.moduleEnabled

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        currentRatio = { config.statusBar.batteryDetailCurrentRatio }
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

    private val whileAttached = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            val refresh = v.getTag(TAG_LIVE) as? Runnable ?: return
            v.removeCallbacks(refresh)
            v.postDelayed(refresh, LIVE_INTERVAL_MS)
        }

        override fun onViewDetachedFromWindow(v: View) {
            (v.getTag(TAG_LIVE) as? Runnable)?.let(v::removeCallbacks)
        }
    }

    /** The setting for the unit of the current, as it is right now. */
    private var currentRatio: () -> Int = { 0 }

    /** Texts with live values are kept up to date while they can be seen. */
    private fun setText(view: TextView?, text: String) {
        if (view == null || text.isEmpty()) return
        view.text = DeviceTokens.render(view.context, text, currentRatio())
        (view.getTag(TAG_LIVE) as? Runnable)?.let(view::removeCallbacks)
        view.setTag(TAG_LIVE, null)
        if (!DeviceTokens.hasTokens(text)) return
        val refresh = object : Runnable {
            override fun run() {
                if (!isWanted() || SafeModeFuse.isStopped(ID)) return
                try {
                    if (view.isShown) view.text = DeviceTokens.render(view.context, text, currentRatio())
                } finally {
                    // One failure must not end the updates.
                    if (isWanted()) view.postDelayed(this, LIVE_INTERVAL_MS)
                }
            }

            private fun isWanted() = view.getTag(TAG_LIVE) === this && view.isAttachedToWindow
        }
        view.setTag(TAG_LIVE, refresh)
        if (view.getTag(TAG_WATCHED) != true) {
            view.setTag(TAG_WATCHED, true)
            view.addOnAttachStateChangeListener(whileAttached)
        }
        if (view.isAttachedToWindow) view.postDelayed(refresh, LIVE_INTERVAL_MS)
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
        val params = logo.layoutParams as? RelativeLayout.LayoutParams ?: return
        arrangeHeader(card, style, params)
        val isText = style.titleMode == MyDeviceConfig.TITLE_TEXT && style.titleText.isNotBlank()
        val hasOwnColors = style.titleEffect != MyDeviceConfig.EFFECT_BLEND && style.titleEffect != MyDeviceConfig.EFFECT_RISE
        val density = card.resources.displayMetrics.density
        val title: Drawable = when (style.titleMode) {
            MyDeviceConfig.TITLE_TEXT -> {
                if (!isText) return
                val text = DeviceTitle(style, density, isDark(card.context), isBlended && !hasOwnColors, maxTitleWidth(card.context).toFloat())
                params.marginStart -= text.margin.toInt()
                // The version follows the letters, not their shadow.
                params.bottomMargin = -text.margin.toInt()
                TitleDrawable(logo, text)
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
        // Around the middle of the logo it replaces, or down to the button.
        params.topMargin += if (style.titleLayout == MyDeviceConfig.LAYOUT_LOW) {
            params.height - title.intrinsicHeight + (LOW_SHIFT_DP * density).toInt()
        } else {
            (params.height - title.intrinsicHeight) / 2
        }
        params.width = title.intrinsicWidth
        params.height = title.intrinsicHeight
        logo.layoutParams = params
        if (style.titleMode == MyDeviceConfig.TITLE_IMAGE || (isText && hasOwnColors)) endBlending(card, logo)
        logo.background = title
    }

    /** Puts logo, version and button to the start of the page, and the version into a badge. */
    private fun arrangeHeader(card: View, style: MyDeviceConfig, logo: RelativeLayout.LayoutParams) {
        val density = card.resources.displayMetrics.density
        val version = ReflectHelper.getFieldValue<ViewGroup>(card, "mVersionLayout")
        if (style.titleLayout == MyDeviceConfig.LAYOUT_BADGE) {
            val text = ReflectHelper.getFieldValue<TextView>(card, "mVersionNameText") ?: return
            val isDark = isDark(card.context)
            text.setPadding((14 * density).toInt(), (4 * density).toInt(), (14 * density).toInt(), (4 * density).toInt())
            text.setTextColor(if (isDark) Color.WHITE else Color.BLACK)
            text.background = GradientDrawable().apply {
                setColor(if (isDark) 0x4DFFFFFF else 0x99FFFFFF.toInt())
                cornerRadius = 100 * density
            }
            return
        }
        if (style.titleLayout == MyDeviceConfig.LAYOUT_CENTER) return
        val button = ReflectHelper.getFieldValue<View>(card, "mUpdateText")
        val start = (START_MARGIN_DP * density).toInt()
        for (params in listOfNotNull(logo, version?.layoutParams, button?.layoutParams).filterIsInstance<RelativeLayout.LayoutParams>()) {
            params.removeRule(RelativeLayout.CENTER_HORIZONTAL)
            params.addRule(RelativeLayout.ALIGN_PARENT_START)
            params.marginStart = start
        }
        if (style.titleLayout == MyDeviceConfig.LAYOUT_LOW) {
            (button?.layoutParams as? RelativeLayout.LayoutParams)?.let {
                it.width = ViewGroup.LayoutParams.MATCH_PARENT
                it.marginStart = (12 * density).toInt()
                it.marginEnd = (12 * density).toInt()
                it.bottomMargin = (24 * density).toInt()
            }
        } else {
            button?.minimumWidth = (170 * density).toInt()
        }
        version?.requestLayout()
        button?.requestLayout()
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
        if (style.tiles) {
            addTiles(card, style)
            return
        }
        if (style.rows.isEmpty() || card.findViewWithTag<View>(TAG_ROW) != null) return
        val context = card.context
        val layout = idOf(context, "layout", "my_device_info_item").takeIf { it != 0 } ?: return
        // The last view is an offer of the Mi Store, which is hidden most of the time.
        var index = (card.childCount - 1).coerceAtLeast(0)
        for (row in style.rows) {
            val view = LayoutInflater.from(context).inflate(layout, card, false)
            view.tag = TAG_ROW
            view.findViewById<TextView>(idOf(context, "id", "title"))?.text = row.title
            setText(view.findViewById(idOf(context, "id", "summary")), row.value)
            view.findViewById<View>(idOf(context, "id", "arrow_right"))?.visibility = View.GONE
            card.addView(view, index++)
        }
    }

    /**
     * The rows as tiles in two columns, each with its value on top. The rows of the system stay where they are
     * without a height: they keep getting their values, and a tap on a tile goes to them.
     */
    private fun addTiles(card: ViewGroup, style: MyDeviceConfig) {
        if (card.findViewWithTag<View>(TAG_ROW) != null) return
        val context = card.context
        val density = context.resources.displayMetrics.density
        fun dp(value: Float) = (value * density).roundToInt()
        val titleId = idOf(context, "id", "title")
        val valueId = idOf(context, "id", "summary")
        val isDark = isDark(context)
        val ink = if (isDark) Color.WHITE else Color.BLACK
        val solid = (card.background as? GradientDrawable)?.color?.defaultColor ?: if (isDark) 0xFF2C2D32.toInt() else Color.WHITE

        fun tile(title: CharSequence): Pair<View, TextView> {
            val value = TextView(context).apply {
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, 600, false)
                setTextColor(ink)
                maxLines = 2
                setAutoSizeTextTypeUniformWithConfiguration(11, 16, 1, TypedValue.COMPLEX_UNIT_SP)
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
            }
            val label = TextView(context).apply {
                textSize = 13f
                setTextColor((ink and 0xFFFFFF) or (0x99 shl 24))
                text = title
                isSingleLine = true
                ellipsize = TextUtils.TruncateAt.END
            }
            val view = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16f), dp(13f), dp(16f), dp(13f))
                addView(value, LinearLayout.LayoutParams(MATCH, dp(26f)))
                addView(label, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
                background = GradientDrawable().also { applyCardStyle(it, style, density, isDark, solid) }
            }
            return view to value
        }

        val tiles = mutableListOf<View>()
        for (i in 0 until card.childCount) {
            val row = card.getChildAt(i)
            val value = row.findViewById<TextView>(valueId)
            // The warranty and the offers of the shop have more in them than a value.
            if (value == null || row.javaClass.simpleName !in TILE_ROWS || row.visibility == View.GONE) {
                row.background = GradientDrawable().also { applyCardStyle(it, style, density, isDark, solid) }
                (row.layoutParams as? ViewGroup.MarginLayoutParams)?.topMargin = dp(TILE_GAP_DP)
                continue
            }
            val (view, copy) = tile(row.findViewById<TextView>(titleId)?.text ?: "")
            copy.text = value.text
            value.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    copy.text = s?.toString()
                }
            })
            view.setOnClickListener { row.performClick() }
            row.layoutParams = row.layoutParams.also { it.height = 0 }
            tiles += view
        }
        for (row in style.rows) {
            val (view, copy) = tile(row.title)
            setText(copy, row.value)
            tiles += view
        }

        val grid = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            tag = TAG_ROW
        }
        tiles.chunked(2).forEachIndexed { index, pair ->
            val line = LinearLayout(context)
            pair.forEachIndexed { column, view ->
                line.addView(view, LinearLayout.LayoutParams(0, MATCH, 1f).apply { if (column > 0) marginStart = dp(TILE_GAP_DP) })
            }
            if (pair.size == 1) line.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(TILE_GAP_DP) })
            grid.addView(line, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT).apply { if (index > 0) topMargin = dp(TILE_GAP_DP) })
        }
        card.addView(grid, 0, LinearLayout.LayoutParams(MATCH, ViewGroup.LayoutParams.WRAP_CONTENT))
        card.background = null
    }

    private fun applyCardStyle(card: GradientDrawable, style: MyDeviceConfig, density: Float, isDark: Boolean, solid: Int?) {
        val ink = if (isDark) 0xFFFFFF else 0x000000
        when (style.cardStyle) {
            MyDeviceConfig.CARD_GLASS -> {
                card.setColor(if (isDark) 0x52484A52 else 0x70FFFFFF)
                card.setStroke(density.roundToInt(), if (isDark) 0x33FFFFFF else 0x8CFFFFFF.toInt())
            }

            MyDeviceConfig.CARD_OUTLINE -> {
                card.setColor(Color.TRANSPARENT)
                card.setStroke((1.4f * density).roundToInt(), ink or (0x57 shl 24))
            }

            MyDeviceConfig.CARD_NONE -> card.setColor(Color.TRANSPARENT)
            else -> {
                if (solid != null) card.setColor(solid)
                card.alpha = style.cardOpacity * 255 / 100
            }
        }
        card.cornerRadius = (if (style.cardCorner == MyDeviceConfig.CORNER_SYSTEM) USUAL_CORNER_DP else style.cardCorner) * density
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
            if (own is GradientDrawable) {
                applyCardStyle(own, style, rows.resources.displayMetrics.density, isDark(rows.context), solid = null)
            } else {
                own.alpha = if (style.cardStyle == MyDeviceConfig.CARD_SOLID) style.cardOpacity * 255 / 100 else 0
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

            MyDeviceConfig.BACKGROUND_SCENE -> {
                view.background = SceneDrawable(view, style, isDark(view.context))
                return true
            }

            MyDeviceConfig.BACKGROUND_COLORS -> {
                // Slower phones get a picture instead of moving lights.
                val utils = page?.javaClass?.classLoader?.let { ReflectHelper.loadClassOrNull(it, "com.android.settings.MiuiUtils") }
                if (utils == null || ReflectHelper.invokeStaticMethod(utils, "isLiteOrLowDevice") != true) return false
                val isDark = isDark(view.context)
                val colors = MyDeviceConfig.lightColors(style.colorsFor(isDark), isDark, turn = 0)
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
            MyDeviceConfig.lightColors(style.colorsFor(isDark), isDark, turn).copyInto(target, endIndex = minOf(16, target.size))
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
        const val TAG_LIVE = 0x7A060012
        const val TAG_WATCHED = 0x7A060013
        const val LIVE_INTERVAL_MS = 3000L
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val START_MARGIN_DP = 26f

        /** Between the logo of the system and the button there is this much more room. */
        const val LOW_SHIFT_DP = 58f
        const val TILE_GAP_DP = 10f
        const val USUAL_CORNER_DP = 20
        val TILE_ROWS = setOf("MiuiDeviceNameCard", "MiuiMemoryCard", "MiuiVersionNameCard")
        const val INDEX_MODEL = 6
        const val KEY_PROCESSOR = "cpu_item"

        fun idOf(context: Context, type: String, name: String): Int =
            context.resources.getIdentifier(name, type, "com.android.settings")

        fun isDark(context: Context): Boolean =
            context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    }
}

private const val ID = "settings_my_device"

/** A picture in the background of [host] that changes with time while it can be seen. */
private abstract class MovingDrawable(private val host: View, private val pauseMs: Long) : Drawable() {
    protected var seconds = 0f
        private set
    private var last = 0L

    private val next = object : Runnable {
        override fun run() {
            if (!isWanted() || isOver() || SafeModeFuse.isStopped(ID)) return
            var pause = HIDDEN_PAUSE_MS
            try {
                val now = SystemClock.uptimeMillis()
                val isSeen = host.isShown && host.windowVisibility == View.VISIBLE
                if (isSeen) {
                    // Goes on where it stopped when the page comes back.
                    seconds += (now - last).coerceAtMost(100L) / 1000f
                    invalidateSelf()
                }
                last = now
                if (isSeen) pause = pauseMs
            } finally {
                // One failure must not end the movement.
                if (isWanted()) host.postDelayed(this, pause)
            }
        }

        private fun isWanted() = host.background === this@MovingDrawable && host.isAttachedToWindow
    }

    protected open fun isOver(): Boolean = false

    /** @param still what the time stands at when nothing should move */
    protected fun start(moves: Boolean, still: Float) {
        val saver = host.context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        if (!moves || saver || !ValueAnimator.areAnimatorsEnabled()) {
            seconds = still
            return
        }
        last = SystemClock.uptimeMillis()
        host.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = restart()
            override fun onViewDetachedFromWindow(v: View) {
                host.removeCallbacks(next)
            }
        })
        restart()
    }

    private fun restart() {
        host.removeCallbacks(next)
        host.post(next)
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    private companion object {
        const val HIDDEN_PAUSE_MS = 400L
    }
}

private class TitleDrawable(host: View, private val title: DeviceTitle) : MovingDrawable(host, pauseMs = 16L) {
    init {
        start(title.isMoving, still = 4f)
    }

    override fun isOver(): Boolean = title.isFinished(seconds)
    override fun getIntrinsicWidth(): Int = title.width
    override fun getIntrinsicHeight(): Int = title.height

    override fun draw(canvas: Canvas) {
        val count = canvas.save()
        canvas.translate(bounds.left.toFloat(), bounds.top.toFloat())
        title.draw(canvas, seconds)
        canvas.restoreToCount(count)
    }
}

/** One of the moving backgrounds that HyperGO draws; about 30 pictures a second are enough for them. */
private class SceneDrawable(host: View, style: MyDeviceConfig, isDark: Boolean) : MovingDrawable(host, pauseMs = 24L) {
    private val renderer = DeviceSceneRenderer(style.scene, style.colorsFor(isDark), style.sceneShape, isDark)
    private val speed = style.backgroundSpeed
    private val paint = Paint().apply { shader = renderer.shader }

    init {
        start(speed > 0f, still = 0f)
    }

    override fun draw(canvas: Canvas) {
        if (bounds.isEmpty) return
        renderer.prepare(bounds.width().toFloat(), bounds.height().toFloat(), seconds * speed)
        canvas.drawRect(bounds, paint)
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
