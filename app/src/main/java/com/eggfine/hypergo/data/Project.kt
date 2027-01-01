package com.eggfine.hypergo.data

import android.net.Uri
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.data.FrameworkStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.Reader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** HyperGO on GitHub. */
object Project {
    const val PAGE = "https://github.com/EggFine/HyperGO"
    private const val API = "https://api.github.com/repos/EggFine/HyperGO"
    private const val TIMEOUT_MS = 10_000

    /** A file of announcements that is larger than this is not one. */
    private const val MAX_ANNOUNCEMENTS_CHARS = 256 * 1024

    /**
     * GitHub sends whoever is not signed in to its login page, with this address encoded once more. That works with
     * 4567 characters of Chinese text, but with 5017 the address is lost, and from 6817 on there is only an error.
     */
    internal const val MAX_FORM_ADDRESS = 4000

    /** Enough for every name; only the status may be long. */
    private const val MAX_FIELD = 300
    private const val CUT = "（太长，后面的没有写进来，排错包里有完整的）"

    /** The form for a problem. Its fields are filled by their IDs in `.github/ISSUE_TEMPLATE/bug_report.yml`. */
    fun problemForm(framework: FrameworkStatus, feature: String, status: List<String>): Uri =
        Uri.parse(problemAddress(DeviceInfo.model, DeviceInfo.osVersion, DeviceInfo.describe(framework), feature, status))

    internal fun problemAddress(device: String, system: String, framework: String, feature: String, status: List<String>): String = formAddress(
        "bug_report.yml",
        mapOf(
            "hypergo_version" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            "device" to device,
            "os_version" to system,
            "framework" to framework,
            "feature" to feature
        ),
        status
    )

    fun suggestionForm(): Uri = Uri.parse(formAddress("feature_request.yml", mapOf("os_version" to DeviceInfo.osVersion)))

    /** Never longer than [MAX_FORM_ADDRESS]. What is too much of the [status] is left out by whole lines, from the end. */
    private fun formAddress(template: String, fields: Map<String, String>, status: List<String> = emptyList()): String {
        val address = StringBuilder("$PAGE/issues/new?template=$template")
        for ((id, value) in fields) if (value.isNotBlank()) address.append("&$id=").append(encode(shorten(value)))
        if (status.isEmpty()) return address.toString()
        address.append("&run_status=")
        val whole = encode(status.joinToString("\n"))
        if (address.length + whole.length <= MAX_FORM_ADDRESS) return address.append(whole).toString()
        val end = encode(CUT)
        for (line in status) {
            val next = encode(line + "\n")
            if (address.length + next.length + end.length > MAX_FORM_ADDRESS) break
            address.append(next)
        }
        return address.append(end).toString()
    }

    /** By whole characters, as half of one cannot be encoded. */
    private fun shorten(text: String): String {
        var end = 0
        var length = 0
        while (end < text.length) {
            val next = text.offsetByCodePoints(end, 1)
            length += encode(text.substring(end, next)).length
            if (length > MAX_FIELD) break
            end = next
        }
        return text.substring(0, end)
    }

    private fun encode(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    /** `null` without a usable answer. The request says nothing about the phone or its user. */
    suspend fun stars(): Int? = ask(API, "application/vnd.github+json") { JSONObject(it.readText()).getInt("stargazers_count") }

    /**
     * `announcements.json` as it is on GitHub now, or `null` like [stars].
     * [onReached] runs once GitHub was asked, whatever it answers.
     */
    suspend fun announcements(onReached: () -> Unit): String? = ask(
        "$API/contents/announcements.json", "application/vnd.github.raw+json", onReached
    ) { reader ->
        val text = CharArray(MAX_ANNOUNCEMENTS_CHARS + 1)
        var length = 0
        while (length < text.size) {
            val count = reader.read(text, length, text.size - length)
            if (count < 0) break
            length += count
        }
        // Not kept when it is something else, for example the page of a Wi-Fi that wants a login.
        String(text, 0, length).takeIf { length <= MAX_ANNOUNCEMENTS_CHARS && JSONObject(it).has("announcements") }
    }

    private suspend fun <T> ask(
        address: String,
        accept: String,
        onReached: () -> Unit = {},
        read: (Reader) -> T?
    ): T? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(address).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("User-Agent", "HyperGO")
                connection.setRequestProperty("Accept", accept)
                connection.connect()
                onReached()
                connection.inputStream.bufferedReader().use(read)
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}
