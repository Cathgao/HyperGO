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

/** HyperGO on GitHub. */
object Project {
    const val PAGE = "https://github.com/EggFine/HyperGO"
    private const val API = "https://api.github.com/repos/EggFine/HyperGO"
    private const val TIMEOUT_MS = 10_000

    /** A file of announcements that is larger than this is not one. */
    private const val MAX_ANNOUNCEMENTS_CHARS = 256 * 1024

    /** The form for a problem. Its fields are filled by their IDs in `.github/ISSUE_TEMPLATE/bug_report.yml`. */
    fun problemForm(framework: FrameworkStatus): Uri = form("bug_report.yml")
        .appendQueryParameter("hypergo_version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        .appendQueryParameter("device", DeviceInfo.model)
        .appendQueryParameter("os_version", DeviceInfo.osVersion)
        .apply { DeviceInfo.describe(framework).takeIf { it.isNotEmpty() }?.let { appendQueryParameter("framework", it) } }
        .build()

    fun suggestionForm(): Uri = form("feature_request.yml")
        .appendQueryParameter("os_version", DeviceInfo.osVersion)
        .build()

    private fun form(template: String): Uri.Builder =
        Uri.parse("$PAGE/issues/new").buildUpon().appendQueryParameter("template", template)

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
