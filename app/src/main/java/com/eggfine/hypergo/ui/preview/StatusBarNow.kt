package com.eggfine.hypergo.ui.preview

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.BatteryManager
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.RemoteFiles
import com.eggfine.hypergo.data.TempSourceAvailability
import com.eggfine.hypergo.hook.core.BatteryTempSource
import com.eggfine.hypergo.hook.core.BatteryCurrent
import com.eggfine.hypergo.hook.core.BatteryText
import com.eggfine.hypergo.hook.core.StatusBarCatalog
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.WifiIconStyle
import com.eggfine.hypergo.hook.rules.systemui.statusbar.NotificationLines
import com.eggfine.hypergo.hook.rules.systemui.statusbar.StatusIconRules
import com.eggfine.hypergo.hook.rules.systemui.statusbar.SystemHiddenIcons
import com.eggfine.hypergo.ui.designsystem.WhileVisible
import java.io.File
import java.net.NetworkInterface
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine

// The state of the phone that the preview shows: time, battery, traffic, Wi-Fi and active icons, or a sample of them.

internal data class RealBatterySnapshot(
    val level: Int = 86,
    val isCharging: Boolean = false,
    val tempC: Float = 32.5f,
    val voltageV: Float = 4.25f,
    /** Null if the phone does not report it. */
    val current: BatteryCurrent? = BatteryCurrent(-320, isMicro = false)
)

internal data class Charge(val level: Int, val isCharging: Boolean)

/** All that an icon shows. The system tells when it changes, so there is no need to ask again and again. */
@Composable
internal fun rememberCharge(): Charge {
    val context = LocalContext.current
    fun read(intent: Intent? = null) = readBatterySnapshotOnce(context, intent).let { Charge(it.level, it.isCharging) }
    var charge by remember(context) { mutableStateOf(read()) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                charge = read(intent)
            }
        }
        runCatching { context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return charge
}

@Composable
private fun rememberRealBatterySnapshot(
    refreshSec: Int = 2,
    tempSourceCode: Int = BatteryTempSource.BATTERY.code
): RealBatterySnapshot {
    val context = LocalContext.current
    val tempSource = remember(tempSourceCode) { BatteryTempSource.fromCode(tempSourceCode) }
    var snapshot by remember(context) {
        val base = readBatterySnapshotOnce(context)
        mutableStateOf(if (tempSource == BatteryTempSource.BATTERY) base else base.copy(tempC = Float.NaN))
    }

    DisposableEffect(context, tempSource) {
        if (tempSource != BatteryTempSource.BATTERY) {
            snapshot = snapshot.copy(tempC = Float.NaN)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val base = readBatterySnapshotOnce(context, intent)
                snapshot = if (tempSource == BatteryTempSource.BATTERY) base else base.copy(tempC = snapshot.tempC)
            }
        }
        runCatching {
            context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            TempSourceAvailability.releasePreviewReader()
        }
    }

    WhileVisible(context, refreshSec, tempSourceCode) {
        val intervalMs = refreshSec.coerceIn(1, 10) * 1000L
        while (true) {
            val base = readBatterySnapshotOnce(context)
            snapshot = if (tempSource == BatteryTempSource.BATTERY) {
                base
            } else {
                val hwTemp = suspendCancellableCoroutine<Float?> { cont ->
                    TempSourceAvailability.readTempForPreviewAsync(tempSource) { value ->
                        if (cont.isActive) cont.resume(value)
                    }
                }
                // Never silently fall back to battery temperature for a selected hardware source.
                base.copy(tempC = hwTemp ?: Float.NaN)
            }
            delay(intervalMs)
        }
    }
    return snapshot
}

private fun readBatterySnapshotOnce(context: Context, broadcastIntent: Intent? = null): RealBatterySnapshot {
    val sticky = broadcastIntent ?: runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }.getOrNull()

    val rawLevel = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, 86) ?: 86
    val scale = (sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
    val pct = ((rawLevel * 100f) / scale).roundToInt().coerceIn(0, 100)

    val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1

    val tempTenth = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 325) ?: 325
    val tempC = tempTenth / 10f
    val voltageMv = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 4200) ?: 4200
    val voltageV = BatteryText.volts(voltageMv)

    return RealBatterySnapshot(
        level = pct,
        isCharging = BatteryText.isCharging(status),
        tempC = tempC,
        voltageV = voltageV,
        current = BatteryCurrent.read(context, sticky)
    )
}

internal data class LiveTrafficRates(
    val upBytesPerSec: Long,
    val downBytesPerSec: Long
)

@Composable
internal fun rememberLiveTrafficRates(enabled: Boolean): LiveTrafficRates {
    var rates by remember { mutableStateOf(LiveTrafficRates(upBytesPerSec = 0L, downBytesPerSec = 0L)) }
    WhileVisible(enabled) {
        if (!enabled) return@WhileVisible
        var prevTx = -1L
        var prevRx = -1L
        var prevTimeMs = 0L
        while (true) {
            val now = System.currentTimeMillis()
            val rawTx = runCatching { TrafficStats.getTotalTxBytes() }.getOrDefault(-1L)
            val rawRx = runCatching { TrafficStats.getTotalRxBytes() }.getOrDefault(-1L)
            if (rawTx >= 0L && rawRx >= 0L) {
                val loTx = runCatching { TrafficStats.getTxBytes("lo") }.getOrDefault(0L).coerceAtLeast(0L)
                val loRx = runCatching { TrafficStats.getRxBytes("lo") }.getOrDefault(0L).coerceAtLeast(0L)
                val tx = (rawTx - loTx).coerceAtLeast(0L)
                val rx = (rawRx - loRx).coerceAtLeast(0L)
                val dt = now - prevTimeMs
                if (prevTx >= 0L && prevRx >= 0L && dt > 200L) {
                    val up = ((tx - prevTx).coerceAtLeast(0L) * 1000L) / dt
                    val down = ((rx - prevRx).coerceAtLeast(0L) * 1000L) / dt
                    rates = LiveTrafficRates(upBytesPerSec = up, downBytesPerSec = down)
                }
                prevTx = tx
                prevRx = rx
                prevTimeMs = now
            }
            delay(1000L)
        }
    }
    return rates
}

@Composable
private fun rememberWifiConnectedState(): Boolean {
    val context = LocalContext.current
    var connected by remember(context) { mutableStateOf(isWifiTransportActiveSafe(context)) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                connected = isWifiTransportActiveSafe(context, intent)
            }
        }
        val filter = IntentFilter().apply {
            addAction("android.net.wifi.STATE_CHANGE")
            addAction("android.net.wifi.WIFI_STATE_CHANGED")
            addAction("android.net.conn.CONNECTIVITY_CHANGE")
        }
        var registered = false
        runCatching {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            registered = true
        }.onFailure {
            runCatching {
                context.registerReceiver(receiver, filter)
                registered = true
            }
        }
        onDispose {
            if (registered) {
                runCatching { context.unregisterReceiver(receiver) }
            }
        }
    }

    WhileVisible(context) {
        while (true) {
            connected = isWifiTransportActiveSafe(context)
            delay(3000L)
        }
    }
    return connected
}

private fun isWifiTransportActiveSafe(context: Context, broadcastIntent: Intent? = null): Boolean {
    // 1. Primary: ConnectivityManager NetworkCapabilities.TRANSPORT_WIFI
    val cmResult: Boolean? = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@runCatching null
        val active = cm.activeNetwork
        active != null && cm.getNetworkCapabilities(active)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }.getOrNull()
    if (cmResult != null) return cmResult

    // 2. Fallback when ACCESS_NETWORK_STATE is absent: sticky Wi-Fi state broadcasts
    @Suppress("DEPRECATION")
    val stickyResult: Boolean? = runCatching {
        val wifiStateIntent = if (broadcastIntent?.action == "android.net.wifi.WIFI_STATE_CHANGED") {
            broadcastIntent
        } else {
            context.registerReceiver(null, IntentFilter("android.net.wifi.WIFI_STATE_CHANGED"))
        }
        if (wifiStateIntent != null) {
            val wifiState = wifiStateIntent.getIntExtra("wifi_state", -1)
            if (wifiState == 0 || wifiState == 1) return@runCatching false
        }
        val netIntent = if (broadcastIntent?.action == "android.net.wifi.STATE_CHANGE") {
            broadcastIntent
        } else {
            context.registerReceiver(null, IntentFilter("android.net.wifi.STATE_CHANGE"))
        }
        val netInfo = netIntent?.getParcelableExtra<android.net.NetworkInfo>("networkInfo")
        netInfo?.isConnected
    }.getOrNull()
    if (stickyResult != null) return stickyResult

    // 3. Secondary fallback: active wlan* interface or sysfs operstate
    val ifaceResult: Boolean? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
        while (interfaces.hasMoreElements()) {
            val ni = interfaces.nextElement()
            val name = ni.name?.lowercase(Locale.US) ?: continue
            if ((name == "wlan0" || name.startsWith("wlan")) && ni.isUp && !ni.isLoopback) {
                val addrs = ni.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                        return@runCatching true
                    }
                }
            }
        }
        false
    }.getOrNull()
    if (ifaceResult != null) return ifaceResult

    return runCatching {
        File("/sys/class/net/wlan0/operstate").takeIf { it.canRead() }
            ?.readText()?.trim()?.equals("up", ignoreCase = true) == true
    }.getOrDefault(false)
}

/** What the preview shows: the phone as it is, or a sample in which the settings of a page can be seen. */
enum class PreviewScene(@StringRes val labelRes: Int?) {
    LIVE(null),
    MOBILE(R.string.fused_sample_mobile),
    CHARGING(R.string.fused_sample_charging),
    ICONS(R.string.preview_sample_icons),
    ICONS_AND_NOTIFICATIONS(R.string.preview_sample_icons_and_notifications);

    val isAboutIcons: Boolean get() = this == ICONS || this == ICONS_AND_NOTIFICATIONS
}

/** What the status bar shows besides its settings. */
internal class StatusBarNow(
    /** What is shown in the end, as a phone that is charging needs no sample of that. */
    val scene: PreviewScene,
    val millis: Long,
    val battery: RealBatterySnapshot,
    val showWifi: Boolean,
    val showMobile: Boolean,
    val allowMobileType: Boolean,
    /** The status icons from the start to the end, with those next to the clock. */
    val icons: List<String>,
    /** The most notification icons there can be, null if the scene is not about them. */
    val notifications: Int?,
    val remoteVer: Int
)

/** Active in the sample of the icons: the system hides one of them until the user changes that, and two can be merged. */
private val SAMPLE_ICONS = listOf("nfc", "location", "alarm_clock", "bluetooth", "zen")

/** What the phone would report instead of [now] at about 4 A into the battery, in its own unit and with its own sign. */
internal fun chargingCurrent(now: BatteryCurrent, ratio: Int): BatteryCurrent {
    // A wrong choice of milliamperes looks as wrong here as it does in the status bar. One of microamperes cannot be told
    // from a small current, so that is taken to be right.
    val isMicro = now.isMicro || ratio == 2
    return now.copy(raw = (if (now.raw > 0) -4000 else 4000) * if (isMicro) 1000 else 1)
}

@Composable
internal fun rememberStatusBarNow(config: StatusBarConfig, scene: PreviewScene = PreviewScene.LIVE): StatusBarNow {
    val context = LocalContext.current
    val remoteVer by RemoteFiles.version.collectAsState()
    val isWifiConnected = rememberWifiConnectedState() && scene != PreviewScene.MOBILE
    val mobileAlwaysShowType = config.mobileStandaloneType == 1 &&
        !config.mobileHideTypeOnWifi &&
        !config.stackedSignalHideOnWifi

    var millis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val tickMs = remember(config) { previewInterval(config) }
    WhileVisible(tickMs) {
        while (true) {
            millis = System.currentTimeMillis()
            delay(tickMs)
        }
    }
    val battery = rememberRealBatterySnapshot(
        refreshSec = config.batteryDetailRefreshSec,
        tempSourceCode = if (config.batteryDetailEnabled && config.batteryDetailShowTemp) {
            config.batteryDetailTempSource
        } else {
            BatteryTempSource.BATTERY.code
        }
    )
    val isLive = scene == PreviewScene.LIVE || (scene == PreviewScene.CHARGING && battery.isCharging)
    val showWifi = isWifiConnected || (scene != PreviewScene.MOBILE && config.wifiCustomIconStyle != WifiIconStyle.DEFAULT.code)
    val showMobile = !(config.mobileHideSim1 && config.mobileHideSim2) && !(config.mobileHideOnWifi && isWifiConnected)
    val hiddenBySystem = SystemHiddenIcons.read(context)
    val icons = remember(config, scene, showWifi, showMobile, hiddenBySystem) {
        val active = buildSet {
            // Those on the left are drawn whether they are active or not, to show what the place looks like.
            if (!config.dualRowEnabled) addAll(StatusIconRules.leftSlots(config) - listOf("network_speed", "wifi", "mobile"))
            if (scene.isAboutIcons) addAll(SAMPLE_ICONS) else if (config.compoundIconEnabled) addAll(StatusBarCatalog.defaultCompoundPriority)
            if (config.dualRowEnabled) add("bluetooth")
            if (config.netSpeedEnabled) add("network_speed")
            if (showWifi) add("wifi")
            if (showMobile) add("mobile")
        }
        StatusIconRules.shown(config, active, hiddenBySystem, PreviewAssetCache.systemIconOrder(context))
    }
    return StatusBarNow(
        scene = if (isLive) PreviewScene.LIVE else scene,
        millis = millis,
        battery = if (scene == PreviewScene.CHARGING && !battery.isCharging) {
            battery.copy(isCharging = true, current = battery.current?.let { chargingCurrent(it, config.batteryDetailCurrentRatio) })
        } else {
            battery
        },
        showWifi = showWifi,
        showMobile = showMobile,
        allowMobileType = !config.mobileHideType && (!isWifiConnected || mobileAlwaysShowType),
        icons = icons,
        notifications = if (scene == PreviewScene.ICONS_AND_NOTIFICATIONS) NotificationLines.limit(config, notificationIconSetting(context)) else null,
        remoteVer = remoteVer
    )
}

/** How many notification icons HyperOS itself is set to show. */
private fun notificationIconSetting(context: Context): Int =
    runCatching { Settings.System.getInt(context.contentResolver, "status_bar_show_notification_icon", 1) }.getOrDefault(1)
