package com.eggfine.hypergo.hook.rules.framework

import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Modifier

private const val OP_READ_CLIPBOARD = 29

/**
 * `bgClipboardReadWhitelist`: these apps can read the clipboard in the background.
 * - `com.android.server.clipboard.ClipboardService.clipboardAccessAllowed(ILjava/lang/String;Ljava/lang/String;IIIZZ)Z`
 * - `com.android.server.clipboard.ClipboardChecker.isAllowedSensitive(ILjava/lang/String;I)Z`
 */
internal class BgClipboardWhitelist(private val id: String) {
    @Volatile
    private var cachedClipboardRaw: String = ""

    @Volatile
    private var cachedClipboardPkgs: Set<String> = emptySet()

    fun installBgClipboardWhitelistHooks(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore,
        handles: MutableList<XposedInterface.HookHandle>
    ) {
        // 17a. ClipboardService.clipboardAccessAllowed(op, callingPackage, attributionTag, uid, userId, intendingDeviceId, shouldNoteOp, ignoreDeny)
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.clipboard.ClipboardService",
            module
        )?.let { clipSvcCls ->
            ReflectHelper.findAllMethodsByNameOrR8(clipSvcCls, "clipboardAccessAllowed")
                .filter {
                    it.parameterCount == 8 &&
                        it.parameterTypes[0] == Int::class.javaPrimitiveType &&
                        it.parameterTypes[1] == String::class.java &&
                        it.returnType == Boolean::class.javaPrimitiveType &&
                        !Modifier.isStatic(it.modifiers)
                }
                .forEach { m ->
                    ReflectHelper.hookSafe(module, "${id}_bg_clip_allowed", m) { chain ->
                        val orig = chain.proceed() as? Boolean ?: false
                        if (orig || !config.moduleEnabled) {
                            return@hookSafe orig
                        }
                        val op = chain.getArg(0) as? Int ?: -1
                        val callingPkg = chain.getArg(1) as? String
                        val intendingDeviceId = chain.getArg(5) as? Int ?: -1
                        if (op == OP_READ_CLIPBOARD &&
                            intendingDeviceId != -1 &&
                            !callingPkg.isNullOrEmpty() &&
                            isPackageInBgClipboardWhitelist(callingPkg, config)
                        ) {
                            return@hookSafe true
                        }
                        false
                    }?.let { handles.add(it) }
                }
        }

        // 17b. ClipboardChecker.isAllowedSensitive(type, callingPackage, callingUid): allow whitelisted apps to read sensitive clipboard too
        ReflectHelper.loadClassOrNull(
            classLoader,
            "com.android.server.clipboard.ClipboardChecker"
        )?.let { checkerCls ->
            ReflectHelper.findMethodExactOrR8(
                checkerCls,
                "isAllowedSensitive",
                Int::class.javaPrimitiveType!!,
                String::class.java,
                Int::class.javaPrimitiveType!!
            )?.takeIf { it.returnType == Boolean::class.javaPrimitiveType }?.let { m ->
                ReflectHelper.hookSafe(module, "${id}_bg_clip_sensitive", m) { chain ->
                    if (config.moduleEnabled) {
                        val callingPkg = chain.getArg(1) as? String
                        if (!callingPkg.isNullOrEmpty() && isPackageInBgClipboardWhitelist(callingPkg, config)) {
                            return@hookSafe true
                        }
                    }
                    chain.proceed()
                }?.let { handles.add(it) }
            }
        }
    }

    private fun isPackageInBgClipboardWhitelist(pkg: String, config: HookConfigStore): Boolean {
        val raw = config.system.framework.bgClipboardReadWhitelist
        if (raw.isBlank()) return false
        if (raw != cachedClipboardRaw) {
            val parsed = raw.split(',', ';', '\n', '\r', ' ', '\t')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet()
            cachedClipboardPkgs = parsed
            cachedClipboardRaw = raw
        }
        return pkg in cachedClipboardPkgs
    }
}
