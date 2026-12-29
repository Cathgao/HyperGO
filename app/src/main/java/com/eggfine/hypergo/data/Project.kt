package com.eggfine.hypergo.data

import android.net.Uri
import com.eggfine.hypergo.BuildConfig
import com.eggfine.hypergo.data.FrameworkStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** HyperGO on GitHub. */
object Project {
    const val PAGE = "https://github.com/EggFine/HyperGO"
    private const val API = "https://api.github.com/repos/EggFine/HyperGO"
    private const val TIMEOUT_MS = 10_000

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
    suspend fun stars(): Int? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(API).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("User-Agent", "HyperGO")
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getInt("stargazers_count")
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}
