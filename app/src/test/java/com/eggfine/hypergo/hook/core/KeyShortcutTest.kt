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
        val stored = collectValues(nav::writeTo)
        assertEquals(nav, GestureNavConfig.fromPreferences(MapPreferences(stored)))
        assertTrue(KeyTrigger.entries.all { it.key in stored })
        assertEquals(GestureNavConfig(), nav.shortcuts.keys.fold(nav) { c, t -> c.with(t, KeyShortcut()) })
    }

    @Test fun aCommandNeverTravelsWithTheSettings() {
        assertEquals("COMMAND", KeyShortcut(KeyAction.COMMAND, "rm -rf /data").encode())
        assertEquals(KeyShortcut(KeyAction.COMMAND), KeyShortcut.decode("COMMAND:rm -rf /data"))
        assertFalse(collectValues(nav::writeTo).values.any { it is String && "rm" in it })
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
    }

    @Test fun everyShortcutHasItsRow() {
        for (trigger in KeyTrigger.entries) {
            val page = if (trigger.isAiKey) HyperGoSubPage.AI_KEY else HyperGoSubPage.GESTURE_BAR
            val group = if (trigger.isAiKey) null else R.string.key_section
            assertEquals("$trigger", 1, SettingCatalog.onPage(page).count { it.titleRes == trigger.labelRes && it.groupRes == group })
        }
    }
}
