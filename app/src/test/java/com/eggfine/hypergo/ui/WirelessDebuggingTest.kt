package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.HyperGoPreferences
import com.eggfine.hypergo.hook.core.FrameworkCoreConfig
import com.eggfine.hypergo.ui.catalog.RiskySetting
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When a command for the system is started. None of them runs here. */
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
        askAboutRisk = { risk, action -> questions += risk to action }, showMessage = {}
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
    fun `a reset or an import touches the port only when another one should be open`() {
        val closed = state.value.system.framework.copy(adbFixedTcpPortEnabled = false)
        fun changes(before: FrameworkCoreConfig, after: FrameworkCoreConfig): Boolean {
            state.value = state.value.copy(system = state.value.system.copy(framework = after))
            val earlier = started
            wireless.syncFixedPort(before)
            return started > earlier
        }
        val open = closed.copy(adbFixedTcpPortEnabled = true)
        val other = open.copy(adbFixedTcpPort = open.adbFixedTcpPort + 1)
        assertFalse(changes(closed, closed.copy(adbFixedTcpPort = closed.adbFixedTcpPort + 1)))
        assertFalse(changes(open, open))
        assertTrue(changes(closed, open))
        assertTrue(changes(open, closed))
        // The switch also follows a port that a computer opened, so it may be on without a yes from the user.
        assertFalse(changes(open, other))
        prefs.acceptRisk(RiskySetting.FIXED_DEBUG_PORT.name)
        assertTrue(changes(open, other))
        assertTrue(changes(other, open))
    }
}
