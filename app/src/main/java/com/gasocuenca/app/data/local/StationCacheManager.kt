package com.gasocuenca.app.data.local

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class CachedStationsPayload(
    val rawJson: String,
    val fetchedAtEpochMs: Long
)

class StationCacheManager(
    cacheDir: File,
    private val ttlMs: Long = DEFAULT_CACHE_TTL_MS
) {
    private val jsonFile = File(cacheDir, "cuenca_stations_cache.json")
    private val metaFile = File(cacheDir, "cuenca_stations_cache.meta")

    suspend fun readIfValid(nowEpochMs: Long = System.currentTimeMillis()): CachedStationsPayload? =
        withContext(Dispatchers.IO) {
            val payload = readAny() ?: return@withContext null
            val ageMs = nowEpochMs - payload.fetchedAtEpochMs
            if (ageMs in 0..ttlMs) payload else null
        }

    suspend fun readAny(): CachedStationsPayload? = withContext(Dispatchers.IO) {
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
        fetchedAtEpochMs: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val tempJson = File(jsonFile.parentFile, "${jsonFile.name}.tmp")
        tempJson.writeText(rawJson)
        if (!tempJson.renameTo(jsonFile)) {
            jsonFile.writeText(rawJson)
            tempJson.delete()
        }
        metaFile.writeText(fetchedAtEpochMs.toString())
    }

    companion object {
        const val DEFAULT_CACHE_TTL_MS: Long = 30L * 60L * 1000L // 30 minutos
    }
}
