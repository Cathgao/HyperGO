package com.eggfine.hypergo.hook.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class HardwareTempReaderTest {

    private fun createTempDir(): File =
        Files.createTempDirectory("hypergo_temp_test").toFile().apply { deleteOnExit() }

    private fun writeZone(root: File, zoneName: String, type: String, tempRaw: String): File {
        val dir = File(root, zoneName).apply { mkdirs() }
        File(dir, "type").writeText("$type\n")
        return File(dir, "temp").apply { writeText("$tempRaw\n") }
    }

    @Test
    fun unitScaleLocksAcrossThreshold_deciCelsius999To1000() {
        val root = createTempDir()
        try {
            val cpuTemp = writeZone(root, "thermal_zone0", "cpu-0-0-0", "999")
            val reader = HardwareTempReader(
                keepOpen = true,
                thermalRootDir = root,
                formulaConfCandidates = emptyArray(),
                boardSensorPath = File(root, "missing_board").path,
                ioExecutor = { it.run() }
            )

            assertEquals(99.9f, reader.readTempC(BatteryTempSource.CPU_MAX.code)!!, 0.01f)
            cpuTemp.writeText("1000\n")
            assertEquals(100.0f, reader.readTempC(BatteryTempSource.CPU_MAX.code)!!, 0.01f)
            reader.release()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun formulaUsesLockedSensorUnitScale_crossingThreshold() {
        val root = createTempDir()
        try {
            val s1 = writeZone(root, "thermal_zone0", "quiet_therm", "999")
            val s2 = writeZone(root, "thermal_zone1", "battery", "30000")
            val conf = File(root, "thermal-chg-only.conf").apply {
                writeText(
                    """
                    [VIRTUAL-SENSOR-FORMULA-A]
                    algo_type	Virtual
                    sensors	quiet_therm	battery
                    weight	1000	0
                    weight_sum	1000
                    compensation	0

                    [VIRTUAL-SENSOR-FORMULA]
                    algo_type	formula
                    sensors	VIRTUAL-SENSOR-FORMULA-A
                    math	0
                    """.trimIndent()
                )
            }
            val reader = HardwareTempReader(
                keepOpen = true,
                thermalRootDir = root,
                formulaConfCandidates = arrayOf(conf.path),
                boardSensorPath = File(root, "missing_board").path,
                ioExecutor = { it.run() }
            )

            assertEquals(99.9f, reader.readTempC(BatteryTempSource.VIRTUAL_SKIN.code)!!, 0.01f)
            s1.writeText("1000\n")
            s2.writeText("31000\n")
            assertEquals(100.0f, reader.readTempC(BatteryTempSource.VIRTUAL_SKIN.code)!!, 0.01f)
            reader.release()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun failedProbeRetriesAfterCooldownAndRecovers() {
        val root = createTempDir()
        val nowMs = AtomicLong(1_000L)
        try {
            val cpuTemp = writeZone(root, "thermal_zone0", "cpu-0-0-0", "")
            val reader = HardwareTempReader(
                keepOpen = true,
                thermalRootDir = root,
                formulaConfCandidates = emptyArray(),
                boardSensorPath = File(root, "missing_board").path,
                clockMs = nowMs::get,
                retryCooldownMs = 10_000L,
                ioExecutor = { it.run() }
            )

            // Initial empty probe fails and enters cooldown
            assertNull(reader.readTempC(BatteryTempSource.CPU_MAX.code))
            val cpuBit = 1 shl BatteryTempSource.CPU_MAX.code
            assertEquals(0, reader.probeAvailableMask() and cpuBit)

            // Node starts reporting valid millidegrees; still cached as None until cooldown passes
            cpuTemp.writeText("42300\n")
            nowMs.addAndGet(5_000L)
            assertNull(reader.readTempC(BatteryTempSource.CPU_MAX.code))

            // After cooldown, probe & read recover cleanly
            nowMs.addAndGet(5_001L)
            assertEquals(42.3f, reader.readTempC(BatteryTempSource.CPU_MAX.code)!!, 0.01f)
            assertTrue((reader.probeAvailableMask() and cpuBit) != 0)
            reader.release()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun probeDetectsDisappearedSensorAndConsecutiveFailuresInvalidatePlan() {
        val root = createTempDir()
        val nowMs = AtomicLong(1_000L)
        try {
            val cpuTemp = writeZone(root, "thermal_zone0", "cpu-0-0-0", "45000")
            val reader = HardwareTempReader(
                keepOpen = true,
                thermalRootDir = root,
                formulaConfCandidates = emptyArray(),
                boardSensorPath = File(root, "missing_board").path,
                clockMs = nowMs::get,
                retryCooldownMs = 10_000L,
                maxConsecutiveFailures = 2,
                ioExecutor = { it.run() }
            )
            val cpuBit = 1 shl BatteryTempSource.CPU_MAX.code
            assertTrue((reader.probeAvailableMask() and cpuBit) != 0)
            assertEquals(45.0f, reader.readTempC(BatteryTempSource.CPU_MAX.code)!!, 0.01f)

            // Sensor becomes empty: live probe immediately stops advertising it
            cpuTemp.writeText("")
            assertEquals(0, reader.probeAvailableMask() and cpuBit)

            // Recover after cooldown, then verify consecutive read failures invalidate the plan
            nowMs.addAndGet(11_000L)
            cpuTemp.writeText("46000\n")
            assertEquals(46.0f, reader.readTempC(BatteryTempSource.CPU_MAX.code)!!, 0.01f)

            cpuTemp.writeText("")
            assertNull(reader.readTempC(BatteryTempSource.CPU_MAX.code))
            assertNull(reader.readTempC(BatteryTempSource.CPU_MAX.code))
            // Now in cooldown even if value returns immediately
            cpuTemp.writeText("47000\n")
            assertNull(reader.readTempC(BatteryTempSource.CPU_MAX.code))
            // Recovers again after cooldown
            nowMs.addAndGet(11_000L)
            assertEquals(47.0f, reader.readTempC(BatteryTempSource.CPU_MAX.code)!!, 0.01f)
            reader.release()
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun releaseDoesNotBlockOnSlowRead() {
        val root = createTempDir()
        val executor = Executors.newSingleThreadExecutor()
        val readStarted = CountDownLatch(1)
        val releaseCalled = CountDownLatch(1)
        val readFinished = CountDownLatch(1)
        try {
            val reader = HardwareTempReader(
                keepOpen = true,
                thermalRootDir = root,
                formulaConfCandidates = emptyArray(),
                boardSensorPath = File(root, "missing_board").path,
                ioExecutor = executor,
                thermalServiceReader = { type ->
                    if (type == HardwareTempReader.TEMP_TYPE_CPU) {
                        readStarted.countDown()
                        Thread.sleep(300L)
                        48.5f
                    } else {
                        null
                    }
                }
            )

            executor.execute {
                assertNotNull(reader.readTempC(BatteryTempSource.CPU_MAX.code))
                readFinished.countDown()
            }
            assertTrue(readStarted.await(2, TimeUnit.SECONDS))

            val startNs = System.nanoTime()
            reader.release()
            val elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNs)
            releaseCalled.countDown()

            assertTrue("release() blocked for ${elapsedMs}ms", elapsedMs < 100L)
            assertTrue(readFinished.await(2, TimeUnit.SECONDS))
        } finally {
            executor.shutdown()
            executor.awaitTermination(2, TimeUnit.SECONDS)
            root.deleteRecursively()
        }
    }

    @Test
    fun coordinatorCoalescesSlowReadAndFansOutToMultipleSubscribers() {
        val executor = Executors.newSingleThreadExecutor()
        val readCount = AtomicInteger(0)
        val firstReadStarted = CountDownLatch(1)
        val allowFinish = CountDownLatch(1)
        val noSubsCount = AtomicInteger(0)
        val view1Results = CopyOnWriteArrayList<Float?>()
        val view2Results = CopyOnWriteArrayList<Float?>()
        val delivered = CountDownLatch(2)

        try {
            val coordinator = TempSourceCoordinator(
                ioExecutor = executor,
                readTemp = {
                    readCount.incrementAndGet()
                    firstReadStarted.countDown()
                    allowFinish.await(2, TimeUnit.SECONDS)
                    51.2f
                },
                onNoSubscribers = { noSubsCount.incrementAndGet() },
                deliver = { it.run() }
            )

            val sub1 = coordinator.subscribe(BatteryTempSource.CPU_MAX.code) {
                view1Results.add(it)
                delivered.countDown()
            }
            val sub2 = coordinator.subscribe(BatteryTempSource.CPU_MAX.code) {
                view2Results.add(it)
                delivered.countDown()
            }

            // Simulate slow sampling (1.2s read vs 1s ticks) across two concurrent views
            assertTrue(coordinator.requestRead(BatteryTempSource.CPU_MAX.code))
            assertTrue(firstReadStarted.await(2, TimeUnit.SECONDS))
            assertFalse(coordinator.requestRead(BatteryTempSource.CPU_MAX.code))
            assertFalse(coordinator.requestRead(BatteryTempSource.CPU_MAX.code))

            allowFinish.countDown()
            assertTrue(delivered.await(2, TimeUnit.SECONDS))
            assertEquals(1, readCount.get())
            assertEquals(listOf(51.2f), view1Results)
            assertEquals(listOf(51.2f), view2Results)

            // Unsubscribing one view does not trigger cleanup while another remains
            coordinator.unsubscribe(sub1)
            assertEquals(0, noSubsCount.get())
            coordinator.unsubscribe(sub2)
            assertEquals(1, noSubsCount.get())
        } finally {
            executor.shutdown()
            executor.awaitTermination(2, TimeUnit.SECONDS)
        }
    }

    @Test
    fun coordinatorUnsubscribeInvalidatesOnlyRemovedSubscriber() {
        val executor = Executors.newSingleThreadExecutor()
        val readStarted = CountDownLatch(1)
        val allowFinish = CountDownLatch(1)
        val view1Results = CopyOnWriteArrayList<Float?>()
        val view2Results = CopyOnWriteArrayList<Float?>()
        val view2Delivered = CountDownLatch(1)

        try {
            val coordinator = TempSourceCoordinator(
                ioExecutor = executor,
                readTemp = {
                    readStarted.countDown()
                    allowFinish.await(2, TimeUnit.SECONDS)
                    44.4f
                },
                onNoSubscribers = {},
                deliver = { it.run() }
            )

            val sub1 = coordinator.subscribe(BatteryTempSource.GPU.code) { view1Results.add(it) }
            val sub2 = coordinator.subscribe(BatteryTempSource.GPU.code) {
                view2Results.add(it)
                view2Delivered.countDown()
            }

            assertTrue(coordinator.requestRead(BatteryTempSource.GPU.code))
            assertTrue(readStarted.await(2, TimeUnit.SECONDS))
            // sub1 detaches mid-flight; sub2 stays active and still gets the reading
            coordinator.unsubscribe(sub1)
            allowFinish.countDown()

            assertTrue(view2Delivered.await(2, TimeUnit.SECONDS))
            assertTrue(view1Results.isEmpty())
            assertEquals(listOf(44.4f), view2Results)
            coordinator.unsubscribe(sub2)
        } finally {
            executor.shutdown()
            executor.awaitTermination(2, TimeUnit.SECONDS)
        }
    }
}
