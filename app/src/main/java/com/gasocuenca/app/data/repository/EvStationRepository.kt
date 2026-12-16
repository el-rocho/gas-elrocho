package com.gasocuenca.app.data.repository

import com.gasocuenca.app.data.local.CachedEvProvincePayload
import com.gasocuenca.app.data.local.EvStationCacheManager
import com.gasocuenca.app.data.remote.MapaReveApiClient
import com.gasocuenca.app.data.remote.NapDgtApiClient
import com.gasocuenca.app.domain.model.EvStation
import com.gasocuenca.app.domain.model.ReveEvseLiveStatus
import com.gasocuenca.app.domain.model.SpanishProvince
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

data class EvStationsLoadResult(
    val stations: List<EvStation>,
    val publicationDate: String,
    val loadedFromCache: Boolean,
    val isStaleFallback: Boolean,
    val fetchedAtEpochMs: Long
)

class EvStationRepository(
    private val napApiClient: NapDgtApiClient,
    private val cacheManager: EvStationCacheManager,
    private val reveApiClient: MapaReveApiClient = MapaReveApiClient(),
    private val backgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    private val memoryByProvince = ConcurrentHashMap<String, CachedEvProvincePayload>()
    private var cachePersistJob: Job? = null

    /**
     * Carga las electrolineras de la provincia seleccionada:
     * 1. Si no se fuerza refresco y existe caché válida (<24h) en RAM o disco, responde al instante.
     * 2. Intenta primero la ruta rápida por provincia (~5-110 KB JSON desde la rama `ev-data`, <0,5 s).
     * 3. Si falla o está desactualizada, recurre automáticamente al XML oficial directo del NAP DGT.
     * 4. Si no hay red, devuelve la última caché disponible (aunque caducada) como respaldo offline.
     */
    suspend fun loadStations(
        provinceCode: String = SpanishProvince.DEFAULT.code,
        forceRefresh: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
        allowStaleFallback: Boolean = true
    ): EvStationsLoadResult {
        val normalizedCode = SpanishProvince.fromCode(provinceCode).code

        if (!forceRefresh) {
            val inMemory = memoryByProvince[normalizedCode]
            if (inMemory != null && (nowEpochMs - inMemory.fetchedAtEpochMs) in 0..EvStationCacheManager.DEFAULT_CACHE_TTL_MS) {
                return EvStationsLoadResult(
                    stations = inMemory.stations,
                    publicationDate = inMemory.publicationDate,
                    loadedFromCache = true,
                    isStaleFallback = false,
                    fetchedAtEpochMs = inMemory.fetchedAtEpochMs
                )
            }

            val validCache = cacheManager.readProvinceIfValid(
                provinceCode = normalizedCode,
                nowEpochMs = nowEpochMs
            )
            if (validCache != null) {
                memoryByProvince[normalizedCode] = validCache
                return EvStationsLoadResult(
                    stations = validCache.stations,
                    publicationDate = validCache.publicationDate,
                    loadedFromCache = true,
                    isStaleFallback = false,
                    fetchedAtEpochMs = validCache.fetchedAtEpochMs
                )
            }
        }

        // 1. Ruta rápida: JSON compacto por provincia (~5-110 KB)
        val fastMirrorResult = runCatching {
            napApiClient.fetchProvinceFastJson(
                provinceCode = normalizedCode,
                nowEpochMs = nowEpochMs
            )
        }.getOrNull()

        if (fastMirrorResult != null) {
            val payload = CachedEvProvincePayload(
                stations = fastMirrorResult.stations,
                publicationDate = fastMirrorResult.publicationDate,
                fetchedAtEpochMs = nowEpochMs
            )
            memoryByProvince[normalizedCode] = payload
            cacheManager.saveSingleProvince(
                provinceCode = normalizedCode,
                publicationDate = fastMirrorResult.publicationDate,
                stations = fastMirrorResult.stations,
                fetchedAtEpochMs = nowEpochMs
            )
            return EvStationsLoadResult(
                stations = fastMirrorResult.stations,
                publicationDate = fastMirrorResult.publicationDate,
                loadedFromCache = false,
                isStaleFallback = false,
                fetchedAtEpochMs = nowEpochMs
            )
        }

        // 2. Fallback automático: XML oficial completo directo de nap.dgt.es
        return try {
            val parsed = napApiClient.fetchAndParseAllSpain()
            for (province in SpanishProvince.ALL) {
                val list = parsed.stationsByProvince[province.code].orEmpty()
                memoryByProvince[province.code] = CachedEvProvincePayload(
                    stations = list,
                    publicationDate = parsed.publicationDate,
                    fetchedAtEpochMs = nowEpochMs
                )
            }

            cachePersistJob?.cancel()
            cachePersistJob = backgroundScope.launch {
                runCatching {
                    cacheManager.saveAllProvinces(
                        publicationDate = parsed.publicationDate,
                        stationsByProvince = parsed.stationsByProvince,
                        fetchedAtEpochMs = nowEpochMs,
                        priorityProvinceCode = normalizedCode
                    )
                }
            }

            val provinceStations = parsed.stationsByProvince[normalizedCode].orEmpty()
            EvStationsLoadResult(
                stations = provinceStations,
                publicationDate = parsed.publicationDate,
                loadedFromCache = false,
                isStaleFallback = false,
                fetchedAtEpochMs = nowEpochMs
            )
        } catch (networkError: Exception) {
            if (allowStaleFallback) {
                val inMemory = memoryByProvince[normalizedCode]
                if (inMemory != null) {
                    return EvStationsLoadResult(
                        stations = inMemory.stations,
                        publicationDate = inMemory.publicationDate,
                        loadedFromCache = true,
                        isStaleFallback = true,
                        fetchedAtEpochMs = inMemory.fetchedAtEpochMs
                    )
                }
                val stale = cacheManager.readProvinceAny(normalizedCode)
                if (stale != null) {
                    return EvStationsLoadResult(
                        stations = stale.stations,
                        publicationDate = stale.publicationDate,
                        loadedFromCache = true,
                        isStaleFallback = true,
                        fetchedAtEpochMs = stale.fetchedAtEpochMs
                    )
                }
            }
            throw networkError
        }
    }

    suspend fun fetchLiveReveStatuses(
        evseIds: List<String>,
        reveApiKey: String
    ): List<ReveEvseLiveStatus> = reveApiClient.fetchStationEvseStatuses(
        evseIds = evseIds,
        apiKey = reveApiKey
    )
}
