package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.data.collectValues
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyShortcutTest {
    private val nav = GestureNavConfig()
        .with(KeyTrigger.BAR_HOLD, KeyShortcut(KeyAction.FLASHLIGHT))
        .with(KeyTrigger.AI_DOUBLE_PRESS, KeyShortcut(KeyAction.APP, "com.tencent.mm"))
        .with(KeyTrigger.AI_PRESS, KeyShortcut(KeyAction.COMMAND))

    @Test fun whatIsStoredComesBack() {
        val stored = collectValues { nav.stored(SettingWriter(it)) }
        assertEquals(nav, GestureNavConfig().stored(SettingReader(MapPreferences(stored))))
        assertTrue(KeyTrigger.entries.filter { it.place != KeyPlace.STATUS_BAR }.all { it.key in stored })
        assertEquals(GestureNavConfig(), nav.shortcuts.keys.fold(nav) { c, t -> c.with(t, KeyShortcut()) })
    }

    @Test fun aCommandNeverTravelsWithTheSettings() {
        assertEquals("COMMAND", KeyShortcut(KeyAction.COMMAND, "rm -rf /data").encode())
        assertEquals(KeyShortcut(KeyAction.COMMAND), KeyShortcut.decode("COMMAND:rm -rf /data"))
        assertFalse(collectValues { nav.stored(SettingWriter(it)) }.values.any { it is String && "rm" in it })
    }

    @Test fun nonsenseFromOthersMeansTheDefault() {
        for (text in listOf(null, "", "SOMETHING", "app:com.a.b", ":com.a.b")) assertEquals(KeyShortcut(), KeyShortcut.decode(text))
        for (app in listOf("", "x", "com.a;reboot", "com.a.b com.c.d")) assertEquals("", KeyShortcut.decode("APP:$app").app)
        assertEquals("com.miui.home", KeyShortcut.decode("APP:com.miui.home").app)
    }

    @Test fun anAppHasToBeChosenBeforeTheSystemStepsBack() {
        assertFalse(KeyShortcut(KeyAction.APP).isSet)
        assertTrue(KeyShortcut(KeyAction.APP, "com.miui.home").isSet)
        assertTrue(KeyShortcut(KeyAction.NONE).isSet)
        assertFalse(KeyShortcut().isSet)
    }

    @Test fun aLockedPhoneOnlyDoesWhatAnybodyMay() {
        assertEquals(
            setOf(KeyAction.FLASHLIGHT, KeyAction.CAMERA, KeyAction.LOCK, KeyAction.NONE),
            KeyAction.entries.filter { it.whenLocked }.toSet()
        )
        assertEquals(
            setOf(KeyAction.FLASHLIGHT, KeyAction.CAMERA, KeyAction.LOCK, KeyAction.NONE),
            KeyAction.entries.filter { KeyShortcut(it, "com.a.b").isPossible(isLocked = true) }.toSet()
        )
        assertFalse(KeyShortcut(KeyAction.APP).isPossible(isLocked = false))
    }

    /** All that up to 1.6.4 could be stored, as it was written in each of the three places. */
    private val older: Map<KeyPlace, Map<Any, KeyAction>> = mapOf(
        KeyPlace.STATUS_BAR to mapOf(
            0 to KeyAction.DEFAULT, 1 to KeyAction.NONE, 2 to KeyAction.LOCK, 3 to KeyAction.SCREENSHOT, 4 to KeyAction.NOTIFICATIONS,
            5 to KeyAction.CONTROL_CENTER, 6 to KeyAction.RECENTS, 7 to KeyAction.FREEFORM, 8 to KeyAction.XIAOAI,
            9 to KeyAction.XIAOAI_SCREEN, 10 to KeyAction.SCROLL_TO_TOP
        ),
        KeyPlace.MBACK to mapOf(
            "BACK" to KeyAction.BACK, "HOME" to KeyAction.HOME, "RECENTS" to KeyAction.RECENTS, "NOTIFICATIONS" to KeyAction.NOTIFICATIONS,
            "CONTROL_CENTER" to KeyAction.CONTROL_CENTER, "LOCK" to KeyAction.LOCK, "SCREENSHOT" to KeyAction.SCREENSHOT,
            "ASSISTANT" to KeyAction.ASSISTANT, "CORNER" to KeyAction.CORNER, "INDEX" to KeyAction.INDEX, "HOVER" to KeyAction.HOVER,
            "RECOGNIZE_SCREEN" to KeyAction.XIAOAI_SCREEN, "FREEFORM" to KeyAction.FREEFORM, "NONE" to KeyAction.NONE
        ),
        KeyPlace.GESTURE_BAR to KEY_NAMES,
        KeyPlace.AI_KEY to KEY_NAMES
    )

    private fun read(trigger: KeyTrigger, stored: Map<String, Any>): KeyShortcut {
        val sp = MapPreferences(stored)
        return when (trigger) {
            KeyTrigger.STATUS_TAP -> StatusBarConfig.fromPreferences(sp).gestureSingleTap
            KeyTrigger.STATUS_DOUBLE_TAP -> StatusBarConfig.fromPreferences(sp).gestureDoubleTap
            KeyTrigger.MBACK_TAP -> GestureNavConfig().stored(SettingReader(sp)).mBackTap
            KeyTrigger.MBACK_HOLD -> GestureNavConfig().stored(SettingReader(sp)).mBackHold
            else -> GestureNavConfig().stored(SettingReader(sp)).shortcut(trigger)
        }
    }

    private fun stored(trigger: KeyTrigger, shortcut: KeyShortcut): Map<String, Any> {
        val nav = GestureNavConfig()
        return when (trigger) {
            KeyTrigger.STATUS_TAP -> collectValues(StatusBarConfig(gestureSingleTap = shortcut)::writeTo)
            KeyTrigger.STATUS_DOUBLE_TAP -> collectValues(StatusBarConfig(gestureDoubleTap = shortcut)::writeTo)
            KeyTrigger.MBACK_TAP -> collectValues { nav.copy(mBackTap = shortcut).stored(SettingWriter(it)) }
            KeyTrigger.MBACK_HOLD -> collectValues { nav.copy(mBackHold = shortcut).stored(SettingWriter(it)) }
            else -> collectValues { nav.with(trigger, shortcut).stored(SettingWriter(it)) }
        }
    }

    private val KeyTrigger.olderKey: String
        get() = when (this) {
            KeyTrigger.STATUS_TAP -> PrefKeys.GESTURE_SINGLE_TAP_ACTION
            KeyTrigger.STATUS_DOUBLE_TAP -> PrefKeys.GESTURE_DOUBLE_TAP_ACTION
            else -> key
        }

    @Test fun whatOlderVersionsStoredStaysTheSameAction() {
        for (trigger in KeyTrigger.entries) for ((value, action) in older.getValue(trigger.place)) {
            val shortcut = read(trigger, mapOf(trigger.olderKey to value))
            assertEquals("$trigger $value", KeyShortcut(action), shortcut)
            assertTrue("$trigger $value can still be chosen", action in trigger.actions)
            assertEquals("$trigger $value is stored again", shortcut, read(trigger, stored(trigger, shortcut)))
        }
        assertEquals(KeyShortcut(KeyAction.APP, "com.a.b"), read(KeyTrigger.BAR_TAP, mapOf(KeyTrigger.BAR_TAP.key to "APP:com.a.b")))
    }

    @Test fun everyChoiceComesBack() {
        for (trigger in KeyTrigger.entries) for (action in trigger.actions) {
            val shortcut = KeyShortcut(action, if (action == KeyAction.APP) "com.a.b" else "")
            assertEquals("$trigger", shortcut, read(trigger, stored(trigger, shortcut)))
        }
    }

    /** 1.6.4 reads the number of the status bar with `getInt().coerceIn(0, 10)`, and a name it does not know as its default. */
    @Test fun olderVersionsReadWhatTheyKnowAndTheDefaultOtherwise() {
        for (trigger in KeyTrigger.entries) for (action in trigger.actions) {
            val known = older.getValue(trigger.place)
            val value = stored(trigger, KeyShortcut(action, if (action == KeyAction.APP) "com.a.b" else "")).getValue(trigger.olderKey)
            // What replaces Taplus was not there, so it is the default as well.
            val isKnown = action in known.values && (trigger.isAiKey || trigger.place == KeyPlace.GESTURE_BAR || action != KeyAction.XIAOAI_SCREEN)
            if (trigger.place == KeyPlace.STATUS_BAR) {
                assertTrue("$trigger $action", value is Int && value in 0..10)
                assertEquals("$trigger $action", if (isKnown) action else KeyAction.DEFAULT, known[value])
            } else {
                assertEquals("$trigger $action", action.takeIf { isKnown }, known[(value as String).substringBefore(':')])
            }
        }
    }

    @Test fun anOlderVersionInBetweenHasTheLastWord() {
        val flashlight = stored(KeyTrigger.STATUS_TAP, KeyShortcut(KeyAction.FLASHLIGHT))
        assertEquals(KeyShortcut(KeyAction.LOCK), read(KeyTrigger.STATUS_TAP, flashlight + (PrefKeys.GESTURE_SINGLE_TAP_ACTION to 2)))
        val backup = mapOf<String, Any>(PrefKeys.GESTURE_SINGLE_TAP_ACTION to 0)
        assertEquals(KeyShortcut(), read(KeyTrigger.STATUS_TAP, flashlight + KeyTrigger.withStatusBarTexts(backup)))
        assertEquals("a newer one is left as it is", flashlight, KeyTrigger.withStatusBarTexts(flashlight))
    }

    @Test fun whatIsNotPossibleSomewhereMeansTheDefaultThere() {
        for (trigger in KeyTrigger.entries) for (action in KeyAction.entries - trigger.actions.toSet()) {
            assertEquals("$trigger $action", trigger.standard, trigger.read(action.name))
        }
        assertTrue(KeyTrigger.entries.all { it.standard.action in it.actions })
    }

    /** `system_server` does what the system has a function for, and these. SystemUI does the others itself. */
    @Test fun everyActionIsPossibleWhereItIsOffered() {
        val alsoInSystem = setOf(KeyAction.DEFAULT, KeyAction.NONE, KeyAction.BACK, KeyAction.APP, KeyAction.COMMAND)
        for (trigger in KeyTrigger.shortcuts) for (action in trigger.actions) {
            assertTrue("$trigger $action", action.function != null || action in alsoInSystem)
        }
    }

    @Test fun whatSystemUiDoesItselfDoesNotNeedTheSystem() {
        fun needing(trigger: KeyTrigger) = trigger.actions.filterTo(HashSet()) { trigger.needsSystem(KeyShortcut(it, if (it == KeyAction.APP) "com.a.b" else "")) }
        val onlySystem = setOf(
            KeyAction.FLASHLIGHT, KeyAction.CAMERA, KeyAction.APP, KeyAction.XIAOAI_SCREEN, KeyAction.XIAOAI_MEMORY, KeyAction.FREEFORM, KeyAction.COMMAND
        )
        for (trigger in listOf(KeyTrigger.STATUS_TAP, KeyTrigger.MBACK_HOLD)) assertEquals("$trigger", onlySystem, needing(trigger))
        // The gesture bar leaves all but the way back to the system.
        assertEquals(KeyTrigger.BAR_TAP.actions.toSet() - setOf(KeyAction.DEFAULT, KeyAction.NONE, KeyAction.BACK), needing(KeyTrigger.BAR_TAP))
        assertFalse("no app yet", KeyTrigger.STATUS_TAP.needsSystem(KeyShortcut(KeyAction.APP)))
    }

    @Test fun everyShortcutHasItsRow() {
        for (trigger in KeyTrigger.entries) {
            val page = when (trigger.place) {
                KeyPlace.GESTURE_BAR -> HyperGoSubPage.GESTURE_BAR
                KeyPlace.MBACK -> HyperGoSubPage.FLYME
                KeyPlace.AI_KEY -> HyperGoSubPage.AI_KEY
                KeyPlace.STATUS_BAR -> HyperGoSubPage.TAP_GESTURES
            }
            val group = R.string.key_section.takeIf { trigger.place == KeyPlace.GESTURE_BAR }
            assertEquals("$trigger", 1, SettingCatalog.onPage(page).count { it.titleRes == trigger.labelRes && it.groupRes == group })
        }
    }

    private companion object {
        val KEY_NAMES: Map<Any, KeyAction> = mapOf(
            "" to KeyAction.DEFAULT, "BACK" to KeyAction.BACK, "HOME" to KeyAction.HOME, "RECENTS" to KeyAction.RECENTS,
            "NOTIFICATIONS" to KeyAction.NOTIFICATIONS, "CONTROL_CENTER" to KeyAction.CONTROL_CENTER, "FLASHLIGHT" to KeyAction.FLASHLIGHT,
            "CAMERA" to KeyAction.CAMERA, "SCREENSHOT" to KeyAction.SCREENSHOT, "LOCK" to KeyAction.LOCK, "XIAOAI" to KeyAction.XIAOAI,
            "XIAOAI_SCREEN" to KeyAction.XIAOAI_SCREEN, "XIAOAI_MEMORY" to KeyAction.XIAOAI_MEMORY, "APP" to KeyAction.APP,
            "COMMAND" to KeyAction.COMMAND, "NONE" to KeyAction.NONE
        )
    }
}
