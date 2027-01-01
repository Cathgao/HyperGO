package com.eggfine.hypergo.hook.core

import com.eggfine.hypergo.data.HookReports
import com.eggfine.hypergo.data.missedIn
import com.eggfine.hypergo.hook.core.HookReport.State
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy

/** What a feature looks for while it runs and does not find, which used to leave no trace. */
class MissedMembersTest {
    @Suppress("unused")
    private class Host {
        val there = 1
        fun getEntry(): Any? = null
        fun run() = Unit
    }

    private class Other

    private class Wallpaper

    @Before
    fun begin() {
        forget()
        HookReport.begin("com.example", "com.example")
    }

    @After
    fun forget() {
        ReflectHelper.clearCaches()
        HookReport.clear()
    }

    private fun report() = HookReports.parseProcess(JSONObject(HookReport.toJson()))
    private fun missedBy(id: String) = report().features.firstOrNull { it.id == id }?.missed.orEmpty()

    /** Runs [body] the way the system calls a hook that [id] has placed. */
    private fun hooked(id: String, original: () -> Any? = { null }, body: (XposedInterface.Chain) -> Any?): Any? {
        val framework = Framework()
        HookReport.record(id) { ReflectHelper.hookSafe(framework.module, "${id}_hook", Host::class.java.getDeclaredMethod("run"), onIntercept = body) }
        return framework.call(original)
    }

    @Test
    fun `a field and a method that a hook does not find belong to its feature`() {
        hooked("clock") {
            ReflectHelper.getFieldValue<Any>(Host(), "gone")
            ReflectHelper.setFieldValue(Host(), "goneToo", 1)
            ReflectHelper.invokeMethod(Host(), "goneCall", 1)
            ReflectHelper.getFieldValue<Any>(Host(), "there")
        }
        val host = Host::class.java.name
        assertEquals(listOf("field $host.gone", "field $host.goneToo", "method $host.goneCall with 1 parameters"), missedBy("clock"))
        assertTrue(report().missed.isEmpty())
    }

    @Test
    fun `it is noted once and then comes from the cache`() {
        hooked("clock") { repeat(3) { ReflectHelper.getFieldValue<Any>(Host(), "gone") } }
        assertEquals(1, missedBy("clock").size)
        HookReport.clear()
        hooked("clock") {
            ReflectHelper.getFieldValue<Any>(Host(), "gone")
            ReflectHelper.findAllMethodsByNameOrR8(Host::class.java, "allGone")
            ReflectHelper.loadClassOrNull(javaClass.classLoader!!, "com.example.Gone")
        }
        assertEquals(listOf("method ${Host::class.java.name}.allGone", "class com.example.Gone"), missedBy("clock"))
        HookReport.clear()
        hooked("clock") {
            ReflectHelper.findAllMethodsByNameOrR8(Host::class.java, "allGone")
            ReflectHelper.loadClassOrNull(javaClass.classLoader!!, "com.example.Gone")
        }
        assertEquals(emptyList<String>(), missedBy("clock"))
    }

    @Test
    fun `it changes neither the state nor what was missing at the start`() {
        hooked("clock") { ReflectHelper.getFieldValue<Any>(Host(), "gone") }
        HookReport.setState("clock", State.WORKING, 1)
        val feature = report().features.single()
        assertEquals(State.WORKING, feature.state)
        assertEquals(emptyList<String>(), feature.missing)

        // With nothing in `missing`, one that placed no hooks counts as off. A field must not change that.
        HookReport.record("battery") { ReflectHelper.getFieldValue<Any>(Other(), "gone") }
        HookReport.record("battery") { ReflectHelper.findMethodByNameOrR8(Other::class.java, "gone") }
        val battery = report().features.first { it.id == "battery" }
        assertEquals(listOf("field ${Other::class.java.name}.gone"), battery.missed)
        assertEquals(listOf("method ${Other::class.java.name}.gone"), battery.missing)
    }

    @Test
    fun `what the system does in between does not belong to the feature`() {
        hooked("clock", original = { ReflectHelper.getFieldValue<Any>(Other(), "within") }) { chain ->
            chain.proceed()
            ReflectHelper.getFieldValue<Any>(Other(), "after")
        }
        assertEquals(listOf("field ${Other::class.java.name}.after"), missedBy("clock"))
        // Listed on its own, with who asked.
        val other = report().missed.single()
        assertTrue(other, other.startsWith("field ${Other::class.java.name}.within @ ${javaClass.name}"))
    }

    @Test
    fun `hooks that are placed by another hook belong to the same feature`() {
        val inner = Framework()
        hooked("plugin") {
            ReflectHelper.hookSafe(inner.module, "inner", Host::class.java.getDeclaredMethod("run")) {
                ReflectHelper.getFieldValue<Any>(Host(), "gone")
            }
        }
        inner.call { null }
        assertEquals(1, missedBy("plugin").size)
    }

    @Test
    fun `a task is told by the class of the feature`() {
        val strategy = TaskStrategy()
        HookReport.know(listOf(strategy))
        HookReport.record(strategy.id) { }
        strategy.later()
        assertEquals(1, missedBy(strategy.id).size)
    }

    @Test
    fun `a member with another way is not missed until that is gone as well`() {
        hooked("clock") {
            ReflectHelper.invokeMethod(Host(), "getEntry") ?: ReflectHelper.getFieldValue<Any>(Host(), "mEntry")
            ReflectHelper.getFieldValue<Any>(Host(), "mInstance")
        }
        assertEquals(emptyList<String>(), missedBy("clock"))
        hooked("clock") { ReflectHelper.invokeMethod(Wallpaper(), "getComponent") ?: ReflectHelper.getFieldValue<Any>(Wallpaper(), "wallpaperComponent") }
        assertEquals(2, missedBy("clock").size)
    }

    @Test
    fun `the list has an end`() {
        for (id in 0 until 6) hooked("feature_$id") { for (name in 0 until 20) ReflectHelper.getFieldValue<Any>(Host(), "gone_${id}_$name") }
        val report = report()
        assertEquals(16, report.features.first().missed.size)
        assertEquals(64, report.features.sumOf { it.missed.size })
        assertEquals(120, report.missedCount)
        assertTrue(missedIn(listOf(report)).endsWith("and 56 more"))
    }

    @Test
    fun `what belongs to no feature leaves room for the others`() {
        for (name in 0 until 70) ReflectHelper.getFieldValue<Any>(Other(), "gone_$name")
        hooked("clock") { ReflectHelper.getFieldValue<Any>(Host(), "gone") }
        assertEquals(16, report().missed.size)
        assertEquals(54, report().missedMore)
        assertEquals(1, missedBy("clock").size)
    }

    @Test
    fun `a report that is too long only says how much it leaves out`() {
        hooked("clock") { for (name in 0 until 20) ReflectHelper.getFieldValue<Any>(Host(), "gone_$name") }
        ReflectHelper.getFieldValue<Any>(Other(), "gone")
        assertTrue("gone" in HookReport.toSend())

        val long = "x".repeat(290)
        for (id in 0 until 7) HookReport.record("feature_$id") { for (name in 0 until 24) HookReport.missing(long + name) }
        val sent = HookReport.toSend()
        assertFalse("gone" in sent)
        val process = HookReports.parseProcess(JSONObject(sent))
        assertEquals(21, process.missedMore)
        assertEquals(21, process.missedCount)
        assertEquals("and 21 more", missedIn(listOf(process)))
    }

    @Test
    fun `a thread keeps nothing of HyperGO once the hook has ended`() {
        var during: Any? = null
        hooked("clock") { during = HookReport.onThread[0] }
        assertTrue(during is HookReport.Feature)
        assertEquals(null, HookReport.onThread[0])
        assertEquals(null, HookReport.onThread.javaClass.classLoader)
    }

    @Test
    fun `the original that stands in for a failed hook does not belong to the feature`() {
        var calls = 0
        val result = hooked("failing", original = { calls++; ReflectHelper.getFieldValue<Any>(Other(), "within"); "original" }) { error("no") }
        assertEquals("original", result)
        assertEquals(1, calls)
        assertEquals(emptyList<String>(), missedBy("failing"))
        assertEquals(1, report().missed.size)
        assertEquals(null, HookReport.onThread[0])

        val thrown = runCatching { hooked("failing_too", original = { calls++; throw java.io.IOException("own") }) { error("no") } }.exceptionOrNull()
        assertTrue("$thrown", thrown is java.io.IOException)
        assertEquals(2, calls)
    }

    @Test
    fun `the time of a search is only there when there was one`() {
        assertEquals(0, report().scanMs)
        HookReport.scanned(700)
        assertEquals(700, report().scanMs)
    }

    @Test
    fun `substitutes are names that the hooks still use`() {
        val sources = File("src/main/java/com/eggfine/hypergo/hook/rules").walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() }
        val names = Regex("\"([^\"]+)\"").findAll(File("src/main/java/com/eggfine/hypergo/hook/core/Substitutes.kt").readText().substringBefore("fun cover("))
            .flatMap { it.groupValues[1].split(' ') }.toSet()
        assertTrue(names.size > 30)
        assertEquals(emptyList<String>(), names.filter { "\"$it\"" !in sources })
    }

    /** Keeps the hook that is placed with it, to call it as the real one would. */
    private class Framework {
        private var hooker: XposedInterface.Hooker? = null

        private val builder: XposedInterface.HookBuilder = fake { name, args ->
            if (name == "intercept") fake<XposedInterface.HookHandle> { _, _ -> null }.also { hooker = args[0] as XposedInterface.Hooker } else builder()
        }

        private fun builder(): XposedInterface.HookBuilder = builder

        val module = object : XposedModule() {}.apply {
            attachFramework(fake<XposedInterface> { name, _ -> if (name == "hook") builder else null }) { }
        }

        fun call(original: () -> Any?): Any? = hooker!!.intercept(fake<XposedInterface.Chain> { _, _ -> original() })

        private inline fun <reified T> fake(crossinline answer: (String, Array<out Any?>) -> Any?): T =
            Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { _, method, args -> answer(method.name, args.orEmpty()) } as T
    }
}

private class TaskStrategy : HookStrategy {
    override val id = "with_tasks"
    override val targetPackage = "com.example"
    override fun install(module: XposedModule, classLoader: ClassLoader, config: HookConfigStore) = emptyList<XposedInterface.HookHandle>()

    /** As a `Handler` would call it, with no hook around it. */
    fun later() = ReflectHelper.getFieldValue<Any>(this, "goneLater")
}
