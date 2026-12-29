package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.ContentResolver
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookReport
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.HookStrings
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Array as ReflectArray
import java.lang.reflect.Constructor
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Adds a "Use 5G" toggle inside the Mobile Data Quick Settings detail panel
 * (long-press the Mobile Data tile in Control Center).
 *
 * Merged from HyperFlow5G (`FiveGTileHook`), verified on MiuiSystemUI 17.03.260226.r (HyperOS 4 / SDK 37).
 * Handles constructorless R8-shrunk `QSDetailContent$ToggleItem` via `sun.misc.Unsafe.allocateInstance`.
 */
class CellularDetailFiveGStrategy : HookStrategy {
    override val id: String = "cellular_detail_fiveg"
    override val targetPackage: String = "com.android.systemui"

    private val originalMargins = WeakHashMap<View, Int>()

    // Weak identity list (ToggleItem.hashCode mutates when isChecked flips, so avoid WeakHashMap keys)
    private val customToggles = ArrayList<WeakReference<Any>>()
    private val trackedDetailViews: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.notifCc.ccShow5gDetailToggle

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        val detailCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.qs.QSDetailContent",
            module
        ) ?: return handles
        val base = detailCls.name
        val itemCls = ReflectHelper.loadClassOrNull(classLoader, "$base\$Item", module) ?: return handles
        val selectableCls = ReflectHelper.loadClassOrNull(classLoader, "$base\$SelectableItem", module) ?: return handles
        val toggleCls = ReflectHelper.loadClassOrNull(classLoader, "$base\$ToggleItem", module) ?: return handles
        val adapterCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.systemui.qs.tiles.MiuiCellularTile\$CellularDetailAdapter",
            module
        ) ?: return handles

        val factory = runCatching { ToggleItemFactory(itemCls, toggleCls) }.getOrElse { t ->
            HookLogger.warn(module, "${id}_factory_failed", "reason=${t.javaClass.simpleName}", t)
            return handles
        }
        val suffixField = ReflectHelper.findFieldOrNull(detailCls, "suffix") ?: return handles

        val onClick = ReflectHelper.findMethodExactOrR8(adapterCls, "onDetailItemClick", itemCls)
            ?.takeIf { it.returnType == Void.TYPE } ?: return handles
        val setItems = ReflectHelper.findMethodExactOrR8(
            detailCls, "setItems", ReflectArray.newInstance(itemCls, 0).javaClass
        ) ?: return handles
        val update = ReflectHelper.findMethodExactOrR8(adapterCls, "updateItems")
        val feature = HookReport.current
        val radio = runCatching {
            FiveGAccess.resolve(Class.forName("miui.telephony.TelephonyManager", false, classLoader)) {
                HookReport.failed(feature, "${id}_read", it)
                HookLogger.warn(module, "${id}_read_failed", "reason=${it.javaClass.simpleName}", it)
            }
        }.getOrElse {
            HookReport.missing("5G controls: ${it.javaClass.simpleName}")
            HookLogger.warn(module, "${id}_telephony_unavailable", "reason=${it.javaClass.simpleName}", it)
            return handles
        }

        // SystemUI treats every unclaimed ToggleItem as its smart dual-SIM switch. A stale row
        // must be consumed even after the user pauses the module or the radio becomes unavailable.
        val click = ReflectHelper.hookSafe(module, "${id}_on_item_click", onClick) { chain ->
            val item = chain.getArg(0)
            if (item == null || !isCustomToggle(item)) return@hookSafe chain.proceed()
            runCatching {
                if (isEnabled(config)) {
                    radio.change(
                        factory.checkedField?.getBoolean(item),
                        disableNonDataSimFiveG = config.system.commModem.phoneDisableNonDataSimFiveG
                    )
                }
            }.onFailure { HookLogger.warn(module, "${id}_click_failed", "reason=${it.javaClass.simpleName}", it) }
            runCatching { update?.invoke(chain.thisObject) }
                .onFailure { HookLogger.warn(module, "${id}_refresh_failed", "reason=${it.javaClass.simpleName}", it) }
            null
        } ?: return handles

        val insert = ReflectHelper.hookSafe(module, "${id}_set_items", setItems) { chain ->
            if (!isEnabled(config)) return@hookSafe chain.proceed()
            val content = chain.thisObject as? ViewGroup ?: return@hookSafe chain.proceed()
            if (suffixField.get(content) != "Cellular") return@hookSafe chain.proceed()
            val items = chain.getArg(0) as? Array<*> ?: return@hookSafe chain.proceed()
            val index = findInsertIndex(items, selectableCls)
            if (index < 0) return@hookSafe chain.proceed()
            val enabled = radio.read() ?: return@hookSafe chain.proceed()
            val label = HookStrings.get(module, content.context, R.string.dashboard_5g).ifBlank { "5G" }
            val toggle = factory.create(label, enabled)
            @Suppress("UNCHECKED_CAST")
            val result = ReflectArray.newInstance(itemCls, items.size + 1) as Array<Any?>
            System.arraycopy(items, 0, result, 0, index)
            result[index] = toggle
            System.arraycopy(items, index, result, index + 1, items.size - index)
            rememberCustomToggle(toggle)
            chain.proceed(arrayOf(result))
        }
        if (insert == null) {
            runCatching { click.unhook() }
            return handles
        }
        handles.add(click)
        handles.add(insert)

        ReflectHelper.findMethodExactOrR8(
            adapterCls, "createDetailView", Context::class.java, View::class.java, ViewGroup::class.java
        )?.let { create ->
            ReflectHelper.hookAfter(module, "${id}_create_detail_view", create) { chain, res ->
                if (!isEnabled(config) || radio.read() == null) return@hookAfter
                val view = res as? View ?: return@hookAfter
                if (trackedDetailViews.add(view)) {
                    val adjustment = DetailHeightAdjustment { isEnabled(config) }
                    view.addOnAttachStateChangeListener(adjustment)
                    if (view.isAttachedToWindow) adjustment.onViewAttachedToWindow(view)
                    if (update != null && chain.thisObject != null) {
                        val stateObserver = FiveGStateObserver(
                            active = { isEnabled(config) },
                            adapter = WeakReference(chain.thisObject),
                            update = update,
                            onError = { HookLogger.warn(module, "${id}_observe_failed", "reason=${it.javaClass.simpleName}", it) }
                        )
                        view.addOnAttachStateChangeListener(stateObserver)
                        if (view.isAttachedToWindow) stateObserver.onViewAttachedToWindow(view)
                    }
                }
            }?.let(handles::add)
        }
        installToggleTopMarginHook(module, classLoader, detailCls, suffixField, handles)
        return handles
    }

    private fun installToggleTopMarginHook(
        module: XposedModule,
        classLoader: ClassLoader,
        detailCls: Class<*>,
        suffixField: Field,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val adapterCls = ReflectHelper.loadClassOrNull(classLoader, "com.android.systemui.qs.QSDetailContent\$Adapter") ?: return
        val toggleHolderCls = ReflectHelper.loadClassOrNull(classLoader, "com.android.systemui.qs.QSDetailContent\$ToggleItemHolder") ?: return
        val outerField = ReflectHelper.findFieldOrNull(adapterCls, "this\$0") ?: return
        val itemsField = ReflectHelper.findFieldOrNull(detailCls, "items") ?: return
        val itemViewField = ReflectHelper.findFieldOrNull(toggleHolderCls, "itemView") ?: return

        adapterCls.declaredMethods
            .filter { it.name == "onBindViewHolder" && it.parameterCount == 2 && it.parameterTypes[1] == Int::class.javaPrimitiveType }
            .forEachIndexed { idx, m ->
                ReflectHelper.hookAfter(module, "${id}_bind_margin_$idx", m) { chain, _ ->
                    val holder = chain.getArg(0)
                    if (!toggleHolderCls.isInstance(holder)) return@hookAfter
                    val itemView = itemViewField.get(holder) as? View ?: return@hookAfter
                    val mlp = itemView.layoutParams as? ViewGroup.MarginLayoutParams ?: return@hookAfter
                    val content = outerField.get(chain.thisObject) ?: return@hookAfter
                    val items = itemsField.get(content) as? Array<*>
                    val pos = chain.getArg(1) as? Int ?: return@hookAfter
                    val item = items?.getOrNull(pos)
                    if (suffixField.get(content) != "Cellular" || item == null || !isCustomToggle(item)) {
                        originalMargins.remove(itemView)?.let { original ->
                            mlp.topMargin = original
                            itemView.layoutParams = mlp
                        }
                        return@hookAfter
                    }
                    originalMargins.getOrPut(itemView) { mlp.topMargin }
                    val gap = TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP,
                        8f,
                        itemView.resources.displayMetrics
                    ).roundToInt()
                    if (mlp.topMargin != gap) {
                        mlp.topMargin = gap
                        itemView.layoutParams = mlp
                    }
                }?.let(handles::add)
            }
    }

    private fun findInsertIndex(items: Array<*>, selectableCls: Class<*>): Int {
        var insertIndex = -1
        for (i in items.indices.reversed()) {
            val item = items[i]
            if (item != null && isCustomToggle(item)) return -1
            if (insertIndex < 0 && selectableCls.isInstance(item)) {
                insertIndex = i + 1
            }
        }
        return insertIndex
    }

    private fun rememberCustomToggle(item: Any) {
        synchronized(customToggles) {
            customToggles.removeAll { it.get() == null }
            customToggles.add(WeakReference(item))
        }
    }

    private fun isCustomToggle(item: Any): Boolean {
        synchronized(customToggles) {
            for (i in customToggles.indices.reversed()) {
                val target = customToggles[i].get()
                if (target == null) {
                    customToggles.removeAt(i)
                } else if (target === item) {
                    return true
                }
            }
            return false
        }
    }

    private class FiveGStateObserver(
        private val active: () -> Boolean,
        private val adapter: WeakReference<Any>,
        private val update: Method,
        private val onError: (Throwable) -> Unit
    ) : View.OnAttachStateChangeListener {
        private var contentResolver: ContentResolver? = null
        private val refresh = Runnable {
            if (!active()) return@Runnable
            val target = adapter.get() ?: return@Runnable
            runCatching { update.invoke(target) }.onFailure(onError)
        }
        private val observer = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                mainHandler.removeCallbacks(refresh)
                mainHandler.post(refresh)
            }
        }

        override fun onViewAttachedToWindow(view: View) {
            if (!active() || contentResolver != null) return
            val cr = view.context?.contentResolver ?: return
            var registered = false
            runCatching {
                for (key in OBSERVED_SETTINGS) {
                    val uri = Settings.Global.getUriFor(key) ?: continue
                    cr.registerContentObserver(uri, false, observer)
                    registered = true
                }
                if (registered) contentResolver = cr
            }.onFailure { t ->
                if (registered) runCatching { cr.unregisterContentObserver(observer) }
                onError(t)
            }
        }

        override fun onViewDetachedFromWindow(view: View) {
            mainHandler.removeCallbacks(refresh)
            contentResolver?.let { cr ->
                contentResolver = null
                runCatching { cr.unregisterContentObserver(observer) }.onFailure(onError)
            }
        }

        companion object {
            private val OBSERVED_SETTINGS = arrayOf("fiveg_user_enable", "multi_sim_data_call")
            private val mainHandler = Handler(Looper.getMainLooper())
        }
    }

    private class DetailHeightAdjustment(private val active: () -> Boolean) : View.OnAttachStateChangeListener {
        private var container: WeakReference<View>? = null
        private var originalHeight = 0
        private var adjustedHeight = 0

        override fun onViewAttachedToWindow(view: View) {
            if (!active() || view.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return
            var child: View = view
            while (child.parent is View) {
                val parent = child.parent as View
                child = parent
                val id = parent.id
                if (id == View.NO_ID) continue
                val entryName = try {
                    parent.resources.getResourceEntryName(id)
                } catch (_: Resources.NotFoundException) {
                    continue
                }
                if (entryName != "detail_container") continue
                val height = ReflectHelper.invokeMethod(parent, "getMaxHeight") as? Int ?: return
                val extra = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    36f,
                    parent.resources.displayMetrics
                ).roundToInt()
                if (height > 0 && height <= Int.MAX_VALUE - extra) {
                    ReflectHelper.invokeMethod(parent, "setMaxHeight", height + extra)
                    container = WeakReference(parent)
                    originalHeight = height
                    adjustedHeight = height + extra
                    parent.requestLayout()
                }
                return
            }
        }

        override fun onViewDetachedFromWindow(view: View) {
            val c = container?.get()
            container = null
            if (c == null) return
            val cur = ReflectHelper.invokeMethod(c, "getMaxHeight") as? Int ?: return
            if (cur == adjustedHeight) {
                ReflectHelper.invokeMethod(c, "setMaxHeight", originalHeight)
                c.requestLayout()
            }
        }
    }

    private class ToggleItemFactory(itemCls: Class<*>, private val type: Class<*>) {
        val ctor: Constructor<*>?
        val unsafe: Any?
        val allocateInstance: Method?
        val titleField: Field?
        val summaryField: Field?
        val checkedField: Field?

        init {
            if (!itemCls.isAssignableFrom(type)) {
                throw NoSuchMethodException("Unexpected ToggleItem: ${type.name}")
            }
            val ctors = type.declaredConstructors
            if (ctors.isEmpty() && type.superclass == Any::class.java &&
                Modifier.isFinal(type.modifiers) && type.fields.size == 3
            ) {
                // HyperOS 4 R8-shrunk ToggleItem has no constructor and is allocated via Unsafe
                titleField = requireField(type, "title", CharSequence::class.java)
                summaryField = requireField(type, "summary", CharSequence::class.java)
                checkedField = requireField(type, "isChecked", Boolean::class.javaPrimitiveType!!)
                val unsafeCls = Class.forName("sun.misc.Unsafe")
                val singleton = unsafeCls.getDeclaredField("theUnsafe").apply { isAccessible = true }
                unsafe = singleton.get(null)
                allocateInstance = unsafeCls.getMethod("allocateInstance", Class::class.java)
                ctor = null
            } else {
                ctor = try {
                    type.getConstructor(CharSequence::class.java, CharSequence::class.java, Boolean::class.javaPrimitiveType)
                } catch (_: NoSuchMethodException) {
                    type.getConstructor(
                        CharSequence::class.java,
                        CharSequence::class.java,
                        Boolean::class.javaPrimitiveType,
                        Any::class.java
                    )
                }
                unsafe = null
                allocateInstance = null
                titleField = null
                summaryField = null
                checkedField = ReflectHelper.findFieldOrNull(type, "isChecked")
                    ?.takeIf { it.type == Boolean::class.javaPrimitiveType }
            }
        }

        fun create(label: CharSequence, enabled: Boolean): Any {
            ctor?.let {
                return if (it.parameterCount == 3) {
                    it.newInstance(label, null, enabled)
                } else {
                    it.newInstance(label, null, enabled, null)
                }
            }
            val item = allocateInstance!!.invoke(unsafe, type)!!
            titleField!!.set(item, label)
            summaryField!!.set(item, null)
            checkedField!!.setBoolean(item, enabled)
            return item
        }

        private fun requireField(owner: Class<*>, name: String, fieldType: Class<*>): Field {
            val f = owner.getDeclaredField(name)
            val mods = f.modifiers
            if (f.type != fieldType || Modifier.isStatic(mods) || Modifier.isFinal(mods)) {
                throw NoSuchFieldException("Unexpected field: $f")
            }
            f.isAccessible = true
            return f
        }
    }
}
