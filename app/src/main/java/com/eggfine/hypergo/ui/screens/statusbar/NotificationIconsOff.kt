package com.eggfine.hypergo.ui.screens.statusbar

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.eggfine.hypergo.HyperGoApp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle

/** Exported by the settings of HyperOS 4.0.6 and 4.0.10; the number of notification icons is one page further. */
private const val NOTIFICATION_STATUS_BAR_SETTINGS = "miui.intent.action.NOTIFICATION_STATUS_BAR_SETTINGS"

/** Whether HyperOS itself is set to show no notification icons, which HyperGO leaves as it is. */
@Composable
internal fun rememberNotificationIconsOff(): Boolean {
    val context = LocalContext.current
    fun read() = runCatching { Settings.System.getInt(context.contentResolver, "status_bar_show_notification_icon", 1) == 0 }.getOrDefault(false)
    var isOff by remember { mutableStateOf(read()) }
    // It may have been changed in the settings meanwhile.
    LifecycleResumeEffect(Unit) {
        isOff = read()
        onPauseOrDispose {}
    }
    return isOff
}

/** Goes above the settings for notification icons, as nothing they do can be seen while [rememberNotificationIconsOff]. */
@Composable
internal fun NotificationIconsOffItem() {
    val context = LocalContext.current
    val uiStyle = LocalUiStyle.current
    val showFeedback = LocalHyperGoFeedback.current
    HyperGoActionItem(
        title = stringResource(R.string.notif_icons_off),
        summary = stringResource(R.string.notif_icons_off_summary),
        onClick = {
            runCatching { context.startActivity(Intent(NOTIFICATION_STATUS_BAR_SETTINGS)) }.onFailure {
                val msg = HyperGoApp.str(R.string.couldnt_open_this_settings_page)
                if (uiStyle == UiStyle.MIUIX) showFeedback(msg) else Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    )
}
