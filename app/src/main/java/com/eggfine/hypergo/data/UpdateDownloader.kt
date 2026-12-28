package com.eggfine.hypergo.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import com.eggfine.hypergo.R
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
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
    private const val MAX_BYTES = 200L * 1024 * 1024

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
                Download.fetch(asset, part) { done -> withContext(Dispatchers.Main) { onProgress(done, asset.size) } }
                if (Download.sha256(part) != asset.sha256) {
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

    private fun findAsset(version: AppVersion): RemoteFile {
        val connection = Download.open(RELEASE + version.tag)
        val release = try {
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
        val assets = release.getJSONArray("assets")
        return (0 until assets.length()).map { assets.getJSONObject(it) }
            .filter { it.getString("name").endsWith(".apk") }
            .map { RemoteFile(it.getString("browser_download_url"), it.getLong("size"), it.optString("digest").removePrefix("sha256:")) }
            .firstOrNull { it.url.startsWith(FILES) && it.size in 1..MAX_BYTES && it.sha256.length == 64 }
            ?: throw UpdateException(R.string.update_failed_missing)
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
