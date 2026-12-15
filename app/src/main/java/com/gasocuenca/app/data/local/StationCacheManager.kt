package com.gasocuenca.app.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class CachedStationsPayload(
    val rawJson: String,
    val fetchedAtEpochMs: Long
)

class StationCacheManager(
    private val cacheDir: File,
    private val ttlMs: Long = DEFAULT_CACHE_TTL_MS
) {
    private fun jsonFileFor(cacheKey: String): File =
        File(cacheDir, "stations_cache_${sanitizeKey(cacheKey)}.json")

    private fun metaFileFor(cacheKey: String): File =
        File(cacheDir, "stations_cache_${sanitizeKey(cacheKey)}.meta")

    suspend fun readIfValid(
        cacheKey: String = DEFAULT_CACHE_KEY,
        nowEpochMs: Long = System.currentTimeMillis()
    ): CachedStationsPayload? = withContext(Dispatchers.IO) {
        val payload = readAny(cacheKey) ?: return@withContext null
        val ageMs = nowEpochMs - payload.fetchedAtEpochMs
        if (ageMs in 0..ttlMs) payload else null
    }

    suspend fun readAny(
        cacheKey: String = DEFAULT_CACHE_KEY
    ): CachedStationsPayload? = withContext(Dispatchers.IO) {
        val jsonFile = jsonFileFor(cacheKey)
        val metaFile = metaFileFor(cacheKey)
        if (!jsonFile.exists() || !metaFile.exists()) return@withContext null
        runCatching {
            val fetchedAt = metaFile.readText().trim().toLongOrNull() ?: return@withContext null
            val rawJson = jsonFile.readText()
            if (rawJson.isBlank()) return@withContext null
            CachedStationsPayload(rawJson = rawJson, fetchedAtEpochMs = fetchedAt)
        }.getOrNull()
    }

    suspend fun save(
        rawJson: String,
        cacheKey: String = DEFAULT_CACHE_KEY,
        fetchedAtEpochMs: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val jsonFile = jsonFileFor(cacheKey)
        val metaFile = metaFileFor(cacheKey)
        val tempJson = File(jsonFile.parentFile, "${jsonFile.name}.tmp")
        tempJson.writeText(rawJson)
        if (!tempJson.renameTo(jsonFile)) {
            jsonFile.writeText(rawJson)
            tempJson.delete()
        }
        metaFile.writeText(fetchedAtEpochMs.toString())
    }

    private fun sanitizeKey(raw: String): String =
        raw.replace(SAFE_KEY_REGEX, "_").ifBlank { DEFAULT_CACHE_KEY }

    companion object {
        const val DEFAULT_CACHE_TTL_MS: Long = 30L * 60L * 1000L // 30 minutos
        const val DEFAULT_CACHE_KEY: String = "province_16"
        private val SAFE_KEY_REGEX = Regex("[^a-zA-Z0-9_-]")

        fun cacheKeyForProvince(provinceCode: String): String =
            "province_${provinceCode.trim().padStart(2, '0')}"

        fun cacheKeyForCustomUrl(url: String): String =
            "custom_${url.trim().hashCode().toUInt().toString(16)}"
    }
}
