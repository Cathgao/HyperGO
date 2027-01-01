package com.eggfine.hypergo.hook.rules.framework

import android.content.Intent
import android.content.pm.ResolveInfo
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

private const val PKG_MI_MARKET = "com.xiaomi.market"
private const val PKG_MI_DOWNLOADS_UI = "com.android.providers.downloads.ui"
private const val ACTION_VIEW_DOWNLOADS = "android.intent.action.VIEW_DOWNLOADS"

private val DOWNLOAD_MIME_TYPES = setOf(
    "application/octet-stream",
    "application/zip",
    "application/x-rar-compressed",
    "application/x-7z-compressed",
    "application/x-bittorrent"
)

/**
 * `stopForceMiStoreAndDownload`: links to an app store or a download do not have to open in the apps of Xiaomi.
 * - `com.android.server.pm.PackageManagerServiceImpl`: `hookChooseBestActivity`, `getMarketResolveInfo`
 * - `com.android.server.pm.ResolveIntentHelper.chooseBestActivity`
 * - `android.app.DownloadManagerImpl.fitDownloadUiResolveInfo`
 */
internal fun HookStrategy.installStopForceMiStoreAndDownloadHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    // 12a. PackageManagerServiceImpl: stop forcing com.xiaomi.market for market:// & mimarket:// links
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.android.server.pm.PackageManagerServiceImpl",
        module
    )?.let { pmsImplCls ->
        ReflectHelper.findAllMethodsByNameOrR8(pmsImplCls, "getMarketResolveInfo")
            .filter { it.parameterCount == 1 && it.returnType == ResolveInfo::class.java }
            .forEach { m ->
                ReflectHelper.hookSafe(module, "${id}_stop_force_market_ri", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.stopForceMiStoreAndDownload) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }

        ReflectHelper.findAllMethodsByNameOrR8(pmsImplCls, "hookChooseBestActivity")
            .filter { it.parameterCount == 6 && it.returnType == ResolveInfo::class.java }
            .forEach { m ->
                ReflectHelper.hookSafe(module, "${id}_stop_force_choose_best", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.stopForceMiStoreAndDownload) {
                        val intent = chain.getArg(0) as? Intent
                        val defaultValue = chain.getArg(5)
                        if (intent != null && isMarketOrDownloadIntent(intent)) {
                            return@hookSafe defaultValue
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
    }

    // 12b. DownloadManagerImpl.fitDownloadUiResolveInfo: stop forcing com.android.providers.downloads.ui
    ReflectHelper.loadClassOrNull(classLoader, "android.app.DownloadManagerImpl")?.let { dmCls ->
        ReflectHelper.findAllMethodsByNameOrR8(dmCls, "fitDownloadUiResolveInfo")
            .filter { it.parameterCount == 2 && it.returnType == ResolveInfo::class.java }
            .forEach { m ->
                ReflectHelper.hookSafe(module, "${id}_stop_force_download_ui_ri", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.stopForceMiStoreAndDownload) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
    }

    // 12c. ResolveIntentHelper.chooseBestActivity: neutralize inflated manifest priority of
    // com.xiaomi.market & com.android.providers.downloads.ui on implicit market/download links
    // using shallow copies so PMS state is never mutated and user preferred apps remain respected.
    ReflectHelper.loadClassOrNull(classLoader, "com.android.server.pm.ResolveIntentHelper")?.let { rihCls ->
        ReflectHelper.findAllMethodsByNameOrR8(rihCls, "chooseBestActivity")
            .filter {
                it.parameterCount == 8 &&
                    it.parameterTypes[1] == Intent::class.java &&
                    List::class.java.isAssignableFrom(it.parameterTypes[5]) &&
                    it.returnType == ResolveInfo::class.java
            }
            .forEach { m ->
                ReflectHelper.hookSafe(module, "${id}_stop_force_rih_choose_best", m) { chain ->
                    if (config.moduleEnabled && config.system.framework.stopForceMiStoreAndDownload) {
                        val intent = chain.getArg(1) as? Intent
                        @Suppress("UNCHECKED_CAST")
                        val query = chain.getArg(5) as? List<ResolveInfo>
                        if (intent != null &&
                            intent.getPackage().isNullOrEmpty() &&
                            intent.component == null &&
                            query != null &&
                            query.size > 1 &&
                            isMarketOrDownloadIntent(intent)
                        ) {
                            val topPkg = query[0].activityInfo?.packageName
                            if ((topPkg == PKG_MI_MARKET || topPkg == PKG_MI_DOWNLOADS_UI) &&
                                query[0].priority != query[1].priority
                            ) {
                                val normalized = ArrayList<ResolveInfo>(query.size)
                                for (ri in query) {
                                    val copy = ResolveInfo(ri)
                                    val pkg = copy.activityInfo?.packageName
                                    if (pkg == PKG_MI_MARKET || pkg == PKG_MI_DOWNLOADS_UI) {
                                        copy.priority = 0
                                    }
                                    normalized.add(copy)
                                }
                                val newArgs = chain.args.toTypedArray()
                                newArgs[5] = normalized
                                return@hookSafe chain.proceed(newArgs)
                            }
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
    }
}

private fun isMarketOrDownloadIntent(intent: Intent): Boolean {
    val action = intent.action
    if (action == ACTION_VIEW_DOWNLOADS) {
        return true
    }
    val scheme = intent.scheme?.lowercase()
    if (scheme == "market" || scheme == "mimarket" || scheme == "magnet") {
        return true
    }
    val dataStr = intent.dataString?.lowercase()
    if (dataStr != null && dataStr.startsWith("content://downloads/")) {
        return true
    }
    val mime = intent.type?.lowercase()
    if (action == Intent.ACTION_VIEW && mime != null && mime in DOWNLOAD_MIME_TYPES) {
        return true
    }
    return false
}
