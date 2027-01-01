package com.eggfine.hypergo.ui.share

import android.util.Base64
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.alive.AliveDesign
import com.eggfine.hypergo.alive.AliveDesignText
import com.eggfine.hypergo.alive.forOthers
import com.eggfine.hypergo.data.CustomLight
import com.eggfine.hypergo.data.CustomLightCodec
import com.eggfine.hypergo.data.MapPreferences
import com.eggfine.hypergo.data.collectValues
import com.eggfine.hypergo.hook.core.FusedIconStyle
import com.eggfine.hypergo.hook.core.MyDeviceConfig
import com.eggfine.hypergo.hook.core.PrefKeys
import com.eggfine.hypergo.hook.core.SPLIT_FROM
import com.eggfine.hypergo.hook.core.StatusBarConfig
import com.eggfine.hypergo.hook.core.SystemModulesConfig
import com.eggfine.hypergo.ui.catalog.ConfigSnapshot
import com.eggfine.hypergo.ui.catalog.SettingEntry
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

/** Settings that somebody passes on to others, as opposed to a backup of everything. */
data class SharedConfig(
    val name: String = "",
    /** The version of HyperGO it was made with; 0 when an older code does not say. */
    val version: Int = 0,
    /**
     * Pages that are passed on as they are: what is not in [values] is at its default there. The names are
     * those of `HyperGoSubPage`.
     */
    val pages: Set<String> = emptySet(),
    /** By preference key, only what differs from the defaults. */
    val values: Map<String, Any> = emptyMap(),
    val lights: List<CustomLight> = emptyList(),
    /** Alive wallpapers that somebody made. */
    val wallpapers: List<AliveDesign> = emptyList(),
    /** Settings this version does not know. */
    val unknownCount: Int = 0,
    /** Format 1 attached extra page values even when the sender selected an unrelated row. */
    val implicitExtras: Boolean = false
) {
    val isEmpty: Boolean get() = values.isEmpty() && pages.isEmpty() && lights.isEmpty() && wallpapers.isEmpty() && unknownCount == 0
}

/** Every setting by its preference key, as it would be stored. */
internal fun ConfigSnapshot.toValues(): Map<String, Any> = collectValues {
    statusBar.writeTo(it)
    system.writeTo(it)
}

/** Reads settings as from a file: whatever is out of range or missing gets a usable value. */
internal fun configOf(values: Map<String, Any>): ConfigSnapshot = MapPreferences(values).let {
    ConfigSnapshot(StatusBarConfig.fromPreferences(it), SystemModulesConfig.fromPreferences(it))
}

/** What older versions stored under keys that are only read now. */
internal val OLDER: Map<String, Any> = mapOf(
    PrefKeys.BATTERY_DETAIL_ICONS_AFTER to 0,
    PrefKeys.CENTER_SHADE_CLOCK_SCALE to 1f,
    PrefKeys.MOBILE_HIDE_NO_SIM to false
)

/** What an older version [stored] under the keys of today. The own settings have those as well, and would win over the older ones. */
internal fun upgraded(stored: Map<String, Any>): Map<String, Any> {
    val values = stored + SPLIT_FROM.filterKeys { it !in stored }.mapNotNull { (part, whole) -> stored[whole]?.let { part to it } }
    if (OLDER.keys.none { it in values }) return values
    val read = configOf(values).statusBar
    var result = values - OLDER.keys
    if (PrefKeys.BATTERY_DETAIL_ICONS_AFTER in values) result = result + (PrefKeys.BATTERY_DETAIL_BEFORE_ICON to read.batteryDetailBeforeIcon)
    if (PrefKeys.CENTER_SHADE_CLOCK_SCALE in values) result = result + (PrefKeys.SHADE_CLOCK_SCALE to read.centerShadeClockScale)
    if (values[PrefKeys.MOBILE_HIDE_NO_SIM] == true) result = result + read.hiddenIcons()
    return result
}

/** As they are stored. */
private fun StatusBarConfig.hiddenIcons(): Map<String, Any> =
    collectValues(::writeTo).filterKeys { it == PrefKeys.HIDDEN_STATUS_BAR_ICONS || it == PrefKeys.HIDDEN_CONTROL_CENTER_ICONS }

/**
 * The one form in which HyperGO shares anything: the letters after [PREFIX] are packed JSON. What comes in
 * is written by somebody else, so sizes are limited, and nothing but known settings of the right type gets
 * through. The older codes, one kind for each feature, are still read.
 */
object SharedConfigCodec {
    private const val PREFIX = "HyperGO:"
    private const val FORMAT = 2
    private const val MAX_CODE_CHARS = 400_000
    private const val MAX_JSON_BYTES = 512 * 1024
    private const val MAX_TEXT_CHARS = 20_000
    private const val FLAGS = Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
    private val defaults: Map<String, Any> by lazy { SettingEntry.DEFAULTS.toValues() }

    fun encode(shared: SharedConfig): String {
        val json = JSONObject()
            .put("format", if (shared.implicitExtras) 1 else FORMAT)
            .put("version", BuildConfig.VERSION_CODE)
        if (shared.name.isNotBlank()) json.put("name", shared.name.trim())
        if (shared.pages.isNotEmpty()) json.put("pages", JSONArray(shared.pages.toList()))
        if (shared.values.isNotEmpty()) {
            json.put("settings", JSONObject().apply { for ((key, value) in shared.values) put(key, if (value is Float) value.toDouble() else value) })
        }
        if (shared.lights.isNotEmpty()) json.put("lights", JSONArray(shared.lights.map(CustomLightCodec::toJson)))
        if (shared.wallpapers.isNotEmpty()) json.put("alive", JSONArray(shared.wallpapers.map { AliveDesignText.write(it.forOthers()) }))
        return PREFIX + Base64.encodeToString(pack(json.toString().toByteArray()), FLAGS)
    }

    /** What is in [text], which may have other words around the code; `null` without a usable code. */
    fun parse(text: String): SharedConfig? {
        val code = codeAfter(PREFIX, text)
        return if (code != null) parseCode(code) else parseOlder(text)
    }

    private fun codeAfter(prefix: String, text: String): String? =
        text.substringAfter(prefix, "").asSequence().take(MAX_CODE_CHARS)
            .takeWhile { it.isAsciiLetterOrDigit() || it == '-' || it == '_' }
            .joinToString("").ifEmpty { null }

    private fun Char.isAsciiLetterOrDigit() = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

    private fun parseCode(code: String): SharedConfig? = try {
        val json = JSONObject(String(unpack(Base64.decode(code, FLAGS))))
        val settings = json.optJSONObject("settings") ?: JSONObject()
        val values = LinkedHashMap<String, Any>()
        var unknown = 0
        for (key in settings.keys()) {
            val value = (defaults[key] ?: OLDER[key])?.let { typed(settings.get(key), like = it) }
            if (value != null) values[key] = value else unknown++
        }
        val pages = json.optJSONArray("pages")
        val lights = json.optJSONArray("lights")
        val wallpapers = json.optJSONArray("alive")
        SharedConfig(
            name = json.optString("name").filterNot { it.isISOControl() }.trim().take(CustomLight.MAX_NAME_LENGTH),
            version = json.optInt("version"),
            pages = (0 until (pages?.length() ?: 0)).mapTo(LinkedHashSet()) { pages!!.optString(it) },
            values = upgraded(values),
            lights = (0 until (lights?.length() ?: 0)).take(CustomLight.MAX_COUNT)
                .mapNotNull { lights!!.optJSONObject(it)?.let(CustomLightCodec::fromShared) },
            wallpapers = (0 until (wallpapers?.length() ?: 0)).take(AliveDesign.MAX_COUNT)
                .mapNotNull { AliveDesignText.readOne(wallpapers!!.optString(it).take(MAX_TEXT_CHARS))?.forOthers()?.copy(id = AliveDesign.newId()) },
            unknownCount = unknown,
            implicitExtras = json.optInt("format", 1) < 2
        ).takeUnless { it.isEmpty }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: JSONException) {
        null
    } catch (_: DataFormatException) {
        null
    }

    /** [value] in the type of [like], or `null` when it is something else. */
    private fun typed(value: Any, like: Any): Any? = when (like) {
        is Boolean -> value as? Boolean
        is Int -> (value as? Number)?.toInt()
        is Long -> (value as? Number)?.toLong()
        is Float -> (value as? Number)?.toFloat()?.takeIf { it.isFinite() }
        is String -> (value as? String)?.takeIf { it.length <= MAX_TEXT_CHARS }
        else -> null
    }

    private fun parseOlder(text: String): SharedConfig? {
        FusedIconStyle.parseShared(text)?.let { style ->
            return ofValues(ConfigSnapshot(statusBar = StatusBarConfig(fusedIconEnabled = true, fusedIconCode = style.encode())))
        }
        MyDeviceConfig.parseLook(text)?.let { look ->
            return ofValues(ConfigSnapshot(system = SystemModulesConfig(myDevice = look.copy(enabled = true))))
        }
        return CustomLightCodec.parseShared(text)?.let { SharedConfig(name = it.name, lights = listOf(it)) }
    }

    private fun ofValues(config: ConfigSnapshot) = SharedConfig(values = config.changedValues())

    /** With a part that is off where the one it was split from is on: without it, the code would read like one of an older version. */
    internal fun ConfigSnapshot.changedValues(): Map<String, Any> = toValues().let { values ->
        values.filter { (key, value) -> defaults[key] != value || SPLIT_FROM[key]?.let { values[it] != defaults[it] } == true }
    }

    private fun pack(bytes: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        return try {
            deflater.setInput(bytes)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    /** @throws DataFormatException also when it unpacks to more than anybody has settings for */
    private fun unpack(bytes: ByteArray): ByteArray {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(bytes)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0 && (inflater.needsInput() || inflater.needsDictionary())) throw DataFormatException("incomplete")
                out.write(buffer, 0, count)
                if (out.size() > MAX_JSON_BYTES) throw DataFormatException("too large")
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }
}
