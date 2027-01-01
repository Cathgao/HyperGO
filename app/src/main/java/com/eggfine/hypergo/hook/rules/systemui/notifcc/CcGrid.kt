package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ccapi.BridgeLoader
import com.eggfine.hypergo.ccapi.CcCard
import com.eggfine.hypergo.ccapi.CcHost
import com.eggfine.hypergo.ccapi.CcPlan
import com.eggfine.hypergo.hook.core.CcEntry
import com.eggfine.hypergo.hook.core.CcLayout
import com.eggfine.hypergo.hook.core.CcPlanner
import com.eggfine.hypergo.hook.core.CcSize
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SafeModeFuse
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference

/**
 * Cards of the control centre where the user wants them, and in the size that they want.
 *
 * The list, its items and all their animations stay those of HyperOS. Only its layout manager is replaced by `GridLm`,
 * which goes by [CcLayout] while the phone is upright and nobody edits the tiles, and otherwise leaves everything to
 * HyperOS. Only the look of Flyme also has a layout for the phone on its side. Without a layout, and after an error, the
 * control centre has its own layout manager and is as HyperOS, or whoever changed the plugin, made it.
 *
 * Read in the plugin 18.3.2.57.0 (HyperOS 4.0.6) and 18.3.2.91.0 (4.0.10), which are the same here.
 */
internal class CcGrid(private val module: XposedModule, private val loader: ClassLoader, private val config: HookConfigStore) {
    private val main = Handler(Looper.getMainLooper())
    private val bridge by lazy {
        BridgeLoader(module.moduleApplicationInfo.sourceDir, loader, requireNotNull(CcGrid::class.java.classLoader))
    }
    private val shape = PanelShape(module, loader, config)
    private val buttons = PanelButtons(module, loader, config, ::redo)
    private val home = HomeCard(module, loader, config)

    /** The controller of the cards and the one of the other tiles, for the tiles in the groups */
    private var controllers: Pair<Any?, Any?> = null to null
    private val groups = CcLayout.GROUPS.associateWith { GroupCard(loader, it) { controllers } }
    private val own = linkedMapOf<String, CcCard>(CcLayout.RINGER to RingerCard(loader), CcLayout.NETWORK to NetworkCard(loader)) + groups

    /** The look of Flyme, which comes with a layout and cards of its own. */
    private val skin = FlymeSkin(module, loader, config, ::redo, ::word)
    private val flyme by lazy {
        val missing = CcLayout.FLYME.cells.map { it.key }.filter { it.startsWith("fly:") && it !in skin.cards }.toSet()
        CcLayout.FLYME.copy(cells = CcLayout.FLYME.cells.filter { it.key !in missing })
    }
    private val cards: Map<String, CcCard> get() = if (skin.active()) skin.cards else own
    private var contents = emptyMap<CcCard, Any>()
    private val lists = PanelLists(::manager)
    private val kinds = TileKinds()

    /** On its side a wide foldable shows something else on the outer screen. */
    private val turns by lazy {
        val devices = ReflectHelper.loadClassOrNull(loader, "miui.systemui.util.DeviceUtils", module)
        devices != null && ReflectHelper.invokeStaticMethod(devices, "isWideFoldDevice") != true
    }

    /** Whether the module arranges a panel of this [style]. */
    private fun suits(style: Any?): Boolean = when ((style as? Enum<*>)?.name) {
        "VERTICAL" -> true
        "HORIZONTAL" -> skin.active() && turns
        else -> false
    }
    private var distributor = WeakReference<Any>(null)

    @Volatile private var text: String? = null
    @Volatile private var layout: CcLayout? = null

    /** The lists have the layout manager from here. Nothing else may be arranged before that. */
    @Volatile private var isArranged = false

    /** What the settings say, no matter what the panel does at the moment. */
    private fun wanted(): CcLayout? {
        if (!isArranged) return null
        if (skin.active()) return flyme.takeIf { !SafeModeFuse.isTripped(FUSE) }
        val now = config.system.notifCc.ccLayout
        if (!config.system.notifCc.ccLayoutOn) return null
        if (now != text) {
            layout = CcLayout.parse(now)
            text = now
        }
        return layout.takeIf { config.moduleEnabled && !SafeModeFuse.isTripped(FUSE) }
    }

    fun install(handles: MutableList<XposedInterface.HookHandle>) {
        shown = stamp()
        runCatching { skin.install(handles) }.onFailure { HookLogger.warn(module, "cc_flyme", "install", it) }
        shape.install(handles)
        buttons.install(handles)
        home.install(handles)
        installDetails(handles)
        fun type(name: String) = ReflectHelper.loadClassOrNull(loader, PANEL + name, module)
        fun after(owner: Class<*>?, method: String, count: Int, run: (XposedInterface.Chain, Any?) -> Unit) {
            val m = ReflectHelper.findMethodByNameOrR8(owner ?: return, method, count) ?: return HookLogger.warn(module, "method_missing", "id=cc_grid method=$method")
            ReflectHelper.hookAfter(module, "cc_grid_${owner.simpleName}_$method", m) { chain, result -> run(chain, result) }?.let(handles::add)
        }

        // Upright, everything is in the right list. Our own cards go in behind the header.
        after(type("MainPanelContentDistributor"), "distributePanels", 1) { chain, _ ->
            val host = chain.thisObject ?: return@after
            distributor = WeakReference(host)
            skin.header.host = distributor
            buttons.host = distributor
            main.post(buttons::refresh)
            // The fuse is reset without a change of the settings.
            if (arrange()) main.post(::redo)
            val layout = wanted() ?: return@after
            val isTurned = chain.getArg(0) == true
            if (isTurned && !(skin.active() && turns) || !usable(ReflectHelper.getFieldValue<Any>(host, "modeController"), "getMode", "NORMAL")) return@after
            fill(layout)
            val added = cards.keys.filter { layout[it] != null && groups[it]?.specs?.isEmpty() != true }.mapNotNull(::content)
            val right = contents(host, "rightPanelContent") ?: return@after
            if (!isTurned) {
                right.addAll(right.size.coerceAtMost(1), added)
                // Then this button is at the top.
                if (if (skin.active()) skin.header.isThere else buttons.isThere) right.removeAll { ReflectHelper.invokeMethod(it, "getPriority") == EDIT }
                return@after
            }
            val left = contents(host, "leftPanelContent") ?: return@after
            val sides = CcPlanner.sides(left, right, added) { ReflectHelper.invokeMethod(it, "getPriority") as? Int ?: 0 }
            for ((list, now) in listOf(left to sides.first, right to sides.second)) {
                list.clear()
                list.addAll(now)
            }
        }

        // Flyme has one grid from side to side, and no gap in the middle.
        after(type("MainPanelController"), "updateResources", 0) { chain, _ -> close(chain.thisObject ?: return@after) }

        // Details open on the side of what they belong to, and that is the other one now.
        val details = ReflectHelper.loadClassOrNull(loader, DETAILS + "SecondaryPanelControllerBase", module)
        for (owner in listOfNotNull(details, ReflectHelper.loadClassOrNull(loader, DETAILS + "detail.DetailPanelController", module))) {
            val side = ReflectHelper.findMethodExactOrR8(owner, "getRightOrLeft") ?: continue
            ReflectHelper.hookSafe(module, "cc_grid_side_${owner.simpleName}", side) { chain ->
                val isRight = chain.proceed()
                if (isRight is Boolean && isTurned) !isRight else isRight
            }?.let(handles::add)
        }
        skin.loosen(details, "updateContainerConstraint")

        for ((name, key) in listOf(
            "media.MediaPlayerController" to CcLayout.MEDIA, "brightness.BrightnessSliderController" to CcLayout.BRIGHTNESS,
            "volume.VolumeSliderController" to CcLayout.VOLUME, "devicecenter.entry.DeviceCenterEntryController" to CcLayout.DEVICES,
            "devicecontrol.DeviceControlsEntryController" to CcLayout.HOME
        )) {
            val available = ReflectHelper.findMethodByNameOrR8(type(name) ?: continue, "available", 1) ?: continue
            ReflectHelper.hookSafe(module, "cc_grid_available_$key", available) { chain ->
                val isOurs = chain.getArg(0) == false || skin.active() && turns
                if (isOurs && wanted()?.hidden?.contains(key) == true) false else chain.proceed()
            }?.let(handles::add)
        }

        type("media.MediaPlayerController")?.let { owner ->
            val method = ReflectHelper.findMethodExactOrR8(owner, "getType") ?: return@let
            ReflectHelper.hookSafe(module, "cc_grid_media_type", method) { chain ->
                val style = ReflectHelper.getFieldValue<Any>(chain.thisObject, "mainPanelStyleController")
                if (wanted()?.get(CcLayout.MEDIA)?.h == 1 && usable(style, "getStyle", "VERTICAL")) MEDIA_WIDE else chain.proceed()
            }?.let(handles::add)
        }

        for (name in listOf("qs.QSCardsController", "qs.QSListController")) {
            val method = ReflectHelper.findMethodExactOrR8(type(name) ?: continue, "getListItems") ?: continue
            ReflectHelper.hookSafe(module, "cc_grid_items_$name", method) { chain ->
                val list = chain.proceed() as? List<*>
                val owner = chain.thisObject
                if (list == null || owner == null) list else runCatching { sort(owner, list) }.getOrElse { failed(it); list }
            }?.let(handles::add)
        }
    }

    private fun fill(layout: CcLayout) {
        for ((key, card) in groups) card.specs = layout.shown(key)
    }

    /**
     * On the way to the details of a tile HyperOS shows its own card for that tile, which none of our cards looks like. So
     * there is none, and the card stays and fades with the rest of the panel. The look of Flyme has a way of its own.
     */
    private fun installDetails(handles: MutableList<XposedInterface.HookHandle>) {
        fun type(name: String) = ReflectHelper.loadClassOrNull(loader, DETAILS + name, module)
        fun isOurs(from: Any?) = !skin.active() && from?.javaClass?.classLoader is BridgeLoader
        val tiles = type("detail.DetailPanelTilesDelegate") ?: return
        val animator = type("detail.DetailPanelAnimator") ?: return
        val prepare = ReflectHelper.findMethodExactOrR8(tiles, "prepareShow", type("DetailPanelParams") ?: return) ?: return
        val visible = ReflectHelper.findMethodExactOrR8(animator, "onSecondaryVisible", Boolean::class.javaPrimitiveType!!) ?: return
        ReflectHelper.hookAfter(module, "cc_grid_details", prepare) { chain, _ ->
            if (isOurs(ReflectHelper.invokeMethod(chain.getArg(0), "getFromView"))) {
                ReflectHelper.invokeMethod(chain.thisObject, "setFakeView", null)
                ReflectHelper.invokeMethod(chain.thisObject, "setFakeViewScaleContent", null)
                ReflectHelper.getFieldValue<ViewGroup>(ReflectHelper.getFieldValue<Any>(chain.thisObject, "secondaryBinding"), "fakeContainer")?.removeAllViews()
            }
        }?.let(handles::add) ?: return
        skin.loosen(animator, "expand", "collapse", "onAnimComplete")
        ReflectHelper.hookAfter(module, "cc_grid_details_card", visible) { chain, _ ->
            val from = ReflectHelper.getFieldValue<Any>(chain.thisObject, "fromView")
            if (chain.getArg(0) == true && isOurs(from)) (ReflectHelper.invokeMethod(from, "getItemFrame") as? View)?.visibility = View.VISIBLE
        }?.let(handles::add)
    }

    @Suppress("UNCHECKED_CAST")
    private fun contents(host: Any, name: String) = ReflectHelper.getFieldValue<Any>(host, name) as? MutableList<Any>

    private var panel = WeakReference<Any>(null)

    /** The two halves have changed sides, as the phone lies on its side and looks like Flyme. */
    private val isTurned: Boolean
        get() = turns && wanted() != null && skin.active() && (ReflectHelper.invokeMethod(panel.get(), "getStyle") as? Enum<*>)?.name == "HORIZONTAL"
    private var isClosed = false

    private fun close(panel: Any) {
        this.panel = WeakReference(panel)
        val isWanted = isTurned
        if (!isWanted && !isClosed || ReflectHelper.getFieldValue<Boolean>(panel, "useSeparatedPanels") != true) return
        val left = ReflectHelper.getFieldValue<View>(panel, "leftMainPanel") ?: return
        val lp = left.layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val gap = if (isWanted) 0 else PanelLook(left.context).size("control_center_horizontal_margin_center", 27.4f).toInt()
        isClosed = isWanted
        ReflectHelper.setFieldValue(panel, "panelMargin", gap)
        if (lp.marginEnd == gap) return
        lp.marginEnd = gap
        left.layoutParams = lp
    }

    /** [holder] is one of the plugin's lazy references to a controller with a [getter]. */
    private fun usable(holder: Any?, getter: String, state: String): Boolean =
        (ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(holder, "get"), getter) as? Enum<*>)?.name == state

    private fun content(key: String): Any? {
        val card = cards.getValue(key)
        contents[card]?.let { return it }
        return runCatching {
            bridge.bridge("CardContent").getConstructor(CcCard::class.java).newInstance(card)
        }.onSuccess { contents = contents + (card to it) }.onFailure(::failed).getOrNull()
    }

    /**
     * Leaves out what is not shown and makes wide tiles cards. The list may be the one that the controller works with,
     * so it is never changed itself.
     */
    private fun sort(owner: Any, list: List<*>): List<*> {
        val isCards = owner.javaClass.simpleName == "QSCardsController"
        val panel = ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(owner, if (isCards) "qsListController" else "mainPanelController"), "get")
        val main = if (isCards) ReflectHelper.invokeMethod(ReflectHelper.getFieldValue<Any>(panel, "mainPanelController"), "get") else panel
        val plain = (ReflectHelper.invokeMethod(main, "getMode") as? Enum<*>)?.name == "NORMAL" && suits(ReflectHelper.invokeMethod(main, "getStyle"))
        val layout = wanted().takeIf { plain }
        if (!isCards) for (item in list) dress(item ?: continue, layout)
        if (layout == null) return list
        val cardsOwner = if (isCards) owner else ReflectHelper.invokeMethod(owner, "getQsCardsController")
        val tilesOwner = if (isCards) panel else owner
        // A card shows these, so the lists do not.
        controllers = cardsOwner to tilesOwner
        fill(layout)
        val taken = when {
            skin.active() -> FlymeSkin.SPECS.also { skin.source(cardsOwner, tilesOwner) }
            layout[CcLayout.NETWORK] != null -> NetworkCard.SPECS.also { network.source(cardsOwner, tilesOwner) } + layout.grouped()
            else -> layout.grouped()
        }
        return list.filter {
            val spec = ReflectHelper.invokeMethod(it, "getSpec") as? String ?: return@filter true
            if (spec in taken) return@filter false
            !isCards || CcLayout.CARD + spec !in layout.hidden
        }
    }

    /** A tile that is wider than one cell is shown by HyperOS's own card, with its name and its state. */
    private fun dress(record: Any, layout: CcLayout?) {
        if (record.javaClass.simpleName != "QSRecord") return
        val spec = ReflectHelper.invokeMethod(record, "getSpec") as? String ?: return
        kinds.set(record, layout?.let { it[CcLayout.TILE + spec] != null })
    }

    /** Before the adapter is given to its list. The controllers must not be asked for anything yet. */
    fun attach(adapter: Any) {
        ReflectHelper.getFieldValue<Context>(adapter, "context")?.let(shape::attach)
        lists.add(adapter)
        arrange()
    }

    /** Says whether the lists have another layout manager now. */
    private fun arrange(): Boolean {
        val isOurs = config.moduleEnabled && config.system.notifCc.ccArranged && !SafeModeFuse.isTripped(FUSE)
        var isDone = isOurs
        lists.arrange(isOurs) {
            isDone = false
            HookLogger.warn(module, "cc_grid_attach", "layout manager not replaced", it)
        }
        return (isDone != isArranged).also { isArranged = isDone }
    }

    private fun manager(adapter: Any, original: Any, spans: Int): Any {
        val context = requireNotNull(ReflectHelper.getFieldValue<Context>(adapter, "context"))
        val isRight = ReflectHelper.getFieldValue<Boolean>(adapter, "isRightPanel") == true
        return bridge.bridge("GridLm").constructors.single().newInstance(context, spans, original, Host(adapter, context, isRight))
    }

    private var shown = ""

    private val network get() = own.getValue(CcLayout.NETWORK) as NetworkCard

    private fun stamp() = config.system.notifCc.run {
        if (!config.moduleEnabled) "" else if (ccFlyme) "flyme $ccFlymeNoLabels" else if (ccLayoutOn) "$ccLayout\n$ccCorner $ccTileSquare $ccTopButtons $ccHomeDevices" else ""
    }

    private fun word(key: String): String {
        val id = when (key) {
            "wifi" -> R.string.cc_fly_wifi
            "cell" -> R.string.cc_fly_cell
            "bt" -> R.string.cc_fly_bt
            "quietmode" -> R.string.cc_fly_dnd
            "hub" -> R.string.cc_fly_hub
            "idle" -> R.string.cc_fly_idle
            "bell" -> R.string.cc_fly_ring
            "shake" -> R.string.cc_fly_vibrate
            "mute" -> R.string.cc_fly_mute
            "settings" -> R.string.cc_fly_settings
            "edit" -> R.string.cc_fly_edit
            "saved" -> R.string.cc_fly_saved
            "nearby" -> R.string.cc_fly_nearby
            "paired" -> R.string.cc_fly_paired
            else -> return ""
        }
        return HookStrings.get(module, ReflectHelper.currentApplication() ?: return "", id)
    }

    /** After a change of the settings, of which most have nothing to do with the layout. */
    fun refresh() {
        val now = stamp()
        if (now == shown) return
        shown = now
        skin.refresh()
        if (shape.apply()) shape.renew(panel.get()) else shape.refresh()
        buttons.refresh()
        redo()
        home.refresh()
    }

    private fun redo() {
        arrange()
        val host = distributor.get() ?: return
        network.release()
        groups.values.forEach(GroupCard::release)
        skin.release()
        val context = ReflectHelper.invokeMethod(host, "getContext") as? Context ?: return
        val upright = context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
        ReflectHelper.invokeMethod(host, "distributePanels", !upright)
        ReflectHelper.invokeMethod(host, "handleNotifyChanged", false, false)
        // Items that only have another look or place now would be taken for unchanged.
        panel.get()?.let { ReflectHelper.invokeMethod(it, "updateResources") }
        for (name in listOf("getRightAdapter", "getLeftAdapter")) ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(host, name), "notifyDataSetChanged")
    }

    private fun failed(error: Throwable) {
        HookLogger.warn(module, "cc_grid_failed", "layout", error)
        if (SafeModeFuse.recordFailure(module, FUSE, error)) main.post(::redo)
    }

    /** The left list has something to show only with the phone on its side. Then it has the cards, and the right one the tiles. */
    private inner class Host(adapter: Any, private val context: Context, private val isRight: Boolean) : CcHost {
        private val adapter = WeakReference(adapter)
        private val heights = HashMap<String, Int>()
        private var items = emptyList<Any>()
        private var entries = emptyList<CcEntry>()
        private var density = 0

        override fun active(): Boolean {
            if (wanted() == null) return false
            val it = adapter.get() ?: return false
            return ReflectHelper.getFieldValue<Enum<*>>(it, "mode")?.name == "NORMAL" && suits(ReflectHelper.getFieldValue<Any>(it, "style"))
        }

        private fun isTurned() = ReflectHelper.getFieldValue<Enum<*>>(adapter.get(), "style")?.name == "HORIZONTAL"

        private fun px(name: String): Int {
            val id = context.resources.getIdentifier(name, "dimen", PLUGIN)
            return if (id != 0) context.resources.getDimensionPixelSize(id) else 0
        }

        override fun plan(count: Int, width: Int, rtl: Boolean): CcPlan {
            val isTurned = isTurned()
            val layout = checkNotNull(wanted()).let { if (isTurned && isRight) it.copy(cells = emptyList()) else it }
            if (density != context.resources.configuration.densityDpi) {
                density = context.resources.configuration.densityDpi
                heights.clear()
            }
            val cell = (px("control_center_universal_1_row_size") + 2 * px("control_center_universal_margin")).takeIf { it > 0 } ?: (width / CcLayout.COLUMNS)
            val map = ReflectHelper.getFieldValue<Map<Any, List<Any>>>(adapter.get(), "contentMap").orEmpty()
            items = map.values.flatten()
            check(items.size == count) { "items=${items.size} expected=$count" }
            entries = items.map { entry(it, layout, cell) }
            val plan = CcPlanner.plan(entries, layout, width, cell, rtl)
            // Flyme's rows just fit, and only the room below them would make the list move.
            if (skin.active()) ReflectHelper.getFieldValue<View>(adapter.get(), "recyclerView")?.height?.let { CcPlanner.fit(plan, entries, it) }
            return plan
        }

        private fun entry(item: Any, layout: CcLayout, cell: Int): CcEntry {
            val type = ReflectHelper.invokeMethod(item, "getType") as? Int ?: 0
            val key = when (type) {
                HEADER -> return CcEntry(CcEntry.Place.HEAD, heights[HEAD] ?: 0, HEAD)
                TILE -> ("" + ReflectHelper.invokeMethod(item, "getSpec")).let { return CcEntry(CcEntry.Place.TILE, heights[it] ?: cell, it) }
                CARD -> {
                    val spec = "" + ReflectHelper.invokeMethod(item, "getSpec")
                    if (layout[CcLayout.TILE + spec] != null && ReflectHelper.invokeMethod(item, "getAdded") == true) CcLayout.TILE + spec else CcLayout.CARD + spec
                }
                MEDIA, MEDIA_WIDE -> CcLayout.MEDIA
                BRIGHTNESS -> CcLayout.BRIGHTNESS
                VOLUME -> CcLayout.VOLUME
                DEVICES -> CcLayout.DEVICES
                HOME -> CcLayout.HOME
                else -> (cards.entries + own.entries).firstOrNull { it.value.type() == type }?.key
                    ?: return CcEntry(CcEntry.Place.TAIL, heights["$type"] ?: 0, "$type")
            }
            return CcEntry(CcEntry.Place.CARD, heights[key] ?: cell, key, CcLayout.sizes(key).firstOrNull() ?: CcSize(CcLayout.COLUMNS, 1))
        }

        override fun size(position: Int, view: View, width: Int, height: Int) {
            val key = entries[position].key
            if (key != CcLayout.BRIGHTNESS && key != CcLayout.VOLUME) return
            // The bar lies on its side and is turned upright, so its width is the height that is seen.
            val binding = ReflectHelper.invokeMethod(ReflectHelper.invokeMethod(items[position], "getHolder"), "getBinding") ?: return
            val slider = ReflectHelper.getFieldValue<View>(binding, "slider") ?: return
            val lp = slider.layoutParams ?: return
            if (lp.width == height && lp.height == width) return
            lp.width = height
            lp.height = width
            slider.layoutParams = lp
        }

        override fun measured(position: Int, height: Int): Boolean {
            val e = entries[position]
            val rows = wanted()?.get(e.key)?.h ?: e.size.h
            if (e.place == CcEntry.Place.CARD && rows > 1 || height <= 0 && e.place != CcEntry.Place.TAIL) return false
            return heights.put(e.key, height) != height && e.height != height
        }

        override fun failed(error: Throwable) = this@CcGrid.failed(error)
    }

    companion object {
        const val PLUGIN = "miui.systemui.plugin"
        private const val PANEL = "miui.systemui.controlcenter.panel.main."
        private const val DETAILS = "miui.systemui.controlcenter.panel.secondary."
        private const val FUSE = "cc_grid"
        private const val HEAD = "head"

        /** The priority of the button that opens the editor */
        private const val EDIT = 200

        // Item types of the panel
        private const val HEADER = 432337
        const val TILE = 8453
        const val CARD = 2273
        private const val MEDIA = 63342
        private const val MEDIA_WIDE = 63343
        private const val BRIGHTNESS = 274442
        private const val VOLUME = 865269
        private const val DEVICES = 338423
        private const val HOME = 2668765
    }
}
