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

    @Test
    fun `a system without it, or with other names, is left as it is`() {
        assertFalse(bringBackNativeInstaller(Service(Settings(Packages(emptyMap())))))
        assertFalse(bringBackNativeInstaller(Any()))
        assertFalse(bringBackNativeInstaller(null))
    }
}
