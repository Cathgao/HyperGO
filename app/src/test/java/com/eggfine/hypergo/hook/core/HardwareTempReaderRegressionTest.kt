package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.atomic.AtomicLong

class HardwareTempReaderRegressionTest {
    @get:Rule val files = TemporaryFolder()
    private val now = AtomicLong(1_000L)
    private val cpu = BatteryTempSource.CPU_MAX.code
    private val bit = 1 shl cpu

    private fun createZone(id: Int, value: String): File {
        val zone = files.newFolder("thermal_zone$id")
        File(zone, "type").writeText("cpu$id\n")
        return File(zone, "temp").apply { writeText(value) }
    }

    private fun reader(keepOpen: Boolean = false) = HardwareTempReader(
        keepOpen = keepOpen,
        thermalRootDir = files.root,
        boardSensorPath = File(files.root, "no_board").path,
        formulaConfCandidates = emptyArray(),
        clockMs = now::get,
        retryCooldownMs = 30_000,
        maxConsecutiveFailures = 2,
        thermalServiceReader = { null },
        ioExecutor = { it.run() }
    )

    @Test fun probeAloneFindsANodeCreatedAfterStartup() {
        val r = reader()
        assertEquals(0, r.probeAvailableMask() and bit)
        createZone(0, "42300\n")
        now.addAndGet(31_000)
        assertTrue("New reader can see the CPU", reader().probeAvailableMask() and bit != 0)
        assertTrue("The dropdown must recover without an intervening read", r.probeAvailableMask() and bit != 0)
    }

    @Test fun cpuMaxIncludesCoreThatRecoveredAfterDiscovery() {
        createZone(0, "42700\n")
        val hotter = createZone(1, "")
        val r = reader()
        assertEquals(42.7f, r.readTempC(cpu)!!, 0.01f)
        hotter.writeText("83900\n")
        now.addAndGet(62_000)
        r.probeAvailableMask()
        assertEquals(83.9f, reader().readTempC(cpu)!!, 0.01f)
        assertEquals(83.9f, r.readTempC(cpu)!!, 0.01f)
    }

    @Test fun establishedDeciCelsiusUnitSurvivesTransientFailure() {
        val temp = createZone(0, "999\n")
        val r = reader()
        assertEquals(99.9f, r.readTempC(cpu)!!, 0.01f)
        temp.writeText("1000\n")
        assertEquals(100f, r.readTempC(cpu)!!, 0.01f)
        temp.writeText("")
        repeat(2) { r.readTempC(cpu) }
        now.addAndGet(31_000)
        temp.writeText("1000\n")
        assertEquals(100f, r.readTempC(cpu)!!, 0.01f)
    }

    @Test fun pollingAlsoFindsNewCoresAndReopensReassignedPaths() {
        val first = createZone(0, "42700")
        val r = reader(keepOpen = true)
        try {
            assertEquals(42.7f, r.readTempC(cpu)!!, 0.01f)
            createZone(1, "83900")
            now.addAndGet(31_000)
            assertEquals(83.9f, r.readTempC(cpu)!!, 0.01f)

            // The same zone number now belongs to a different sensor with a different unit.
            File(first.parentFile, "type").writeText("gpu0")
            first.writeText("435")
            now.addAndGet(31_000)
            assertEquals(43.5f, r.readTempC(BatteryTempSource.GPU.code)!!, 0.01f)
        } finally {
            r.release()
        }
    }

    @Test fun ambiguousInitialValueDoesNotGetPresentedAsOneDegree() {
        val temp = createZone(0, "1000")
        val r = reader()
        assertNull(r.readTempC(cpu))
        temp.writeText("999")
        now.addAndGet(31_000)
        assertEquals(99.9f, r.readTempC(cpu)!!, 0.01f)
    }

    @Test fun switchingOffAndBackOnDuringAReadRequiresAFreshSample() {
        val work = ArrayDeque<Runnable>()
        val results = mutableListOf<Float?>()
        lateinit var coordinator: TempSourceCoordinator
        lateinit var original: TempSourceCoordinator.Subscription
        var samples = 0
        coordinator = TempSourceCoordinator(
            ioExecutor = { work.addLast(it) },
            readTemp = {
                if (++samples == 1) {
                    coordinator.unsubscribe(original)
                    coordinator.subscribe(cpu) { results.add(it) }
                    coordinator.requestRead(cpu)
                    42f
                } else {
                    53f
                }
            },
            onNoSubscribers = {},
            deliver = { it.run() }
        )
        original = coordinator.subscribe(cpu) { results.add(it) }
        assertTrue(coordinator.requestRead(cpu))
        while (work.isNotEmpty()) work.removeFirst().run()
        assertEquals(listOf(53f), results)
        assertEquals(2, samples)
    }

    @Test fun disablingBeforeQueuedDeliveryInvalidatesIt() {
        val deliveries = ArrayDeque<Runnable>()
        val results = mutableListOf<Float?>()
        val coordinator = TempSourceCoordinator(
            ioExecutor = { it.run() },
            readTemp = { 42f },
            onNoSubscribers = {},
            deliver = { deliveries.addLast(it) }
        )
        val sub = coordinator.subscribe(cpu) { results.add(it) }
        coordinator.requestRead(cpu)
        coordinator.unsubscribe(sub)
        deliveries.removeFirst().run()
        assertTrue(results.isEmpty())
    }

    @Test fun diagnosticsFailureCannotPermanentlyBlockTheNextRead() {
        var calls = 0
        val delivered = mutableListOf<Float?>()
        val c = TempSourceCoordinator(
            ioExecutor = { it.run() },
            readTemp = { calls++; 42f },
            onNoSubscribers = {},
            deliver = { it.run() },
            onBackendSample = { _, _ -> if (calls == 1) error("test diagnostic failure") }
        )
        c.subscribe(cpu) { delivered.add(it) }
        runCatching { c.requestRead(cpu) }
        assertTrue("The second read should be accepted", c.requestRead(cpu))
        assertEquals(2, calls)
        assertEquals(listOf(42f, 42f), delivered)
    }
}
