package com.eggfine.hypergo.ui.share

import com.eggfine.hypergo.ui.catalog.SettingRules
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eggfine.hypergo.R
import com.eggfine.hypergo.alive.AliveDesign
import com.eggfine.hypergo.alive.AliveSettings
import com.eggfine.hypergo.alive.hasFiles
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.ui.byWholePage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingEntry
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoConfirmDialog
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogButton
import com.eggfine.hypergo.ui.designsystem.HyperGoDialogTextField
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.LocalHyperGoColors
import com.eggfine.hypergo.ui.designsystem.sidePadding
import com.eggfine.hypergo.ui.screens.engineering.PageText
import com.eggfine.hypergo.ui.screens.modules.AliveStill
import com.eggfine.hypergo.ui.screens.modules.title
import com.eggfine.hypergo.ui.screens.engineering.Tag
import com.eggfine.hypergo.ui.screens.engineering.Tone
import com.eggfine.hypergo.ui.shownPage
import com.eggfine.hypergo.ui.titleInList
import kotlinx.coroutines.launch

/** Chooses settings and passes them on. */
@Composable
fun ShareSettingsPage(
    draft: ShareDraft,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onChange: (ShareDraft) -> Unit,
    onCopy: () -> Unit,
    onShareFile: () -> Unit,
    onSharePicture: (SharePicture) -> Unit
) {
    var showPicture by remember { mutableStateOf(false) }
    val pages = remember(draft.entries) { draft.entries.groupBy { it.shownPage }.toList() }
    val isShort = remember(draft.entries) { draft.entries.byWholePage().size <= 3 }
    val hasLeftOut = remember(draft.entries) { draft.entries.any { !Sharing.isPlain(it, draft.config) } }

    PageWithButtons(
        contentPadding = contentPadding,
        buttons = {
            val isReady = draft.count > 0
            HyperGoDialogButton(stringResource(R.string.share_copy_code), onCopy, Modifier.weight(1.4f), isPrimary = true, enabled = isReady)
            HyperGoDialogButton(stringResource(R.string.share_as_picture), { showPicture = true }, Modifier.weight(1f), enabled = isReady)
            HyperGoDialogButton(stringResource(R.string.share_as_file), onShareFile, Modifier.weight(1f), enabled = isReady)
        }
    ) { padding ->
        HyperGoPageList(padding, modifier) {
            if (pages.isEmpty() && draft.lights.isEmpty() && draft.wallpapers.isEmpty()) {
                item { Note(stringResource(R.string.share_nothing)) }
                return@HyperGoPageList
            }
            item(key = "name") {
                var name by remember { mutableStateOf(TextFieldValue(draft.name)) }
                HyperGoDialogTextField(
                    value = name,
                    onValueChange = {
                        name = it.copy(text = it.text.take(CustomLight.MAX_NAME_LENGTH))
                        onChange(draft.copy(name = name.text))
                    },
                    placeholder = stringResource(R.string.share_name),
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
                Note(
                    listOfNotNull(
                        stringResource(R.string.share_left_out).takeIf { hasLeftOut },
                        stringResource(R.string.share_without_files).takeIf {
                            Sharing.needsFiles(draft.shown) || draft.wallpapers.any { it.id in draft.selectedWallpapers && it.hasFiles }
                        }
                    ).joinToString("\n")
                )
            }
            for ((page, entries) in pages) item(key = page.name) {
                SettingGroup(
                    title = page.titleInList(LocalResources.current),
                    entries = entries,
                    config = draft.config,
                    selected = draft.selected,
                    isOpenAtFirst = draft.page != null || isShort,
                    onSelect = { selected, whole -> onChange(Sharing.choose(draft, page, selected, whole)) }
                ) { entry -> SettingRow(entry, entry.valueText(LocalResources.current, draft.config), draft.config) }
            }
            if (draft.lights.isNotEmpty()) item(key = "lights") {
                LightGroup(draft.lights, draft.selectedLights) { onChange(draft.copy(selectedLights = it)) }
            }
            if (draft.wallpapers.isNotEmpty()) item(key = "wallpapers") {
                WallpaperGroup(draft.wallpapers, draft.selectedWallpapers) { onChange(draft.copy(selectedWallpapers = it)) }
            }
        }
    }

    HyperGoBottomSheet(show = showPicture, title = stringResource(R.string.share_as_picture), onDismiss = { showPicture = false }) {
        val picture = rememberSharePicture(draft)
        val scope = rememberCoroutineScope()
        if (picture == null) {
            Note(stringResource(R.string.share_too_long))
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 540.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) { SharePictureCard(picture) }
            HyperGoDialogButton(
                text = stringResource(R.string.run_share),
                onClick = { scope.launch { onSharePicture(picture) } },
                isPrimary = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            )
        }
    }
}

/** Shows what settings of somebody else or a preset would change, before any of them is taken over. */
@Composable
fun ImportSettingsPage(
    draft: ImportDraft,
    storedLightCount: Int,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onChange: (ImportDraft) -> Unit,
    onImport: () -> Unit
) {
    var asksAboutRisks by remember { mutableStateOf(false) }
    val pages = remember(draft.changes) { draft.changes.groupBy { it.shownPage }.toList() }
    val isShort = remember(draft.changes) { draft.changes.byWholePage().size <= 6 }
    val risks = draft.risks
    val room = draft.lightRoom(storedLightCount)
    val resources = LocalResources.current
    val willPause = remember(draft, resources) { SettingRules.newlyPausedText(resources, draft.current, draft.result) }
    // Nobody expects that of something that turns settings on. In the list it is one row among many.
    val turnsOff = remember(draft, resources) {
        if (draft.preset == null) "" else SettingRules.turnedOffText(resources, draft.current, draft.result)
    }
    val context = LocalContext.current
    val space = remember { (AliveDesign.MAX_COUNT - AliveSettings.of(context).designs.size).coerceAtLeast(0) }

    PageWithButtons(
        contentPadding = contentPadding,
        buttons = {
            HyperGoDialogButton(
                text = stringResource(
                    when {
                        draft.bigChange != null -> R.string.restore_button
                        draft.preset != null -> R.string.apply_button
                        else -> R.string.import_button
                    },
                    draft.count
                ),
                onClick = { if (risks.isEmpty()) onImport() else asksAboutRisks = true },
                isPrimary = true,
                enabled = draft.count > 0 && draft.selectedLights.size <= room && draft.selectedWallpapers.size <= space,
                modifier = Modifier.weight(1f)
            )
        }
    ) { padding ->
        HyperGoPageList(padding, modifier) {
            item(key = "summary") {
                HyperGoCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val colors = LocalHyperGoColors.current
                        val title = draft.bigChange?.describe(context) ?: draft.name.ifEmpty {
                            stringResource(draft.preset?.titleRes ?: if (draft.isBackup) R.string.full_backup else R.string.import_untitled)
                        }
                        PageText(title, colors.primaryText, 18.sp)
                        val lines = listOfNotNull(
                            draft.preset?.let { stringResource(it.subtitleRes) },
                            if (draft.availableCount == 0) stringResource(R.string.import_same)
                            else stringResource(R.string.import_would_change, draft.availableCount),
                            if (draft.selectedLights.size > room) stringResource(R.string.import_light_room, room, draft.selectedLights.size) else null,
                            if (draft.selectedWallpapers.size > space) stringResource(R.string.import_wallpaper_room, space, draft.selectedWallpapers.size) else null,
                            draft.unknownCount.takeIf { it > 0 }?.let { stringResource(R.string.import_newer, it) },
                            draft.skippedCount.takeIf { it > 0 }?.let { stringResource(R.string.import_damaged, it) },
                            stringResource(R.string.share_without_files).takeIf { draft.bigChange == null && Sharing.needsFiles(draft.imported) && !Sharing.needsFiles(draft.current) }
                        )
                        PageText(lines.joinToString("\n"), colors.secondaryText, 14.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            if (willPause.isNotEmpty()) item(key = "will_pause") {
                HyperGoCard { HyperGoActionItem(stringResource(R.string.rule_will_pause), willPause) }
                Spacer(Modifier.height(6.dp))
            }
            if (draft.moduleEnabled != null) item(key = "module_enabled") {
                HyperGoCard {
                    CheckRow(isChecked = draft.withModuleEnabled, onChange = { onChange(draft.copy(withModuleEnabled = it)) }) {
                        val colors = LocalHyperGoColors.current
                        val (on, off) = stringResource(R.string.state_on) to stringResource(R.string.state_off)
                        Column {
                            PageText(stringResource(R.string.enable_hypergo), colors.primaryText, 16.sp)
                            PageText(
                                if (draft.moduleEnabled) stringResource(R.string.import_change, off, on) else stringResource(R.string.import_change, on, off),
                                colors.secondaryText, 13.sp
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            if (turnsOff.isNotEmpty()) item(key = "turns_off") {
                HyperGoCard { HyperGoActionItem(stringResource(R.string.preset_turns_off, draft.preset?.let { stringResource(it.titleRes) }.orEmpty()), turnsOff) }
                Spacer(Modifier.height(6.dp))
            }
            for ((page, entries) in pages) item(key = page.name) {
                val resources = LocalResources.current
                SettingGroup(
                    title = page.titleInList(LocalResources.current),
                    entries = entries,
                    config = draft.imported,
                    selected = draft.selected,
                    isOpenAtFirst = draft.preset != null || isShort,
                    isHarmless = { if (draft.bigChange != null) it !in draft.changedSince else Sharing.isPlain(it, draft.imported) },
                    onSelect = { selected, _ -> onChange(draft.copy(selected = selected)) }
                ) { entry ->
                    val change = entry.changeText(resources, draft.current, draft.imported)
                    SettingRow(
                        entry, if (entry in draft.changedSince) change + "\n" + stringResource(R.string.big_change_changed_since) else change,
                        draft.imported, isOwn = draft.bigChange != null
                    )
                }
            }
            if (draft.lights.isNotEmpty()) item(key = "lights") {
                LightGroup(draft.lights, draft.selectedLights) { onChange(draft.copy(selectedLights = it)) }
            }
            if (draft.wallpapers.isNotEmpty()) item(key = "wallpapers") {
                WallpaperGroup(draft.wallpapers, draft.selectedWallpapers) { onChange(draft.copy(selectedWallpapers = it)) }
            }
            if (draft.alive.isNotEmpty()) item(key = "alive") {
                HyperGoCard {
                    CheckRow(isChecked = draft.withAlive, onChange = { onChange(draft.copy(withAlive = it)) }) {
                        PageText(stringResource(R.string.import_alive), LocalHyperGoColors.current.primaryText, 16.sp)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            if (draft.backup != null) item(key = "others") {
                HyperGoCard {
                    CheckRow(isChecked = draft.withOthers, onChange = { onChange(draft.copy(withOthers = it)) }) {
                        PageText(stringResource(R.string.import_others), LocalHyperGoColors.current.primaryText, 16.sp)
                    }
                }
            }
        }
    }

    val messages = risks.map { stringResource(it.messageRes) }.distinct().joinToString("\n\n")
    HyperGoConfirmDialog(
        show = asksAboutRisks,
        title = stringResource(R.string.risk_title),
        message = messages,
        confirmText = stringResource(R.string.risk_accept),
        dismissText = stringResource(R.string.cancel),
        isDestructive = true,
        onConfirm = {
            asksAboutRisks = false
            onImport()
        },
        onDismiss = { asksAboutRisks = false }
    )
}

/** Where shared settings come from. */
@Composable
fun ImportSheet(show: Boolean, onDismiss: () -> Unit, onPaste: () -> Unit, onOpenFile: () -> Unit) {
    HyperGoBottomSheet(show = show, title = stringResource(R.string.page_import_settings), onDismiss = onDismiss) {
        HyperGoCard {
            HyperGoActionItem(
                title = stringResource(R.string.import_paste),
                summary = stringResource(R.string.import_paste_summary),
                onClick = {
                    onDismiss()
                    onPaste()
                }
            )
            HyperGoDivider()
            HyperGoActionItem(
                title = stringResource(R.string.import_open),
                summary = stringResource(R.string.import_open_summary),
                onClick = {
                    onDismiss()
                    onOpenFile()
                }
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

/** A page whose buttons stay below the list, which fades out behind them. */
@Composable
private fun PageWithButtons(
    contentPadding: PaddingValues,
    buttons: @Composable RowScope.() -> Unit,
    content: @Composable (PaddingValues) -> Unit
) = Box(Modifier.fillMaxSize()) {
    val bottom = contentPadding.calculateBottomPadding()
    content(PaddingValues(top = contentPadding.calculateTopPadding(), bottom = bottom + 72.dp))
    val page = LocalHyperGoColors.current.pageBackground
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to page.copy(alpha = 0f), 0.35f to page))
            .padding(sidePadding())
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = bottom + 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        content = buttons
    )
}

@Composable
private fun Note(text: String) {
    if (text.isNotEmpty()) {
        PageText(
            text, LocalHyperGoColors.current.secondaryText, 13.sp,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp)
        )
    } else {
        Spacer(Modifier.height(8.dp))
    }
}

/** The settings of one page. The mark next to its name selects what is harmless; the rest has to be looked at. */
@Composable
private fun SettingGroup(
    title: String,
    entries: List<SettingEntry>,
    config: ConfigSnapshot,
    selected: Set<SettingEntry>,
    isOpenAtFirst: Boolean,
    /** Whether it may be selected without a look at it. */
    isHarmless: (SettingEntry) -> Boolean = { Sharing.isPlain(it, config) },
    onSelect: (Set<SettingEntry>, Boolean) -> Unit,
    row: @Composable (SettingEntry) -> Unit
) {
    var isOpen by remember { mutableStateOf(isOpenAtFirst) }
    val count = entries.count { it in selected }
    val colors = LocalHyperGoColors.current
    HyperGoCard {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { isOpen = !isOpen }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val state = when (count) {
                0 -> ToggleableState.Off
                entries.size -> ToggleableState.On
                else -> ToggleableState.Indeterminate
            }
            CheckMark(
                state,
                Modifier.triStateToggleable(state, role = Role.Checkbox) {
                    val plain = entries.filter(isHarmless)
                    if (plain.isEmpty()) isOpen = true
                    onSelect(if (count > 0) selected - entries.toSet() else selected + plain, count == 0 && plain.isNotEmpty())
                }
            )
            Column(Modifier.weight(1f)) {
                PageText(title, colors.primaryText, 17.sp)
                PageText(stringResource(R.string.share_selected_count, count, entries.size), colors.secondaryText, 13.sp)
            }
            Chevron(isOpen)
        }
        if (isOpen) for (entry in entries) {
            HyperGoDivider()
            CheckRow(
                isChecked = entry in selected,
                onChange = { onSelect(if (it) selected + entry else selected - entry, false) }
            ) { row(entry) }
        }
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun SettingRow(entry: SettingEntry, value: String, config: ConfigSnapshot, isOwn: Boolean = false) {
    val colors = LocalHyperGoColors.current
    val isRisky = remember(entry, config) { Sharing.riskOf(entry, config) != null }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            PageText(entry.title(LocalResources.current), colors.primaryText, 16.sp)
            PageText(value, colors.secondaryText, 13.sp, maxLines = 3)
        }
        if (isRisky) {
            Tag(stringResource(R.string.share_tag_risky), Tone.BAD)
        } else if (!isOwn && Sharing.isPersonal(entry, config)) {
            Tag(stringResource(R.string.share_tag_personal), Tone.WARNING)
        }
    }
}

@Composable
private fun LightGroup(lights: List<CustomLight>, selected: Set<String>, onSelect: (Set<String>) -> Unit) {
    HyperGoSectionTitle(stringResource(R.string.page_light_workshop))
    HyperGoCard {
        lights.forEachIndexed { index, light ->
            if (index > 0) HyperGoDivider()
            CheckRow(isChecked = light.id in selected, onChange = { onSelect(if (it) selected + light.id else selected - light.id) }) {
                PageText(light.name.ifBlank { stringResource(R.string.light_mine) }, LocalHyperGoColors.current.primaryText, 16.sp)
            }
        }
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun WallpaperGroup(wallpapers: List<AliveDesign>, selected: Set<String>, onSelect: (Set<String>) -> Unit) {
    HyperGoSectionTitle(stringResource(R.string.alive_title))
    HyperGoCard {
        wallpapers.forEachIndexed { index, design ->
            if (index > 0) HyperGoDivider()
            CheckRow(isChecked = design.id in selected, onChange = { onSelect(if (it) selected + design.id else selected - design.id) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AliveStill(remember(design) { design.wallpaper() }, 32.dp)
                    PageText(design.wallpaper().title(), LocalHyperGoColors.current.primaryText, 16.sp)
                }
            }
        }
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun CheckRow(isChecked: Boolean, onChange: (Boolean) -> Unit, content: @Composable () -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .toggleable(isChecked, role = Role.Checkbox, onValueChange = onChange)
        .padding(horizontal = 16.dp, vertical = 11.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    CheckMark(if (isChecked) ToggleableState.On else ToggleableState.Off)
    Box(Modifier.weight(1f)) { content() }
}

@Composable
private fun CheckMark(state: ToggleableState, modifier: Modifier = Modifier) {
    val colors = LocalHyperGoColors.current
    val isOn = state != ToggleableState.Off
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .then(modifier)
            .then(if (isOn) Modifier.background(colors.accent) else Modifier.border(2.dp, colors.secondaryText.copy(alpha = 0.45f), CircleShape))
    ) {
        if (isOn) Canvas(Modifier.fillMaxSize()) {
            val width = 2.2.dp.toPx()
            fun at(x: Float, y: Float) = Offset(size.width * x, size.height * y)
            if (state == ToggleableState.Indeterminate) {
                drawLine(colors.onAccent, at(0.3f, 0.5f), at(0.7f, 0.5f), width, StrokeCap.Round)
            } else {
                drawLine(colors.onAccent, at(0.28f, 0.52f), at(0.44f, 0.67f), width, StrokeCap.Round)
                drawLine(colors.onAccent, at(0.44f, 0.67f), at(0.72f, 0.36f), width, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun Chevron(isOpen: Boolean) {
    val color = LocalHyperGoColors.current.secondaryText
    Canvas(Modifier.size(16.dp)) {
        val (edge, tip) = if (isOpen) 0.64f to 0.36f else 0.36f to 0.64f
        val width = 1.8.dp.toPx()
        drawLine(color, Offset(size.width * 0.2f, size.height * edge), Offset(size.width * 0.5f, size.height * tip), width, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.5f, size.height * tip), Offset(size.width * 0.8f, size.height * edge), width, StrokeCap.Round)
    }
}
