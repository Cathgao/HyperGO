package com.eggfine.hypergo.hook.core

import androidx.annotation.StringRes
import com.eggfine.hypergo.R

/** What can be given an action of its own: gestures on the gesture bar, and presses of the AI key. */
enum class KeyTrigger(val key: String, @StringRes val labelRes: Int) {
    BAR_TAP("nav_key_bar_tap", R.string.mback_tap),
    BAR_DOUBLE_TAP("nav_key_bar_double", R.string.key_double_tap),
    BAR_HOLD("nav_key_bar_hold", R.string.mback_hold),
    BAR_SWIPE_DOWN("nav_key_bar_down", R.string.key_swipe_down),
    AI_PRESS("nav_key_ai_press", R.string.key_press),
    AI_DOUBLE_PRESS("nav_key_ai_double", R.string.key_double_tap),
    AI_HOLD("nav_key_ai_hold", R.string.mback_hold);

    val isAiKey: Boolean get() = this == AI_PRESS || this == AI_DOUBLE_PRESS || this == AI_HOLD
}

/**
 * What such a gesture does.
 *
 * @param function what the system calls it, in `ShortCutActionsUtils` of HyperOS
 * @param whenLocked whether anybody who holds the locked phone may use it
 */
enum class KeyAction(
    @StringRes val labelRes: Int,
    val function: String? = null,
    val whenLocked: Boolean = false
) {
    DEFAULT(R.string.system_default),
    BACK(R.string.back),
    HOME(R.string.mback_home, "launch_home"),
    RECENTS(R.string.open_recents, "launch_recents"),
    NOTIFICATIONS(R.string.open_notification_shade, "launch_notification_center"),
    CONTROL_CENTER(R.string.open_control_center, "launch_control_center"),
    FLASHLIGHT(R.string.key_flashlight, "turn_on_torch", whenLocked = true),
    CAMERA(R.string.key_camera, "launch_camera", whenLocked = true),
    SCREENSHOT(R.string.take_screenshot, "screen_shot"),
    LOCK(R.string.lock_turn_off_screen, "go_to_sleep", whenLocked = true),
    XIAOAI(R.string.launch_super_xiaoai, "launch_voice_assistant"),
    XIAOAI_SCREEN(R.string.key_xiaoai_screen, "launch_xiaoai_screen_identification"),
    XIAOAI_MEMORY(R.string.key_xiaoai_memory, "launch_ai_memory"),
    APP(R.string.key_app),
    /** The command itself is not a setting: it stays in the app, out of backups and shared configurations. */
    COMMAND(R.string.key_command),
    NONE(R.string.no_action_disabled, whenLocked = true);
}

/** [app] is the package to open, for [KeyAction.APP]. */
data class KeyShortcut(val action: KeyAction = KeyAction.DEFAULT, val app: String = "") {

    /** Whether it takes the place of what the system does. An app that has not been chosen yet does not. */
    val isSet: Boolean get() = action != KeyAction.DEFAULT && (action != KeyAction.APP || app.isNotEmpty())

    fun encode(): String = when (action) {
        KeyAction.DEFAULT -> ""
        KeyAction.APP -> "${action.name}:$app"
        else -> action.name
    }

    companion object {
        private val PACKAGE = Regex("""[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+""")

        /** Reads what [encode] wrote; anything else means the default, as settings can come from others. */
        fun decode(text: String?): KeyShortcut {
            val name = text.orEmpty().substringBefore(':')
            val action = KeyAction.entries.firstOrNull { it.name == name } ?: return KeyShortcut()
            val app = text.orEmpty().substringAfter(':', "")
            return KeyShortcut(action, if (action == KeyAction.APP && PACKAGE.matches(app)) app else "")
        }
    }
}
