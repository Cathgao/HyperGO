package com.eggfine.hypergo.ui.designsystem

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.eggfine.flymex.FlymePickerWindow
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.InstalledApp
import com.eggfine.hypergo.data.InstalledApps
import com.eggfine.hypergo.data.UiStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text as MiuixText
import top.yukonga.miuix.kmp.preference.CheckboxLocation
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.RadioButtonLocation
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.saveable.rememberSaveable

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
    launchable: Boolean = false,
    inTextMenu: Boolean = false,
    /** Shown in place of the chosen apps by a row that does something else with them. */
    state: String? = null,
    onValueConfirm: (String) -> Unit
) {
    val context = LocalContext.current
    var showPicker by rememberSaveable { mutableStateOf(false) }
    var showManualInput by rememberSaveable { mutableStateOf(false) }
    var manualStart by rememberSaveable { mutableStateOf("") }
    val packages = remember(value) { InstalledApps.parsePackages(value) }
    var labels by remember(packages) { mutableStateOf(packages) }
    LaunchedEffect(packages) {
        labels = withContext(Dispatchers.IO) { packages.map { InstalledApps.label(context, it) } }
    }

    val flyme = LocalFlymeControls.current
    HyperGoActionItem(
        title = title,
        summary = if (packages.isEmpty() || !multiple && !flyme) summary.ifEmpty { null } else labels.joinToString(stringResource(R.string.list_separator)),
        trailingText = when {
            flyme -> null
            state != null -> state
            packages.isEmpty() -> stringResource(R.string.no_app_chosen)
            multiple -> stringResource(R.string.apps_selected, packages.size)
            else -> labels.first()
        },
        onClick = { showPicker = true }
    )

    val pickerTitle = stringResource(if (multiple) R.string.choose_apps else R.string.choose_app)
    val content: @Composable ColumnScope.() -> Unit = {
        AppPickerContent(
            title = pickerTitle,
            onCancel = { showPicker = false },
            initial = packages,
            multiple = multiple,
            launchable = launchable,
            inTextMenu = inTextMenu,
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

    if (flyme) {
        FlymePickerWindow(showPicker, { showPicker = false }, content)
    } else {
        HyperGoBottomSheet(showPicker, pickerTitle, { showPicker = false }, content = content)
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
    title: String,
    onCancel: () -> Unit,
    initial: List<String>,
    multiple: Boolean,
    launchable: Boolean,
    inTextMenu: Boolean,
    onEnterManually: (List<String>) -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var selected by rememberSaveable { mutableStateOf(initial) }
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }

    var loadCount by remember { mutableIntStateOf(0) }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { loadCount++ }
    LaunchedEffect(Unit) {
        if (InstalledApps.needsPermission(context)) permissionRequest.launch(InstalledApps.LIST_PERMISSION)
    }
    val installed by produceState<List<InstalledApp>?>(null, loadCount) { value = InstalledApps.load(context, launchable, inTextMenu) }

    val notFound = stringResource(R.string.app_not_found_on_phone)
    // What was already chosen comes first, also when the app is not on this phone.
    val apps = remember(installed, notFound) {
        val list = installed ?: return@remember emptyList()
        val byName = list.associateBy { it.packageName }
        initial.map { pkg ->
            // A chosen app may be on the phone without being on the list.
            byName[pkg] ?: InstalledApp(pkg, InstalledApps.label(context, pkg).takeIf { it != pkg } ?: notFound)
        } + list.filter { it.packageName !in initial }
    }
    val search = query.text.trim()
    val matches = remember(apps, search) {
        apps.filter { it.label.contains(search, ignoreCase = true) || it.packageName.contains(search, ignoreCase = true) }
    }

    if (LocalFlymeControls.current) {
        HyperGoFlymeAppPicker(
            title, initial, installed == null, apps, multiple, onEnterManually, onCancel, onConfirm
        )
        return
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
                PickerMessage(
                    stringResource(
                        when {
                            installed == null -> R.string.loading_apps
                            inTextMenu && apps.isEmpty() && !InstalledApps.needsPermission(context) -> R.string.no_apps_in_text_menu
                            else -> R.string.no_matching_apps
                        }
                    )
                )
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
    val iconSlot: @Composable () -> Unit = {
        Box(Modifier.size(40.dp)) {
            icon?.let { Image(bitmap = it, contentDescription = null, modifier = Modifier.size(40.dp)) }
        }
    }

    when (LocalUiStyle.current) {
        UiStyle.MIUIX -> if (multiple) {
            CheckboxPreference(
                title = app.label,
                summary = app.packageName,
                checked = checked,
                onCheckedChange = { onClick() },
                startAction = iconSlot,
                checkboxLocation = CheckboxLocation.End
            )
        } else {
            RadioButtonPreference(
                title = app.label,
                summary = app.packageName,
                selected = checked,
                onClick = onClick,
                startAction = iconSlot,
                radioButtonLocation = RadioButtonLocation.End
            )
        }

        UiStyle.NATIVE -> ListItem(
            headlineContent = { M3Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { M3Text(app.packageName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = iconSlot,
            // The whole row is the target, so the control itself takes no clicks.
            trailingContent = {
                if (multiple) {
                    M3Checkbox(checked = checked, onCheckedChange = null)
                } else {
                    M3RadioButton(selected = checked, onClick = null)
                }
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = if (multiple) {
                Modifier.toggleable(value = checked, role = Role.Checkbox) { onClick() }
            } else {
                Modifier.selectable(selected = checked, role = Role.RadioButton, onClick = onClick)
            }
        )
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
    var draft by rememberSaveable(show, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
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
