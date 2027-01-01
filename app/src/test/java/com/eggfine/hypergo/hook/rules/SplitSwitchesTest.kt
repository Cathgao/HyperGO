package com.eggfine.hypergo.hook.rules

import com.eggfine.hypergo.R
import com.eggfine.hypergo.data.BackupContent
import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.HookStrategy
import com.eggfine.hypergo.hook.core.ReflectHelper
import com.eggfine.hypergo.hook.core.SPLIT_FROM
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.hook.rules.browser.BrowserHookStrategy
import com.eggfine.hypergo.hook.rules.connect.BluetoothExtensionHookStrategy
import com.eggfine.hypergo.hook.rules.security.SecurityAddToolboxStrategy
import com.eggfine.hypergo.hook.rules.security.SecurityCenterCleanAndPowerStrategy
import com.eggfine.hypergo.ui.HyperGoSubPage
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingCatalog
import com.eggfine.hypergo.ui.search.FeatureSearchIndex
import com.eggfine.hypergo.ui.share.SharedConfig
import com.eggfine.hypergo.ui.share.SharedConfigCodec.changedValues
import com.eggfine.hypergo.ui.share.Sharing
import com.eggfine.hypergo.ui.share.configOf
import com.eggfine.hypergo.ui.share.toValues
import com.eggfine.hypergo.ui.share.upgraded
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Executable
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.net.URLClassLoader
import java.nio.file.Files
import javax.tools.ToolProvider

/**
 * Four switches did something else besides what they say, and are two each now. Who had one on has to keep both, and from
 * then on one must not touch the other.
 */
class SplitSwitchesTest {
    private val part = mapOf(
        "sec_lift_video_heat_limit" to R.string.lift_video_toolbox_temperature_limit,
        "sec_keep_a11y_services" to R.string.keep_accessibility_services_on,
        "brw_fix_back_key" to R.string.fix_browser_back_button,
        "con_bt_read_all_notifs" to R.string.read_out_notifications_from_every_app
    )
    private val whole = mapOf(
        "sec_lift_video_heat_limit" to R.string.clean_up_sidebar_game_and_video,
        "sec_keep_a11y_services" to R.string.skip_usb_install_blocking_and_accessibility,
        "brw_fix_back_key" to R.string.fix_back_button_and_disable_url,
        "con_bt_read_all_notifs" to R.string.better_airpods_battery_and_announcements
    )

    private fun switchOf(title: Int) = SettingCatalog.entries.single { it.titleRes == title }.switch!!
    private fun ConfigSnapshot.has(title: Int) = switchOf(title).isOn(this)

    /** As an older version has it stored, without the keys of today. */
    private fun older(key: String, isOn: Boolean) = ConfigSnapshot().toValues() - SPLIT_FROM.keys + (SPLIT_FROM.getValue(key) to isOn)

    @Test
    fun `every part is tested`() = assertEquals(SPLIT_FROM.keys, part.keys)

    @Test
    fun `an update keeps both as they were`() {
        for (key in part.keys) for (isOn in listOf(true, false)) {
            val config = configOf(older(key, isOn))
            assertEquals(key, isOn, config.has(whole.getValue(key)))
            assertEquals(key, isOn, config.has(part.getValue(key)))
            for (other in part.keys - key) assertFalse("$key $other", config.has(part.getValue(other)))
        }
    }

    @Test
    fun `what is stored for a part counts from then on`() {
        for (key in part.keys) for (one in listOf(true, false)) for (other in listOf(true, false)) {
            val config = configOf(older(key, one) + (key to other))
            assertEquals(key, one, config.has(whole.getValue(key)))
            assertEquals(key, other, config.has(part.getValue(key)))
        }
    }

    @Test
    fun `turning one off leaves the other on`() {
        for (key in part.keys) {
            val both = configOf(older(key, isOn = true))
            for ((off, on) in listOf(part.getValue(key) to whole.getValue(key), whole.getValue(key) to part.getValue(key))) {
                val stored = configOf(switchOf(off).turn(both, false).toValues())
                assertFalse(key, stored.has(off))
                assertTrue(key, stored.has(on))
            }
        }
    }

    @Test
    fun `a backup of an older version brings back both, whatever is set now`() {
        for (key in part.keys) for (isOn in listOf(true, false)) for (now in listOf(true, false)) {
            val mine = listOf(whole, part).fold(ConfigSnapshot()) { config, titles -> switchOf(titles.getValue(key)).turn(config, now) }
            val result = Sharing.preview(BackupContent(older(key, isOn), 0L), mine).result
            assertEquals(key, isOn, result.has(whole.getValue(key)))
            assertEquals(key, isOn, result.has(part.getValue(key)))
        }
    }

    @Test
    fun `a code of an older version turns on both`() {
        for (key in part.keys) {
            val shared = SharedConfig(values = upgraded(mapOf(SPLIT_FROM.getValue(key) to true)))
            val result = Sharing.preview(shared, ConfigSnapshot()).result
            assertTrue(key, result.has(whole.getValue(key)))
            assertTrue(key, result.has(part.getValue(key)))
        }
    }

    @Test
    fun `a code of today has just the one that is shared`() {
        for (key in part.keys) for (title in listOf(whole.getValue(key), part.getValue(key))) {
            val sent = switchOf(title).turn(ConfigSnapshot(), true)
            val result = Sharing.preview(SharedConfig(values = upgraded(sent.changedValues())), ConfigSnapshot()).result
            assertEquals(key, sent, result)
        }
        assertEquals(emptyMap<String, Any>(), ConfigSnapshot().changedValues())
    }

    @Test
    fun `a whole page of an older version leaves alone what it did not have`() {
        val limit = R.string.lift_video_toolbox_temperature_limit
        val mine = listOf(limit, R.string.keep_accessibility_services_on).fold(ConfigSnapshot()) { config, title -> switchOf(title).turn(config, true) }
        fun received(version: Int) = Sharing.preview(SharedConfig(version = version, pages = setOf(HyperGoSubPage.PERMISSIONS.name)), mine).result
        assertTrue(received(version = 16).has(limit))
        // This one was there, as part of another.
        assertFalse(received(version = 16).has(R.string.keep_accessibility_services_on))
        assertFalse(received(version = 17).has(limit))
    }

    @Test
    fun `both can be found`() {
        for (title in part.values + whole.values) assertEquals(1, FeatureSearchIndex.allFeatures.count { it.titleRes == title })
    }

    private val loader get() = apps.loader
    private val hooks = LinkedHashMap<Executable, XposedInterface.Hooker>()

    @After
    fun forget() = ReflectHelper.clearCaches()

    private fun module(values: Map<String, Any>) = object : XposedModule() {}.apply {
        attachFramework(fake<XposedInterface> { name, args ->
            when (name) {
                "getRemotePreferences" -> MapPreferences(values)
                "hook" -> builder(args[0] as Executable)
                else -> null
            }
        }) { }
    }

    private fun builder(executable: Executable): XposedInterface.HookBuilder {
        lateinit var builder: XposedInterface.HookBuilder
        builder = fake { name, args ->
            if (name == "intercept") fake<XposedInterface.HookHandle> { _, _ -> null }.also { hooks[executable] = args[0] as XposedInterface.Hooker } else builder
        }
        return builder
    }

    /** Starts [strategy] as in an app with just [key] on. */
    private fun start(strategy: HookStrategy, key: String) {
        hooks.clear()
        ReflectHelper.clearCaches()
        // Everything is stored, as it is once the settings have been saved by this version.
        val module = module(ConfigSnapshot().toValues() + (key to true))
        val config = HookConfigStore(module).apply { init() }
        assertEquals(SystemModulesConfig.fromPreferences(MapPreferences(mapOf(key to true) + SPLIT_FROM.keys.filter { it != key }.associateWith { false })), config.system)
        if (strategy.isEnabled(config)) strategy.install(module, loader, config)
    }

    /** What [name] of [owner] returns to the app, and what it has done. */
    private fun call(owner: String, name: String, vararg args: Any?): Any? {
        val type = loader.loadClass(owner)
        val target = type.getDeclaredConstructor().newInstance()
        return call(target, type.declaredMethods.single { it.name == name }, args)
    }

    private fun call(target: Any, method: Method, args: Array<out Any?>): Any? {
        method.isAccessible = true
        fun original() = try { method.invoke(target, *args) } catch (e: InvocationTargetException) { throw e.targetException }
        val hooker = hooks[method] ?: return original()
        return hooker.intercept(fake<XposedInterface.Chain> { name, _ ->
            when (name) {
                "getThisObject" -> target
                "getArgs" -> args.toList()
                "getArg" -> error("not used")
                else -> original()
            }
        })
    }

    @Test
    fun `the video toolbox and the ads of the sidebar`() {
        start(SecurityCenterCleanAndPowerStrategy(), "sec_lift_video_heat_limit")
        assertEquals(25f, call("hb.m", "q"))
        assertEquals(listOf("an app"), call("f4.l0", "b"))

        start(SecurityCenterCleanAndPowerStrategy(), "sec_clean_sidebar_game_video")
        assertEquals(60f, call("hb.m", "q"))
        assertEquals(emptyList<Any>(), call("f4.l0", "b"))

        // The other app has nothing but ads.
        fun isEnabled(key: String) = SecurityAddToolboxStrategy().isEnabled(HookConfigStore(module(ConfigSnapshot().toValues() + (key to true))).apply { init() })
        assertTrue(isEnabled("sec_clean_sidebar_game_video"))
        assertFalse(isEnabled("sec_lift_video_heat_limit"))
    }

    @Test
    fun `installing over USB and the accessibility services`() {
        val verify = "com.miui.permcenter.install.AdbInstallVerifyActivity"
        start(SecurityCenterCleanAndPowerStrategy(), "sec_keep_a11y_services")
        assertEquals(emptyList<Any>(), call("v4.c", "i", listOf("a service")))
        assertEquals("asked", runCatching { call(verify, "C0") }.exceptionOrNull()?.message)

        start(SecurityCenterCleanAndPowerStrategy(), "sec_bypass_usb_install_a11y")
        assertEquals(listOf("a service"), call("v4.c", "i", listOf("a service")))
        assertEquals(null, call(verify, "C0"))
    }

    @Test
    fun `the back button and the blocked addresses`() {
        val menu = "com.android.browser.menu.PortraitMenuDialog"
        fun isToldToHide(): Any? {
            val type = loader.loadClass(menu)
            val dialog = type.getDeclaredConstructor().newInstance()
            call(dialog, type.declaredMethods.single { it.name == "onViewCreated" }, arrayOf(null, null))
            return type.getDeclaredField("told").get(dialog)
        }
        start(BrowserHookStrategy(), "brw_fix_back_key")
        assertEquals(true, isToldToHide())
        assertEquals(true, call("com.android.browser.BrowserSettings", "checkSecurityUrlEnable"))

        start(BrowserHookStrategy(), "brw_fix_back_disable_blacklist")
        assertEquals(false, isToldToHide())
        assertEquals(false, call("com.android.browser.BrowserSettings", "checkSecurityUrlEnable"))
    }

    @Test
    fun `AirPods and reading out notifications`() {
        val airPods = "com.xiaomi.bluetooth.modules.airlibrary.utils.Config"
        val talk = "com.android.bluetooth.ble.app.headset.notificationtalk.MiHeadsetNotificationListener"
        start(BluetoothExtensionHookStrategy(), "con_bt_read_all_notifs")
        assertEquals(false, call(talk, "m"))
        assertEquals(false, call(airPods, "isSupportBasicNoise", "a model"))

        start(BluetoothExtensionHookStrategy(), "con_bt_enhance_airpods_headset")
        assertEquals(true, call(talk, "m"))
        assertEquals(true, call(airPods, "isSupportBasicNoise", "a model"))
    }

    private inline fun <reified T> fake(crossinline answer: (String, Array<out Any?>) -> Any?): T =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method.name, args.orEmpty()) } as T

    /** The methods that the hooks look for, under the names they have in HyperOS 4.0.6. */
    private class Apps {
        private val folder: File = Files.createTempDirectory("apps").toFile()

        val loader: ClassLoader by lazy {
            val files = SOURCES.map { source ->
                val name = Regex("""package ([\w.]+);.*?class (\w+)""").find(source)!!.groupValues.let { "${it[1]}.${it[2]}" }
                File(folder, name.replace('.', '/') + ".java").apply { parentFile!!.mkdirs(); writeText(source) }.path
            }
            val android = File(android.view.View::class.java.protectionDomain.codeSource.location.toURI()).path
            assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-proc:none", "-cp", android, "-d", folder.path, *files.toTypedArray()))
            URLClassLoader(arrayOf(folder.toURI().toURL()), javaClass.classLoader)
        }

        fun remove() = folder.deleteRecursively()
    }

    companion object {
        private val apps = Apps()

        @AfterClass
        @JvmStatic
        fun remove() {
            apps.remove()
        }

        private val SOURCES = listOf(
            "package hb; public class m { public float q() { return 60f; } }",
            "package f4; public class l0 { public java.util.ArrayList b() { return new java.util.ArrayList(java.util.Arrays.asList(\"an app\")); } }",
            "package v4; public class c { public java.util.List i(java.util.List services) { return services; } }",
            "package com.miui.permcenter.install; public class AdbInstallVerifyActivity { void C0() { throw new IllegalStateException(\"asked\"); } }",
            "package com.android.browser; public class BrowserSettings { public boolean checkSecurityUrlEnable() { return true; } }",
            """package com.android.browser.menu; public class PortraitMenuDialog {
                public boolean told;
                public void onViewCreated(android.view.View view, android.os.Bundle state) { }
                public boolean isHidden() { return true; }
                public void onHiddenChanged(boolean hidden) { told = hidden; }
            }""",
            "package com.xiaomi.bluetooth.modules.airlibrary.utils; public class Config { public boolean isSupportBasicNoise(String model) { return false; } }",
            """package com.android.bluetooth.ble.app.headset.notificationtalk; public class MiHeadsetNotificationListener {
                public boolean m() { return true; }
            }"""
        )
    }
}
