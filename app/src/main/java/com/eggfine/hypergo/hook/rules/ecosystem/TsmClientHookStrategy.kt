package com.eggfine.hypergo.hook.rules.ecosystem

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.nfc.NfcAdapter
import android.os.Handler
import android.os.Looper
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookLogger
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule

private const val PKG_TSMCLIENT = "com.miui.tsmclient"

/**
 * Xiaomi Smart Card (`com.miui.tsmclient`): NFC is on while the swipe page is open
 * (`shareSearchNfc.tsmAutoToggleNfc`).
 *
 * The page is `com.miui.tsmclient.ui.quick.DoubleClickActivity`, opened by pressing power twice or by
 * `https://tsmclient.mi.com/swiping`. It looks at NFC once, when it is resumed, and stays with "NFC is off" after that.
 * `NfcAdapter.enable()` only asks for NFC, which is on a moment later, so the page is made anew at that time.
 */
class TsmClientHookStrategy : HookStrategy {
    override val id: String = "ecosystem_tsmclient"
    override val targetPackage: String = PKG_TSMCLIENT
    override val matchAllSubProcesses: Boolean = true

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

        var known: SwipePageNfc<Activity>? = null
        fun nfcOf(page: Activity) = known ?: SwipePageNfc(SystemNfc(module, page.applicationContext)).also { known = it }

        ReflectHelper.findMethodExactOrR8(swipeCls, "onResume")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_swipe_on_resume", m) { chain, _ ->
                if (!config.moduleEnabled || !config.system.shareSearchNfc.tsmAutoToggleNfc) {
                    return@hookAfter
                }
                val page = chain.thisObject as? Activity ?: return@hookAfter
                nfcOf(page).onShown(page)
            }?.let { handles.add(it) }
        }

        // The other pages of the app have the same onStop.
        ReflectHelper.findMethodExactOrR8(swipeCls, "onStop")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_swipe_on_stop", m) { chain, _ ->
                val page = (chain.thisObject as? Activity)?.takeIf(swipeCls::isInstance) ?: return@hookAfter
                known?.onHidden(page, comesBack = page.isChangingConfigurations)
            }?.let { handles.add(it) }
        }

        ReflectHelper.findMethodExactOrR8(swipeCls, "onDestroy")?.let { m ->
            ReflectHelper.hookAfter(module, "${id}_swipe_on_destroy", m) { chain, _ ->
                val page = (chain.thisObject as? Activity)?.takeIf(swipeCls::isInstance) ?: return@hookAfter
                known?.onHidden(page, comesBack = !page.isFinishing)
            }?.let { handles.add(it) }
        }

        return handles
    }

    private inner class SystemNfc(private val module: XposedModule, private val context: Context) : SwipePageNfc.Device<Activity> {
        private val handler = Handler(Looper.getMainLooper())
        private var turnOff: Runnable? = null
        private var receiving = false

        override val isOn: Boolean
            get() = runCatching { NfcAdapter.getDefaultAdapter(context)?.isEnabled }.getOrNull() ?: true

        override fun turnOn(whenOn: () -> Unit): Boolean {
            if (!receiving) {
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        if (intent.getIntExtra(NfcAdapter.EXTRA_ADAPTER_STATE, 0) == NfcAdapter.STATE_ON) whenOn()
                    }
                }
                // Only the system can send this one.
                context.registerReceiver(
                    receiver,
                    IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED),
                    null,
                    handler,
                    Context.RECEIVER_EXPORTED
                )
                receiving = true
            }
            val asked = call("enable")
            HookLogger.info(module, "swipe_page_nfc", "id=$id asked_on=$asked")
            return asked
        }

        override fun turnOffLater(then: () -> Unit) {
            keepOn()
            turnOff = Runnable {
                then()
                // Also when it is still on its way to being on.
                call("disable", true)
            }.also { handler.postDelayed(it, EXIT_RESTORE_DELAY_MS) }
        }

        override fun keepOn() {
            turnOff?.let { handler.removeCallbacks(it) }
            turnOff = null
        }

        override fun reload(page: Activity) {
            if (page.isFinishing || page.isDestroyed) return
            HookLogger.info(module, "swipe_page_nfc", "id=$id reload=true")
            page.recreate()
        }

        private fun call(name: String, vararg args: Boolean): Boolean = runCatching {
            val adapter = NfcAdapter.getDefaultAdapter(context) ?: return false
            val types = Array<Class<*>>(args.size) { Boolean::class.javaPrimitiveType!! }
            val method = ReflectHelper.findMethodExactOrR8(adapter.javaClass, name, *types) ?: return false
            method.invoke(adapter, *args.toTypedArray()) != false
        }.onFailure { HookLogger.warn(module, "swipe_page_nfc_failed", "id=$id call=$name", it) }.getOrDefault(false)
    }

    private companion object {
        const val EXIT_RESTORE_DELAY_MS = 1500L
    }
}

/** Turns NFC on for the swipe page, and off again once the page is gone if it was off before. Main thread only. */
internal class SwipePageNfc<P : Any>(private val device: Device<P>) {
    interface Device<P> {
        val isOn: Boolean

        /** False when the system refused. NFC is not on yet when this returns; [whenOn] is called every time it gets there. */
        fun turnOn(whenOn: () -> Unit): Boolean

        /** Leaves time to come back to the page; [then] is called right before. */
        fun turnOffLater(then: () -> Unit)
        fun keepOn()
        fun reload(page: P)
    }

    private val pages = LinkedHashSet<P>()
    private var turnedOn = false

    /** The pages still say that NFC is off. */
    private var outdated = false

    fun onShown(page: P) {
        device.keepOn()
        pages += page
        if (!device.isOn && device.turnOn(::onTurnedOn)) {
            turnedOn = true
            outdated = true
        }
    }

    private fun onTurnedOn() {
        if (!outdated) return
        outdated = false
        pages.toList().forEach(device::reload)
    }

    /** [comesBack]: the system makes the page anew, which is not leaving it. */
    fun onHidden(page: P, comesBack: Boolean) {
        pages -= page
        if (comesBack || pages.isNotEmpty()) return
        outdated = false
        if (turnedOn) device.turnOffLater { turnedOn = false }
    }
}
