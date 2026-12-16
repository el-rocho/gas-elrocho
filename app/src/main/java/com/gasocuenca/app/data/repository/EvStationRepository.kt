package com.gasocuenca.app.data.repository

import com.gasocuenca.app.data.local.EvStationCacheManager
import com.gasocuenca.app.data.remote.MapaReveApiClient
import com.gasocuenca.app.data.remote.NapDgtApiClient
import com.gasocuenca.app.domain.model.EvStation
import com.gasocuenca.app.domain.model.ReveEvseLiveStatus
import com.gasocuenca.app.domain.model.SpanishProvince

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
    private val reveApiClient: MapaReveApiClient = MapaReveApiClient()
) {
    /**
     * Carga las electrolineras de la provincia seleccionada desde la caché diaria local (24h)
     * o descargando y particionando el feed oficial del NAP DGT / MITERD.
     */
    suspend fun loadStations(
        provinceCode: String = SpanishProvince.DEFAULT.code,
        forceRefresh: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
        allowStaleFallback: Boolean = true
    ): EvStationsLoadResult {
        val normalizedCode = SpanishProvince.fromCode(provinceCode).code

        if (!forceRefresh) {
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
            cacheManager.saveAllProvinces(
                publicationDate = parsed.publicationDate,
                stationsByProvince = parsed.stationsByProvince,
                fetchedAtEpochMs = nowEpochMs
            )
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
