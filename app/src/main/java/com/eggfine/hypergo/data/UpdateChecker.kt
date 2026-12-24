package com.eggfine.hypergo.data

import com.eggfine.hypergo.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/** A version, called "Canary 1.3.0" on the phone and `v1.3.0-canary` on GitHub. */
data class AppVersion(
    val tag: String,
    private val numbers: List<Int>,
    /** `null` for a stable version. */
    val channel: String?
) {
    val name: String = listOfNotNull(channel, numbers.joinToString(".")).joinToString(" ")

    /** Where GitHub describes this version and offers the file. */
    val page: String get() = "https://github.com/EggFine/HyperGO/releases/tag/$tag"

    fun isUpdateFor(installed: AppVersion): Boolean = when {
        // Somebody with a stable version did not ask for test versions.
        installed.channel == null && channel != null -> false
        numbers == installed.numbers -> channel == null && installed.channel != null
        else -> compare(numbers, installed.numbers) > 0
    }

    companion object {
        private val TAG = Regex("""v(\d+(?:\.\d+)*)(?:-([a-z]+))?""")

        val current: AppVersion = BuildConfig.VERSION_NAME.split(' ').let { parts ->
            of(parts.last(), parts.dropLast(1).lastOrNull())
        }

        /** Newest last. */
        val order: Comparator<AppVersion> = Comparator<AppVersion> { a, b -> compare(a.numbers, b.numbers) }
            .thenBy { it.channel == null }

        fun parse(tag: String): AppVersion? = TAG.matchEntire(tag)?.destructured?.let { (numbers, channel) ->
            of(numbers, channel.replaceFirstChar(Char::uppercase).ifEmpty { null })
        }

        private fun of(numbers: String, channel: String?) = AppVersion(
            tag = "v$numbers" + channel?.let { "-${it.lowercase()}" }.orEmpty(),
            numbers = numbers.split('.').map { it.toIntOrNull() ?: 0 },
            channel = channel
        )

        private fun compare(a: List<Int>, b: List<Int>): Int = (0 until maxOf(a.size, b.size))
            .map { a.getOrElse(it) { 0 }.compareTo(b.getOrElse(it) { 0 }) }
            .firstOrNull { it != 0 } ?: 0
    }
}

/** Asks GitHub which versions there are. The request says nothing about the phone or its user. */
object UpdateChecker {
    // Test versions are pre-releases, which GitHub leaves out of its "latest" address.
    private const val RELEASES = "https://api.github.com/repos/EggFine/HyperGO/releases?per_page=30"
    private const val TIMEOUT_MS = 10_000

    /**
     * The newest version to install over this one, or this one; `null` without a usable answer.
     * [onReached] runs once GitHub was asked, whatever it answers.
     */
    suspend fun newestVersion(onReached: () -> Unit): AppVersion? = withContext(Dispatchers.IO) {
        runCatching {
            val connection = URL(RELEASES).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                // The default names the model and the build of the phone.
                connection.setRequestProperty("User-Agent", "HyperGO")
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.connect()
                onReached()
                newestIn(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    internal fun newestIn(releases: String): AppVersion {
        val list = JSONArray(releases)
        return (0 until list.length()).map { list.getJSONObject(it) }
            .filter { !it.optBoolean("draft") }
            .mapNotNull { AppVersion.parse(it.getString("tag_name")) }
            .filter { it.isUpdateFor(AppVersion.current) }
            .maxWithOrNull(AppVersion.order) ?: AppVersion.current
    }
}
