package com.eggfine.hypergo.hook.rules.search

import android.view.View
import android.content.Context
import android.content.pm.ResolveInfo
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.packageList
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.util.ArrayList

/**
 * HyperOS 4 (`OS4.0.6.0.XBLCNXM`, Android 17 / SDK 37) Share Sheet customization
 * (`com.android.intentresolver` -> `ShareSearchNfcConfig`):
 *
 * 1. `shareUseAospStyle`:
 *    - `com.android.intentresolver.ApplicationStubImpl.useAospVersion() -> true`.
 * 2. `shareBlockPinnedXiaoaiAndPin`:
 *    - `com.android.intentresolver.core.AppLocationSortUtil.checkAppInstalled(Context, String) -> false`
 *      (prevents `UpdateListTask.onPostExecute` from force-pinning XiaoAi / SubScreen / Notes / Mirror / MiShare
 *      into top slots while keeping them naturally listed if installed).
 *    - `com.android.intentresolver.ApplicationStubImpl.compare(ResolveInfo, ResolveInfo) -> 0`
 *      (neutralizes `MiComparator.PRIORITY_PACKAGES` boost).
 * 3. `sharePinnedPackages` & `shareHiddenPackages`:
 *    - Filters hidden packages and promotes pinned packages in exact user-specified order across both
 *      MIUI Share Sheet (`MiuiChooserGridAdapter$UpdateListTask.updateList` + `ChooserGridAdapter.notifyDataSetChangedSafely`)
 *      and AOSP Share Sheet (`ResolverListAdapter.mDisplayList`).
 */
class IntentResolverShareStrategy : HookStrategy {
    override val id: String = "intent_resolver_share_tuner"
    override val targetPackage: String = "com.android.intentresolver"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        val s = config.system.shareSearchNfc
        return config.moduleEnabled && (
            s.shareBlockPinnedXiaoaiAndPin ||
                s.shareUseAospStyle ||
                s.shareHideMiShare ||
                s.sharePinnedPackages.isNotBlank() ||
                s.shareHiddenPackages.isNotBlank()
            )
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 0. The Mi Share row. The share sheet looks it up by its id and goes without it when there is
        // none, so it neither shows up nor starts to look for devices nearby.
        ReflectHelper.loadClassOrNull(classLoader, "com.miui.mishare.app.view.MiShareTransmissionView")?.let { cls ->
            ReflectHelper.findConstructors(cls).forEachIndexed { index, constructor ->
                ReflectHelper.hookAfter(module, "share_hide_mi_share_$index", constructor) { chain, _ ->
                    if (config.moduleEnabled && config.system.shareSearchNfc.shareHideMiShare) {
                        (chain.thisObject as? View)?.id = View.NO_ID
                    }
                }?.let { handles.add(it) }
            }
        }

        // 1. ApplicationStubImpl: AOSP sharesheet toggle & MiComparator priority neutralization
        val appStubCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.intentresolver.ApplicationStubImpl"
        )
        if (appStubCls != null) {
            ReflectHelper.findMethodExactOrR8(appStubCls, "useAospVersion")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "share_use_aosp_version", m) { chain ->
                        if (config.moduleEnabled && config.system.shareSearchNfc.shareUseAospStyle) {
                            true
                        } else {
                            chain.proceed()
                        }
                    }?.let(handles::add)
                }
            }

            ReflectHelper.findMethodExactOrR8(
                appStubCls,
                "compare",
                ResolveInfo::class.java,
                ResolveInfo::class.java
            )?.let { m ->
                if (m.returnType == Int::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "share_disable_mi_priority_compare", m) { chain ->
                        val s = config.system.shareSearchNfc
                        if (config.moduleEnabled &&
                            (s.shareBlockPinnedXiaoaiAndPin || s.sharePinnedPackages.isNotBlank())
                        ) {
                            0
                        } else {
                            chain.proceed()
                        }
                    }?.let(handles::add)
                }
            }
        }

        // 2. AppLocationSortUtil.checkAppInstalled: block forced XiaoAi / SubScreen / Notes / Mirror pinning
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.intentresolver.core.AppLocationSortUtil"
        )?.let { sortUtilCls ->
            ReflectHelper.findMethodExactOrR8(
                sortUtilCls,
                "checkAppInstalled",
                Context::class.java,
                String::class.java
            )?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "share_block_forced_pin_check", m) { chain ->
                        if (config.moduleEnabled && config.system.shareSearchNfc.shareBlockPinnedXiaoaiAndPin) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let(handles::add)
                }
            }
        }

        // 3. MIUI Share Sheet rerank & hide (MiuiChooserGridAdapter$UpdateListTask)
        val updateTaskCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.intentresolver.adapter.MiuiChooserGridAdapter\$UpdateListTask"
        )
        if (updateTaskCls != null) {
            ReflectHelper.findMethodExactOrR8(updateTaskCls, "updateList")?.let { m ->
                if (List::class.java.isAssignableFrom(m.returnType)) {
                    ReflectHelper.hookSafe(module, "share_miui_update_list", m) { chain ->
                        val rawList = chain.proceed() as? List<*> ?: return@hookSafe null
                        if (!config.moduleEnabled) return@hookSafe rawList
                        val s = config.system.shareSearchNfc
                        val pinned = packageList(s.sharePinnedPackages)
                        val hidden = packageList(s.shareHiddenPackages).toHashSet()
                        if (pinned.isEmpty() && hidden.isEmpty()) {
                            rawList
                        } else {
                            rerankAndFilterTargets(rawList, pinned, hidden)
                        }
                    }?.let(handles::add)
                }
            }

            // Re-enforce pinned order after UpdateListTask.onPostExecute populates mGroupedTargets
            // (in case AppLocationSortUtil shifted items when shareBlockPinnedXiaoaiAndPin is off).
            ReflectHelper.findMethodExactOrR8(updateTaskCls, "onPostExecute", Any::class.java)?.let { m ->
                ReflectHelper.hookSafe(module, "share_miui_post_execute_pin", m) { chain ->
                    if (!config.moduleEnabled) return@hookSafe chain.proceed()
                    val s = config.system.shareSearchNfc
                    val pinned = packageList(s.sharePinnedPackages)
                    val hidden = packageList(s.shareHiddenPackages).toHashSet()
                    if (pinned.isEmpty() && hidden.isEmpty()) {
                        return@hookSafe chain.proceed()
                    }
                    val result = chain.proceed()
                    val taskObj = chain.thisObject
                    val groupedRef = ReflectHelper.getFieldValue<WeakReference<*>>(taskObj, "mGroupedTargets")
                    @Suppress("UNCHECKED_CAST")
                    val groupedList = groupedRef?.get() as? MutableList<Any?>
                    if (groupedList != null && groupedList.isNotEmpty()) {
                        val updated = rerankAndFilterTargets(groupedList, pinned, hidden)
                        if (updated != groupedList) {
                            groupedList.clear()
                            groupedList.addAll(updated)
                            val gridAdapter = ReflectHelper.getFieldValue<WeakReference<*>>(
                                taskObj,
                                "mChooserGridAdapter"
                            )?.get()
                            ReflectHelper.invokeMethod(gridAdapter, "notifyDataSetChangedSafely")
                        }
                    }
                    result
                }?.let(handles::add)
            }
        }

        // 4. AOSP Share Sheet / Resolver fallback (ResolverListAdapter.mDisplayList)
        ReflectHelper.loadClassOrNull(classLoader, "com.android.intentresolver.ResolverListAdapter")
            ?.let { resolverAdapterCls ->
                for (methodName in listOf("onRebuildComplete", "postListReadyRunnable")) {
                    for (m in ReflectHelper.findAllMethodsByNameOrR8(resolverAdapterCls, methodName)) {
                        ReflectHelper.hookBefore(module, "share_aosp_${m.name}_${m.parameterCount}", m) { chain ->
                            if (!config.moduleEnabled) return@hookBefore
                            val s = config.system.shareSearchNfc
                            if (!s.shareUseAospStyle) return@hookBefore
                            val pinned = packageList(s.sharePinnedPackages)
                            val hidden = packageList(s.shareHiddenPackages).toHashSet()
                            if (pinned.isEmpty() && hidden.isEmpty()) return@hookBefore
                            val adapter = chain.thisObject ?: return@hookBefore
                            @Suppress("UNCHECKED_CAST")
                            val displayList = ReflectHelper.getFieldValue<MutableList<Any?>>(
                                adapter,
                                "mDisplayList"
                            ) ?: return@hookBefore
                            if (displayList.isEmpty()) return@hookBefore
                            val updated = rerankAndFilterTargets(displayList, pinned, hidden)
                            displayList.clear()
                            displayList.addAll(updated)
                        }?.let(handles::add)
                    }
                }
            }

        return handles
    }

    private fun rerankAndFilterTargets(
        source: List<*>,
        pinnedPackages: List<String>,
        hiddenPackages: Set<String>
    ): ArrayList<Any?> {
        val filtered = ArrayList<Any?>(source.size)
        for (item in source) {
            if (item == null) continue
            val pkg = extractTargetPackageName(item)
            if (pkg != null && pkg in hiddenPackages) continue
            filtered.add(item)
        }
        if (pinnedPackages.isEmpty() || filtered.size <= 1) {
            return filtered
        }

        val rankMap = HashMap<String, Int>(pinnedPackages.size * 2)
        pinnedPackages.forEachIndexed { idx, pkg -> rankMap[pkg] = idx }

        val pinnedBuckets = Array(pinnedPackages.size) { ArrayList<Any?>() }
        val remaining = ArrayList<Any?>(filtered.size)

        for (item in filtered) {
            val pkg = extractTargetPackageName(item)
            val rank = if (pkg != null) rankMap[pkg] else null
            if (rank != null) {
                pinnedBuckets[rank].add(item)
            } else {
                remaining.add(item)
            }
        }

        val result = ArrayList<Any?>(filtered.size)
        for (bucket in pinnedBuckets) {
            result.addAll(bucket)
        }
        result.addAll(remaining)
        return result
    }

    private fun extractTargetPackageName(target: Any?): String? {
        if (target == null) return null
        val resolveInfo = ReflectHelper.getFieldValue<ResolveInfo>(target, "mResolveInfo")
            ?: (ReflectHelper.invokeMethod(target, "getResolveInfo") as? ResolveInfo)
        resolveInfo?.activityInfo?.packageName?.takeIf { it.isNotEmpty() }?.let { return it }

        val comp = ReflectHelper.invokeMethod(target, "getResolvedComponentName") as? android.content.ComponentName
        return comp?.packageName?.takeIf { it.isNotEmpty() }
    }
}
