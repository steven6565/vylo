package com.vylo.downloader.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.google.gson.annotations.SerializedName
import com.vylo.core.VersionComparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import java.io.File
import java.io.FileOutputStream

data class GitHubReleaseDto(
    @SerializedName("tag_name") val tagName: String?,
    @SerializedName("name") val name: String?,
    @SerializedName("body") val body: String?,
    @SerializedName("html_url") val htmlUrl: String?,
    @SerializedName("prerelease") val prerelease: Boolean = false,
    @SerializedName("draft") val draft: Boolean = false,
    @SerializedName("assets") val assets: List<GitHubAssetDto>?
)

data class GitHubAssetDto(
    @SerializedName("name") val name: String?,
    @SerializedName("browser_download_url") val downloadUrl: String?,
    @SerializedName("size") val sizeBytes: Long?
)

interface GitHubReleasesApi {
    @GET("repos/{owner}/{repo}/releases/latest")
    suspend fun getLatestRelease(
        @Path("owner") owner: String,
        @Path("repo") repo: String
    ): GitHubReleaseDto
}

sealed class UpdateCheckResult {
    data class UpdateAvailable(
        val version: String,
        val title: String,
        val releaseNotes: String,
        val htmlUrl: String,
        val apkDownloadUrl: String?,
        val apkSizeBytes: Long?
    ) : UpdateCheckResult()

    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class ApkDownloadState {
    data object Idle : ApkDownloadState()
    data class Downloading(val progress: Float, val downloadedBytes: Long, val totalBytes: Long) : ApkDownloadState()
    data class ReadyToInstall(val apkFile: File) : ApkDownloadState()
    data class Failed(val message: String) : ApkDownloadState()
}

class UpdateManager(private val okHttpClient: OkHttpClient) {

    private val api: GitHubReleasesApi = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttpClient)
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(GitHubReleasesApi::class.java)

    suspend fun checkForUpdates(
        currentVersion: String,
        repoSlug: String
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val parts = repoSlug.trim().trim('/').split('/')
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return@withContext UpdateCheckResult.Error("Invalid GitHub repository format.")
        }
        try {
            val release = api.getLatestRelease(parts[0], parts[1])
            val tag = release.tagName ?: return@withContext UpdateCheckResult.UpToDate(currentVersion)
            if (release.draft || release.prerelease) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }
            if (VersionComparator.isNewer(currentVersion, tag)) {
                val apkAsset = release.assets?.firstOrNull {
                    it.name?.endsWith(".apk", ignoreCase = true) == true &&
                        it.downloadUrl?.startsWith("https://") == true
                }
                UpdateCheckResult.UpdateAvailable(
                    version = tag.trimStart('v', 'V'),
                    title = release.name ?: "VYLO $tag",
                    releaseNotes = release.body ?: "A newer verified release of VYLO is available.",
                    htmlUrl = release.htmlUrl ?: "https://github.com/$repoSlug/releases",
                    apkDownloadUrl = apkAsset?.downloadUrl,
                    apkSizeBytes = apkAsset?.sizeBytes
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } catch (e: retrofit2.HttpException) {
            when (e.code()) {
                404 -> UpdateCheckResult.Error("No published releases found yet.")
                403 -> UpdateCheckResult.Error("GitHub API rate limit reached. Try again later.")
                else -> UpdateCheckResult.Error("GitHub returned HTTP ${e.code()}.")
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.localizedMessage ?: "Unable to check for updates right now.")
        }
    }

    /**
     * Downloads a verified GitHub Release APK with real progress & size integrity verification.
     */
    suspend fun downloadUpdateApk(
        context: Context,
        downloadUrl: String,
        version: String,
        expectedSizeBytes: Long?,
        onProgress: (Float, Long, Long) -> Unit
    ): ApkDownloadState = withContext(Dispatchers.IO) {
        if (!downloadUrl.startsWith("https://")) {
            return@withContext ApkDownloadState.Failed("Update link must use HTTPS.")
        }
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val targetFile = File(updatesDir, "VYLO-v$version.apk")
        val tempFile = File(updatesDir, "VYLO-v$version.apk.part")

        try {
            val req = Request.Builder().url(downloadUrl).build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext ApkDownloadState.Failed("Download failed (HTTP ${resp.code}).")
                }
                val body = resp.body ?: return@withContext ApkDownloadState.Failed("Empty APK response.")
                val total = body.contentLength().takeIf { it > 0L } ?: (expectedSizeBytes ?: -1L)
                var downloaded = 0L
                val buffer = ByteArray(64 * 1024)
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { out ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            downloaded += read
                            val pct = if (total > 0L) (downloaded.toFloat() / total).coerceIn(0f, 1f) else 0f
                            onProgress(pct, downloaded, total)
                        }
                        out.flush()
                    }
                }
                // Integrity verification: non-empty APK zip header + expected size check
                if (tempFile.length() < 1024L || (expectedSizeBytes != null && expectedSizeBytes > 0L && tempFile.length() != expectedSizeBytes)) {
                    tempFile.delete()
                    return@withContext ApkDownloadState.Failed("Downloaded APK failed integrity check (size mismatch).")
                }
                val magic = ByteArray(2)
                val readMagic = tempFile.inputStream().use { it.read(magic) }
                if (readMagic < 2 || magic[0] != 0x50.toByte() || magic[1] != 0x4B.toByte()) {
                    tempFile.delete()
                    return@withContext ApkDownloadState.Failed("Downloaded file is not a valid APK package.")
                }
                if (targetFile.exists()) targetFile.delete()
                tempFile.renameTo(targetFile)
                ApkDownloadState.ReadyToInstall(targetFile)
            }
        } catch (e: Exception) {
            tempFile.delete()
            ApkDownloadState.Failed(e.localizedMessage ?: "Failed to download update.")
        }
    }

    fun createInstallIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
