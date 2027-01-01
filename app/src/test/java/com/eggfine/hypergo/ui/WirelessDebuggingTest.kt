package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.hook.core.FrameworkCoreConfig
import com.eggfine.hypergo.ui.catalog.RiskySetting
import com.eggfine.hypergo.utils.WifiStaticIpState
import com.eggfine.hypergo.utils.WirelessAdbActionResult
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a command for the system is started, and what its end does to the settings. None of them runs here. */
class WirelessDebuggingTest {
    private var started = 0
    private val counting = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            started++
        }
    }
    private val app = FakeApp()
    private val prefs = HyperGoPreferences(app)
    private val state = MutableStateFlow(HyperGoUiState())
    private val questions = ArrayList<Pair<RiskySetting, () -> Unit>>()
    private val wireless = WirelessDebugging(
        app, CoroutineScope(counting), state, prefs,
        askAboutRisk = { risk, action -> questions += risk to action }, showMessage = {}, showPortFailure = {}
    )

    @Test
    fun `the port opens only after the risk was accepted`() {
        wireless.setFixedTcpPortEnabled(enabled = true, port = 5555)
        val (risk, action) = questions.single()
        assertEquals(RiskySetting.FIXED_DEBUG_PORT, risk)
        assertEquals(0, started)
        assertFalse(wireless.wirelessAdbBusy.value)
        prefs.acceptRisk(risk.name)
        action()
        assertEquals(1, questions.size)
        assertEquals(1, started)
        assertTrue(wireless.wirelessAdbBusy.value)
    }

    @Test
    fun `nothing else starts while one change is under way`() {
        wireless.setFixedTcpPortEnabled(enabled = false, port = 5555)
        wireless.setFixedTcpPortEnabled(enabled = true, port = 5555)
        wireless.applyCurrentWifiStaticIp("192.168.1.200", disableRandomMac = true)
        wireless.restoreCurrentWifiDhcp()
        assertEquals(1, started)
        assertEquals(0, questions.size)
    }

    @Test
    fun `how a change of the address ended stays until the next one`() {
        val gate = CompletableDeferred<WirelessAdbActionResult>()
        val answers = ArrayDeque(listOf(gate, CompletableDeferred(WirelessAdbActionResult(success = true, message = "done"))))
        val asked = ArrayList<String?>()
        val messages = ArrayList<String>()
        val job = Job()
        val wireless = WirelessDebugging(
            app, CoroutineScope(Dispatchers.Unconfined + job), state, prefs,
            askAboutRisk = { _, _ -> }, showMessage = { messages += it }, showPortFailure = {},
            readSystem = { WifiStaticIpState() },
            changeStaticIp = { ip, _ ->
                asked += ip
                answers.removeFirst().await()
            }
        )
        fun finish() = runBlocking { job.children.toList().forEach { it.join() } }
        wireless.applyCurrentWifiStaticIp("10.0.0.250", disableRandomMac = true)
        assertNull(wireless.staticIpResult.value)
        gate.complete(WirelessAdbActionResult(success = false, message = "no Wi-Fi"))
        finish()
        assertEquals(ActionResult("no Wi-Fi", isSuccess = false), wireless.staticIpResult.value)
        wireless.restoreCurrentWifiDhcp()
        finish()
        assertEquals(ActionResult("done", isSuccess = true), wireless.staticIpResult.value)
        assertEquals(listOf("10.0.0.250", null), asked)
        assertEquals(listOf("no Wi-Fi", "done"), messages)
        wireless.forgetStaticIpResult()
        assertNull(wireless.staticIpResult.value)
    }

    private val closed = state.value.system.framework.copy(adbFixedTcpPortEnabled = false, adbFixedTcpPort = 5555)
    private val open = closed.copy(adbFixedTcpPortEnabled = true)
    private val other = open.copy(adbFixedTcpPort = 6666)

    private val framework get() = state.value.system.framework

    private fun set(framework: FrameworkCoreConfig) {
        state.value = state.value.copy(system = state.value.system.copy(framework = framework))
    }

    /** A phone that gives root access or not. [readable] says whether the app can see the port that is open. */
    private inner class Phone(var port: Int?, val hasRoot: Boolean, val readable: Boolean = true) {
        val asked = ArrayList<Int?>()
        val failures = ArrayList<WirelessAdbActionResult>()

        /** Happens while the root manager asks. */
        var meanwhile: () -> Unit = {}

        /** The command does its work and still ends with an error. */
        var endsWithError = false

        @Volatile
        var reads = 0
        private val job = Job()
        val wireless = WirelessDebugging(
            app, CoroutineScope(Dispatchers.Unconfined + job), state, prefs,
            askAboutRisk = { risk, action -> questions += risk to action }, showMessage = {}, showPortFailure = { failures += it },
            switchPort = { wanted ->
                asked += wanted
                meanwhile.also { meanwhile = {} }()
                if (hasRoot) port = wanted
                WirelessAdbActionResult(success = hasRoot && !endsWithError, message = "", isRootDenied = !hasRoot)
            },
            readSystem = {
                WifiStaticIpState(bridgeReady = readable, persistTcpPort = port?.takeIf { readable } ?: 0).also { reads++ }
            }
        )

        fun changes(before: FrameworkCoreConfig, after: FrameworkCoreConfig) {
            set(after)
            wireless.syncFixedPort(before)
            finish()
        }

        fun finish() = runBlocking {
            // One may start another.
            while (true) (job.children.firstOrNull() ?: break).join()
            assertFalse(wireless.wirelessAdbBusy.value)
        }
    }

    @Test
    fun `a reset or an import touches the port only when another one should be open`() {
        fun asked(before: FrameworkCoreConfig, after: FrameworkCoreConfig): List<Int?> {
            val phone = Phone(before.adbFixedTcpPort.takeIf { before.adbFixedTcpPortEnabled }, hasRoot = true)
            phone.changes(before, after)
            assertEquals(after, framework)
            assertEquals(0, phone.failures.size)
            return phone.asked
        }
        assertEquals(emptyList<Int?>(), asked(closed, closed.copy(adbFixedTcpPort = 6666)))
        assertEquals(emptyList<Int?>(), asked(open, open))
        assertEquals(listOf<Int?>(null), asked(open, closed))
        // The switch also follows a port that a computer opened, so it may be on without a yes from the user.
        assertEquals(emptyList<Int?>(), asked(open, other))
        prefs.acceptRisk(RiskySetting.FIXED_DEBUG_PORT.name)
        assertEquals(listOf<Int?>(5555), asked(closed, open))
        assertEquals(listOf<Int?>(6666), asked(open, other))
        assertEquals(listOf<Int?>(5555), asked(other, open))
    }

    @Test
    fun `undoing a reset asks before it opens a port that only a computer had opened`() {
        val phone = Phone(5555, hasRoot = true)
        phone.wireless.refreshWirelessAdbState()
        phone.finish()
        assertEquals(open, framework)
        phone.changes(open, closed)
        phone.changes(closed, open)
        assertEquals(listOf<Int?>(null), phone.asked)
        assertNull(phone.port)
        assertEquals("the switch says what is true", closed, framework)
        assertEquals("also after a restart of the app", closed, prefs.readSystemConfig().framework)
        val (risk, yes) = questions.single()
        prefs.acceptRisk(risk.name)
        yes()
        phone.finish()
        assertEquals(5555, phone.port)
        assertEquals(open, framework)
    }

    @Test
    fun `a port counts as changed by the user only when they changed it`() {
        val phone = Phone(5555, hasRoot = true)
        phone.wireless.refreshWirelessAdbState()
        phone.finish()
        assertEquals(open, framework)
        assertFalse(state.value.hasChangedSettings)
        phone.wireless.setFixedTcpPortEnabled(enabled = false, port = 5555)
        phone.finish()
        assertEquals(closed, framework)
        assertTrue(state.value.hasChangedSettings)
        assertTrue(prefs.hasChangedSettings)
    }

    @Test
    fun `it also asks while the port is still being closed`() {
        val phone = Phone(5555, hasRoot = true)
        phone.meanwhile = {
            set(open)
            phone.wireless.syncFixedPort(closed)
            val (risk, yes) = questions.single()
            prefs.acceptRisk(risk.name)
            yes()
        }
        phone.changes(open, closed)
        assertEquals(listOf<Int?>(null, 5555), phone.asked)
        assertEquals(5555, phone.port)
        assertEquals(open, framework)
    }

    @Test
    fun `without root access the settings keep the port that is open`() {
        prefs.acceptRisk(RiskySetting.FIXED_DEBUG_PORT.name)
        for (readable in listOf(true, false)) {
            fun after(port: Int?, before: FrameworkCoreConfig, after: FrameworkCoreConfig): FrameworkCoreConfig {
                val phone = Phone(port, hasRoot = false, readable)
                phone.changes(before, after)
                assertTrue(phone.failures.single().isRootDenied)
                assertEquals("also after a restart of the app", framework, prefs.readSystemConfig().framework)
                return framework
            }
            assertEquals("the number is there for the next try", closed.copy(adbFixedTcpPort = 6666), after(null, closed, other))
            assertEquals(open, after(5555, open, other))
            assertEquals(open, after(5555, open, closed))
        }
        val phone = Phone(7777, hasRoot = false)
        phone.changes(closed, other)
        assertEquals("a computer opened one", open.copy(adbFixedTcpPort = 7777), framework)
    }

    @Test
    fun `a switch that is on without an open port can be reset without root access`() {
        val phone = Phone(null, hasRoot = false)
        phone.changes(open, closed)
        assertEquals(closed, framework)
        assertEquals("nothing is left to report", 0, phone.failures.size)
    }

    @Test
    fun `a command that ends with an error is reported even if the port looks right`() {
        val phone = Phone(5555, hasRoot = true)
        phone.endsWithError = true
        phone.changes(open, closed)
        assertEquals(closed, framework)
        assertFalse(phone.failures.single().isRootDenied)
    }

    @Test
    fun `an undo while the root manager asks leaves the port as it was`() {
        prefs.acceptRisk(RiskySetting.FIXED_DEBUG_PORT.name)
        for (hasRoot in listOf(true, false)) {
            val phone = Phone(null, hasRoot, readable = false)
            phone.meanwhile = {
                set(closed)
                phone.wireless.syncFixedPort(open)
            }
            phone.changes(closed, open)
            assertEquals(closed, framework)
            assertNull(phone.port)
            assertEquals(if (hasRoot) listOf(5555, null) else listOf<Int?>(5555), phone.asked)
            assertEquals("nothing is left to report", 0, phone.failures.size)
        }
    }

    @Test
    fun `a page opened while the port closes does not turn the switch on again`() {
        val phone = Phone(5555, hasRoot = true)
        phone.meanwhile = {
            phone.wireless.refreshWirelessAdbState()
            while (phone.reads == 0) Thread.sleep(1)
        }
        phone.changes(open, closed)
        assertEquals(closed, framework)
        phone.port = 5555
        phone.wireless.refreshWirelessAdbState()
        phone.finish()
        assertEquals("a computer opened it", open, framework)
    }

    @Test
    fun `a new number is saved only once the system listens on it`() {
        prefs.acceptRisk(RiskySetting.FIXED_DEBUG_PORT.name)
        for (hasRoot in listOf(true, false)) {
            set(open)
            val phone = Phone(5555, hasRoot)
            phone.wireless.updateFixedTcpPortNumber(6666)
            phone.finish()
            assertEquals(listOf<Int?>(6666), phone.asked)
            assertEquals(if (hasRoot) other else open, framework)
        }
    }
}
