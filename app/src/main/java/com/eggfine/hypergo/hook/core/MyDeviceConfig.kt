package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences
import android.util.Base64
import com.eggfine.hypergo.data.LightShape
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** A moving background that HyperGO draws. */
enum class DeviceScene { AURORA, DUST, LINES, WAVE, REFRACTION, FLOW }

/** [look] is what [MyDeviceConfig.lookJson] wrote. */
data class SavedLook(val name: String, val look: String)

/** A row the user added to the first card of the page. */
data class MyDeviceRow(val title: String, val value: String)

/** How the "My device" page of the system settings looks. Empty texts keep what the system shows. */
data class MyDeviceConfig(
    val enabled: Boolean = false,

    val titleMode: Int = TITLE_SYSTEM,
    val titleText: String = "",
    val titleScale: Float = 1f,
    val titleWeight: Int = 600,
    val titleEffect: Int = EFFECT_BLEND,
    val titleLayout: Int = LAYOUT_CENTER,
    val titleTwoLines: Boolean = false,
    val titleColorStart: Int = 0x7A3FA0,
    val titleColorEnd: Int = 0xC2427F,
    val versionText: String = "",
    val hideVersion: Boolean = false,

    val backgroundMode: Int = BACKGROUND_SYSTEM,
    /** With [BACKGROUND_SCENE]. */
    val scene: DeviceScene = DeviceScene.AURORA,
    /** With [DeviceScene.REFRACTION] and [DeviceScene.FLOW]. */
    val sceneShape: LightShape = LightShape(),
    val backgroundColors: List<Int> = DEFAULT_COLORS,
    /** For dark mode, or `null` to use [backgroundColors] there too, as in a [com.eggfine.hypergo.data.CustomLight]. */
    val backgroundNightColors: List<Int>? = null,
    val backgroundSpeed: Float = 1f,
    /** Percent of black over a picture. */
    val backgroundDim: Int = 0,
    /** Changes with every picture that is imported, so that the page reads it again. */
    val imageRevision: Int = 0,

    val updateButtonText: String = "",
    val hideUpdateButton: Boolean = false,

    val cardStyle: Int = CARD_SOLID,
    /** The first card as tiles in two columns. */
    val tiles: Boolean = false,
    /** Percent, with [CARD_SOLID]. */
    val cardOpacity: Int = 100,
    /** In dp, or [CORNER_SYSTEM]. */
    val cardCorner: Int = CORNER_SYSTEM,

    val deviceName: String = "",
    val storage: String = "",
    val osVersion: String = "",
    val hideWarranty: Boolean = false,
    val rows: List<MyDeviceRow> = emptyList(),

    val specsName: String = "",
    val specsProcessor: String = "",
    val hideSpecs: Boolean = false,

    /** Looks the user has stored, by name. */
    val savedLooks: List<SavedLook> = emptyList()
) {
    fun colorsFor(isDark: Boolean): List<Int> = backgroundNightColors?.takeIf { isDark } ?: backgroundColors

    /** What the page looks like, without its texts and pictures. */
    fun lookJson(): JSONObject = JSONObject().apply {
        put("scale", titleScale.toDouble())
        put("weight", titleWeight)
        put("effect", titleEffect)
        put("layout", titleLayout)
        put("lines", titleTwoLines)
        put("start", hex(titleColorStart))
        put("end", hex(titleColorEnd))
        put("background", backgroundMode)
        put("scene", scene.name)
        put("shape", JSONArray(sceneShape.run { listOf(bend, slope, height, gap, folds, foldDepth) }.map { it.toDouble() }))
        put("colors", JSONArray(backgroundColors.map(::hex)))
        backgroundNightColors?.let { put("night", JSONArray(it.map(::hex))) }
        put("speed", backgroundSpeed.toDouble())
        put("card", cardStyle)
        put("tiles", tiles)
        put("opacity", cardOpacity)
        put("corner", cardCorner)
    }

    /** Takes over the look of [other], but not its texts. A picture is not part of a look. */
    fun withLook(other: MyDeviceConfig): MyDeviceConfig = copy(
        titleMode = if (titleMode == TITLE_SYSTEM) TITLE_TEXT else titleMode,
        titleText = titleText.ifBlank { USUAL_TITLE },
        titleScale = other.titleScale,
        titleWeight = other.titleWeight,
        titleEffect = other.titleEffect,
        titleLayout = other.titleLayout,
        titleTwoLines = other.titleTwoLines,
        titleColorStart = other.titleColorStart,
        titleColorEnd = other.titleColorEnd,
        backgroundMode = if (other.backgroundMode == BACKGROUND_IMAGE) backgroundMode else other.backgroundMode,
        scene = other.scene,
        sceneShape = other.sceneShape,
        backgroundColors = other.backgroundColors,
        backgroundNightColors = other.backgroundNightColors,
        backgroundSpeed = other.backgroundSpeed,
        cardStyle = other.cardStyle,
        tiles = other.tiles,
        cardOpacity = other.cardOpacity,
        cardCorner = other.cardCorner
    )

    fun writeTo(editor: SharedPreferences.Editor) {
        editor.putBoolean("mdev_enabled", enabled)
        editor.putInt("mdev_title_mode", titleMode)
        editor.putString("mdev_title_text", titleText)
        editor.putFloat("mdev_title_scale", titleScale)
        editor.putInt("mdev_title_weight", titleWeight)
        editor.putString("mdev_look", lookJson().toString())
        editor.putInt("mdev_title_color_start", titleColorStart)
        editor.putInt("mdev_title_color_end", titleColorEnd)
        editor.putString("mdev_version_text", versionText)
        editor.putBoolean("mdev_version_hide", hideVersion)
        editor.putInt("mdev_bg_mode", backgroundMode)
        editor.putString("mdev_bg_colors", backgroundColors.joinToString(",") { "%06X".format(null, it and 0xFFFFFF) })
        editor.putFloat("mdev_bg_speed", backgroundSpeed)
        editor.putInt("mdev_bg_dim", backgroundDim)
        editor.putInt("mdev_image_revision", imageRevision)
        editor.putString("mdev_update_text", updateButtonText)
        editor.putBoolean("mdev_update_hide", hideUpdateButton)
        editor.putInt("mdev_card_opacity", cardOpacity)
        editor.putInt("mdev_card_corner", cardCorner)
        editor.putString("mdev_device_name", deviceName)
        editor.putString("mdev_storage", storage)
        editor.putString("mdev_os_version", osVersion)
        editor.putBoolean("mdev_warranty_hide", hideWarranty)
        editor.putString("mdev_rows", rows.joinToString("\n") { "${it.title}\t${it.value}" })
        editor.putString("mdev_specs_name", specsName)
        editor.putString("mdev_specs_processor", specsProcessor)
        editor.putBoolean("mdev_specs_hide", hideSpecs)
        editor.putString("mdev_saved_looks", JSONArray(savedLooks.map { JSONObject().put("name", it.name).put("look", it.look) }).toString())
    }

    companion object {
        const val TITLE_SYSTEM = 0
        const val TITLE_TEXT = 1
        const val TITLE_IMAGE = 2
        const val TITLE_HIDDEN = 3

        const val BACKGROUND_SYSTEM = 0
        const val BACKGROUND_COLORS = 1
        const val BACKGROUND_IMAGE = 2
        const val BACKGROUND_SCENE = 3

        /** Takes its colour from the background, like the logo of the system. */
        const val EFFECT_BLEND = 0
        const val EFFECT_GRADIENT = 1
        const val EFFECT_SHEEN = 2
        const val EFFECT_OUTLINE = 3
        const val EFFECT_GLASS = 4
        const val EFFECT_RISE = 5

        const val LAYOUT_CENTER = 0
        const val LAYOUT_START = 1
        const val LAYOUT_LOW = 2
        const val LAYOUT_BADGE = 3

        const val CARD_SOLID = 0
        const val CARD_GLASS = 1
        const val CARD_OUTLINE = 2
        const val CARD_NONE = 3

        const val USUAL_TITLE = "Xiaomi HyperOS"
        const val MAX_SAVED_LOOKS = 12
        private const val PREFIX = "HyperGO-Page:"

        private fun hex(rgb: Int) = "%06X".format(null, rgb and 0xFFFFFF)

        /** The look in [text], which may have other words around the code. */
        fun parseLook(text: String): MyDeviceConfig? {
            val code = text.substringAfter(PREFIX, "").takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
            if (code.isEmpty()) return null
            return try {
                lookFrom(String(Base64.decode(code, Base64.URL_SAFE)), MyDeviceConfig())
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        /** [base] with the look that [json] describes; `null` when that is not one. */
        fun lookFrom(json: String, base: MyDeviceConfig): MyDeviceConfig? = try {
            val look = JSONObject(json)
            fun number(key: String, default: Float, range: ClosedFloatingPointRange<Float>) =
                look.optDouble(key, default.toDouble()).toFloat().takeIf { it.isFinite() }?.coerceIn(range) ?: default
            fun color(key: String, default: Int) = look.optString(key).takeIf { it.length == 6 }?.toIntOrNull(16) ?: default
            val usual = LightShape()
            val shape = look.optJSONArray("shape")
            fun part(index: Int, default: Float, range: ClosedFloatingPointRange<Float>) =
                shape?.optDouble(index, default.toDouble())?.toFloat()?.takeIf { it.isFinite() }?.coerceIn(range) ?: default
            fun colors(key: String) = look.optJSONArray(key)
                ?.let { list -> (0 until list.length()).mapNotNull { list.optString(it).toIntOrNull(16) } }?.takeIf { it.size == 4 }
            base.copy(
                titleScale = number("scale", base.titleScale, TITLE_SCALE_RANGE),
                titleWeight = look.optInt("weight", base.titleWeight).coerceIn(100, 900),
                titleEffect = look.optInt("effect", base.titleEffect).coerceIn(EFFECT_BLEND, EFFECT_RISE),
                titleLayout = look.optInt("layout", base.titleLayout).coerceIn(LAYOUT_CENTER, LAYOUT_BADGE),
                titleTwoLines = look.optBoolean("lines", base.titleTwoLines),
                titleColorStart = color("start", base.titleColorStart),
                titleColorEnd = color("end", base.titleColorEnd),
                backgroundMode = look.optInt("background", base.backgroundMode).coerceIn(BACKGROUND_SYSTEM, BACKGROUND_SCENE),
                scene = DeviceScene.entries.firstOrNull { it.name == look.optString("scene") } ?: base.scene,
                sceneShape = LightShape(
                    bend = part(0, usual.bend, LightShape.BEND),
                    slope = part(1, usual.slope, LightShape.SLOPE),
                    height = part(2, usual.height, LightShape.HEIGHT),
                    gap = part(3, usual.gap, LightShape.GAP),
                    folds = part(4, usual.folds, LightShape.FOLDS),
                    foldDepth = part(5, usual.foldDepth, LightShape.FOLD_DEPTH)
                ),
                backgroundColors = colors("colors") ?: base.backgroundColors,
                backgroundNightColors = colors("night"),
                backgroundSpeed = number("speed", base.backgroundSpeed, SPEED_RANGE),
                cardStyle = look.optInt("card", base.cardStyle).coerceIn(CARD_SOLID, CARD_NONE),
                tiles = look.optBoolean("tiles", base.tiles),
                cardOpacity = look.optInt("opacity", base.cardOpacity).coerceIn(0, 100),
                cardCorner = look.optInt("corner", base.cardCorner).coerceIn(CORNER_SYSTEM, 40)
            )
        } catch (_: JSONException) {
            null
        }

        private fun savedLooksFrom(json: String?): List<SavedLook> = try {
            val list = JSONArray(json ?: "[]")
            (0 until list.length()).mapNotNull { list.optJSONObject(it) }
                .map { SavedLook(it.optString("name"), it.optString("look")) }.take(MAX_SAVED_LOOKS)
        } catch (_: JSONException) {
            emptyList()
        }

        const val CORNER_SYSTEM = -1
        const val MAX_ROWS = 10

        const val REMOTE_FILE_TITLE = "my_device_title.webp"
        const val REMOTE_FILE_BACKGROUND = "my_device_background.webp"
        const val MAX_IMAGE_BYTES = 12 * 1024 * 1024

        val DEFAULT_COLORS = listOf(0x6A5AE0, 0xD45FB0, 0x3D7BFF, 0x9A5CF0)
        val TITLE_SCALE_RANGE = 0.5f..1.6f
        val SPEED_RANGE = 0f..3f

        /**
         * The colours as the background of the system needs them, one after the other for its four lights:
         * pale by day, deep and translucent at night. [turn] moves each one on to the next light.
         */
        fun lightColors(colors: List<Int>, isDark: Boolean, turn: Int): FloatArray {
            val out = FloatArray(16)
            for (light in 0 until 4) {
                val rgb = colors[(light + turn) % colors.size]
                for (channel in 0 until 3) {
                    val value = (rgb shr (16 - channel * 8) and 0xFF) / 255f
                    out[light * 4 + channel] = if (isDark) value * 0.85f else value + (1f - value) * 0.42f
                }
                out[light * 4 + 3] = if (isDark) 0.5f else 1f
            }
            return out
        }

        fun fromPreferences(sp: SharedPreferences): MyDeviceConfig {
            val usual = MyDeviceConfig()
            val stored = SettingReader(sp)
            fun text(key: String) = sp.getString(key, null).orEmpty()
            return MyDeviceConfig(
                enabled = sp.getBoolean("mdev_enabled", false),
                titleMode = sp.getInt("mdev_title_mode", TITLE_SYSTEM).coerceIn(TITLE_SYSTEM, TITLE_HIDDEN),
                titleText = text("mdev_title_text"),
                titleScale = stored.number("mdev_title_scale", 1f, TITLE_SCALE_RANGE),
                titleWeight = sp.getInt("mdev_title_weight", usual.titleWeight).coerceIn(100, 900),
                // Before there were looks, colours of one's own were the only effect.
                titleEffect = if (sp.getBoolean("mdev_title_gradient", false)) EFFECT_GRADIENT else EFFECT_BLEND,
                titleColorStart = sp.getInt("mdev_title_color_start", usual.titleColorStart) and 0xFFFFFF,
                titleColorEnd = sp.getInt("mdev_title_color_end", usual.titleColorEnd) and 0xFFFFFF,
                versionText = text("mdev_version_text"),
                hideVersion = sp.getBoolean("mdev_version_hide", false),
                backgroundMode = sp.getInt("mdev_bg_mode", BACKGROUND_SYSTEM).coerceIn(BACKGROUND_SYSTEM, BACKGROUND_SCENE),
                backgroundColors = text("mdev_bg_colors").split(',').mapNotNull { it.toIntOrNull(16) }
                    .takeIf { it.size == 4 } ?: DEFAULT_COLORS,
                backgroundSpeed = stored.number("mdev_bg_speed", 1f, SPEED_RANGE),
                backgroundDim = sp.getInt("mdev_bg_dim", 0).coerceIn(0, 80),
                imageRevision = sp.getInt("mdev_image_revision", 0),
                updateButtonText = text("mdev_update_text"),
                hideUpdateButton = sp.getBoolean("mdev_update_hide", false),
                cardOpacity = sp.getInt("mdev_card_opacity", 100).coerceIn(0, 100),
                cardCorner = sp.getInt("mdev_card_corner", CORNER_SYSTEM).coerceIn(CORNER_SYSTEM, 40),
                deviceName = text("mdev_device_name"),
                storage = text("mdev_storage"),
                osVersion = text("mdev_os_version"),
                hideWarranty = sp.getBoolean("mdev_warranty_hide", false),
                rows = text("mdev_rows").lines().filter { '\t' in it }
                    .map { MyDeviceRow(it.substringBefore('\t'), it.substringAfter('\t')) }.take(MAX_ROWS),
                specsName = text("mdev_specs_name"),
                specsProcessor = text("mdev_specs_processor"),
                hideSpecs = sp.getBoolean("mdev_specs_hide", false),
                savedLooks = savedLooksFrom(sp.getString("mdev_saved_looks", null))
            ).let { older -> sp.getString("mdev_look", null)?.let { lookFrom(it, older) } ?: older }
        }
    }
}

/** Looks to start from. Day and night follow the system. */
enum class DeviceLook(val config: MyDeviceConfig) {
    MIST(look(DeviceScene.FLOW, listOf(0x3D97FF, 0xD45FB0, 0x8A7BFF, 0xFF9FC0))),
    POLAR(
        look(DeviceScene.AURORA, listOf(0x2EE6A8, 0x3D8BFF, 0x8A5CFF, 0x23C4D8)).copy(
            cardStyle = MyDeviceConfig.CARD_GLASS, titleEffect = MyDeviceConfig.EFFECT_SHEEN,
            titleColorStart = 0x18A88A, titleColorEnd = 0x4F7DF0
        )
    ),
    LAVA(
        look(DeviceScene.REFRACTION, listOf(0xFF5A36, 0xFFB03A, 0xC2427F, 0x6A5AE0)).copy(
            titleLayout = MyDeviceConfig.LAYOUT_LOW, titleTwoLines = true, titleEffect = MyDeviceConfig.EFFECT_GRADIENT,
            titleColorStart = 0xE87A2A, titleColorEnd = 0xE0452C, cardStyle = MyDeviceConfig.CARD_NONE
        )
    ),
    STARS(
        look(DeviceScene.DUST, listOf(0x3A5FC8, 0x5A2F9A, 0xFFFFFF, 0xFFD27A)).copy(
            titleEffect = MyDeviceConfig.EFFECT_RISE, titleLayout = MyDeviceConfig.LAYOUT_BADGE, cardStyle = MyDeviceConfig.CARD_OUTLINE
        )
    ),
    RIDGE(
        look(DeviceScene.LINES, listOf(0x2C9A57, 0x1FA39A, 0x7A9A2C, 0x3A8FC8)).copy(
            titleLayout = MyDeviceConfig.LAYOUT_START, titleTwoLines = true, titleEffect = MyDeviceConfig.EFFECT_GRADIENT,
            titleColorStart = 0x259A62, titleColorEnd = 0x2496A8, tiles = true, cardCorner = 26, cardOpacity = 82
        )
    ),
    TIDE(
        look(DeviceScene.WAVE, listOf(0x4FC3E8, 0x3A7BD8, 0x53D6C0, 0x5A6FF0)).copy(
            titleEffect = MyDeviceConfig.EFFECT_GLASS, cardStyle = MyDeviceConfig.CARD_GLASS, tiles = true, cardCorner = 24
        )
    ),
    PAPER(
        look(DeviceScene.LINES, listOf(0x8A8F98, 0xA4A9B2, 0x777C86, 0x9EA3AC)).copy(
            titleEffect = MyDeviceConfig.EFFECT_OUTLINE, titleLayout = MyDeviceConfig.LAYOUT_START,
            cardStyle = MyDeviceConfig.CARD_OUTLINE, cardCorner = 6, backgroundSpeed = 0.4f
        )
    ),
    NEON(
        look(DeviceScene.WAVE, listOf(0xFF2E88, 0x7A2EFF, 0x00D0FF, 0xFF7A2E)).copy(
            titleLayout = MyDeviceConfig.LAYOUT_LOW, titleTwoLines = true, titleEffect = MyDeviceConfig.EFFECT_SHEEN,
            titleColorStart = 0xFF3F98, titleColorEnd = 0x1FA8E8, cardStyle = MyDeviceConfig.CARD_GLASS, tiles = true
        )
    )
}

private fun look(scene: DeviceScene, colors: List<Int>) =
    MyDeviceConfig(backgroundMode = MyDeviceConfig.BACKGROUND_SCENE, scene = scene, backgroundColors = colors)
