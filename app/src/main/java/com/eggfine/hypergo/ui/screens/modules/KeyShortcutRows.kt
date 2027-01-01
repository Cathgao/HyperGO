package com.eggfine.hypergo.ui.screens.modules

import android.view.KeyCharacterMap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.RadioButton as M3RadioButton
import androidx.compose.material3.Text as M3Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eggfine.flymex.FlymeChoice
import com.eggfine.flymex.FlymeChoiceSheet
import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.DiagnosticTools
import com.eggfine.hypergo.data.KeyCommands
import com.eggfine.hypergo.data.UiStyle
import com.eggfine.hypergo.hook.core.GestureNavConfig
import com.eggfine.hypergo.hook.core.KeyAction
import com.eggfine.hypergo.hook.core.KeyPlace
import com.eggfine.hypergo.hook.core.KeyShortcut
import com.eggfine.hypergo.hook.core.KeyTrigger
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.designsystem.HyperGoActionItem
import com.eggfine.hypergo.ui.designsystem.HyperGoAppPickerItem
import com.eggfine.hypergo.ui.designsystem.HyperGoBottomSheet
import com.eggfine.hypergo.ui.designsystem.HyperGoCard
import com.eggfine.hypergo.ui.designsystem.HyperGoDivider
import com.eggfine.hypergo.ui.designsystem.HyperGoDropdownItem
import com.eggfine.hypergo.ui.designsystem.HyperGoNotice
import com.eggfine.hypergo.ui.designsystem.HyperGoPageList
import com.eggfine.hypergo.ui.designsystem.HyperGoReveal
import com.eggfine.hypergo.ui.designsystem.HyperGoSectionTitle
import com.eggfine.hypergo.ui.designsystem.HyperGoTextInputItem
import com.eggfine.hypergo.ui.designsystem.LocalFlymeControls
import com.eggfine.hypergo.ui.designsystem.LocalUiStyle
import com.eggfine.hypergo.ui.designsystem.rememberWhile
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.preference.RadioButtonLocation
import top.yukonga.miuix.kmp.preference.RadioButtonPreference

/** The gestures on the gesture bar that nothing else uses at the moment. */
@Composable
internal fun BarShortcutsCard(config: SystemModulesConfig, onUpdate: UpdateSystem) {
    val nav = config.gestureNav
    HyperGoSectionTitle(stringResource(R.string.key_section))
    HyperGoCard {
        if (!nav.mBackEnabled) {
            ShortcutRow(nav, KeyTrigger.BAR_TAP, onUpdate)
            HyperGoDivider()
            ShortcutRow(nav, KeyTrigger.BAR_DOUBLE_TAP, onUpdate, stringResource(R.string.key_double_tap_summary))
            HyperGoDivider()
            ShortcutRow(nav, KeyTrigger.BAR_HOLD, onUpdate)
            HyperGoDivider()
        }
        val owner = when {
            // With both of them on it is this one that gets the swipe.
            config.flyme.hover -> R.string.fly_hover
            config.oneHanded.enabled -> R.string.small_screen
            else -> null
        }
        if (owner == null) {
            ShortcutRow(nav, KeyTrigger.BAR_SWIPE_DOWN, onUpdate)
        } else {
            HyperGoActionItem(
                title = stringResource(R.string.key_swipe_down),
                summary = stringResource(R.string.key_swipe_down_taken, stringResource(owner))
            )
        }
    }
}

@Composable
fun AiKeyPage(
    config: SystemModulesConfig,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onUpdate: UpdateSystem
) {
    val hasKey = remember { hasAiKey() }
    HyperGoPageList(contentPadding, modifier) {
        if (!hasKey) item {
            HyperGoNotice(stringResource(R.string.ai_key_missing), stringResource(R.string.ai_key_missing_summary))
            Spacer(Modifier.height(6.dp))
        }
        item {
            HyperGoCard {
                ShortcutRow(config.gestureNav, KeyTrigger.AI_PRESS, onUpdate)
                HyperGoDivider()
                ShortcutRow(config.gestureNav, KeyTrigger.AI_DOUBLE_PRESS, onUpdate, stringResource(R.string.key_double_press_summary))
                HyperGoDivider()
                ShortcutRow(config.gestureNav, KeyTrigger.AI_HOLD, onUpdate)
            }
            Spacer(Modifier.height(6.dp))
        }
        item {
            HyperGoCard {
                HyperGoActionItem(stringResource(R.string.ai_key_locked), stringResource(R.string.ai_key_locked_summary))
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** The key code HyperOS gives to the AI key, see `MiuiSingleKeyRuleManager`. */
private const val KEYCODE_AI = 690

@Composable
private fun ShortcutRow(nav: GestureNavConfig, trigger: KeyTrigger, onUpdate: UpdateSystem, summary: String? = null) =
    ActionRows(trigger, nav.shortcut(trigger), { v -> onUpdate.gestureNav { it.with(trigger, v) } }, summary)

internal fun hasAiKey(): Boolean = runCatching { KeyCharacterMap.deviceHasKey(KEYCODE_AI) }.getOrDefault(true)

/** An action, and below it what the action still needs to know. */
@Composable
internal fun ActionRows(trigger: KeyTrigger, shortcut: KeyShortcut, onChange: (KeyShortcut) -> Unit, summary: String? = null) {
    ActionChoice(trigger, shortcut.action, { onChange(KeyShortcut(it)) }, summary)
    val opensApp = shortcut.action == KeyAction.APP
    val app = rememberWhile(opensApp, shortcut.app)
    HyperGoReveal(opensApp) {
        HyperGoDivider()
        HyperGoAppPickerItem(
            title = stringResource(R.string.key_app_which),
            // mBack has taken the place of the system already.
            summary = stringResource(if (trigger.place == KeyPlace.MBACK) R.string.key_app_which_none else R.string.key_app_which_summary),
            value = app,
            multiple = false,
            launchable = true,
            onValueConfirm = { onChange(KeyShortcut(KeyAction.APP, it)) }
        )
    }
    HyperGoReveal(shortcut.action == KeyAction.COMMAND) { CommandRows(trigger) }
}

/** The list ends with "More actions", which opens the rare ones. One that is chosen is in the first list as well. */
@Composable
private fun ActionChoice(trigger: KeyTrigger, chosen: KeyAction, onChoose: (KeyAction) -> Unit, summary: String?) {
    var showRare by remember { mutableStateOf(false) }
    val title = stringResource(trigger.labelRes)
    val first = trigger.actions.filter { !it.isRare || it == chosen }
    val rare = trigger.actions.filter { it.isRare }
    val names = first.map { stringResource(trigger.labelOf(it)) } + stringResource(R.string.key_more)
    val rareNames = rare.map { stringResource(trigger.labelOf(it)) }
    val choose = { i: Int -> if (i < first.size) onChoose(first[i]) else showRare = true }
    if (LocalFlymeControls.current) {
        FlymeChoice(title, names, first.indexOf(chosen), onSelectedIndexChange = choose)
        FlymeChoiceSheet(showRare, title, rareNames, rare.indexOf(chosen), { showRare = false }) { onChoose(rare[it]) }
        return
    }
    HyperGoDropdownItem(title, summary, names, first.indexOf(chosen), choose)
    HyperGoBottomSheet(showRare, title, { showRare = false }) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            rareNames.forEachIndexed { i, name ->
                ActionRow(name, rare[i] == chosen) {
                    showRare = false
                    onChoose(rare[i])
                }
            }
        }
    }
}

/** Like a row of the app picker. */
@Composable
private fun ActionRow(name: String, isChosen: Boolean, onClick: () -> Unit) = when (LocalUiStyle.current) {
    UiStyle.MIUIX -> RadioButtonPreference(name, isChosen, onClick, radioButtonLocation = RadioButtonLocation.End)
    UiStyle.NATIVE -> ListItem(
        headlineContent = { M3Text(name) },
        trailingContent = { M3RadioButton(selected = isChosen, onClick = null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.selectable(selected = isChosen, role = Role.RadioButton, onClick = onClick)
    )
}

@Composable
private fun CommandRows(trigger: KeyTrigger) {
    val context = LocalContext.current
    val commands = remember { KeyCommands(context) }
    var command by remember(trigger) { mutableStateOf(commands[trigger]) }
    var result by remember(trigger, command) { mutableStateOf<String?>(null) }
    var isRunning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    HyperGoDivider()
    HyperGoTextInputItem(
        title = stringResource(R.string.key_command_text),
        summary = stringResource(R.string.key_command_text_summary),
        value = command,
        placeholder = stringResource(R.string.key_command_none),
        onValueConfirm = {
            commands[trigger] = it
            command = commands[trigger]
        }
    )
    HyperGoReveal(command.isNotEmpty()) {
        HyperGoDivider()
        val done = stringResource(R.string.key_command_done)
        val failed = stringResource(R.string.key_command_failed)
        HyperGoActionItem(
            title = stringResource(R.string.key_command_test),
            summary = if (isRunning) stringResource(R.string.key_command_running) else result ?: stringResource(R.string.key_command_test_summary),
            onClick = {
                if (!isRunning) isRunning = true else return@HyperGoActionItem
                scope.launch {
                    val run = DiagnosticTools.runRootCommand(command)
                    val output = run.output.trim().take(MAX_SHOWN)
                    result = listOf(if (run.exitCode == 0) done else failed, output).filter { it.isNotEmpty() }.joinToString("\n")
                    isRunning = false
                }
            }
        )
    }
}

private const val MAX_SHOWN = 300
