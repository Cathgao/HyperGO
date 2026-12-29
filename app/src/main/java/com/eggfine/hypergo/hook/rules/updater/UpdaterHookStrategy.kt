package com.eggfine.hypergo.hook.rules.updater

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.eggfine.hypergo.hook.core.DexKitCacheManager
import com.eggfine.hypergo.hook.core.DexMethodDescriptor
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.packageList
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method

/**
 * System Updater enhancement & control for HyperOS 4 (`com.android.updater`).
 *
 * Verified against real HyperOS 4.0.6.0 `com.android.updater.apk`:
 * - `miui.util.FeatureParser`: `hasFeature(String, int)Z` & `getBoolean(String, boolean)Z` (`"support_ota_validate"`)
 * - `f0.l`: `o1()Z` (OTA validate), `H()String` (`ro.product.mod_device`), `z()String` & `A()String` (`Build.VERSION.RELEASE`),
 *   `R()String` (`ro.mi.os.version.incremental`), `Z()String` (`ro.mi.os.version.name`)
 * - `B2.m4`: `u()String` (`ro.mi.os.version.incremental`), `s()String` (`ro.mi.os.version.name`)
 * - `q0.x`: `E()String` (`persist.sys.xms.version`), `x2.t`: `l()String` / `m()String`, `B2.Z`: `a()String`
 * - `com.android.updater.NewVersionDialogActivity`: `onCreate(Bundle)`, `onNewIntent(Intent)`, `onResume()`, `U0(int)`
 * - `com.android.updater.AutoDownloadManager`: `k/l/m/n/o/p(...)Z`
 * - `q0.v.b(Context)Z` (`auto_download`)
 * - `com.android.updater.xms.bean.XmsUpdateInfo`: `<init>`, `readFromParcel`, `getHasXmsUpdate()I`, `getPkgCnt()I`, `getPkgs()List`, `getPkgsFromJson(JSONObject)List`
 * - `android.os.UpdateEngine`: `applyPayload(String, long, long, String[])` & `applyPayload(AssetFileDescriptor, String[])`
 * - `android.os.SystemProperties` & `miuix.core.util.SystemProperties`: `mod_device`, Android & HyperOS/XMS version spoofing
 */
class UpdaterHookStrategy : HookStrategy {
    override val id: String = "system_updater_control"
    override val targetPackage: String = "com.android.updater"
    override val matchAllSubProcesses: Boolean = true

    override fun isEnabled(config: HookConfigStore): Boolean {
        return config.moduleEnabled
    }

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()

        // 1. Disable local OTA package validation
        ReflectHelper.loadClassOrNull(classLoader, "miui.util.FeatureParser", module)?.let { cls ->
            ReflectHelper.findMethodExactOrR8(
                cls,
                "hasFeature",
                String::class.java,
                Int::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_ota_has_feature", m) { chain ->
                    if (config.moduleEnabled &&
                        config.system.updater.disableOtaValidate &&
                        chain.getArg(0) == "support_ota_validate"
                    ) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(
                cls,
                "getBoolean",
                String::class.java,
                Boolean::class.javaPrimitiveType!!
            )?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_ota_get_bool", m) { chain ->
                    if (config.moduleEnabled &&
                        config.system.updater.disableOtaValidate &&
                        chain.getArg(0) == "support_ota_validate"
                    ) {
                        false
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
        installOlderPatch(module, classLoader, config, handles)
        ReflectHelper.loadClassOrNull(classLoader, "f0.l")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "o1")?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_ota_l_o1", m) { chain ->
                        if (config.moduleEnabled && config.system.updater.disableOtaValidate) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
            ReflectHelper.findMethodExactOrR8(cls, "H")?.let { m ->
                if (m.returnType == String::class.java) {
                    ReflectHelper.hookSafe(module, "${id}_mod_device_h", m) { chain ->
                        val spoof = config.system.updater.spoofModDevice.trim()
                        if (config.moduleEnabled && spoof.isNotBlank()) spoof else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        // 2. Block auto-update dialog & background auto-download
        ReflectHelper.loadClassOrNull(classLoader, "com.android.updater.NewVersionDialogActivity", module)
            ?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, "onCreate", Bundle::class.java)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_block_dialog_create", m) { chain, _ ->
                        if (config.moduleEnabled && config.system.updater.blockAutoUpdateDialog) {
                            (chain.thisObject as? Activity)?.finish()
                        }
                    }?.let { handles.add(it) }
                }
                ReflectHelper.findMethodExactOrR8(cls, "onNewIntent", Intent::class.java)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_block_dialog_new_intent", m) { chain, _ ->
                        if (config.moduleEnabled && config.system.updater.blockAutoUpdateDialog) {
                            (chain.thisObject as? Activity)?.finish()
                        }
                    }?.let { handles.add(it) }
                }
                ReflectHelper.findMethodExactOrR8(cls, "onResume")?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_block_dialog_resume", m) { chain, _ ->
                        if (config.moduleEnabled && config.system.updater.blockAutoUpdateDialog) {
                            (chain.thisObject as? Activity)?.finish()
                        }
                    }?.let { handles.add(it) }
                }
                ReflectHelper.findMethodExactOrR8(cls, "U0", Int::class.javaPrimitiveType!!)?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_block_dialog_u0", m) { chain ->
                        if (config.moduleEnabled && config.system.updater.blockAutoUpdateDialog) {
                            (chain.thisObject as? Activity)?.finish()
                            null
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }

        ReflectHelper.loadClassOrNull(classLoader, "com.android.updater.AutoDownloadManager")?.let { cls ->
            val blockNames = setOf("k", "l", "m", "n", "o", "p")
            for (m in cls.declaredMethods) {
                if (m.name in blockNames && m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_autodl_${m.name}_${m.parameterCount}", m) { chain ->
                        if (config.moduleEnabled && config.system.updater.blockAutoUpdateDialog) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        ReflectHelper.loadClassOrNull(classLoader, "q0.v")?.let { cls ->
            ReflectHelper.findMethodByNameOrR8(cls, "b", 1)?.let { m ->
                if (m.returnType == Boolean::class.javaPrimitiveType) {
                    ReflectHelper.hookSafe(module, "${id}_q0_auto_dl", m) { chain ->
                        if (config.moduleEnabled && config.system.updater.blockAutoUpdateDialog) {
                            false
                        } else {
                            chain.proceed()
                        }
                    }?.let { handles.add(it) }
                }
            }
        }

        // 3. Block or fine-grained filter SOTA silent component updates across fields, Parcel & getters
        ReflectHelper.loadClassOrNull(classLoader, "com.android.updater.xms.bean.XmsUpdateInfo", module)
            ?.let { cls ->
                ReflectHelper.findConstructors(cls).forEachIndexed { idx, ctor ->
                    ReflectHelper.hookAfter(module, "${id}_sota_ctor_$idx", ctor) { chain, _ ->
                        if (!config.moduleEnabled) return@hookAfter
                        val upd = config.system.updater
                        val filterSet = packageList(upd.sotaFilterPackages).toSet()
                        if (upd.blockSotaUpdates || filterSet.isNotEmpty()) {
                            sanitizeXmsUpdateInfo(chain.thisObject, upd.blockSotaUpdates, filterSet)
                        }
                    }?.let { handles.add(it) }
                }
                ReflectHelper.findMethodByNameOrR8(cls, "readFromParcel", 1)?.let { m ->
                    ReflectHelper.hookAfter(module, "${id}_sota_parcel", m) { chain, _ ->
                        if (!config.moduleEnabled) return@hookAfter
                        val upd = config.system.updater
                        val filterSet = packageList(upd.sotaFilterPackages).toSet()
                        if (upd.blockSotaUpdates || filterSet.isNotEmpty()) {
                            sanitizeXmsUpdateInfo(chain.thisObject, upd.blockSotaUpdates, filterSet)
                        }
                    }?.let { handles.add(it) }
                }
                ReflectHelper.findMethodExactOrR8(cls, "getHasXmsUpdate")?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_sota_getHasXmsUpdate", m) { chain ->
                        if (!config.moduleEnabled) return@hookSafe chain.proceed()
                        val upd = config.system.updater
                        if (upd.blockSotaUpdates) return@hookSafe 0
                        val filterSet = packageList(upd.sotaFilterPackages).toSet()
                        if (filterSet.isNotEmpty()) {
                            sanitizeXmsUpdateInfo(chain.thisObject, false, filterSet)
                            val pkgs = ReflectHelper.getFieldValue<List<*>>(chain.thisObject, "pkgs")
                            if (pkgs != null && pkgs.isEmpty()) return@hookSafe 0
                        }
                        chain.proceed()
                    }?.let { handles.add(it) }
                }
                ReflectHelper.findMethodExactOrR8(cls, "getPkgCnt")?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_sota_getPkgCnt", m) { chain ->
                        if (!config.moduleEnabled) return@hookSafe chain.proceed()
                        val upd = config.system.updater
                        if (upd.blockSotaUpdates) return@hookSafe 0
                        val filterSet = packageList(upd.sotaFilterPackages).toSet()
                        if (filterSet.isNotEmpty()) {
                            sanitizeXmsUpdateInfo(chain.thisObject, false, filterSet)
                            val pkgs = ReflectHelper.getFieldValue<List<*>>(chain.thisObject, "pkgs")
                            if (pkgs != null) return@hookSafe pkgs.size
                        }
                        chain.proceed()
                    }?.let { handles.add(it) }
                }
                for (listGetter in listOf("getPkgs", "getPkgsFromJson")) {
                    ReflectHelper.findMethodByNameOrR8(cls, listGetter)?.let { m ->
                        ReflectHelper.hookSafe(module, "${id}_sota_$listGetter", m) { chain ->
                            if (!config.moduleEnabled) return@hookSafe chain.proceed()
                            val upd = config.system.updater
                            if (upd.blockSotaUpdates) return@hookSafe ArrayList<String>()
                            val filterSet = packageList(upd.sotaFilterPackages).toSet()
                            val rawList = chain.proceed()
                            if (filterSet.isNotEmpty() && rawList is List<*>) {
                                val filtered = ArrayList<String>(rawList.size)
                                for (item in rawList) {
                                    val pkg = (item as? String)?.trim()
                                    if (!pkg.isNullOrEmpty() && pkg !in filterSet) {
                                        filtered.add(pkg)
                                    }
                                }
                                chain.thisObject?.let { info ->
                                    ReflectHelper.setFieldValue(info, "pkgs", filtered)
                                    ReflectHelper.setFieldValue(info, "pkgCnt", filtered.size)
                                    if (filtered.isEmpty()) {
                                        ReflectHelper.setFieldValue(info, "hasXmsUpdate", 0)
                                    }
                                }
                                filtered
                            } else {
                                rawList
                            }
                        }?.let { handles.add(it) }
                    }
                }
            }

        // 4. Android version & HyperOS / XMS version spoofing across helper classes
        ReflectHelper.loadClassOrNull(classLoader, "f0.l")?.let { cls ->
            ReflectHelper.findMethodExactOrR8(cls, "z")?.takeIf { it.returnType == String::class.java }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_android_ver_z", m) { chain ->
                    val spoof = config.system.updater.spoofAndroidVersion.trim()
                    if (config.moduleEnabled && spoof.isNotBlank()) spoof else chain.proceed()
                }?.let { handles.add(it) }
            }
            ReflectHelper.findMethodExactOrR8(cls, "A")?.takeIf { it.returnType == String::class.java }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_android_ver_a", m) { chain ->
                    val spoof = config.system.updater.spoofAndroidVersion.trim()
                    if (config.moduleEnabled && spoof.isNotBlank()) {
                        formatAndroidMajorMinor(spoof)
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }
        for ((clsName, methodName) in listOf("x2.t" to "m", "B2.Z" to "a")) {
            ReflectHelper.loadClassOrNull(classLoader, clsName)?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, methodName)?.takeIf { it.returnType == String::class.java }?.let { m ->
                    ReflectHelper.hookSafe(module, "${id}_android_ver_${clsName.replace('.', '_')}_$methodName", m) { chain ->
                        val spoof = config.system.updater.spoofAndroidVersion.trim()
                        if (config.moduleEnabled && spoof.isNotBlank()) spoof else chain.proceed()
                    }?.let { handles.add(it) }
                }
            }
        }

        val hookedOsMethods = HashSet<String>()
        resolveZeroArgStringMethods(
            classLoader = classLoader,
            cacheKey = "upd_os_incremental",
            uniqueString = "ro.mi.os.version.incremental",
            fallbacks = listOf("f0.l" to "R", "B2.m4" to "u", "x2.t" to "l")
        ).forEachIndexed { idx, m ->
            if (hookedOsMethods.add("${m.declaringClass.name}#${m.name}")) {
                ReflectHelper.hookSafe(module, "${id}_os_inc_$idx", m) { chain ->
                    val spoof = config.system.updater.spoofOsVersion.trim()
                    if (config.moduleEnabled && spoof.isNotBlank()) {
                        normalizeOsIncremental(spoof)
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        resolveZeroArgStringMethods(
            classLoader = classLoader,
            cacheKey = "upd_os_short_name",
            uniqueString = "ro.mi.os.version.name",
            fallbacks = listOf("f0.l" to "Z", "B2.m4" to "s")
        ).forEachIndexed { idx, m ->
            if (hookedOsMethods.add("${m.declaringClass.name}#${m.name}")) {
                ReflectHelper.hookSafe(module, "${id}_os_name_$idx", m) { chain ->
                    val spoof = config.system.updater.spoofOsVersion.trim()
                    if (config.moduleEnabled && spoof.isNotBlank()) {
                        normalizeOsShortName(spoof)
                    } else {
                        chain.proceed()
                    }
                }?.let { handles.add(it) }
            }
        }

        resolveZeroArgStringMethods(
            classLoader = classLoader,
            cacheKey = "upd_xms_version",
            uniqueString = "persist.sys.xms.version",
            fallbacks = listOf("q0.x" to "E")
        ).forEachIndexed { idx, m ->
            if (hookedOsMethods.add("${m.declaringClass.name}#${m.name}")) {
                ReflectHelper.hookSafe(module, "${id}_xms_ver_$idx", m) { chain ->
                    val spoof = config.system.updater.spoofOsVersion.trim()
                    if (config.moduleEnabled && spoof.isNotBlank()) spoof else chain.proceed()
                }?.let { handles.add(it) }
            }
        }

        // 5. SystemProperties spoofing (mod_device, Android version & HyperOS/XMS version)
        //    The whole app reads properties through these.
        config.whenSystemNeeds({ with(it.updater) { spoofModDevice + spoofAndroidVersion + spoofOsVersion }.isNotBlank() }) {
            for (propClsName in listOf("android.os.SystemProperties", "miuix.core.util.SystemProperties")) ReflectHelper.loadClassOrNull(classLoader, propClsName)?.let { spCls ->
                ReflectHelper.findAllMethodsByNameOrR8(spCls, "get")
                    .filter { it.parameterCount in 1..2 && it.parameterTypes[0] == String::class.java }
                    .forEachIndexed { idx, m ->
                        ReflectHelper.hookSafe(
                            module,
                            "${id}_sysprop_${spCls.name.replace('.', '_')}_${m.parameterCount}_$idx",
                            m
                        ) { chain ->
                            if (!config.moduleEnabled) return@hookSafe chain.proceed()
                            val upd = config.system.updater
                            val key = chain.getArg(0) as? String ?: return@hookSafe chain.proceed()
                            when (key) {
                                "ro.product.mod_device" -> {
                                    val spoof = upd.spoofModDevice.trim()
                                    if (spoof.isNotBlank()) spoof else chain.proceed()
                                }
                                "ro.build.version.release",
                                "ro.system.build.version.release",
                                "ro.vendor.build.version.release" -> {
                                    val spoof = upd.spoofAndroidVersion.trim()
                                    if (spoof.isNotBlank()) spoof else chain.proceed()
                                }
                                "ro.mi.os.version.incremental", "ro.build.version.incremental" -> {
                                    val spoof = upd.spoofOsVersion.trim()
                                    if (spoof.isNotBlank()) normalizeOsIncremental(spoof) else chain.proceed()
                                }
                                "ro.mi.os.version.name" -> {
                                    val spoof = upd.spoofOsVersion.trim()
                                    if (spoof.isNotBlank()) normalizeOsShortName(spoof) else chain.proceed()
                                }
                                "persist.sys.xms.version" -> {
                                    val spoof = upd.spoofOsVersion.trim()
                                    if (spoof.isNotBlank()) spoof else chain.proceed()
                                }
                                else -> chain.proceed()
                            }
                        }?.let { handles.add(it) }
                    }
            }
        }

        return handles
    }

    /**
     * `update_engine` refuses an update whose security patch is older than what `ro.build.version.security_patch` says,
     * with the same error as for an older build (51). Other modules change that property. The signature, the hashes and the
     * age of the build are still checked.
     */
    private fun installOlderPatch(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        val engine = ReflectHelper.loadClassOrNull(classLoader, "android.os.UpdateEngine", module) ?: return
        for (method in ReflectHelper.findAllMethodsByNameOrR8(engine, "applyPayload")) {
            val last = method.parameterCount - 1
            if (method.parameterTypes.lastOrNull() != Array<String>::class.java) continue
            ReflectHelper.hookSafe(module, "${id}_older_patch_${method.parameterCount}", method) { chain ->
                @Suppress("UNCHECKED_CAST")
                val headers = chain.getArg(last) as? Array<String>
                if (headers == null || !config.moduleEnabled || !config.system.updater.allowOlderPatch) return@hookSafe chain.proceed()
                val args = Array(method.parameterCount) { if (it == last) allowingOlderPatch(headers) else chain.getArg(it) }
                chain.proceed(args)
            }?.let(handles::add)
        }
    }

    private fun sanitizeXmsUpdateInfo(info: Any?, blockAll: Boolean, filterSet: Set<String>) {
        if (info == null) return
        if (blockAll) {
            ReflectHelper.setFieldValue(info, "hasXmsUpdate", 0)
            ReflectHelper.setFieldValue(info, "pkgCnt", 0)
            ReflectHelper.setFieldValue(info, "pkgs", ArrayList<String>())
            ReflectHelper.getFieldValue<MutableMap<*, *>>(info, "changeLogMap")?.let { map ->
                runCatching { map.clear() }
            }
            return
        }
        if (filterSet.isEmpty()) return

        val rawPkgs = ReflectHelper.getFieldValue<List<*>>(info, "pkgs")
        if (rawPkgs != null) {
            val filtered = ArrayList<String>(rawPkgs.size)
            for (item in rawPkgs) {
                val pkg = (item as? String)?.trim()
                if (!pkg.isNullOrEmpty() && pkg !in filterSet) {
                    filtered.add(pkg)
                }
            }
            ReflectHelper.setFieldValue(info, "pkgs", filtered)
            ReflectHelper.setFieldValue(info, "pkgCnt", filtered.size)
            if (filtered.isEmpty()) {
                ReflectHelper.setFieldValue(info, "hasXmsUpdate", 0)
            }
        }
        ReflectHelper.getFieldValue<MutableMap<*, *>>(info, "changeLogMap")?.let { map ->
            runCatching {
                val it = map.keys.iterator()
                while (it.hasNext()) {
                    val key = (it.next() as? String)?.trim()
                    if (key != null && key in filterSet) {
                        it.remove()
                    }
                }
            }
        }
    }

    private fun resolveZeroArgStringMethods(
        classLoader: ClassLoader,
        cacheKey: String,
        uniqueString: String,
        fallbacks: List<Pair<String, String>>
    ): List<Method> {
        val methods = ArrayList<Method>(fallbacks.size + 1)
        DexKitCacheManager.getOrFindMethod(cacheKey) { bridge ->
            val match = bridge.findMethod {
                matcher {
                    usingStrings(uniqueString)
                    paramCount = 0
                    returnType = "java.lang.String"
                }
            }.firstOrNull() ?: return@getOrFindMethod null
            DexMethodDescriptor(
                className = match.className,
                methodName = match.methodName,
                paramTypeNames = emptyList()
            )
        }?.resolve(classLoader)?.let { methods.add(it) }

        for ((clsName, mName) in fallbacks) {
            ReflectHelper.loadClassOrNull(classLoader, clsName)?.let { cls ->
                ReflectHelper.findMethodExactOrR8(cls, mName)
                    ?.takeIf { it.parameterCount == 0 && it.returnType == String::class.java }
                    ?.let { methods.add(it) }
            }
        }
        return methods
    }

    private fun formatAndroidMajorMinor(raw: String): String {
        val parts = raw.split('.')
        val major = parts.getOrNull(0)?.trim().orEmpty()
        val minor = parts.getOrNull(1)?.trim()
        return if (!minor.isNullOrEmpty()) "$major.$minor" else "$major.0"
    }

    private fun normalizeOsIncremental(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("OS", ignoreCase = true) || trimmed.startsWith("V", ignoreCase = true)) {
            return trimmed
        }
        return if (trimmed.firstOrNull()?.isDigit() == true) "OS$trimmed" else trimmed
    }

    private fun normalizeOsShortName(raw: String): String {
        val inc = normalizeOsIncremental(raw)
        if (!inc.startsWith("OS", ignoreCase = true)) return inc
        val body = inc.substring(2)
        val parts = body.split('.')
        val major = parts.getOrNull(0)?.takeIf { it.all(Char::isDigit) } ?: return inc
        val minor = parts.getOrNull(1)?.takeIf { it.all(Char::isDigit) } ?: "0"
        return "OS$major.$minor"
    }
}

private const val OLDER_PATCH = "SPL_DOWNGRADE"

/** What the updater passes on to `update_engine` together with a package, which takes no name twice. */
internal fun allowingOlderPatch(headers: Array<String>): Array<String> =
    headers.filterNot { it.substringBefore('=') == OLDER_PATCH }.toTypedArray() + "$OLDER_PATCH=1"
