package com.eggfine.hypergo.ui.light

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.Festival
import com.eggfine.hypergo.ui.festive.Festivity
import com.eggfine.hypergo.data.LightEffect
import com.eggfine.hypergo.data.LightShape
import com.eggfine.hypergo.ui.ModuleStatus

/** What the light is behind: a whole page, or only the card at its top. */
internal enum class LightPlace { PAGE, CARD }

/** What the light shows. */
internal enum class LightScene {
    /** The mark of the module status: `>>`, `!`, `||` or `×`. */
    STATUS,

    /** The HyperGO logo in the middle. */
    LOGO,

    /** Only colour, for pages whose content starts at the top. */
    PLAIN
}

/**
 * Everything an effect needs to draw one picture, by the names of the uniforms in [LightShaders].
 * Pictures of the same effect have the same names in the same order, so any two can be blended.
 */
@Immutable
internal class LightLook private constructor(
    val effect: LightEffect,
    val isDark: Boolean,
    /** Whether the graphic stays in the middle of a wide screen, instead of at the end of the line. */
    val isCentered: Boolean,
    /** Which mark [LightShaders] draws. */
    val form: Float,
    /** How fast the light moves; 0 for a state in which nothing runs. */
    val speed: Float,
    val startTime: Float,
    /** The colour in which the edges of the logo light up, or `null` for the usual one. */
    val edge: FloatArray?,
    /** Drawn by the shaders for a [Festival], which know other values. */
    val isFestive: Boolean,
    val holiday: Festival?,
    val customInk: Int?,
    val names: List<String>,
    val values: List<FloatArray>
) {
    /** What the shader gets under this name. */
    internal fun value(name: String): FloatArray? = names.indexOf(name).takeIf { it >= 0 }?.let(values::get)

    /** The tree in its final place, once it stands. */
    fun tree(): TreeShape? {
        val spin = value("uSpin")?.get(0) ?: return null
        if (spin == 0f) return null
        return TreeShape(value("uAt")!!, spin, List(3) { value("uT$it")!! }, value("uHex")?.get(0) ?: 1f, value("uShow")!![0])
    }

    companion object {
        private const val LOGO_FORM = 4f
        private const val BLACK = 0x000000
        private const val WHITE = 0xFFFFFF
        private val SILK_COLORS = listOf("uA", "uB", "uC", "uD")
        private val USUAL = LightShape()

        fun of(
            effect: LightEffect,
            place: LightPlace,
            scene: LightScene,
            status: ModuleStatus,
            isDark: Boolean,
            /** A light of the user that is based on [effect]. The other states keep their own colours, which mean something. */
            custom: CustomLight? = null,
            festivity: Festivity? = null,
            /** Whether the arrows have turned into a tree yet. */
            isRaised: Boolean = true
        ): LightLook {
            val isPage = place == LightPlace.PAGE
            val own = custom?.takeIf { status == ModuleStatus.ACTIVE || status == ModuleStatus.CONNECTING }
            val values = linkedMapOf(
                "uSurface" to when {
                    isPage -> if (isDark) color(0x000000) else color(0xF7F7F7)
                    else -> if (isDark) color(0x242424) else color(0xFFFFFF)
                },
                "uDark" to floatArrayOf(if (isDark) 1f else 0f),
                "uShow" to floatArrayOf(if (scene == LightScene.PLAIN) 0f else 1f)
            )
            when (effect) {
                LightEffect.REFRACTION -> values.putRefraction(isPage, scene, status, isDark, own)
                LightEffect.FLOW -> values.putFlow(isPage, scene, status, isDark, own)
            }
            val isStatus = scene == LightScene.STATUS
            val festival = festivity?.festival?.takeIf {
                status == ModuleStatus.ACTIVE && (isStatus || it.hasCapy)
            }
            val hasMark = festival?.changesMark == true
            if (festival != null && hasMark) {
                values.dressUp(festival, effect, isPage, scene, status, isDark, isRaised, own, festivity.art?.sky)
            }
            return LightLook(
                effect = effect,
                isDark = isDark,
                isCentered = scene == LightScene.LOGO,
                form = if (isStatus) status.form else LOGO_FORM,
                speed = (if (isStatus) status.speed else 1f) * (own?.shape?.speed ?: 1f),
                startTime = when {
                    effect == LightEffect.FLOW -> if (scene == LightScene.LOGO) 11f else 7f
                    scene == LightScene.LOGO -> 14f
                    isStatus && status == ModuleStatus.PAUSED -> 13f
                    else -> 6f
                },
                edge = own?.let { mix(it.colorsFor(isDark)[0], WHITE, if (isDark) 0.25f else 0.1f) },
                isFestive = hasMark,
                holiday = festival,
                customInk = own?.colorsFor(isDark)?.first()?.or(0xFF000000.toInt()),
                names = values.keys.toList(),
                values = values.values.toList()
            )
        }

        /** Adds what only the festive shaders know, and the colours of the day. */
        private fun MutableMap<String, FloatArray>.dressUp(
            festival: Festival,
            effect: LightEffect,
            isPage: Boolean,
            scene: LightScene,
            status: ModuleStatus,
            isDark: Boolean,
            isRaised: Boolean,
            own: CustomLight?,
            sky: Pair<Int, Int>?
        ) {
            val isLogo = effect == LightEffect.FLOW || scene == LightScene.LOGO || status == ModuleStatus.CONNECTING
            put("uArt", floatArrayOf(if (isRaised && !festival.isTree) 1f else 0f))
            put("uSpin", floatArrayOf(if (isRaised) QUARTER_TURN else 0f))
            TreeShape.tiers(isLogo, isRaised).forEachIndexed { i, tier -> put("uT$i", tier) }
            if (effect == LightEffect.REFRACTION) put("uHex", floatArrayOf(if (isLogo) 1f else 0f))
            if (!isRaised) return

            // A tree stands higher than the arrows are wide.
            if (scene == LightScene.STATUS) {
                put(
                    "uAt",
                    when {
                        !festival.isTree && effect == LightEffect.FLOW ->
                            if (isPage) floatArrayOf(.765f, .49f, .585f) else floatArrayOf(.78f, .255f, .49f)
                        !festival.isTree ->
                            if (isPage) floatArrayOf(.766f, .49f, .59f) else floatArrayOf(.773f, .26f, .505f)
                        effect == LightEffect.FLOW -> if (isPage) floatArrayOf(0.745f, 0.470f, 0.62f) else floatArrayOf(0.79f, 0.255f, 0.46f)
                        isPage -> floatArrayOf(0.762f, 0.462f, 0.68f)
                        else -> floatArrayOf(0.80f, 0.262f, 0.50f)
                    }
                )
            }
            if (own != null) return
            when (effect) {
                LightEffect.REFRACTION -> {
                    val (skyNear, skyFar) = sky ?: if (festival == Festival.CHRISTMAS_EVE) 0x2B5FB4 to 0x4AA3C4 else 0x2C9470 to 0xD9AE58
                    val (near, far) = sky ?: if (festival == Festival.CHRISTMAS_EVE) 0x0F6B52 to 0x3BB489 else 0x0D6B45 to 0x4BB77D
                    put("uBase", if (isDark) mix(BLACK, skyNear, if (isPage) 0.06f else 0.12f) else mix(skyNear, WHITE, 0.94f))
                    put("uSkyNear", color(skyNear))
                    put("uSkyFar", color(skyFar))
                    put("uNear", color(near))
                    put("uFar", color(far))
                    put("uInk", if (isDark) mix(near, WHITE, 0.8f) else color(WHITE))
                }

                LightEffect.FLOW -> {
                    val colors = if (sky != null) listOf(sky.first, sky.second, sky.second, sky.first) else when (festival) {
                        Festival.CHRISTMAS_EVE -> listOf(0x2B5FB4, 0x3FB0C8, 0x1F4F9E, 0x4FC39E)
                        else -> listOf(0x2C9470, 0xE0B65C, 0x1F7F62, 0x9CC46A)
                    }
                    colors.zip(SILK_COLORS).forEach { (rgb, name) ->
                        put(name, if (isDark) mix(BLACK, rgb, 0.46f) else mix(rgb, WHITE, 0.52f))
                    }
                }
            }
        }

        private const val QUARTER_TURN = (Math.PI / 2).toFloat()

        private val ModuleStatus.form: Float
            get() = when (this) {
                ModuleStatus.CONNECTING -> LOGO_FORM
                ModuleStatus.ACTIVE -> 0f
                ModuleStatus.TRIPPED, ModuleStatus.WAITING, ModuleStatus.OUTDATED, ModuleStatus.SILENT, ModuleStatus.STOPPED -> 1f
                ModuleStatus.PAUSED -> 2f
                ModuleStatus.INACTIVE -> 3f
            }

        private val ModuleStatus.speed: Float
            get() = when (this) {
                ModuleStatus.CONNECTING, ModuleStatus.ACTIVE -> 1f
                ModuleStatus.TRIPPED, ModuleStatus.WAITING, ModuleStatus.OUTDATED, ModuleStatus.SILENT, ModuleStatus.STOPPED -> 0.6f
                ModuleStatus.PAUSED, ModuleStatus.INACTIVE -> 0f
            }

        private fun MutableMap<String, FloatArray>.putRefraction(
            isPage: Boolean,
            scene: LightScene,
            status: ModuleStatus,
            isDark: Boolean,
            own: CustomLight?
        ) {
            val tipX: Float
            val bend: Float
            val slope: Float
            when (status.takeIf { scene == LightScene.STATUS }) {
                ModuleStatus.TRIPPED, ModuleStatus.WAITING, ModuleStatus.OUTDATED, ModuleStatus.SILENT, ModuleStatus.STOPPED -> { tipX = 0.90f; bend = 0.45f; slope = 0f }
                ModuleStatus.PAUSED -> { tipX = 1.10f; bend = 0.12f; slope = 0.18f }
                ModuleStatus.INACTIVE -> { tipX = 0.90f; bend = 0f; slope = 0.75f }
                else -> { tipX = 0.86f; bend = own?.shape?.bend ?: USUAL.bend; slope = own?.shape?.slope ?: USUAL.slope }
            }
            when {
                isPage && scene == LightScene.STATUS -> {
                    put("uAt", floatArrayOf(0.770f, 0.450f, 0.93f))
                    put("uFade", floatArrayOf(1.05f, 1.85f))
                    put("uTip", floatArrayOf(tipX, 0.46f, bend, slope))
                    put("uQuiet", quiet(isDark, 0.58f, 0.90f, 0.72f, 1.10f))
                }

                isPage && scene == LightScene.LOGO -> {
                    put("uAt", floatArrayOf(0.5f, 0.455f, 0.44f))
                    put("uFade", floatArrayOf(1.15f, 1.95f))
                    put("uTip", floatArrayOf(0.93f, 0.50f, bend, slope))
                    put("uQuiet", quiet(isDark, -2f, -1f, 0.50f, 0.78f))
                }

                isPage -> {
                    put("uAt", floatArrayOf(4f, 4f, 0.9f))
                    put("uFade", floatArrayOf(0.55f, 1.25f))
                    put("uTip", floatArrayOf(0.98f, 0.20f, bend, slope))
                    put("uQuiet", quiet(isDark, 0.58f, 0.90f, 0.72f, 1.10f))
                }

                scene == LightScene.STATUS -> {
                    put("uAt", floatArrayOf(0.800f, 0.236f, 0.78f))
                    put("uFade", floatArrayOf(8f, 9f))
                    put("uTip", floatArrayOf(tipX, 0.25f, bend, slope))
                    put("uQuiet", quiet(isDark, 0.55f, 0.85f, 8f, 9f))
                }

                else -> {
                    put("uAt", floatArrayOf(0.5f, 0.205f, 0.36f))
                    put("uFade", floatArrayOf(8f, 9f))
                    put("uTip", floatArrayOf(0.95f, 0.24f, bend, slope))
                    put("uQuiet", quiet(isDark, -2f, -1f, 0.30f, 0.52f))
                }
            }
            if (own != null) getValue("uTip")[1] *= own.shape.height / USUAL.height
            put("uGap", floatArrayOf(own?.shape?.gap ?: USUAL.gap))
            if (own != null) {
                val (near, far) = own.colorsFor(isDark)
                put("uBase", if (isDark) mix(BLACK, near, if (isPage) 0.06f else 0.12f) else mix(near, WHITE, 0.94f))
                putColors(near, far)
                put("uInk", if (isDark) mix(near, WHITE, 0.8f) else color(WHITE))
                return
            }
            val colors = when (status) {
                ModuleStatus.CONNECTING, ModuleStatus.ACTIVE ->
                    if (isDark) listOf(if (isPage) 0x03090C else 0x0A1518, 0x0F86BA, 0x1FAE8C, 0xBFF6FF)
                    else listOf(0xF0F4F7, 0x1F86AE, 0x3DB39C, 0xFFFFFF)

                ModuleStatus.TRIPPED, ModuleStatus.WAITING, ModuleStatus.OUTDATED, ModuleStatus.SILENT, ModuleStatus.STOPPED ->
                    if (isDark) listOf(if (isPage) 0x0B0702 else 0x17100A, 0xC46A0C, 0xE39A2E, 0xFFE9C2)
                    else listOf(0xF9F5EF, 0xDF7A12, 0xF0A43C, 0xFFFFFF)

                ModuleStatus.PAUSED ->
                    if (isDark) listOf(if (isPage) 0x07080A else 0x15171A, 0x5C6678, 0x7F8AA0, 0xE6ECF8)
                    else listOf(0xF3F4F6, 0x717C8F, 0x98A2B3, 0xFFFFFF)

                ModuleStatus.INACTIVE ->
                    if (isDark) listOf(if (isPage) 0x0C0405 else 0x180C0E, 0xC22B33, 0xD9525F, 0xFFD3D3)
                    else listOf(0xFAF3F3, 0xD0393F, 0xE8737A, 0xFFFFFF)
            }
            put("uBase", color(colors[0]))
            putColors(colors[1], colors[2])
            put("uInk", color(colors[3]))
        }

        /** The same for the graphic and for the light behind it. */
        private fun MutableMap<String, FloatArray>.putColors(near: Int, far: Int) {
            put("uNear", color(near))
            put("uFar", color(far))
            put("uSkyNear", color(near))
            put("uSkyFar", color(far))
        }

        private fun MutableMap<String, FloatArray>.putFlow(
            isPage: Boolean,
            scene: LightScene,
            status: ModuleStatus,
            isDark: Boolean,
            own: CustomLight?
        ) {
            when {
                isPage && scene == LightScene.STATUS -> {
                    put("uAt", floatArrayOf(0.735f, 0.455f, 0.78f))
                    put("uFade", floatArrayOf(0.75f, 1.95f))
                    put("uQuiet", quiet(isDark, 0.50f, 0.85f, 0.72f, 1.20f))
                }

                isPage && scene == LightScene.LOGO -> {
                    put("uAt", floatArrayOf(0.5f, 0.455f, 0.44f))
                    put("uFade", floatArrayOf(0.75f, 1.95f))
                    put("uQuiet", quiet(isDark, -2f, -1f, 0.50f, 0.78f))
                }

                isPage -> {
                    put("uAt", floatArrayOf(4f, 4f, 0.9f))
                    put("uFade", floatArrayOf(0.35f, 1.15f))
                    put("uQuiet", quiet(isDark, 0.50f, 0.85f, 0.72f, 1.20f))
                }

                scene == LightScene.STATUS -> {
                    put("uAt", floatArrayOf(0.772f, 0.236f, 0.60f))
                    put("uFade", floatArrayOf(8f, 9f))
                    put("uQuiet", quiet(isDark, 0.45f, 0.80f, 8f, 9f))
                }

                else -> {
                    put("uAt", floatArrayOf(0.5f, 0.205f, 0.34f))
                    put("uFade", floatArrayOf(8f, 9f))
                    put("uQuiet", quiet(isDark, -2f, -1f, 0.24f, 0.40f))
                }
            }
            put(
                "uTall",
                floatArrayOf(
                    when {
                        isPage -> 1.7f
                        scene == LightScene.STATUS -> 0.47f
                        else -> 0.575f
                    }
                )
            )
            put("uFold", floatArrayOf(own?.shape?.folds ?: USUAL.folds, own?.shape?.foldDepth ?: USUAL.foldDepth))
            if (own != null) {
                own.colorsFor(isDark).zip(SILK_COLORS).forEach { (rgb, name) ->
                    put(name, if (isDark) mix(BLACK, rgb, 0.46f) else mix(rgb, WHITE, 0.52f))
                }
                return
            }
            val colors = when (status) {
                ModuleStatus.CONNECTING, ModuleStatus.ACTIVE ->
                    if (isDark) listOf(0x0C4676, 0x0E7060, 0x0B5570, 0x357A35)
                    else listOf(0x9CCBFF, 0x97EFD6, 0x8FE6EE, 0xC4F3AE)

                ModuleStatus.TRIPPED, ModuleStatus.WAITING, ModuleStatus.OUTDATED, ModuleStatus.SILENT, ModuleStatus.STOPPED ->
                    if (isDark) listOf(0x5E3408, 0x8A4A0A, 0x5A2620, 0x7A5208)
                    else listOf(0xFFE2A6, 0xFFC183, 0xFFCBC0, 0xFFD795)

                ModuleStatus.PAUSED ->
                    if (isDark) listOf(0x2C3444, 0x434F63, 0x262C39, 0x3A4557)
                    else listOf(0xD6DCE9, 0xBFCADB, 0xE1E5EF, 0xCBD5E4)

                ModuleStatus.INACTIVE ->
                    if (isDark) listOf(0x5C1740, 0x8A2028, 0x401C5C, 0x7C2A20)
                    else listOf(0xFFC6E6, 0xFF9FA6, 0xE4CBFF, 0xFFBBAE)
            }
            SILK_COLORS.forEachIndexed { i, name -> put(name, color(colors[i])) }
        }

        /** Where text stands in dark mode the light stays low; light mode does not need that. */
        private fun quiet(isDark: Boolean, vararg area: Float): FloatArray =
            if (isDark) area else floatArrayOf(-2f, -1f, 9f, 10f)
    }
}

private fun mix(from: Int, to: Int, part: Float): FloatArray {
    val start = color(from)
    val end = color(to)
    return FloatArray(3) { start[it] + (end[it] - start[it]) * part }
}

internal fun color(rgb: Int): FloatArray =
    floatArrayOf((rgb shr 16 and 0xFF) / 255f, (rgb shr 8 and 0xFF) / 255f, (rgb and 0xFF) / 255f)

/** Colours for text on a flowing light of the user. */
internal fun customInk(light: CustomLight, isDark: Boolean): List<Color> =
    light.colorsFor(isDark).let { listOf(it[0], it[1], it[3]) }.map { rgb ->
        // Just as far towards black or white as it takes to be easy to read.
        val color = Color(rgb or 0xFF000000.toInt())
        val end = if (isDark) Color.White else Color.Black
        generateSequence(0f) { it + 0.05f }.takeWhile { it < 1f }.map { lerp(color, end, it) }
            .firstOrNull { if (isDark) it.luminance() >= 0.62f else it.luminance() <= 0.075f } ?: end
    }

/** Colours for text on flowing light: dark and saturated by day, pale at night. */
internal fun statusInk(status: ModuleStatus, isDark: Boolean): List<Color> = when (status) {
    ModuleStatus.CONNECTING, ModuleStatus.ACTIVE ->
        if (isDark) listOf(0xFFA6E4FF, 0xFFA9F2E2, 0xFFD3F7B4) else listOf(0xFF064C74, 0xFF05564F, 0xFF265A22)

    ModuleStatus.TRIPPED, ModuleStatus.WAITING, ModuleStatus.OUTDATED, ModuleStatus.SILENT, ModuleStatus.STOPPED ->
        if (isDark) listOf(0xFFFFD9A0, 0xFFFFE2B8, 0xFFFFEFC2) else listOf(0xFF7C340A, 0xFF7D4000, 0xFF6A4600)

    ModuleStatus.PAUSED ->
        if (isDark) listOf(0xFFDCE4F2, 0xFFC6D0E2) else listOf(0xFF343D4E, 0xFF48526A)

    ModuleStatus.INACTIVE ->
        if (isDark) listOf(0xFFFFC2D6, 0xFFFFC4C4, 0xFFF3CCFF) else listOf(0xFF84192D, 0xFF8C2222, 0xFF702462)
}.map { Color(it) }
