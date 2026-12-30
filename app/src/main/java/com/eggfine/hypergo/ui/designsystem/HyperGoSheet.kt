package com.eggfine.hypergo.ui.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text as M3Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.eggfine.flymeui.FlymeSheet
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Bottom sheet in the current interface style. [content] is as tall as it needs to be. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HyperGoBottomSheet(
    show: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    if (LocalFlymeControls.current) {
        FlymeSheet(show, title, onDismiss, content = content)
        return
    }
    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> {
            OverlayBottomSheet(
                show = show,
                title = title,
                endAction = {
                    MiuixIconButton(
                        onClick = onDismiss,
                        modifier = Modifier.padding(end = 16.dp),
                        backgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                        cornerRadius = 16.dp,
                        minHeight = 32.dp,
                        minWidth = 32.dp
                    ) {
                        MiuixIcon(
                            imageVector = HyperGoMiuixIcons.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                backgroundColor = MiuixTheme.colorScheme.surface,
                onDismissRequest = onDismiss,
                insideMargin = DpSize(0.dp, 0.dp),
                defaultWindowInsetsPadding = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    content = content
                )
            }
        }

        UiStyle.NATIVE -> {
            if (!show) return
            ModalBottomSheet(
                onDismissRequest = onDismiss,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ) {
                M3Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    content = content
                )
            }
        }
    }
}
