package com.gasocuenca.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val latestVersion: String,
    val releaseUrl: String
)

sealed interface AppUpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateCheckResult
    data object UpToDate : AppUpdateCheckResult
    data object Failed : AppUpdateCheckResult
}

@Serializable
private data class GitHubLatestReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("draft") val draft: Boolean = false,
    @SerialName("prerelease") val prerelease: Boolean = false
)

class AppUpdateChecker(
    private val client: OkHttpClient = defaultClient(),
    private val latestReleaseEndpoint: String = GITHUB_LATEST_RELEASE_URL
) {
    suspend fun checkForUpdate(currentVersion: String): AppUpdateCheckResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(latestReleaseEndpoint)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "gas-elrocho/$currentVersion")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext AppUpdateCheckResult.Failed
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) return@withContext AppUpdateCheckResult.Failed

                    val releaseInfo = parseLatestReleaseJson(body)
                        ?: return@withContext AppUpdateCheckResult.UpToDate

                    if (isNewerVersion(releaseInfo.latestVersion, currentVersion)) {
                        AppUpdateCheckResult.UpdateAvailable(releaseInfo)
                    } else {
                        AppUpdateCheckResult.UpToDate
                    }
                }
            }.getOrElse {
                AppUpdateCheckResult.Failed
            }
        }

    companion object {
        const val GITHUB_LATEST_RELEASE_URL =
            "https://api.github.com/repos/el-rocho/gas-elrocho/releases/latest"

        const val DEFAULT_RELEASES_PAGE_URL =
            "https://github.com/el-rocho/gas-elrocho/releases/latest"

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        fun parseLatestReleaseJson(rawJson: String): AppUpdateInfo? {
            val dto = runCatching {
                json.decodeFromString(GitHubLatestReleaseDto.serializer(), rawJson)
            }.getOrNull() ?: return null

            if (dto.draft || dto.prerelease) return null
            val cleanTag = dto.tagName.trim()
            if (cleanTag.isEmpty()) return null

            val normalizedTag = if (cleanTag.startsWith("v", ignoreCase = true)) {
                "v${cleanTag.drop(1)}"
            } else {
                "v$cleanTag"
            }
            val url = dto.htmlUrl.trim().ifBlank { DEFAULT_RELEASES_PAGE_URL }
            return AppUpdateInfo(
                latestVersion = normalizedTag,
                releaseUrl = url
            )
        }

        fun isNewerVersion(latestVersion: String, currentVersion: String): Boolean {
            val latestParts = parseVersionParts(latestVersion) ?: return false
            val currentParts = parseVersionParts(currentVersion) ?: return false
            val maxLen = maxOf(latestParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val l = latestParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (l != c) return l > c
            }
            return false
        }

        private fun parseVersionParts(raw: String): List<Int>? {
            val cleaned = raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            if (cleaned.isEmpty()) return null
            val parts = cleaned.split('.').map { segment ->
                segment.toIntOrNull() ?: return null
            }
            return parts.takeIf { it.isNotEmpty() }
        }

        private fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }
}
