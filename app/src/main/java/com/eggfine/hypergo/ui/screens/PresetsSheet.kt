package com.eggfine.hypergo.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.material3.SnackbarDuration as M3SnackbarDuration
import androidx.compose.material3.SnackbarHost as M3SnackbarHost
import androidx.compose.material3.SnackbarHostState as M3SnackbarHostState
import androidx.compose.material3.SnackbarResult as M3SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.HyperGoPreset
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import top.yukonga.miuix.kmp.basic.Scaffold as MiuixScaffold

@Composable
internal fun PresetsSelectionSheet(
    show: Boolean,
    config: ConfigSnapshot,
    onDismiss: () -> Unit,
    onClosed: () -> Unit,
    onSelectPreset: (HyperGoPreset) -> Unit
) {
    HyperGoBottomSheet(
        show = show,
        title = stringResource(R.string.recommended_presets),
        onDismiss = onDismiss,
        onClosed = onClosed
    ) {
        HyperGoPreset.entries.forEach { preset ->
            HyperGoCard {
                HyperGoActionItem(
                    title = stringResource(preset.titleRes),
                    summary = stringResource(preset.subtitleRes),
                    leading = { PresetPicture(preset, config) },
                    onClick = { onSelectPreset(preset) }
                )
            }
        }
    }
}
