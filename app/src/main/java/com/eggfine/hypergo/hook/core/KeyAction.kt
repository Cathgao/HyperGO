package com.eggfine.hypergo.hook.core

import androidx.annotation.StringRes
import com.eggfine.hypergo.R

/** What can be given an action of its own. It decides which process the action starts in, and so what is possible. */
enum class KeyPlace { GESTURE_BAR, AI_KEY, MBACK, STATUS_BAR }

/**
 * Each thing that can be given an action. SystemUI tells `system_server` the place in this list, so new ones go to the end.
 *
 * @param key where the action is stored, see [KeyShortcut.encode]
 * @param standard what it does as long as nothing else is chosen
 */
enum class KeyTrigger(
    val key: String,
    @StringRes val labelRes: Int,
    val place: KeyPlace,
    val standard: KeyShortcut = KeyShortcut()
) {
    BAR_TAP("nav_key_bar_tap", R.string.mback_tap, KeyPlace.GESTURE_BAR),
    BAR_DOUBLE_TAP("nav_key_bar_double", R.string.key_double_tap, KeyPlace.GESTURE_BAR),
    BAR_HOLD("nav_key_bar_hold", R.string.mback_hold, KeyPlace.GESTURE_BAR),
    BAR_SWIPE_DOWN("nav_key_bar_down", R.string.key_swipe_down, KeyPlace.GESTURE_BAR),
    AI_PRESS("nav_key_ai_press", R.string.key_press, KeyPlace.AI_KEY),
    AI_DOUBLE_PRESS("nav_key_ai_double", R.string.key_double_tap, KeyPlace.AI_KEY),
    AI_HOLD("nav_key_ai_hold", R.string.mback_hold, KeyPlace.AI_KEY),
    MBACK_TAP("nav_mback_tap", R.string.mback_tap, KeyPlace.MBACK, KeyShortcut(KeyAction.BACK)),
    MBACK_HOLD("nav_mback_hold", R.string.mback_hold, KeyPlace.MBACK, KeyShortcut(KeyAction.ASSISTANT)),
    STATUS_TAP("sb_gesture_single_action", R.string.tap_empty_area, KeyPlace.STATUS_BAR),
    STATUS_DOUBLE_TAP("sb_gesture_double_action", R.string.double_tap_empty_area, KeyPlace.STATUS_BAR);

    val isAiKey: Boolean get() = place == KeyPlace.AI_KEY

    /** What can be chosen here, in the order of the menu. */
    val actions: List<KeyAction> = KeyAction.entries.filter { place in it.places }

    @StringRes
    fun labelOf(action: KeyAction): Int =
        if (action == KeyAction.DEFAULT && place == KeyPlace.STATUS_BAR) R.string.system_default_scroll_top else action.labelRes

    /** Whether [shortcut] does nothing as long as HyperGO is not in `system_server`. */
    fun needsSystem(shortcut: KeyShortcut): Boolean = shortcut.isSet && shortcut.action != KeyAction.NONE && when (place) {
        KeyPlace.AI_KEY -> true
        KeyPlace.GESTURE_BAR -> shortcut.action != KeyAction.BACK
        KeyPlace.MBACK, KeyPlace.STATUS_BAR -> shortcut.action in KeyAction.ONLY_SYSTEM
    }

    /** Settings can come from others or from a newer version: what is not possible here means [standard]. */
    fun read(stored: String?): KeyShortcut = KeyShortcut.decode(stored).takeIf { it.action in actions } ?: standard

    /**
     * The status bar has a number for the actions it had up to 1.6.4, so that version can still read them. Everything else
     * is the default there, and only in [text] here. That version leaves [text] as it is, so the number comes first.
     */
    fun readStatusBar(code: Int, text: String?): KeyShortcut = when (code) {
        0 -> read(text)
        KeyShortcut.TAPLUS_CODE -> KeyShortcut(KeyAction.XIAOAI_SCREEN)
        else -> KeyShortcut(KeyAction.entries.firstOrNull { it.statusCode == code } ?: KeyAction.DEFAULT)
    }

    internal fun stored(store: SettingStore, value: KeyShortcut): KeyShortcut = store.text(key, value, KeyShortcut::encode, ::read)

    /** The same for the status bar, with the number under [codeKey], see [readStatusBar]. */
    internal fun stored(store: SettingStore, codeKey: String, value: KeyShortcut): KeyShortcut =
        readStatusBar(store.number(codeKey, value.action.statusCode ?: 0), store.text(key, value.statusBarText()))

    companion object {
        /** Those in [GestureNavConfig.shortcuts]. */
        val shortcuts: List<KeyTrigger> = entries.filter { it.place == KeyPlace.GESTURE_BAR || it.place == KeyPlace.AI_KEY }

        /** In a backup up to 1.6.4 the number of the status bar says it all, so the text this phone has must not stay. */
        fun withStatusBarTexts(values: Map<String, Any>): Map<String, Any> = values + listOf(
            PrefKeys.GESTURE_SINGLE_TAP_ACTION to STATUS_TAP.key, PrefKeys.GESTURE_DOUBLE_TAP_ACTION to STATUS_DOUBLE_TAP.key
        ).filter { (code, text) -> code in values && text !in values }.associate { (_, text) -> text to "" }
    }
}

/**
 * What a gesture or a key does, in the order of the menu. Stored by name.
 *
 * @param function what the system calls it, in `ShortCutActionsUtils` of HyperOS
 * @param whenLocked whether anybody who holds the locked phone may use it
 * @param isRare whether it is behind "More actions"
 * @param places where it can be chosen: everywhere, unless only one of them has what it takes
 * @param statusCode the number that stands for it in [PrefKeys.GESTURE_SINGLE_TAP_ACTION]
 */
enum class KeyAction(
    @StringRes val labelRes: Int,
    val function: String? = null,
    val whenLocked: Boolean = false,
    val isRare: Boolean = false,
    val places: Set<KeyPlace> = KeyPlace.entries.toSet(),
    val statusCode: Int? = null
) {
    DEFAULT(R.string.system_default, places = KeyPlace.entries.toSet() - KeyPlace.MBACK, statusCode = 0),
    BACK(R.string.back),
    HOME(R.string.mback_home, "launch_home"),
    RECENTS(R.string.open_recents, "launch_recents", statusCode = 6),
    NOTIFICATIONS(R.string.open_notification_shade, "launch_notification_center", statusCode = 4),
    CONTROL_CENTER(R.string.open_control_center, "launch_control_center", statusCode = 5),
    FLASHLIGHT(R.string.key_flashlight, "turn_on_torch", whenLocked = true),
    CAMERA(R.string.key_camera, "launch_camera", whenLocked = true),
    SCREENSHOT(R.string.take_screenshot, "screen_shot", statusCode = 3),
    LOCK(R.string.lock_turn_off_screen, "go_to_sleep", whenLocked = true, statusCode = 2),
    APP(R.string.key_app),
    /** What mBack takes the place of, so the others have it as their default. */
    ASSISTANT(R.string.mback_assistant, places = setOf(KeyPlace.MBACK)),
    /** Only the status bar knows how to. */
    SCROLL_TO_TOP(R.string.always_scroll_top, isRare = true, places = setOf(KeyPlace.STATUS_BAR), statusCode = 10),
    XIAOAI(R.string.launch_super_xiaoai, "launch_voice_assistant", isRare = true, statusCode = 8),
    XIAOAI_SCREEN(R.string.key_xiaoai_screen, "launch_xiaoai_screen_identification", isRare = true),
    XIAOAI_MEMORY(R.string.key_xiaoai_memory, "launch_ai_memory", isRare = true),
    FREEFORM(R.string.turn_current_app_into_floating_window, "launch_app_small_window", isRare = true, statusCode = 7),
    CORNER(R.string.fly_corner, isRare = true, places = setOf(KeyPlace.MBACK)),
    INDEX(R.string.fly_index, isRare = true, places = setOf(KeyPlace.MBACK)),
    HOVER(R.string.fly_hover, isRare = true, places = setOf(KeyPlace.MBACK)),
    /** The command itself is not a setting: it stays in the app, out of backups and shared configurations. */
    COMMAND(R.string.key_command, isRare = true),
    NONE(R.string.no_action_disabled, whenLocked = true, statusCode = 1);

    /** Match the disable flags SystemUI receives from StatusBarManager. */
    internal fun allowed(disabled: Int, disabled2: Int): Boolean = when (this) {
        DEFAULT, NONE, SCROLL_TO_TOP -> false
        HOME, APP, CAMERA -> disabled and 0x00200000 == 0
        BACK -> disabled and 0x00400000 == 0
        RECENTS, FREEFORM, CORNER, INDEX -> disabled and 0x01000000 == 0
        ASSISTANT, XIAOAI, XIAOAI_SCREEN, XIAOAI_MEMORY -> disabled and 0x02000000 == 0
        NOTIFICATIONS -> disabled and 0x00010000 == 0 && disabled2 and 4 == 0
        CONTROL_CENTER -> disabled and 0x00010000 == 0 && disabled2 and 5 == 0
        LOCK, SCREENSHOT, HOVER, FLASHLIGHT, COMMAND -> true
    }

    companion object {
        /** SystemUI has no way of its own to do these. */
        val ONLY_SYSTEM: Set<KeyAction> = setOf(FLASHLIGHT, CAMERA, APP, XIAOAI_SCREEN, XIAOAI_MEMORY, FREEFORM, COMMAND)
    }
}

/** [app] is the package to open, for [KeyAction.APP]. */
data class KeyShortcut(val action: KeyAction = KeyAction.DEFAULT, val app: String = "") {

    /** Whether it takes the place of what the system does. An app that has not been chosen yet does not. */
    val isSet: Boolean get() = action != KeyAction.DEFAULT && (action != KeyAction.APP || app.isNotEmpty())

    fun isPossible(isLocked: Boolean): Boolean = isSet && (!isLocked || action.whenLocked)

    fun encode(): String = when (action) {
        KeyAction.DEFAULT -> ""
        KeyAction.APP -> "${action.name}:$app"
        else -> action.name
    }

    /** What the number of the status bar cannot say, see [KeyTrigger.readStatusBar]. */
    fun statusBarText(): String = if (action.statusCode == null) encode() else ""

    companion object {
        private val PACKAGE = Regex("""[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+""")

        /**
         * Up to 1.6.4 the status bar and mBack asked Taplus to look at the screen, which no version of HyperOS 4 answers.
         * XiaoAi does the same.
         */
        private const val TAPLUS = "RECOGNIZE_SCREEN"
        internal const val TAPLUS_CODE = 9

        /** Reads what [encode] wrote; anything else means the default, as settings can come from others. */
        fun decode(text: String?): KeyShortcut {
            val name = text.orEmpty().substringBefore(':')
            if (name == TAPLUS) return KeyShortcut(KeyAction.XIAOAI_SCREEN)
            val action = KeyAction.entries.firstOrNull { it.name == name } ?: return KeyShortcut()
            val app = text.orEmpty().substringAfter(':', "")
            return KeyShortcut(action, if (action == KeyAction.APP && PACKAGE.matches(app)) app else "")
        }
    }
}

internal fun HookConfigStore.shortcut(trigger: KeyTrigger): KeyShortcut = when (trigger) {
    KeyTrigger.MBACK_TAP -> system.gestureNav.mBackTap
    KeyTrigger.MBACK_HOLD -> system.gestureNav.mBackHold
    KeyTrigger.STATUS_TAP -> statusBar.gestureSingleTap
    KeyTrigger.STATUS_DOUBLE_TAP -> statusBar.gestureDoubleTap
    else -> system.gestureNav.shortcut(trigger)
}
