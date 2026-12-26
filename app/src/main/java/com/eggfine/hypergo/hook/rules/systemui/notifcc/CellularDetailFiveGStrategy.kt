package com.eggfine.hypergo.hook.rules.systemui.notifcc

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.R
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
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

    private var telResolved = false
    private var telInstance: Any? = null
    private var isFiveGCapableMethod: Method? = null
    private var isUserFiveGEnabledMethod: Method? = null
    private var setUserFiveGEnabledMethod: Method? = null

    @Volatile
    private var labelUse5G: String? = null

    // Weak identity list (ToggleItem.hashCode mutates when isChecked flips, so avoid WeakHashMap keys)
    private val customToggles = ArrayList<WeakReference<Any>>()
    private val trackedDetailViews: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.notifCc.ccShow5gDetailToggle

    private fun isActive(config: HookConfigStore): Boolean =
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

        val createDetailView = ReflectHelper.findMethodExactOrR8(
            adapterCls,
            "createDetailView",
            Context::class.java,
            View::class.java,
            ViewGroup::class.java
        )
        val onDetailItemClick = ReflectHelper.findMethodExactOrR8(
            adapterCls,
            "onDetailItemClick",
            itemCls
        )
        val setItems = ReflectHelper.findMethodExactOrR8(
            detailCls,
            "setItems",
            ReflectArray.newInstance(itemCls, 0).javaClass
        )
        val updateItems = factory.checkedField?.let {
            ReflectHelper.findMethodExactOrR8(adapterCls, "updateItems")
        }

        if (onDetailItemClick != null) {
            ReflectHelper.hookSafe(module, "${id}_on_item_click", onDetailItemClick) { chain ->
                val item = chain.getArg(0)
                if (item == null || !isCustomToggle(item)) {
                    return@hookSafe chain.proceed()
                }
                runCatching {
                    val checkedField = factory.checkedField
                    if (updateItems == null) {
                        setUserFiveGEnabled(module, !isUserFiveGEnabled())
                    } else {
                        val checked = checkedField.getBoolean(item)
                        setUserFiveGEnabled(module, checked)
                        updateItems.invoke(chain.thisObject)
                    }
                }.onFailure { t ->
                    HookLogger.warn(module, "${id}_click_failed", "reason=${t.javaClass.simpleName}", t)
                }
                null
            }?.let(handles::add)
        }

        if (createDetailView != null) {
            ReflectHelper.hookAfter(module, "${id}_create_detail_view", createDetailView) { chain, res ->
                if (!isActive(config)) return@hookAfter
                val view = res as? View ?: return@hookAfter
                synchronized(trackedDetailViews) {
                    if (trackedDetailViews.add(view)) {
                        val adj = DetailHeightAdjustment()
                        view.addOnAttachStateChangeListener(adj)
                        if (view.isAttachedToWindow) adj.onViewAttachedToWindow(view)
                    }
                }
            }?.let(handles::add)
        }

        if (setItems != null) {
            ReflectHelper.hookSafe(module, "${id}_set_items", setItems) { chain ->
                if (!isActive(config)) return@hookSafe chain.proceed()
                val content = chain.thisObject as? ViewGroup ?: return@hookSafe chain.proceed()
                @Suppress("UNCHECKED_CAST")
                val items = chain.getArg(0) as? Array<Any?> ?: return@hookSafe chain.proceed()
                if (items.isNotEmpty() && "Cellular" == suffixField.get(content)) {
                    val insertIdx = findInsertIndex(items, selectableCls)
                    if (insertIdx >= 0 && isFiveGCapable(module)) {
                        val label = resolveLabel(module, content.context)
                        val toggle = factory.create(label, isUserFiveGEnabled())
                        @Suppress("UNCHECKED_CAST")
                        val newItems = ReflectArray.newInstance(itemCls, items.size + 1) as Array<Any?>
                        System.arraycopy(items, 0, newItems, 0, insertIdx)
                        newItems[insertIdx] = toggle
                        System.arraycopy(items, insertIdx, newItems, insertIdx + 1, items.size - insertIdx)
                        rememberCustomToggle(toggle)
                        return@hookSafe chain.proceed(arrayOf(newItems))
                    }
                }
                chain.proceed()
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
                    val content = outerField.get(chain.thisObject) ?: return@hookAfter
                    if ("Cellular" != suffixField.get(content)) return@hookAfter
                    val items = itemsField.get(content) as? Array<*> ?: return@hookAfter
                    val pos = chain.getArg(1) as? Int ?: return@hookAfter
                    if (pos !in items.indices) return@hookAfter
                    val item = items[pos] ?: return@hookAfter
                    if (!isCustomToggle(item)) return@hookAfter
                    val itemView = itemViewField.get(holder) as? View ?: return@hookAfter
                    val mlp = itemView.layoutParams as? ViewGroup.MarginLayoutParams ?: return@hookAfter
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

    private fun findInsertIndex(items: Array<Any?>, selectableCls: Class<*>): Int {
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

    private fun resolveLabel(module: XposedModule, hostCtx: Context?): String {
        labelUse5G?.let { return it }
        val resolved = if (hostCtx != null) {
            HookStrings.get(module, hostCtx, R.string.dashboard_5g).ifBlank { "使用 5G 网络" }
        } else {
            "使用 5G 网络"
        }
        labelUse5G = resolved
        return resolved
    }

    private fun ensureTelephony(module: XposedModule) {
        if (telResolved) return
        telResolved = true
        runCatching {
            val cls = Class.forName("miui.telephony.TelephonyManager", false, ClassLoader.getSystemClassLoader())
            val getDefault = cls.getDeclaredMethod("getDefault").apply { isAccessible = true }
            telInstance = getDefault.invoke(null)
            isFiveGCapableMethod = cls.getDeclaredMethod("isFiveGCapable").apply { isAccessible = true }
            isUserFiveGEnabledMethod = cls.getDeclaredMethod("isUserFiveGEnabled").apply { isAccessible = true }
            setUserFiveGEnabledMethod = cls.getDeclaredMethod("setUserFiveGEnabled", Boolean::class.javaPrimitiveType).apply {
                isAccessible = true
            }
        }.onFailure { t ->
            HookLogger.warn(module, "${id}_telephony_unavailable", "reason=${t.javaClass.simpleName}", t)
        }
    }

    private fun isFiveGCapable(module: XposedModule): Boolean {
        ensureTelephony(module)
        val instance = telInstance ?: return false
        val method = isFiveGCapableMethod ?: return false
        return runCatching { method.invoke(instance) == true }.getOrDefault(false)
    }

    private fun isUserFiveGEnabled(): Boolean {
        val instance = telInstance ?: return false
        val method = isUserFiveGEnabledMethod ?: return false
        return runCatching { method.invoke(instance) == true }.getOrDefault(false)
    }

    private fun setUserFiveGEnabled(module: XposedModule, enabled: Boolean) {
        ensureTelephony(module)
        val instance = telInstance ?: return
        val method = setUserFiveGEnabledMethod ?: return
        runCatching { method.invoke(instance, enabled) }.onFailure { t ->
            HookLogger.warn(module, "${id}_set_5g_failed", "reason=${t.javaClass.simpleName}", t)
        }
    }

    private class DetailHeightAdjustment : View.OnAttachStateChangeListener {
        private var container: WeakReference<View>? = null
        private var originalHeight = 0
        private var adjustedHeight = 0

        override fun onViewAttachedToWindow(view: View) {
            if (view.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return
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
                checkedField = null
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
