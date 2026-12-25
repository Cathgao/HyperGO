package com.eggfine.hypergo.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.ui.ModuleStatus
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoConfirmDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoFeedback
import com.eggfine.hypergo.ui.designsystem.LocalIsDarkTheme
import com.eggfine.hypergo.ui.light.Light
import com.eggfine.hypergo.ui.light.LightLook
import com.eggfine.hypergo.ui.light.LightPlace
import com.eggfine.hypergo.ui.light.LightScene
import com.eggfine.hypergo.ui.share.SharedConfig
import com.eggfine.hypergo.ui.share.SharedConfigCodec

/** What can be done with the lights of the user. */
internal class LightActions(
    /** Opens the workshop, for a new light if the second value says so. */
    val onEdit: (CustomLight, Boolean) -> Unit,
    val onStore: (CustomLight) -> Unit,
    val onDelete: (CustomLight) -> Unit
)

/** Everything there is to do with [light]; hidden while that is `null`. */
@Composable
internal fun LightSheet(light: CustomLight?, onDismiss: () -> Unit, actions: LightActions) {
    val context = LocalContext.current
    val showFeedback = LocalHyperGoFeedback.current
    var isRenaming by remember { mutableStateOf<CustomLight?>(null) }
    var isDeleting by remember { mutableStateOf<CustomLight?>(null) }
    // Stays filled while the sheet slides out.
    var shown by remember { mutableStateOf(light) }
    if (light != null) shown = light

    HyperGoBottomSheet(show = light != null, title = shown?.name.orEmpty(), onDismiss = onDismiss) {
        val current = shown ?: return@HyperGoBottomSheet
        val isDark = LocalIsDarkTheme.current
        val look = remember(current, isDark) {
            LightLook.of(current.base, LightPlace.CARD, LightScene.STATUS, ModuleStatus.ACTIVE, isDark, current)
        }
        val copyName = stringResource(R.string.light_copy_name, current.name).take(CustomLight.MAX_NAME_LENGTH)
        val copied = stringResource(R.string.segment_code_copied)
        fun then(action: () -> Unit) {
            onDismiss()
            action()
        }
        Column(Modifier.padding(bottom = 16.dp)) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .height(140.dp)
                    .clip(RoundedCornerShape(16.dp))
            ) { Light(look, Modifier.fillMaxSize()) }
            Spacer(Modifier.height(12.dp))
            HyperGoCard {
                HyperGoActionItem(title = stringResource(R.string.light_edit), onClick = { then { actions.onEdit(current, false) } })
                HyperGoDivider()
                HyperGoActionItem(title = stringResource(R.string.light_rename), onClick = { then { isRenaming = current } })
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.light_duplicate),
                    onClick = { then { actions.onStore(current.copy(id = CustomLight.newId(), name = copyName)) } }
                )
                HyperGoDivider()
                HyperGoActionItem(
                    title = stringResource(R.string.light_share),
                    summary = stringResource(R.string.light_share_summary),
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText(current.name, SharedConfigCodec.encode(SharedConfig(name = current.name, lights = listOf(current)))))
                        then { showFeedback(copied) }
                    }
                )
                HyperGoDivider()
                HyperGoActionItem(title = stringResource(R.string.light_delete), onClick = { then { isDeleting = current } })
            }
        }
    }

    LightNameDialog(
        show = isRenaming != null,
        initial = isRenaming?.name.orEmpty(),
        onDismiss = { isRenaming = null },
        onConfirm = { name ->
            isRenaming?.let { actions.onStore(it.copy(name = name)) }
            isRenaming = null
        }
    )
    HyperGoConfirmDialog(
        show = isDeleting != null,
        title = stringResource(R.string.light_delete_title, isDeleting?.name.orEmpty()),
        message = stringResource(R.string.light_delete_message),
        confirmText = stringResource(R.string.light_delete),
        isDestructive = true,
        onConfirm = {
            isDeleting?.let(actions.onDelete)
            isDeleting = null
        },
        onDismiss = { isDeleting = null }
    )
}

/** Where a new light comes from. */
@Composable
internal fun NewLightSheet(show: Boolean, onDismiss: () -> Unit, actions: LightActions) {
    val context = LocalContext.current
    val showFeedback = LocalHyperGoFeedback.current
    val defaultName = stringResource(R.string.light_mine)
    val noCode = stringResource(R.string.light_no_code)
    HyperGoBottomSheet(show = show, title = stringResource(R.string.light_new), onDismiss = onDismiss) {
        Column(Modifier.padding(bottom = 16.dp)) {
            HyperGoCard {
                LightEffect.entries.forEach { effect ->
                    HyperGoActionItem(
                        title = stringResource(effect.labelRes),
                        summary = stringResource(effect.summaryRes),
                        onClick = {
                            onDismiss()
                            actions.onEdit(CustomLight(CustomLight.newId(), defaultName, effect, LIGHT_PALETTES[0]), true)
                        }
                    )
                    HyperGoDivider()
                }
                HyperGoActionItem(
                    title = stringResource(R.string.light_paste),
                    summary = stringResource(R.string.light_paste_summary),
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                        val light = text?.let(SharedConfigCodec::parse)?.lights?.firstOrNull()
                        if (light == null) {
                            showFeedback(noCode)
                        } else {
                            onDismiss()
                            actions.onEdit(if (light.name.isBlank()) light.copy(name = defaultName) else light, true)
                        }
                    }
                )
            }
        }
    }
}
