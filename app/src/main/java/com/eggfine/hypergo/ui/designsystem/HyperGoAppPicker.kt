package com.eggfine.hypergo.ui.designsystem

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox as M3Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton as M3RadioButton
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.InstalledApp
import com.eggfine.hypergo.data.InstalledApps
import com.eggfine.hypergo.data.UiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Checkbox as MiuixCheckbox
import top.yukonga.miuix.kmp.basic.RadioButton as MiuixRadioButton
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * A setting that holds one package name, or several separated by commas. The user picks apps from a
 * list; names of apps that are not on the list can still be typed.
 */
@Composable
fun HyperGoAppPickerItem(
    title: String,
    summary: String,
    value: String,
    multiple: Boolean,
    onValueConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    var showPicker by remember { mutableStateOf(false) }
    var showManualInput by remember { mutableStateOf(false) }
    var manualStart by remember { mutableStateOf("") }
    val packages = remember(value) { InstalledApps.parsePackages(value) }
    var labels by remember(packages) { mutableStateOf(packages) }
    LaunchedEffect(packages) {
        labels = withContext(Dispatchers.IO) { packages.map { InstalledApps.label(context, it) } }
    }

    HyperGoActionItem(
        title = title,
        summary = if (packages.isEmpty() || !multiple) summary else labels.joinToString(stringResource(R.string.list_separator)),
        trailingText = when {
            packages.isEmpty() -> stringResource(R.string.no_app_chosen)
            multiple -> stringResource(R.string.apps_selected, packages.size)
            else -> labels.first()
        },
        onClick = { showPicker = true }
    )

    HyperGoBottomSheet(
        show = showPicker,
        title = stringResource(if (multiple) R.string.choose_apps else R.string.choose_app),
        onDismiss = { showPicker = false }
    ) {
        AppPickerContent(
            initial = packages,
            multiple = multiple,
            onEnterManually = { selected ->
                manualStart = InstalledApps.formatPackages(selected)
                showPicker = false
                showManualInput = true
            },
            onConfirm = {
                showPicker = false
                onValueConfirm(InstalledApps.formatPackages(it))
            }
        )
    }

    ManualPackageInput(
        show = showManualInput,
        title = title,
        value = manualStart,
        multiple = multiple,
        onDismiss = { showManualInput = false },
        onConfirm = {
            showManualInput = false
            onValueConfirm(InstalledApps.formatPackages(InstalledApps.parsePackages(it)))
        }
    )
}

@Composable
private fun ColumnScope.AppPickerContent(
    initial: List<String>,
    multiple: Boolean,
    onEnterManually: (List<String>) -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var selected by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf(TextFieldValue()) }

    var loadCount by remember { mutableIntStateOf(0) }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { loadCount++ }
    LaunchedEffect(Unit) {
        if (InstalledApps.needsPermission(context)) permissionRequest.launch(InstalledApps.LIST_PERMISSION)
    }
    val installed by produceState<List<InstalledApp>?>(null, loadCount) { value = InstalledApps.load(context) }

    val notFound = stringResource(R.string.app_not_found_on_phone)
    // What was already chosen comes first, also when the app is not on this phone.
    val apps = remember(installed, notFound) {
        val list = installed ?: return@remember emptyList()
        val byName = list.associateBy { it.packageName }
        initial.map { byName[it] ?: InstalledApp(it, notFound) } + list.filter { it.packageName !in initial }
    }
    val search = query.text.trim()
    val matches = remember(apps, search) {
        apps.filter { it.label.contains(search, ignoreCase = true) || it.packageName.contains(search, ignoreCase = true) }
    }

    HyperGoDialogTextField(
        value = query,
        onValueChange = { query = it },
        placeholder = stringResource(R.string.search_apps),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = Modifier.padding(horizontal = 16.dp)
    )
    Spacer(Modifier.height(8.dp))

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .height((LocalConfiguration.current.screenHeightDp * 0.55f).dp)
    ) {
        if (installed == null || matches.isEmpty()) {
            item(key = "message") {
                PickerMessage(stringResource(if (installed == null) R.string.loading_apps else R.string.no_matching_apps))
            }
        }
        items(matches, key = { it.packageName }) { app ->
            val checked = app.packageName in selected
            AppRow(app = app, checked = checked, multiple = multiple) {
                when {
                    !multiple -> onConfirm(listOf(app.packageName))
                    checked -> selected -= app.packageName
                    else -> selected += app.packageName
                }
            }
        }
        item(key = "manual") {
            HyperGoActionItem(
                title = stringResource(R.string.enter_package_name),
                onClick = { onEnterManually(selected) }
            )
        }
    }

    Spacer(Modifier.height(12.dp))
    Row(Modifier.padding(horizontal = 16.dp)) {
        HyperGoDialogButton(
            text = stringResource(R.string.clear_selection),
            enabled = selected.isNotEmpty(),
            onClick = { if (multiple) selected = emptyList() else onConfirm(emptyList()) },
            modifier = Modifier.weight(1f)
        )
        if (multiple) {
            Spacer(Modifier.width(12.dp))
            HyperGoDialogButton(
                text = stringResource(R.string.ok),
                isPrimary = true,
                onClick = { onConfirm(selected) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun AppRow(app: InstalledApp, checked: Boolean, multiple: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(app.packageName).toBitmap(ICON_PIXELS, ICON_PIXELS).asImageBitmap()
            }.getOrNull()
        }
    }
    val isMiuix = LocalUiStyle.current == UiStyle.MIUIX

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let {
                if (multiple) {
                    it.toggleable(value = checked, role = Role.Checkbox) { onClick() }
                } else {
                    it.selectable(selected = checked, role = Role.RadioButton, onClick = onClick)
                }
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(40.dp)) {
            icon?.let { Image(bitmap = it, contentDescription = null, modifier = Modifier.size(40.dp)) }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            if (isMiuix) {
                MiuixText(app.label, style = MiuixTheme.textStyles.headline1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                MiuixText(
                    text = app.packageName,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                M3Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                M3Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        // The whole row is the target, so the control itself takes no clicks.
        when {
            isMiuix && multiple -> MiuixCheckbox(state = ToggleableState(checked), onClick = null)
            isMiuix -> MiuixRadioButton(selected = checked, onClick = null)
            multiple -> M3Checkbox(checked = checked, onCheckedChange = null)
            else -> M3RadioButton(selected = checked, onClick = null)
        }
    }
}

@Composable
private fun PickerMessage(text: String) {
    val modifier = Modifier.padding(16.dp)
    if (LocalUiStyle.current == UiStyle.MIUIX) {
        MiuixText(text, modifier = modifier, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    } else {
        M3Text(text, modifier = modifier, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ManualPackageInput(
    show: Boolean,
    title: String,
    value: String,
    multiple: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var draft by remember(show) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    HyperGoModalDialog(
        show = show,
        title = title,
        summary = if (multiple) stringResource(R.string.enter_package_name_hint) else null,
        onDismissRequest = onDismiss,
        content = {
            HyperGoDialogTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = stringResource(R.string.enter_package_name),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm(draft.text) })
            )
        },
        actions = {
            HyperGoDialogButton(
                text = stringResource(R.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            )
            HyperGoDialogButton(
                text = stringResource(R.string.ok),
                isPrimary = true,
                onClick = { onConfirm(draft.text) },
                modifier = Modifier.weight(1f)
            )
        }
    )
}

private const val ICON_PIXELS = 144
