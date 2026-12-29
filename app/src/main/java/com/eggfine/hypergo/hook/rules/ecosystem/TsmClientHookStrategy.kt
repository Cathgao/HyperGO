package com.eggfine.hypergo.hook.rules.ecosystem

import android.app.Activity
import android.content.Context
import android.nfc.NfcAdapter
import android.os.Handler
import android.os.Looper
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

private const val PKG_TSMCLIENT = "com.miui.tsmclient"

/**
 * Xiaomi Smart Card (`com.miui.tsmclient`) auto NFC toggle strategy (`shareSearchNfc.tsmAutoToggleNfc`):
 * - Verified against real HyperOS 4 `MITSMClient.apk`:
 *   - `com.miui.tsmclient.ui.quick.DoubleClickActivity` (Xiaomi Smart Card swipe page,
 *     power double-click / `https://tsmclient.mi.com/swiping`)
 *   - Uses privileged `NfcAdapter.enable()` / `NfcAdapter.disable(boolean)` (same hidden API used by
 *     `AutoRepairModel.java` inside `com.miui.tsmclient`).
 * - Enables NFC on entering swipe page if NFC was originally OFF, and restores NFC OFF after a 1.5s
 *   grace delay upon exiting (cancelled immediately if re-entered). If NFC was already ON, leaves it ON.
 */
class TsmClientHookStrategy : HookStrategy {
    override val id: String = "ecosystem_tsmclient"
    override val targetPackage: String = PKG_TSMCLIENT
    override val matchAllSubProcesses: Boolean = true

    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeSwipeCount = AtomicInteger(0)
    private val autoEnabledByModule = AtomicBoolean(false)

    @Volatile
    private var pendingDisableRunnable: Runnable? = null

    override fun isEnabled(config: HookConfigStore): Boolean =
        config.moduleEnabled && config.system.shareSearchNfc.tsmAutoToggleNfc

    override fun install(
        module: XposedModule,
        classLoader: ClassLoader,
        config: HookConfigStore
    ): List<XposedInterface.HookHandle> {
        val handles = mutableListOf<XposedInterface.HookHandle>()
        if (!config.system.shareSearchNfc.tsmAutoToggleNfc) {
            return handles
        }

        val swipeCls = ReflectHelper.loadClassOrNull(
            classLoader,
            "com.miui.tsmclient.ui.quick.DoubleClickActivity",
            module
        ) ?: return handles

        ReflectHelper.findMethodExactOrR8(swipeCls, "onResume")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_swipe_on_resume", m) { chain, _ ->
                if (!config.moduleEnabled || !config.system.shareSearchNfc.tsmAutoToggleNfc) {
                    return@hookAfter
                }
                val activity = chain.thisObject as? Activity ?: return@hookAfter
                cancelPendingDisable()
                activeSwipeCount.incrementAndGet()
                ensureNfcEnabledForSwipe(activity.applicationContext)
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(swipeCls, "onStop")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_swipe_on_stop", m) { chain, _ ->
                val activity = chain.thisObject as? Activity ?: return@hookAfter
                val remaining = activeSwipeCount.updateAndGet { cur -> (cur - 1).coerceAtLeast(0) }
                if (remaining == 0 && autoEnabledByModule.get()) {
                    scheduleRestoreNfcOff(activity.applicationContext)
                }
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(swipeCls, "onDestroy")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_swipe_on_destroy", m) { chain, _ ->
                val activity = chain.thisObject as? Activity ?: return@hookAfter
                if (activeSwipeCount.get() == 0 && autoEnabledByModule.get() && activity.isFinishing) {
                    scheduleRestoreNfcOff(activity.applicationContext)
                }
            }?.let { handles.add(it) }
        }

        return handles
    }

    private fun ensureNfcEnabledForSwipe(appContext: Context) {
        runCatching {
            val adapter = NfcAdapter.getDefaultAdapter(appContext) ?: return
            if (!adapter.isEnabled) {
                val enabled = invokeNfcEnable(adapter)
                if (enabled) {
                    autoEnabledByModule.set(true)
                }
            }
        }
    }

    private fun scheduleRestoreNfcOff(appContext: Context) {
        cancelPendingDisable()
        val task = Runnable {
            if (activeSwipeCount.get() == 0 && autoEnabledByModule.compareAndSet(true, false)) {
                runCatching {
                    val adapter = NfcAdapter.getDefaultAdapter(appContext)
                    if (adapter != null && adapter.isEnabled) {
                        invokeNfcDisable(adapter)
                    }
                }
            }
        }
        pendingDisableRunnable = task
        mainHandler.postDelayed(task, EXIT_RESTORE_DELAY_MS)
    }

    private fun cancelPendingDisable() {
        pendingDisableRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingDisableRunnable = null
    }

    private fun invokeNfcEnable(adapter: NfcAdapter): Boolean {
        val m = ReflectHelper.findMethodExactOrR8(adapter.javaClass, "enable") ?: return false
        return (runCatching { m.invoke(adapter) }.getOrNull() as? Boolean) ?: true
    }

    private fun invokeNfcDisable(adapter: NfcAdapter) {
        val disableWithPersist = ReflectHelper.findMethodExactOrR8(
            adapter.javaClass,
            "disable",
            Boolean::class.javaPrimitiveType!!
        )
        if (disableWithPersist != null) {
            runCatching { disableWithPersist.invoke(adapter, true) }
            return
        }
        ReflectHelper.findMethodExactOrR8(adapter.javaClass, "disable")?.let { m ->
            runCatching { m.invoke(adapter) }
        }
    }

    private companion object {
        const val EXIT_RESTORE_DELAY_MS = 1500L
    }
}
