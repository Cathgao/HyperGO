package com.eggfine.hypergo.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import com.eggfine.hypergo.R
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/** How far the newer version is on its way to this phone. */
sealed interface UpdateDownload {
    data object None : UpdateDownload

    /** [total] is 0 until GitHub has answered. */
    data class Running(val done: Long, val total: Long) : UpdateDownload

    data object Ready : UpdateDownload

    data class Failed(@StringRes val reasonRes: Int) : UpdateDownload
}

class UpdateException(@StringRes val reasonRes: Int, cause: Throwable? = null) : Exception(cause)

/**
 * Fetches the APK of a newer version from its GitHub release and hands it to the package installer.
 * A file only counts as downloaded once its checksum, package name, version and signature are right.
 */
object UpdateDownloader {
    private const val RELEASE = "https://api.github.com/repos/EggFine/HyperGO/releases/tags/"
    private const val FILES = "https://github.com/EggFine/HyperGO/releases/download/"
    private const val APK_TYPE = "application/vnd.android.package-archive"
    private const val TIMEOUT_MS = 20_000
    private const val MAX_BYTES = 200L * 1024 * 1024

    private class Asset(val url: String, val size: Long, val sha256: String)

    private fun folder(context: Context) = File(context.cacheDir, "updates")

    private fun apk(context: Context, version: AppVersion) = File(folder(context), "HyperGO-${version.tag}.apk")

    fun isReady(context: Context, version: AppVersion): Boolean = apk(context, version).exists()

    /** Removes downloads of every version but [version]. */
    fun clean(context: Context, version: AppVersion?) {
        val prefix = version?.let { apk(context, it).name }
        folder(context).listFiles()?.filter { prefix == null || !it.name.startsWith(prefix) }?.forEach { it.delete() }
    }

    /** Goes on where an interrupted download stopped. [onProgress] is called on the main thread. */
    suspend fun download(context: Context, version: AppVersion, onProgress: (Long, Long) -> Unit) =
        withContext(Dispatchers.IO) {
            val target = apk(context, version)
            if (target.exists()) return@withContext
            folder(context).mkdirs()
            clean(context, version)
            val part = File(target.path + ".part")
            try {
                val asset = findAsset(version)
                fetch(asset, part) { done -> withContext(Dispatchers.Main) { onProgress(done, asset.size) } }
                if (sha256(part) != asset.sha256) {
                    part.delete()
                    throw UpdateException(R.string.update_failed_damaged)
                }
            } catch (e: IOException) {
                throw UpdateException(R.string.update_failed_network, e)
            } catch (e: JSONException) {
                throw UpdateException(R.string.update_failed_network, e)
            }
            try {
                checkPackage(context, part)
            } catch (e: UpdateException) {
                part.delete()
                throw e
            }
            if (!part.renameTo(target)) throw UpdateException(R.string.update_failed_damaged)
        }

    /** @return whether the installer was opened */
    fun install(context: Context, version: AppVersion): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk(context, version))
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_TYPE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.isSuccess

    private fun open(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = TIMEOUT_MS
        readTimeout = TIMEOUT_MS
        // The default names the model and the build of the phone.
        setRequestProperty("User-Agent", "HyperGO")
    }

    private fun findAsset(version: AppVersion): Asset {
        val connection = open(RELEASE + version.tag)
        val release = try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
        val assets = release.getJSONArray("assets")
        return (0 until assets.length()).map { assets.getJSONObject(it) }
            .filter { it.getString("name").endsWith(".apk") }
            .map { Asset(it.getString("browser_download_url"), it.getLong("size"), it.optString("digest").removePrefix("sha256:")) }
            .firstOrNull { it.url.startsWith(FILES) && it.size in 1..MAX_BYTES && it.sha256.length == 64 }
            ?: throw UpdateException(R.string.update_failed_missing)
    }

    private suspend fun fetch(asset: Asset, part: File, onProgress: suspend (Long) -> Unit) {
        if (part.length() > asset.size) part.delete()
        var done = part.length()
        onProgress(done)
        if (done == asset.size) return
        val connection = open(asset.url)
        try {
            if (done > 0) connection.setRequestProperty("Range", "bytes=$done-")
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) throw IOException("HTTP $code")
            val goesOn = code == HttpURLConnection.HTTP_PARTIAL
            if (!goesOn) done = 0
            var reported = done
            connection.inputStream.use { input ->
                FileOutputStream(part, goesOn).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        done += count
                        if (done > asset.size) throw IOException("longer than announced")
                        output.write(buffer, 0, count)
                        if (done - reported >= asset.size / 100 || done == asset.size) {
                            reported = done
                            onProgress(done)
                        }
                    }
                }
            }
            if (done < asset.size) throw IOException("ended early")
        } finally {
            connection.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** The installer would refuse these too, but without saying what to do about it. */
    private fun checkPackage(context: Context, file: File) {
        val flags = PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
        val packages = context.packageManager
        val installed = packages.getPackageInfo(context.packageName, flags)
        val update = packages.getPackageArchiveInfo(file.path, flags)
        if (update == null || update.packageName != installed.packageName || update.longVersionCode <= installed.longVersionCode) {
            throw UpdateException(R.string.update_failed_damaged)
        }
        if (update.signers() != installed.signers()) throw UpdateException(R.string.update_failed_signature)
    }

    private fun PackageInfo.signers() = signingInfo?.apkContentsSigners?.toSet().orEmpty()
}
