package com.vylo.downloader.update

import com.google.gson.annotations.SerializedName
import com.vylo.core.VersionComparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path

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

class UpdateManager(okHttpClient: okhttp3.OkHttpClient) {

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
            return@withContext UpdateCheckResult.Error("Invalid GitHub repository format. Use owner/repo.")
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
                404 -> UpdateCheckResult.Error("No published releases found for $repoSlug yet.")
                403 -> UpdateCheckResult.Error("GitHub API rate limit reached. Try again later.")
                else -> UpdateCheckResult.Error("GitHub returned HTTP ${e.code()}.")
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.localizedMessage ?: "Unable to check for updates right now.")
        }
    }
}
