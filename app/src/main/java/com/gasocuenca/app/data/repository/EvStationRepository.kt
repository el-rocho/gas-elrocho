package com.gasocuenca.app.data.repository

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

data class EvStationsLoadResult(
    val stations: List<EvStation>,
    val publicationDate: String,
    val loadedFromCache: Boolean,
    val isStaleFallback: Boolean,
    val fetchedAtEpochMs: Long
)

private data class MemoryEvSnapshot(
    val stationsByProvince: Map<String, List<EvStation>>,
    val publicationDate: String,
    val fetchedAtEpochMs: Long
)

class EvStationRepository(
    private val napApiClient: NapDgtApiClient,
    private val cacheManager: EvStationCacheManager,
    private val reveApiClient: MapaReveApiClient = MapaReveApiClient(),
    private val backgroundScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    @Volatile
    private var memorySnapshot: MemoryEvSnapshot? = null
    private var cachePersistJob: Job? = null

    /**
     * Carga las electrolineras de la provincia seleccionada:
     * 1. Si hay snapshot reciente en memoria (<24h) y no se fuerza refresco, responde en 0 ms.
     * 2. Si existe caché válida en disco (<24h), lee solo el JSON de la provincia activa (~20 ms).
     * 3. Si caducó o se fuerza refresco, descarga y parsea en streaming el feed oficial del NAP DGT,
     *    devuelve al instante la provincia solicitada a la UI y guarda las 52 provincias en disco
     *    de forma asíncrona en segundo plano sin bloquear la pantalla.
     */
    suspend fun loadStations(
        provinceCode: String = SpanishProvince.DEFAULT.code,
        forceRefresh: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
        allowStaleFallback: Boolean = true
    ): EvStationsLoadResult {
        val normalizedCode = SpanishProvince.fromCode(provinceCode).code

        if (!forceRefresh) {
            val snapshot = memorySnapshot
            if (snapshot != null && (nowEpochMs - snapshot.fetchedAtEpochMs) in 0..EvStationCacheManager.DEFAULT_CACHE_TTL_MS) {
                return EvStationsLoadResult(
                    stations = snapshot.stationsByProvince[normalizedCode].orEmpty(),
                    publicationDate = snapshot.publicationDate,
                    loadedFromCache = true,
                    isStaleFallback = false,
                    fetchedAtEpochMs = snapshot.fetchedAtEpochMs
                )
            }

            val validCache = cacheManager.readProvinceIfValid(
                provinceCode = normalizedCode,
                nowEpochMs = nowEpochMs
            )
            if (validCache != null) {
                return EvStationsLoadResult(
                    stations = validCache.stations,
                    publicationDate = validCache.publicationDate,
                    loadedFromCache = true,
                    isStaleFallback = false,
                    fetchedAtEpochMs = validCache.fetchedAtEpochMs
                )
            }
        }

        return try {
            val parsed = napApiClient.fetchAndParseAllSpain()
            memorySnapshot = MemoryEvSnapshot(
                stationsByProvince = parsed.stationsByProvince,
                publicationDate = parsed.publicationDate,
                fetchedAtEpochMs = nowEpochMs
            )

            // Guardamos la caché particionada de las 52 provincias en segundo plano
            // para no bloquear el renderizado de la provincia activa en la UI.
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
                val snapshot = memorySnapshot
                if (snapshot != null) {
                    return EvStationsLoadResult(
                        stations = snapshot.stationsByProvince[normalizedCode].orEmpty(),
                        publicationDate = snapshot.publicationDate,
                        loadedFromCache = true,
                        isStaleFallback = true,
                        fetchedAtEpochMs = snapshot.fetchedAtEpochMs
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
