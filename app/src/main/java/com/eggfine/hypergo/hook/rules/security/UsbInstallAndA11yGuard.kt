package com.eggfine.hypergo.hook.rules.security

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.eggfine.hypergo.hook.compat.SecurityCenterTargets
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.ArrayList

/**
 * `bypassUsbInstallAndA11yGuard`: installing over USB asks nothing.
 * `keepAccessibilityServices`: accessibility services stay switched on.
 */
internal fun HookStrategy.installUsbDialogAndA11yKeepHooks(
    module: XposedModule,
    classLoader: ClassLoader,
    config: HookConfigStore,
    handles: MutableList<XposedInterface.HookHandle>
) {
    // 1. Auto-confirm USB install toggle page (AdbInstallVerifyActivity) without account/network prompt
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.permcenter.install.AdbInstallVerifyActivity"
    )?.let { verifyCls ->
        val applyMethod = SecurityCenterTargets.applyInstallSwitch.find(classLoader)
        val isInputField = ReflectHelper.findFieldOrNull(verifyCls, "b")
        ReflectHelper.findMethodExactOrR8(verifyCls, "onCreate", Bundle::class.java)?.let { onCreate ->
            ReflectHelper.hookSafe(module, "${id}_usb_verify_autoconfirm", onCreate) { chain ->
                if (!config.moduleEnabled || !config.system.security.bypassUsbInstallAndA11yGuard) {
                    return@hookSafe chain.proceed()
                }
                val act = chain.thisObject as? Activity ?: return@hookSafe chain.proceed()
                if (applyMethod != null) {
                    val isInput = act.intent?.getBooleanExtra("is_input", false) ?: false
                    runCatching { isInputField?.setBoolean(act, isInput) }
                    val res = chain.proceed()
                    if (!act.isFinishing) {
                        runCatching { applyMethod.invoke(act) }
                        act.finish()
                    }
                    res
                } else {
                    chain.proceed()
                }
            }?.let(handles::add)
        }

        // Suppress network dialog and account prompt when auto-confirm is active
        SecurityCenterTargets.askForNetwork.find(classLoader)?.let { c0 ->
            if (c0.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_usb_verify_skip_net_dlg", c0) { chain ->
                    if (config.moduleEnabled && config.system.security.bypassUsbInstallAndA11yGuard) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }
        }
        SecurityCenterTargets.askForAccount.find(classLoader)?.let { y0 ->
            if (y0.returnType == Void.TYPE) {
                ReflectHelper.hookSafe(module, "${id}_usb_verify_skip_login", y0) { chain ->
                    if (config.moduleEnabled && config.system.security.bypassUsbInstallAndA11yGuard) {
                        null
                    } else {
                        chain.proceed()
                    }
                }?.let(handles::add)
            }
        }
    }

    // 2. Auto-allow per-install ADB confirmation prompt (AdbInstallActivity)
    ReflectHelper.loadClassOrNull(
        classLoader,
        "com.miui.permcenter.install.AdbInstallActivity"
    )?.let { installCls ->
        val resultCodeField = ReflectHelper.findFieldOrNull(installCls, "a")
        val messengerField = ReflectHelper.findFieldOrNull(installCls, "c")
        val handlerField = ReflectHelper.findFieldOrNull(installCls, "m")
        val finishOnCreateField = ReflectHelper.findFieldOrNull(installCls, "finishOnCreate")
        val iMessengerStub = ReflectHelper.loadClassOrNull(classLoader, "android.os.IMessenger\$Stub")

        ReflectHelper.findMethodExactOrR8(installCls, "onActivityCreated")?.let { onActCreated ->
            ReflectHelper.hookSafe(module, "${id}_usb_install_auto_allow", onActCreated) { chain ->
                if (!config.moduleEnabled || !config.system.security.bypassUsbInstallAndA11yGuard) {
                    return@hookSafe chain.proceed()
                }
                val act = chain.thisObject as? Activity ?: return@hookSafe chain.proceed()
                val binder: IBinder? = act.intent?.extras?.getBinder("observer")
                val messenger = if (binder != null && iMessengerStub != null) {
                    ReflectHelper.invokeStaticMethod(iMessengerStub, "asInterface", binder)
                } else {
                    null
                }
                runCatching { handlerField?.set(act, Handler(Looper.getMainLooper())) }
                if (messenger != null) {
                    runCatching { messengerField?.set(act, messenger) }
                }
                runCatching { resultCodeField?.setInt(act, -1) }
                runCatching { finishOnCreateField?.setBoolean(act, true) }
                act.finish()
                null
            }?.let(handles::add)
        }
    }

    // 3. Preserve user-enabled Accessibility services against background auto-removal
    SecurityCenterTargets.dropServices.find(classLoader)?.let { removeMethod ->
        if (List::class.java.isAssignableFrom(removeMethod.returnType)) {
            ReflectHelper.hookSafe(module, "${id}_keep_a11y_batch", removeMethod) { chain ->
                if (config.moduleEnabled && config.system.security.keepAccessibilityServices) {
                    ArrayList<Any>()
                } else {
                    chain.proceed()
                }
            }?.let(handles::add)
        }
    }

    SecurityCenterTargets.dropService.find(classLoader)?.let { closeMethod ->
        ReflectHelper.hookSafe(module, "${id}_keep_a11y_single", closeMethod) { chain ->
            if (config.moduleEnabled && config.system.security.keepAccessibilityServices) {
                null
            } else {
                chain.proceed()
            }
        }?.let(handles::add)
    }
}
