package com.eggfine.hypergo.hook.rules.home

import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.luckypray.dexkit.query.FindClass
import org.luckypray.dexkit.query.matchers.ClassMatcher
import org.luckypray.dexkit.query.matchers.FieldMatcher
import java.util.Collections
import java.util.WeakHashMap

/**
 * Hide Recents bottom Clear-All (`X`) button for `com.miui.home`.
 *
 * Forensic architecture notes verified on Xiaomi 17 Pro (`pandora`, `OS4.0.6.0.XBLCNXM`, SDK 37):
 * 1. HyperOS 4 Flagship Rust + Flutter Launcher (`RELEASE-8.01.02.9239` / `8.01.02.8602`):
 *    - `com.miui.home` is packaged with `isRustPackage=true`, `usesLibraries=[hyperos.rustruntime.v5]`,
 *      and `dex=[]` (zero `.dex` files in `base.apk`).
 *    - Recents (`com.rust.hyper_launcher.recents.TouchInteractionService` in `libapp_launcher.so`)
 *      and the Clear-All button (`RecentsPageState._insertClearButtonOverlay`,
 *      `_ClearAnimationWidgetState._syncVisibility`, `NormalClearButton`, `PowerClearButton`)
 *      are rendered directly onto the Flutter Canvas inside stripped Dart AOT `lib/arm64-v8a/libapp.so`,
 *      which cannot be hooked from pure Java/ART `libxposed` without a Zygisk / `native_init` C++ AOT patcher.
 *    - When no Java `MiuiHome` classes exist in `classLoader`, this strategy logs a clean diagnostic
 *      (`reason=flutter_rust_zero_dex_launcher`) and skips without opening `DexKitBridge`.
 *
 * 2. Java-DEX `MiuiHome` Editions (HyperOS Pad / Fold / Classic Java `MiuiHome` with `classes.dex`):
 *    - Hooks `com.miui.home.recents.views.RecentsContainer`:
 *      - `isClearContainerVisible(): boolean` -> returns `false` when `hideRecentsClearButton` is active.
 *      - `onFinishInflate()`, `onAttachedToWindow()`, and clear-button visibility update methods ->
 *        tracks `mClearAnimView` (`R.id.clearAnimView`) and sets `View.GONE`, `alpha = 0f`,
 *        `isClickable = false`, `isLongClickable = false`, `isEnabled = false` (zero ghost touch target).
 *    - Guards `View.setVisibility(int)` & `View.setAlpha(float)` via an O(1) `WeakHashMap` check on
 *      tracked `mClearAnimView` instances so Folme / `ObjectAnimator` transitions never re-expose the
 *      button while hidden, and restores live via `config.addOnSystemChangeListener`.
 */
class HomeRecentsHookStrategy : HookStrategy {
    override val id: String = "home_recents_clear_button"
    override val targetPackage: String = "com.miui.home"

    private val trackedContainers: MutableSet<ViewGroup> =
        Collections.newSetFromMap(WeakHashMap())

    private val trackedClearViews: MutableSet<View> =
        Collections.newSetFromMap(WeakHashMap())

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // Fast-path check: verify whether this MiuiHome process actually carries Java MiuiHome DEX code
        // (avoids opening DexKitBridge on HyperOS 4 zero-DEX Rust+Flutter MiuiHome 8.01.x).
        val directRecentsCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.home.recents.views.RecentsContainer"
        )
        val hasJavaLauncherDex = directRecentsCls != null ||
            ReflectHelper.loadClassOrNull(classLoader, "com.miui.home.launcher.Application") != null ||
            ReflectHelper.loadClassOrNull(classLoader, "com.miui.home.launcher.DeviceConfig") != null

        if (!hasJavaLauncherDex) {
            HookLogger.info(
                module,
                "${id}_skipped_native_host",
                "reason=flutter_rust_zero_dex_launcher package=$targetPackage"
            )
            return handles
        }

        val recentsContainerCls = directRecentsCls ?: run {
            val resolvedName = DexKitCacheManager.getOrFindClass("miuihome_recents_container") { bridge ->
                bridge.findClass(
                    FindClass.create().matcher(
                        ClassMatcher.create()
                            .addField(FieldMatcher.create().name("mClearAnimView"))
                    )
                ).singleOrNull()?.name
            }
            resolvedName?.let { ReflectHelper.loadClassOrNull(classLoader, it) }
        }

        if (recentsContainerCls == null) {
            HookLogger.info(
                module,
                "${id}_recents_container_missing",
                "reason=class_not_found package=$targetPackage"
            )
            return handles
        }

        // 1. RecentsContainer.isClearContainerVisible() -> false when hidden
        ReflectHelper.findMethodExactOrR8(recentsContainerCls, "isClearContainerVisible")?.let { m ->
            if (m.returnType == Boolean::class.javaPrimitiveType) {
                ReflectHelper.hookSafe(module, "${id}_is_clear_visible", m) { chain ->
                    if (isHideClearActive(config)) {
                        (chain.thisObject as? ViewGroup)?.let { container ->
                            captureAndSyncContainer(container, hide = true)
                        }
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        // 2. Capture mClearAnimView on inflate / attach / Recents visibility updates
        for (lifecycleMethod in listOf("onFinishInflate", "onAttachedToWindow")) {
            ReflectHelper.findMethodExactOrR8(recentsContainerCls, lifecycleMethod)?.let { m ->
                ReflectHelper.hookAfter(module, "${id}_container_$lifecycleMethod", m) { chain, _ ->
                    val container = chain.thisObject as? ViewGroup ?: return@hookAfter
                    captureAndSyncContainer(container, hide = isHideClearActive(config))
                }?.let { handles.add(it) }
            }
        }

        recentsContainerCls.declaredMethods
            .filter { m ->
                val n = m.name
                n.startsWith("startRecentsAnim") ||
                    n.startsWith("updateClear") ||
                    n.startsWith("showClear") ||
                    n.startsWith("dismissClear") ||
                    n.startsWith("onRecentsVisibleBoundChanged")
            }
            .forEachIndexed { idx, m ->
                ReflectHelper.hookAfter(module, "${id}_clear_sync_$idx", m) { chain, _ ->
                    if (!isHideClearActive(config)) return@hookAfter
                    val container = chain.thisObject as? ViewGroup ?: return@hookAfter
                    captureAndSyncContainer(container, hide = true)
                }?.let { handles.add(it) }
            }

        // 3. Guard View.setVisibility(int) & View.setAlpha(float) for tracked mClearAnimView instances
        //    so Folme / ObjectAnimator animations cannot re-show the clear button while hidden.
        ReflectHelper.findMethodExactOrR8(
            View::class.java,
            "setVisibility",
            Int::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_clear_view_vis_guard", m) { chain ->
                val view = chain.thisObject as? View
                if (view != null && isTrackedClearView(view) && isHideClearActive(config)) {
                    val requested = chain.args.getOrNull(0) as? Int ?: View.VISIBLE
                    if (requested != View.GONE) {
                        view.isClickable = false
                        view.isLongClickable = false
                        view.isEnabled = false
                        return@hookSafe chain.proceed(arrayOf(View.GONE))
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(
            View::class.java,
            "setAlpha",
            Float::class.javaPrimitiveType!!
        )?.let { m ->
            ReflectHelper.hookSafe(module, "${id}_clear_view_alpha_guard", m) { chain ->
                val view = chain.thisObject as? View
                if (view != null && isTrackedClearView(view) && isHideClearActive(config)) {
                    val requested = chain.args.getOrNull(0) as? Float ?: 1f
                    if (requested > 0f) {
                        return@hookSafe chain.proceed(arrayOf(0f))
                    }
                }
                chain.proceed()
            }?.let { handles.add(it) }
        }

        // 4. Live reactive toggle support without restarting MiuiHome
        config.addOnSystemChangeListener {
            mainHandler.post {
                val hide = isHideClearActive(config)
                val containers = synchronized(trackedContainers) { trackedContainers.toList() }
                for (container in containers) {
                    captureAndSyncContainer(container, hide = hide)
                }
                val views = synchronized(trackedClearViews) { trackedClearViews.toList() }
                for (clearView in views) {
                    applyClearViewState(clearView, hide = hide)
                }
            }
        }

        return handles
    }

    private fun isHideClearActive(config: HookConfigStore): Boolean {
        return config.moduleEnabled && config.system.gestureNav.hideRecentsClearButton
    }

    private fun isTrackedClearView(view: View): Boolean {
        return synchronized(trackedClearViews) { trackedClearViews.contains(view) }
    }

    private fun captureAndSyncContainer(container: ViewGroup, hide: Boolean) {
        synchronized(trackedContainers) {
            trackedContainers.add(container)
        }
        val clearView = resolveClearAnimView(container) ?: return
        synchronized(trackedClearViews) {
            trackedClearViews.add(clearView)
        }
        applyClearViewState(clearView, hide = hide)
    }

    private fun resolveClearAnimView(container: ViewGroup): View? {
        ReflectHelper.getFieldValue<View>(container, "mClearAnimView")?.let { return it }
        val res = container.resources ?: return null
        val pkg = container.context?.packageName ?: targetPackage
        val id = res.getIdentifier("clearAnimView", "id", pkg)
        if (id != 0) {
            container.findViewById<View>(id)?.let { return it }
        }
        return null
    }

    private fun applyClearViewState(clearView: View, hide: Boolean) {
        if (hide) {
            clearView.isClickable = false
            clearView.isLongClickable = false
            clearView.isEnabled = false
            clearView.alpha = 0f
            clearView.visibility = View.GONE
        } else {
            clearView.isEnabled = true
            clearView.isClickable = true
            clearView.isLongClickable = true
            clearView.alpha = 1f
            clearView.visibility = View.VISIBLE
        }
    }
}
