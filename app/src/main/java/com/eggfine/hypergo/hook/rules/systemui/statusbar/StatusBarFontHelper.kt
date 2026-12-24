package com.eggfine.hypergo.hook.rules.systemui.statusbar

import android.graphics.Paint
import android.graphics.Typeface
import android.util.LruCache
import android.widget.TextView
import com.eggfine.hypergo.hook.core.HookConfigStore
import com.eggfine.hypergo.hook.core.MobileTypeFontStyle
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.StatusBarConfig
import io.github.libxposed.api.XposedModule
import java.io.File
import kotlin.math.roundToInt

/**
 * Variable font & weight helper matching Hyper Helper's crisp typography rendering.
 * Supports:
 * - Global variable font (System default / MiSansVF / custom Remote File)
 * - Dedicated Network Type typography (MiSansVF / MiSansCondensed2T / RobotoFlex / MiSansRoundedF / custom Remote File)
 */
object StatusBarFontHelper {

    data class MobileTypeTypography(
        val typeface: Typeface?,
        val textScaleX: Float,
        val variationSettings: String?
    )

    /** The keys name everything a font depends on, besides the file behind an imported one. */
    private val cache = LruCache<String, Typeface>(24)
    private var fileRevision = 0

    private inline fun cached(key: String, build: () -> Typeface): Typeface =
        cache[key] ?: build().also { cache.put(key, it) }

    private val miSansCandidates = listOf(
        "/system/fonts/MiSansVF.ttf",
        "/product/fonts/MiSansVF.ttf",
        "/system/fonts/MiSans-VF.ttf",
        "/system/fonts/MiLanProVF.ttf",
        "/system/fonts/RobotoFlex-Regular.ttf"
    )

    private val miSansCondensedCandidates = listOf(
        "/product/fonts/MiSansCondensed2T.ttf",
        "/system/fonts/MiSansCondensed2T.ttf"
    )

    private val robotoFlexCandidates = listOf(
        "/system/fonts/RobotoFlex-Regular.ttf",
        "/product/fonts/RobotoFlex-Regular.ttf"
    )

    private val miSansRoundedCandidates = listOf(
        "/product/fonts/MiSansRoundedF.ttf",
        "/system/fonts/MiSansRoundedF.ttf"
    )

    @Volatile
    private var resolvedMiSansFile: File? = null

    private fun findFirstReadable(candidates: List<String>): File? {
        return candidates.map { File(it) }.firstOrNull { it.exists() && it.canRead() }
    }

    private fun findMiSansFile(): File? {
        resolvedMiSansFile?.let { if (it.exists()) return it }
        val found = findFirstReadable(miSansCandidates)
        resolvedMiSansFile = found
        return found
    }

    /** Several features call this for the same change; only a newly imported file makes a difference. */
    @Synchronized
    fun update(config: StatusBarConfig) {
        if (config.fileRevision == fileRevision) return
        fileRevision = config.fileRevision
        cache.evictAll()
    }

    fun hasCustomMobileTypeTypography(config: StatusBarConfig): Boolean {
        return config.mobileTypeFontMode != MobileTypeFontStyle.DEFAULT.code ||
            config.mobileTypeFontWeight >= 100 ||
            kotlin.math.abs(config.mobileTypeWidthScale - 1.0f) >= 0.01f ||
            (config.fontEnabled && config.fontWeightMobileType >= 100)
    }

    fun resolveMobileTypeStyle(
        module: XposedModule,
        config: StatusBarConfig
    ): MobileTypeTypography {
        val style = MobileTypeFontStyle.fromCode(config.mobileTypeFontMode)
        val explicitWeight = when {
            config.mobileTypeFontWeight >= 100 -> config.mobileTypeFontWeight.coerceIn(100, 900)
            config.fontEnabled && config.fontWeightMobileType >= 100 -> config.fontWeightMobileType.coerceIn(100, 900)
            else -> 0
        }
        val effectiveWeight = if (explicitWeight >= 100) explicitWeight else 650
        val widthScale = config.mobileTypeWidthScale.coerceIn(0.65f, 1.30f)
        val wdthVal = (widthScale * 100f).roundToInt().coerceIn(50, 150)

        return when (style) {
            MobileTypeFontStyle.DEFAULT -> {
                val tf = when {
                    explicitWeight >= 100 && config.fontEnabled -> resolveTypeface(module, config, explicitWeight)
                    explicitWeight >= 100 -> cached("mt_default:$explicitWeight") {
                        buildFromFile(findMiSansFile(), explicitWeight, null)
                            ?: Typeface.create(Typeface.DEFAULT, explicitWeight, false)
                    }
                    config.fontEnabled -> resolveTypeface(module, config, 650)
                    else -> null
                }
                val defaultScale = if (kotlin.math.abs(widthScale - 1.0f) >= 0.01f) widthScale else 0.94f
                MobileTypeTypography(
                    typeface = tf,
                    textScaleX = defaultScale,
                    variationSettings = if (explicitWeight >= 100) "'wght' $explicitWeight" else null
                )
            }

            MobileTypeFontStyle.MI_SANS -> {
                val axis = "'wght' $effectiveWeight"
                val key = "mt_misans:$effectiveWeight"
                val tf = cached(key) {
                    buildFromFile(findMiSansFile(), effectiveWeight, axis)
                        ?: Typeface.create(Typeface.DEFAULT, effectiveWeight, false)
                }
                MobileTypeTypography(tf, widthScale, axis)
            }

            MobileTypeFontStyle.MI_SANS_CONDENSED -> {
                val condensedFile = findFirstReadable(miSansCondensedCandidates)
                if (condensedFile != null) {
                    val condWdth = (widthScale * 100f).roundToInt().coerceIn(50, 140)
                    val axis = "'wght' $effectiveWeight, 'wdth' $condWdth"
                    val key = "mt_misans_cond:$effectiveWeight:$condWdth"
                    val tf = cached(key) {
                        buildFromFile(condensedFile, effectiveWeight, axis)
                            ?: buildFromFile(condensedFile, effectiveWeight, "'wght' $effectiveWeight")
                            ?: buildFromFile(findMiSansFile(), effectiveWeight, "'wght' $effectiveWeight")
                            ?: Typeface.create(Typeface.DEFAULT, effectiveWeight, false)
                    }
                    MobileTypeTypography(tf, 1.0f, axis)
                } else {
                    val axis = "'wght' $effectiveWeight"
                    val key = "mt_misans_cond_fb:$effectiveWeight"
                    val tf = cached(key) {
                        buildFromFile(findMiSansFile(), effectiveWeight, axis)
                            ?: Typeface.create(Typeface.DEFAULT, effectiveWeight, false)
                    }
                    MobileTypeTypography(tf, (widthScale * 0.86f).coerceIn(0.60f, 1.25f), axis)
                }
            }

            MobileTypeFontStyle.ROBOTO_FLEX -> {
                val axis = "'wght' $effectiveWeight, 'wdth' $wdthVal"
                val key = "mt_roboto_flex:$effectiveWeight:$wdthVal"
                val tf = cached(key) {
                    buildFromFile(findFirstReadable(robotoFlexCandidates), effectiveWeight, axis)
                        ?: Typeface.create(Typeface.SANS_SERIF, effectiveWeight, false)
                }
                MobileTypeTypography(tf, 1.0f, axis)
            }

            MobileTypeFontStyle.MI_SANS_ROUNDED -> {
                val axis = "'wght' $effectiveWeight, 'wdth' $wdthVal"
                val key = "mt_misans_round:$effectiveWeight:$wdthVal"
                val tf = cached(key) {
                    buildFromFile(findFirstReadable(miSansRoundedCandidates), effectiveWeight, axis)
                        ?: buildFromFile(findFirstReadable(miSansRoundedCandidates), effectiveWeight, "'wght' $effectiveWeight")
                        ?: buildFromFile(findMiSansFile(), effectiveWeight, "'wght' $effectiveWeight")
                        ?: Typeface.create(Typeface.DEFAULT, effectiveWeight, false)
                }
                MobileTypeTypography(tf, 1.0f, axis)
            }

            MobileTypeFontStyle.CUSTOM_FILE -> {
                val axis = if (explicitWeight >= 100) "'wght' $explicitWeight" else null
                val key = "mt_custom:$explicitWeight"
                val tf = cache[key] ?: buildFromRemoteFile(
                    module = module,
                    remoteFileName = PrefKeys.REMOTE_FILE_MOBILE_TYPE_FONT,
                    weight = explicitWeight
                )?.also { cache.put(key, it) }
                    ?: buildFromFile(findMiSansFile(), effectiveWeight, "'wght' $effectiveWeight")
                MobileTypeTypography(tf, widthScale, axis)
            }
        }
    }

    fun applyMobileTypeToTextView(
        module: XposedModule,
        config: StatusBarConfig,
        textView: TextView?
    ) {
        if (textView == null || !hasCustomMobileTypeTypography(config)) return
        val typo = resolveMobileTypeStyle(module, config)
        runCatching {
            if (typo.typeface != null && textView.typeface != typo.typeface) {
                textView.typeface = typo.typeface
            }
            if (typo.variationSettings != null) {
                textView.fontVariationSettings = typo.variationSettings
            }
            textView.textScaleX = typo.textScaleX
        }
    }

    fun applyMobileTypeToPaint(
        module: XposedModule,
        config: StatusBarConfig,
        paint: Paint?
    ) {
        if (paint == null || !hasCustomMobileTypeTypography(config)) return
        val typo = resolveMobileTypeStyle(module, config)
        runCatching {
            if (typo.typeface != null) {
                paint.typeface = typo.typeface
            }
            paint.textScaleX = typo.textScaleX
        }
    }

    fun resolveTypeface(
        module: XposedModule,
        config: StatusBarConfig,
        weight: Int
    ): Typeface? {
        if (!config.fontEnabled) return null
        val clampedWeight = when {
            weight >= 100 -> weight.coerceIn(100, 900)
            config.fontMode != 0 -> 500
            else -> return null
        }
        val cacheKey = "${config.fontMode}:$clampedWeight"
        cache[cacheKey]?.let { return it }

        val tf = when (config.fontMode) {
            1 -> buildFromFile(findMiSansFile(), clampedWeight, "'wght' $clampedWeight")
            2 -> buildFromRemoteFile(module, PrefKeys.REMOTE_FILE_CUSTOM_FONT, clampedWeight)
                ?: buildFromFile(findMiSansFile(), clampedWeight, "'wght' $clampedWeight")
            else -> runCatching { Typeface.create(Typeface.DEFAULT, clampedWeight, false) }.getOrNull()
        } ?: runCatching { Typeface.create(Typeface.DEFAULT, clampedWeight, false) }.getOrNull()

        if (tf != null) {
            cache.put(cacheKey, tf)
        }
        return tf
    }

    fun applyToTextView(
        module: XposedModule,
        config: StatusBarConfig,
        textView: TextView?,
        weight: Int
    ) {
        if (textView == null || !config.fontEnabled) return
        val tf = resolveTypeface(module, config, weight) ?: return
        runCatching {
            if (textView.typeface != tf) {
                textView.typeface = tf
            }
            if (weight >= 100) {
                textView.fontVariationSettings = "'wght' ${weight.coerceIn(100, 900)}"
            }
        }
    }

    fun applyToPaint(
        module: XposedModule,
        config: StatusBarConfig,
        paint: Paint?,
        weight: Int
    ) {
        if (paint == null || !config.fontEnabled) return
        val tf = resolveTypeface(module, config, weight) ?: return
        runCatching {
            paint.typeface = tf
        }
    }

    private fun buildFromFile(file: File?, weight: Int, variationAxis: String?): Typeface? {
        if (file == null || !file.exists() || !file.canRead()) return null
        return runCatching {
            val builder = Typeface.Builder(file)
            if (!variationAxis.isNullOrBlank()) {
                builder.setFontVariationSettings(variationAxis)
            } else if (weight >= 100) {
                builder.setFontVariationSettings("'wght' $weight")
            }
            builder.build()
        }.getOrNull() ?: runCatching {
            val base = Typeface.createFromFile(file)
            if (weight >= 100) Typeface.create(base, weight, false) else base
        }.getOrNull()
    }

    private fun buildFromRemoteFile(
        module: XposedModule,
        remoteFileName: String,
        weight: Int
    ): Typeface? {
        return runCatching {
            module.openRemoteFile(remoteFileName).use { pfd ->
                val builder = Typeface.Builder(pfd.fileDescriptor)
                if (weight >= 100) {
                    builder.setFontVariationSettings("'wght' $weight")
                }
                builder.build()
            }
        }.getOrNull()
    }

    fun loadCustomSvgText(configStore: HookConfigStore, remoteFileName: String): String? {
        val bytes = configStore.readRemoteFileBytes(remoteFileName, maxBytes = 256 * 1024) ?: return null
        return runCatching { bytes.toString(Charsets.UTF_8) }.getOrNull()
    }
}
