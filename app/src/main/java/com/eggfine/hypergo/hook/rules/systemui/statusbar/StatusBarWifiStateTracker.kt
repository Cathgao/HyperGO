package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-wide live Wi-Fi connection state tracker inside SystemUI.
 * Syncs directly with SystemUI's own WifiIcon (Visible/Hidden) AND Android's
 * ConnectivityManager (activeNetwork + NetworkCallback) so mobile type hides
 * and restores on the exact frame Wi-Fi connects or disconnects (zero lag!).
 */
object StatusBarWifiStateTracker {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val registered = AtomicBoolean(false)
    private val listeners = CopyOnWriteArrayList<(Boolean) -> Unit>()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var lastKnownWifiConnected: Boolean = false

    @Volatile
    private var wifiIconVisibleHint: Boolean? = null

    fun addListener(listener: (Boolean) -> Unit) {
        if (!listeners.contains(listener)) {
            listeners.add(listener)
        }
    }

    fun ensureRegistered(context: Context?) {
        val ctx = context?.applicationContext ?: context ?: return
        appContext = ctx
        if (!registered.compareAndSet(false, true)) return

        lastKnownWifiConnected = wifiIconVisibleHint ?: queryActiveWifiConnected(ctx)
        runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            cm.registerNetworkCallback(
                request,
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        if (wifiIconVisibleHint == null) {
                            updateState(true)
                        }
                    }

                    override fun onLost(network: Network) {
                        val stillActiveWifi = queryActiveWifiConnected(ctx)
                        if (!stillActiveWifi) {
                            wifiIconVisibleHint = false
                            updateState(false)
                        }
                    }

                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                        if (wifiIconVisibleHint == null) {
                            val activeWifi = queryActiveWifiConnected(ctx)
                            updateState(activeWifi)
                        }
                    }
                }
            )
        }
    }

    fun isWifiConnected(context: Context? = null): Boolean {
        val ctx = context?.applicationContext ?: context ?: appContext
        if (ctx != null) {
            ensureRegistered(ctx)
        }
        wifiIconVisibleHint?.let { return it }
        if (ctx != null) {
            val live = queryActiveWifiConnected(ctx)
            lastKnownWifiConnected = live
            return live
        }
        return lastKnownWifiConnected
    }

    /**
     * Authoritative signal directly from SystemUI's WifiIcon (Visible vs Hidden).
     * Guarantees 5G/4G appears on the exact same frame the status bar Wi-Fi icon disappears!
     */
    fun notifyWifiHint(connected: Boolean) {
        wifiIconVisibleHint = connected
        updateState(connected)
    }

    private fun queryActiveWifiConnected(ctx: Context): Boolean {
        return runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return@runCatching false
            val active = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        }.getOrDefault(false)
    }

    private fun updateState(connected: Boolean) {
        val changed = lastKnownWifiConnected != connected
        lastKnownWifiConnected = connected
        if (!changed) return
        mainHandler.post {
            for (listener in listeners) {
                runCatching { listener(connected) }
            }
        }
    }
}
