package com.eggfine.hypergo.hook.rules.framework

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeInstallerTest {
    private val android = "com.android.packageinstaller"
    private val xiaomi = "com.miui.packageinstaller"

    @Test
    fun `the installer of Android opens when only the two of the system are there`() {
        assertEquals(1, chooseInstaller(listOf(xiaomi, android), isOn = true))
        assertEquals(0, chooseInstaller(listOf(android, xiaomi), isOn = true))
    }

    @Test
    fun `the user is asked once another app can do it, and no longer when it is gone`() {
        assertEquals(ASK, chooseInstaller(listOf(xiaomi, android, "another.installer"), isOn = true))
        assertEquals(1, chooseInstaller(listOf(xiaomi, android), isOn = true))
    }

    @Test
    fun `the one of HyperOS is back at once while HyperGO is paused`() {
        assertEquals(0, chooseInstaller(listOf(xiaomi, android), isOn = false))
        assertEquals(1, chooseInstaller(listOf("another.installer", xiaomi, android), isOn = false))
    }

    @Test
    fun `everything else is left to HyperOS`() {
        for (packages in listOf(
            emptyList(), listOf(null, null), listOf("one.browser", "another.browser"),
            listOf(xiaomi, "another.installer"), listOf(android, "another.installer")
        )) {
            assertNull("$packages", chooseInstaller(packages, isOn = true))
            assertNull("$packages", chooseInstaller(packages, isOn = false))
        }
    }

    @Test
    fun `only the main user has Android's own one confirm an install`() {
        assertEquals(android, confirmingInstaller(xiaomi, user = 0, isOn = true))
        for (user in listOf(10, 999, null)) assertNull("$user", confirmingInstaller(xiaomi, user, isOn = true))
        assertNull(confirmingInstaller(xiaomi, user = 0, isOn = false))
        assertNull(confirmingInstaller("another.installer", user = 0, isOn = true))
        assertNull(confirmingInstaller(null, user = 0, isOn = true))
    }

    @Test
    fun `both installers of the system may remove apps, each for its own user, and nobody else`() {
        val main = mapOf(android to 10_050, xiaomi to 10_049)
        val second = mapOf(android to -1, xiaomi to 1_010_049)
        assertTrue(isSystemInstaller(10_050, main::get))
        assertTrue(isSystemInstaller(10_049, main::get))
        assertTrue(isSystemInstaller(1_010_049, second::get))
        assertFalse(isSystemInstaller(1_010_050, second::get))
        assertFalse(isSystemInstaller(10_200, main::get))
        assertFalse(isSystemInstaller(-1, second::get))
        assertFalse(isSystemInstaller(10_050) { null })
    }

    @Suppress("unused")
    private class Setting {
        private val installed = mutableSetOf<Int>()
        fun setInstalled(isInstalled: Boolean, user: Int) { if (isInstalled) installed += user else installed -= user }
        fun getInstalled(user: Int) = user in installed
    }

    @Suppress("unused")
    private class Packages(private val all: Map<String, Any>) {
        fun get(key: Any?): Any? = all[key]
    }

    private class Settings(@Suppress("unused") private val mPackages: Packages)

    private class Service(@Suppress("unused") private val mPkgSettings: Settings)

    @Test
    fun `it is installed again for the main user only`() {
        val installers = mapOf(android to Setting(), xiaomi to Setting())
        assertTrue(bringBackNativeInstaller(Service(Settings(Packages(installers)))))
        assertTrue(installers.getValue(android).getInstalled(0))
        assertFalse(installers.getValue(android).getInstalled(999))
        assertFalse(installers.getValue(xiaomi).getInstalled(0))
    }

    /** As a later version of the system could have it: the state can be set, but not be read under this name. */
    @Suppress("unused")
    private class SilentSetting {
        val users = mutableSetOf<Int>()
        fun setInstalled(isInstalled: Boolean, user: Int) { if (isInstalled) users += user else users -= user }
    }

    @Test
    fun `it is left alone when the system does not tell whether it is there`() {
        val android = SilentSetting()
        assertFalse(bringBackNativeInstaller(Service(Settings(Packages(mapOf(this.android to android))))))
        assertTrue("${android.users}", android.users.isEmpty())
    }

    @Test
    fun `a system without it, or with other names, is left as it is`() {
        assertFalse(bringBackNativeInstaller(Service(Settings(Packages(emptyMap())))))
        assertFalse(bringBackNativeInstaller(Any()))
        assertFalse(bringBackNativeInstaller(null))
    }
}
