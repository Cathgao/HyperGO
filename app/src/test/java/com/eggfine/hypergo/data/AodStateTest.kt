package com.eggfine.hypergo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AodStateTest {
    private val keys = listOf("doze_always_on", "full_screen_aod_on", "full_screen_aod_support", "full_screen_aod_disable_reason")

    private fun lines(vararg values: String?, version: String = "OS4.0.10.0.XBLCNXM"): List<String> =
        AodState.describe(version) { values[keys.indexOf(it)] }.lines()

    private fun reason(code: String, version: String = "OS4.0.10.0.XBLCNXM") = lines("1", "0", "0", code, version = version)[3]

    @Test
    fun `everything is on`() {
        assertEquals(
            listOf(
                "- doze_always_on = 1：息屏显示已开",
                "- full_screen_aod_on = 1：全屏息屏已开",
                "- full_screen_aod_support = 1：系统判断现在能用全屏息屏",
                "- full_screen_aod_disable_reason = 0：系统没有记录原因"
            ),
            lines("1", "1", "1", "0")
        )
    }

    @Test
    fun `either switch is off`() {
        val display = lines("0", "1", "1", "0")
        assertEquals("- doze_always_on = 0：息屏显示已关", display[0])
        assertEquals("- full_screen_aod_on = 1：全屏息屏已开", display[1])
        val fullScreen = lines("1", "0", "1", "0")
        assertEquals("- doze_always_on = 1：息屏显示已开", fullScreen[0])
        assertEquals("- full_screen_aod_on = 0：全屏息屏已关，可能是用户关的，也可能是系统判断不能用时关的", fullScreen[1])
    }

    @Test
    fun `each reason is named, and the code stays`() {
        assertEquals("- full_screen_aod_disable_reason = 16：设备限制（16）", reason("16"))
        assertEquals("- full_screen_aod_disable_reason = 8：第三方主题（8）", reason("8"))
        assertEquals("- full_screen_aod_disable_reason = 28：第三方壁纸（4）、第三方主题（8）、设备限制（16）", reason("28"))
        assertEquals(
            "- full_screen_aod_disable_reason = 63：涂鸦锁屏样式（1）、超级壁纸（2）、第三方壁纸（4）、第三方主题（8）、设备限制（16）、视频景深壁纸（32）",
            reason("63")
        )
        assertEquals("- full_screen_aod_disable_reason = 80：设备限制（16）、没见过的原因（64）", reason("80"))
    }

    /** What the number means was only looked up in some versions. */
    @Test
    fun `a version that was not looked at is not explained as if it was`() {
        assertEquals("- full_screen_aod_disable_reason = 16：设备限制（16）", reason("16", "OS4.0.6.0.XBLCNXM"))
        for (version in listOf("OS4.0.2.0.XNKCNXM", "OS4.0.60.0.XBLCNXM", "OS4.0.100.0.XBLCNXM", "OS14.0.6.0", "AP3A.1", "")) {
            assertEquals(
                "- full_screen_aod_disable_reason = 20：这个系统版本没有核对过含义，在 4.0.6 和 4.0.10 上是第三方壁纸（4）、设备限制（16）",
                reason("20", version)
            )
        }
        assertEquals("- full_screen_aod_disable_reason = 0：系统没有记录原因", reason("0", "OS4.0.2.0.XNKCNXM"))
    }

    @Test
    fun `no support does not mean that the phone cannot do it`() {
        val expected = "- full_screen_aod_support = 0：系统判断现在不能用全屏息屏，不一定是机型不支持，原因看下一行"
        assertEquals(expected, lines("1", "0", "0", "8")[2])
        // System UI can store this as well, when it has not noticed a change of the wallpaper yet.
        assertEquals(listOf(expected, "- full_screen_aod_disable_reason = 0：系统没有记录原因"), lines("1", "0", "0", "0").drop(2))
    }

    @Test
    fun `a missing value is unknown, not off`() {
        assertEquals(keys.map { "- $it：未知，系统里没有这一项" }, lines(null, null, null, null))
        val some = lines("1", null, null, "16")
        assertEquals("- doze_always_on = 1：息屏显示已开", some[0])
        assertEquals("- full_screen_aod_on：未知，系统里没有这一项", some[1])
        assertEquals("- full_screen_aod_disable_reason = 16：设备限制（16）", some[3])
    }

    @Test
    fun `a value that cannot be read does not take the others with it`() {
        val all = AodState.describe("OS4.0.10.0.XBLCNXM") { throw SecurityException("not readable") }.lines()
        assertEquals(keys.map { "- $it：未知，读取失败（SecurityException）" }, all)
        val one = AodState.describe("OS4.0.10.0.XBLCNXM") { if (it == keys[1]) throw IllegalStateException() else "1" }.lines()
        assertEquals("- doze_always_on = 1：息屏显示已开", one[0])
        assertEquals("- full_screen_aod_on：未知，读取失败（IllegalStateException）", one[1])
        assertEquals("- full_screen_aod_support = 1：系统判断现在能用全屏息屏", one[2])
    }

    @Test
    fun `anything else is written down as it is, on one line`() {
        val odd = lines("yes", "", "2", "1\n2" + "3".repeat(100))
        assertEquals("- doze_always_on = yes：未知，不是数字", odd[0])
        assertEquals("- full_screen_aod_on = ：未知，不是数字", odd[1])
        assertTrue(odd[2], odd[2].startsWith("- full_screen_aod_support = 2："))
        assertEquals(4, odd.size)
        assertFalse(odd[3].length > 120)
    }
}
