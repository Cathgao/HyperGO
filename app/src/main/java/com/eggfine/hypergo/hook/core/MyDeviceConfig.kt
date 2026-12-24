package com.eggfine.hypergo.hook.core

import android.content.SharedPreferences

/** A row the user added to the first card of the page. */
data class MyDeviceRow(val title: String, val value: String)

/** How the "My device" page of the system settings looks. Empty texts keep what the system shows. */
data class MyDeviceConfig(
    val enabled: Boolean = false,

    val titleMode: Int = TITLE_SYSTEM,
    val titleText: String = "",
    val titleScale: Float = 1f,
    val titleWeight: Int = 600,
    /** Off: the title takes its colour from the background, like the logo of the system. */
    val titleGradient: Boolean = false,
    val titleColorStart: Int = 0x7A3FA0,
    val titleColorEnd: Int = 0xC2427F,
    val versionText: String = "",
    val hideVersion: Boolean = false,

    val backgroundMode: Int = BACKGROUND_SYSTEM,
    val backgroundColors: List<Int> = DEFAULT_COLORS,
    val backgroundSpeed: Float = 1f,
    /** Percent of black over a picture. */
    val backgroundDim: Int = 0,
    /** Changes with every picture that is imported, so that the page reads it again. */
    val imageRevision: Int = 0,

    val updateButtonText: String = "",
    val hideUpdateButton: Boolean = false,

    /** Percent. */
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
    val hideSpecs: Boolean = false
) {
    fun writeTo(editor: SharedPreferences.Editor) {
        editor.putBoolean("mdev_enabled", enabled)
        editor.putInt("mdev_title_mode", titleMode)
        editor.putString("mdev_title_text", titleText)
        editor.putFloat("mdev_title_scale", titleScale)
        editor.putInt("mdev_title_weight", titleWeight)
        editor.putBoolean("mdev_title_gradient", titleGradient)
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
    }

    companion object {
        const val TITLE_SYSTEM = 0
        const val TITLE_TEXT = 1
        const val TITLE_IMAGE = 2
        const val TITLE_HIDDEN = 3

        const val BACKGROUND_SYSTEM = 0
        const val BACKGROUND_COLORS = 1
        const val BACKGROUND_IMAGE = 2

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
            fun text(key: String) = sp.getString(key, null).orEmpty()
            return MyDeviceConfig(
                enabled = sp.getBoolean("mdev_enabled", false),
                titleMode = sp.getInt("mdev_title_mode", TITLE_SYSTEM).coerceIn(TITLE_SYSTEM, TITLE_HIDDEN),
                titleText = text("mdev_title_text"),
                titleScale = sp.getFloat("mdev_title_scale", 1f).coerceIn(TITLE_SCALE_RANGE),
                titleWeight = sp.getInt("mdev_title_weight", usual.titleWeight).coerceIn(100, 900),
                titleGradient = sp.getBoolean("mdev_title_gradient", false),
                titleColorStart = sp.getInt("mdev_title_color_start", usual.titleColorStart) and 0xFFFFFF,
                titleColorEnd = sp.getInt("mdev_title_color_end", usual.titleColorEnd) and 0xFFFFFF,
                versionText = text("mdev_version_text"),
                hideVersion = sp.getBoolean("mdev_version_hide", false),
                backgroundMode = sp.getInt("mdev_bg_mode", BACKGROUND_SYSTEM).coerceIn(BACKGROUND_SYSTEM, BACKGROUND_IMAGE),
                backgroundColors = text("mdev_bg_colors").split(',').mapNotNull { it.toIntOrNull(16) }
                    .takeIf { it.size == 4 } ?: DEFAULT_COLORS,
                backgroundSpeed = sp.getFloat("mdev_bg_speed", 1f).coerceIn(SPEED_RANGE),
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
                hideSpecs = sp.getBoolean("mdev_specs_hide", false)
            )
        }
    }
}
