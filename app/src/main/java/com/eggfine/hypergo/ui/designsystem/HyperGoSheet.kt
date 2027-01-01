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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.eggfine.flymex.FlymeSheet
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.UiStyle
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import top.yukonga.miuix.kmp.basic.Icon as MiuixIcon
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Bottom sheet in the current interface style. [content] is as tall as it needs to be.
 *
 * [onClosed] is the moment for what comes after the sheet, such as a dialog.
 */
@Composable
fun HyperGoBottomSheet(
    show: Boolean,
    title: String,
    onDismiss: () -> Unit,
    onClosed: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    if (!LocalFlymeControls.current && LocalUiStyle.current == UiStyle.NATIVE) {
        NativeBottomSheet(show, title, onDismiss, onClosed, content)
        return
    }
    // The other sheets lie in the same window as the dialogs, which may come up while a sheet goes down.
    val closed by rememberUpdatedState(onClosed)
    var wasShown by remember { mutableStateOf(show) }
    LaunchedEffect(show) {
        if (wasShown && !show) closed()
        wasShown = show
    }
    if (LocalFlymeControls.current) {
        FlymeSheet(show, title, onDismiss, content = content)
        return
    }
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

/** The Material sheet is a window of its own. It has to slide out before it may leave, and before anything else comes up. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NativeBottomSheet(
    show: Boolean,
    title: String,
    onDismiss: () -> Unit,
    onClosed: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val closed by rememberUpdatedState(onClosed)
    var isPresent by remember { mutableStateOf(show) }
    var isLeaving by remember { mutableStateOf(false) }
    LaunchedEffect(show) {
        if (show) {
            isPresent = true
            if (isLeaving) {
                isLeaving = false
                sheetState.show()
            }
        } else if (isPresent) {
            isLeaving = true
            try {
                sheetState.hide()
            } catch (_: CancellationException) {
                // Something else has moved the sheet. Its window covers the whole app, so it must not stay, unless it was opened again.
                currentCoroutineContext().ensureActive()
            }
            isLeaving = false
            isPresent = false
            closed()
        }
    }
    if (!show && !isPresent) return
    // A finger would catch the sheet while it slides out.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, sheetGesturesEnabled = show) {
        M3Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp)
        )
        Column(
            modifier = Modifier
                .then(if (show) Modifier else Modifier.ignoreTouches())
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            content = content
        )
    }
}

/** A choice closes the sheet. Another tap while it slides out is not a second choice. */
private fun Modifier.ignoreTouches() = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}
