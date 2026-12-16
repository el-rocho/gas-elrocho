package com.gasocuenca.app.data.local

import com.gasocuenca.app.domain.model.EvStation
import com.gasocuenca.app.domain.model.SpanishProvince
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class EvCacheMeta(
    val publicationDate: String = "",
    val fetchedAtEpochMs: Long = 0L,
    val totalStations: Int = 0
)

data class CachedEvProvincePayload(
    val stations: List<EvStation>,
    val publicationDate: String,
    val fetchedAtEpochMs: Long
)

/**
 * Caché local particionada por provincia para electrolineras del NAP DGT.
 *
 * Una única descarga diaria (TTL 24h) genera 52 archivos JSON ligeros (uno por provincia),
 * permitiendo cambiar de provincia en milisegundos y sin consumir datos adicionales.
 */
class EvStationCacheManager(
    cacheDir: File,
    private val ttlMs: Long = DEFAULT_CACHE_TTL_MS
) {
    private val evDir: File = File(cacheDir, "ev_cache")
    private val metaFile: File = File(evDir, "ev_cache_meta.json")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    private fun provinceFileFor(provinceCode: String): File {
        val code = SpanishProvince.fromCode(provinceCode).code
        return File(evDir, "ev_province_$code.json")
    }

    suspend fun readProvinceIfValid(
        provinceCode: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): CachedEvProvincePayload? = withContext(Dispatchers.IO) {
        val meta = readMeta() ?: return@withContext null
        val ageMs = nowEpochMs - meta.fetchedAtEpochMs
        if (ageMs !in 0..ttlMs) return@withContext null
        readProvinceWithMeta(provinceCode, meta)
    }

    suspend fun readProvinceAny(
        provinceCode: String
    ): CachedEvProvincePayload? = withContext(Dispatchers.IO) {
        val meta = readMeta() ?: return@withContext null
        readProvinceWithMeta(provinceCode, meta)
    }

    suspend fun saveAllProvinces(
        publicationDate: String,
        stationsByProvince: Map<String, List<EvStation>>,
        fetchedAtEpochMs: Long = System.currentTimeMillis(),
        priorityProvinceCode: String? = null
    ) = withContext(Dispatchers.IO) {
        evDir.mkdirs()
        val listSerializer = ListSerializer(EvStation.serializer())
        var total = 0

        val orderedProvinces = if (priorityProvinceCode != null) {
            val priority = SpanishProvince.fromCode(priorityProvinceCode)
            listOf(priority) + SpanishProvince.ALL.filter { it.code != priority.code }
        } else {
            SpanishProvince.ALL
        }

        for (province in orderedProvinces) {
            val list = stationsByProvince[province.code].orEmpty()
            total += list.size
            val encoded = json.encodeToString(listSerializer, list)
            writeAtomic(provinceFileFor(province.code), encoded)
        }

        val meta = EvCacheMeta(
            publicationDate = publicationDate,
            fetchedAtEpochMs = fetchedAtEpochMs,
            totalStations = total
        )
        writeAtomic(metaFile, json.encodeToString(EvCacheMeta.serializer(), meta))
    }

    private fun readMeta(): EvCacheMeta? {
        if (!metaFile.exists()) return null
        return runCatching {
            val raw = metaFile.readText()
            if (raw.isBlank()) return null
            json.decodeFromString(EvCacheMeta.serializer(), raw)
        }.getOrNull()
    }

    private fun readProvinceWithMeta(
        provinceCode: String,
        meta: EvCacheMeta
    ): CachedEvProvincePayload? {
        val file = provinceFileFor(provinceCode)
        if (!file.exists()) return null
        return runCatching {
            val raw = file.readText()
            val stations = if (raw.isBlank()) {
                emptyList()
            } else {
                json.decodeFromString(ListSerializer(EvStation.serializer()), raw)
            }
            CachedEvProvincePayload(
                stations = stations,
                publicationDate = meta.publicationDate,
                fetchedAtEpochMs = meta.fetchedAtEpochMs
            )
        }.getOrNull()
    }

    private fun writeAtomic(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            target.writeText(content)
            tmp.delete()
        }
    }

    companion object {
        const val DEFAULT_CACHE_TTL_MS: Long = 24L * 60L * 60L * 1000L // 24 horas
    }
}
