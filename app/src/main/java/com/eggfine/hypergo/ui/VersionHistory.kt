package com.eggfine.hypergo.ui

import androidx.annotation.StringRes
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.R
import com.eggfine.hypergo.ui.light.color
import java.time.LocalDate

/** A published version, as the version menu shows it. */
class Release(
    /** Three numbers from 0 to 9: the light draws one digit for each. */
    val version: String,
    @StringRes val notesRes: Int?,
    val date: LocalDate?
) {
    /** As the phone shows it, with the channel in front. */
    val name: String = if (version == VersionHistory.currentVersion) BuildConfig.VERSION_NAME else "Canary $version"

    internal val digits: FloatArray = version.split('.').take(3)
        .map { (it.toIntOrNull() ?: 0).coerceIn(0, 9).toFloat() }
        .let { numbers -> FloatArray(3) { numbers.getOrElse(it) { 0f } } }
}

/** Every version so far, the oldest first. Add an entry with each release. */
object VersionHistory {
    /** "Canary 1.3.0" without the channel. */
    val currentVersion: String = BuildConfig.VERSION_NAME.substringAfterLast(' ')

    private val known = listOf(
        Release("1.0.0", R.string.release_1_0_0, LocalDate.of(2026, 12, 19)),
        Release("1.1.0", R.string.release_1_1_0, LocalDate.of(2026, 12, 21)),
        Release("1.2.0", R.string.release_1_2_0, LocalDate.of(2026, 12, 22)),
        Release("1.3.0", R.string.release_1_3_0, LocalDate.of(2026, 12, 23)),
        Release("1.4.0", R.string.release_1_4_0, LocalDate.of(2026, 12, 24)),
        Release("1.5.0", R.string.release_1_5_0, LocalDate.of(2026, 12, 24)),
        Release("1.5.1", R.string.release_1_5_1, LocalDate.of(2026, 12, 24)),
        Release("1.5.2", R.string.release_1_5_2, LocalDate.of(2026, 12, 25)),
        Release("1.5.3", R.string.release_1_5_3, LocalDate.of(2026, 12, 25)),
        Release("1.5.4", R.string.release_1_5_4, LocalDate.of(2026, 12, 26)),
        Release("1.6.0", R.string.release_1_6_0, LocalDate.of(2026, 12, 26)),
        Release("1.6.1", R.string.release_1_6_1, LocalDate.of(2026, 12, 29)),
        Release("1.6.2", R.string.release_1_6_2, LocalDate.of(2026, 12, 29)),
        Release("1.6.3", R.string.release_1_6_3, LocalDate.of(2026, 12, 30)),
        Release("1.6.4", R.string.release_1_6_4, LocalDate.of(2026, 12, 31))
    )

    /** Ends with the version that is installed, even when it has no entry yet. */
    val releases: List<Release> = known.takeWhile { it.version != currentVersion } +
        (known.firstOrNull { it.version == currentVersion } ?: Release(currentVersion, null, null))

    // The newest version has the colours of the module status, the older ones take turns.
    private val dayColors = listOf(
        0x5A7088 to 0x94AABA,
        0x24917F to 0x79B54E,
        0x2A6CBD to 0x3FA8CC
    )
    private val nightColors = listOf(
        0x5C7088 to 0x8AA0B4,
        0x129078 to 0x7CBE3E,
        0x1F66CC to 0x2CA6D6
    )

    internal fun palette(index: Int, isDark: Boolean): Pair<FloatArray, FloatArray> {
        val (near, far) = when {
            index == releases.lastIndex -> if (isDark) 0x0F86BA to 0x1FAE8C else 0x1F86AE to 0x3DB39C
            else -> (if (isDark) nightColors else dayColors).let { it[index % it.size] }
        }
        return color(near) to color(far)
    }
}
