package com.eggfine.hypergo.data

import android.util.Base64
import androidx.compose.runtime.Immutable
import java.util.UUID
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** How a light the user made differs from a built-in one, apart from its colours. */
@Immutable
data class LightShape(
    /** Refraction: how strongly the sheets of glass are bent, how they lean, how high the light stands and how far apart they are. */
    val bend: Float = 0.92f,
    val slope: Float = 0f,
    val height: Float = 0.46f,
    val gap: Float = 0.46f,
    /** Flow: how many folds there are, and how much darker their valleys are. */
    val folds: Float = 2.2f,
    val foldDepth: Float = 1f,
    /** Times the usual speed; 0 stands still. */
    val speed: Float = 1f
) {
    companion object {
        val BEND = 0f..1.4f
        val SLOPE = -1f..1f
        val HEIGHT = 0.1f..0.9f
        val GAP = 0.24f..0.9f
        val FOLDS = 1.2f..4f
        val FOLD_DEPTH = 0f..1.8f
        val SPEED = 0f..3f
    }
}

/** A light the user made in the light workshop. It only colours the light of a module that works. */
@Immutable
data class CustomLight(
    val id: String,
    val name: String,
    val base: LightEffect,
    /** Refraction uses the first two, flow one for each corner. All four are kept when the base changes. */
    val colors: List<Int>,
    /** Colours for dark mode, or `null` to use [colors] there too. Either way they are darkened to suit it. */
    val nightColors: List<Int>? = null,
    val shape: LightShape = LightShape()
) {
    fun colorsFor(isDark: Boolean): List<Int> = nightColors?.takeIf { isDark } ?: colors

    companion object {
        const val COLORS = 4
        const val MAX_COUNT = 12
        const val MAX_NAME_LENGTH = 24

        fun newId(): String = UUID.randomUUID().toString()
    }
}

/** Stores lights, and turns one into the code that users share. */
object CustomLightCodec {
    private const val PREFIX = "HyperGO-Light:"

    fun encodeAll(lights: List<CustomLight>): String =
        JSONArray(lights.map { toJson(it).put("id", it.id) }).toString()

    fun decodeAll(text: String): List<CustomLight> = try {
        val list = JSONArray(text)
        (0 until list.length()).mapNotNull { i ->
            val json = list.optJSONObject(i) ?: return@mapNotNull null
            fromJson(json, id = json.optString("id").ifBlank { CustomLight.newId() })
        }.distinctBy { it.id }.take(CustomLight.MAX_COUNT)
    } catch (_: JSONException) {
        emptyList()
    }

    fun share(light: CustomLight): String =
        PREFIX + Base64.encodeToString(toJson(light).toString().toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    /** The light in [text], which may have other words around the code; `null` without a usable code. */
    fun parseShared(text: String): CustomLight? {
        val code = text.substringAfter(PREFIX, "").takeWhile { it.isLetterOrDigit() || it == '-' || it == '_' }
        if (code.isEmpty()) return null
        return try {
            fromJson(JSONObject(String(Base64.decode(code, Base64.URL_SAFE))), CustomLight.newId())
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: JSONException) {
            null
        }
    }

    private fun toJson(light: CustomLight): JSONObject = JSONObject().apply {
        put("name", light.name)
        put("base", light.base.name)
        put("colors", JSONArray(light.colors.map(::hex)))
        light.nightColors?.let { put("night", JSONArray(it.map(::hex))) }
        val shape = light.shape
        put("bend", shape.bend.toDouble())
        put("slope", shape.slope.toDouble())
        put("height", shape.height.toDouble())
        put("gap", shape.gap.toDouble())
        put("folds", shape.folds.toDouble())
        put("depth", shape.foldDepth.toDouble())
        put("speed", shape.speed.toDouble())
    }

    private fun fromJson(json: JSONObject, id: String): CustomLight? {
        val base = LightEffect.entries.firstOrNull { it.name == json.optString("base") } ?: return null
        val colors = colorsOf(json.optJSONArray("colors")) ?: return null
        val usual = LightShape()
        fun value(key: String, default: Float, range: ClosedFloatingPointRange<Float>): Float =
            json.optDouble(key, default.toDouble()).toFloat().takeIf { it.isFinite() }?.coerceIn(range) ?: default
        return CustomLight(
            id = id,
            name = json.optString("name").filterNot { it.isISOControl() }.trim().take(CustomLight.MAX_NAME_LENGTH),
            base = base,
            colors = colors,
            nightColors = colorsOf(json.optJSONArray("night")),
            shape = LightShape(
                bend = value("bend", usual.bend, LightShape.BEND),
                slope = value("slope", usual.slope, LightShape.SLOPE),
                height = value("height", usual.height, LightShape.HEIGHT),
                gap = value("gap", usual.gap, LightShape.GAP),
                folds = value("folds", usual.folds, LightShape.FOLDS),
                foldDepth = value("depth", usual.foldDepth, LightShape.FOLD_DEPTH),
                speed = value("speed", usual.speed, LightShape.SPEED)
            )
        )
    }

    private fun hex(rgb: Int) = "%06X".format(null, rgb and 0xFFFFFF)

    private fun colorsOf(list: JSONArray?): List<Int>? {
        if (list == null || list.length() != CustomLight.COLORS) return null
        return (0 until list.length()).map { list.optString(it).takeIf { c -> c.length == 6 }?.toIntOrNull(16) ?: return null }
    }
}
