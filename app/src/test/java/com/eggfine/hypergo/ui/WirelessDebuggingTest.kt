package com.eggfine.hypergo.ui

import com.eggfine.hypergo.data.HyperGoPreferences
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
    fun `a reset touches the port only when its switch changed`() {
        val before = state.value.system.framework
        wireless.syncFixedPort(before.copy(adbFixedTcpPort = before.adbFixedTcpPort + 1))
        assertEquals(0, started)
        wireless.syncFixedPort(before.copy(adbFixedTcpPortEnabled = !before.adbFixedTcpPortEnabled))
        assertEquals(1, started)
    }
}
