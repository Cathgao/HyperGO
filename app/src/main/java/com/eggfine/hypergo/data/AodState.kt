package com.eggfine.hypergo.data

import android.content.Context
import android.provider.Settings

/**
 * What HyperOS has stored about its always-on display, for [ReportExporter]. The Alive wallpapers bring a scene for the
 * full-screen one, which is not shown unless HyperOS allows it. Only reads, and written for the developer like the rest.
 */
internal object AodState {
    private const val ALWAYS_ON = "doze_always_on"
    private const val FULL_SCREEN = "full_screen_aod_on"
    private const val SUPPORT = "full_screen_aod_support"
    private const val REASON = "full_screen_aod_disable_reason"

    /** What `MiuiFullAodManager.updateSettings` of System UI adds up, the same in all of [CHECKED]. */
    private val REASONS = mapOf(
        1 to "涂鸦锁屏样式",
        2 to "超级壁纸",
        4 to "第三方壁纸",
        8 to "第三方主题",
        16 to "设备限制",
        32 to "视频景深壁纸"
    )

    /** The versions of HyperOS whose System UI was looked at. Another one may mean something else by the same number. */
    private val CHECKED = listOf("4.0.6", "4.0.10")
    private val VERSION = Regex("""^(?:OS)?(\d+\.\d+\.\d+)(?:\.|$)""")

    fun read(context: Context): String =
        describe(DeviceInfo.osVersion) { Settings.Secure.getString(context.contentResolver, it) }

    /** One line for each setting, also when [get] fails. System UI stores some of them only once they change, so a missing one is not "off". */
    fun describe(osVersion: String, get: (String) -> String?): String {
        fun line(key: String, meaning: (Int) -> String): String {
            val value = runCatching { get(key) }.getOrElse { return "- $key：未知，读取失败（${it.javaClass.simpleName}）" }
                ?: return "- $key：未知，系统里没有这一项"
            return "- $key = ${value.take(40).replace('\n', ' ')}：${value.toIntOrNull()?.let(meaning) ?: "未知，不是数字"}"
        }
        return listOf(
            line(ALWAYS_ON) { if (it != 0) "息屏显示已开" else "息屏显示已关" },
            line(FULL_SCREEN) { if (it != 0) "全屏息屏已开" else "全屏息屏已关，可能是用户关的，也可能是系统判断不能用时关的" },
            line(SUPPORT) { if (it == 1) "系统判断现在能用全屏息屏" else "系统判断现在不能用全屏息屏，不一定是机型不支持，原因看下一行" },
            line(REASON) { reasons(it, isChecked = VERSION.find(osVersion)?.groupValues?.get(1) in CHECKED) }
        ).joinToString("\n")
    }

    private fun reasons(code: Int, isChecked: Boolean): String {
        if (code == 0) return "系统没有记录原因"
        val bits = (0 until Int.SIZE_BITS).map { 1 shl it }.filter { code and it != 0 }
        val names = bits.joinToString("、") { "${REASONS[it] ?: "没见过的原因"}（$it）" }
        return if (isChecked) names else "这个系统版本没有核对过含义，在 ${CHECKED.joinToString(" 和 ")} 上是$names"
    }
}
