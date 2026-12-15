package com.gasocuenca.app.data.repository

import com.gasocuenca.app.data.local.StationCacheManager
import com.gasocuenca.app.data.remote.MitecoApiClient
import com.gasocuenca.app.data.remote.MitecoStationParser
import com.gasocuenca.app.domain.model.GasStation

data class StationsLoadResult(
    val stations: List<GasStation>,
    val apiDate: String,
    val loadedFromCache: Boolean,
    val isStaleFallback: Boolean,
    val fetchedAtEpochMs: Long
)

class FuelStationRepository(
    private val apiClient: MitecoApiClient,
    private val cacheManager: StationCacheManager
) {
    /**
     * Carga las gasolineras de la provincia de Cuenca (código 16).
     * - Si [forceRefresh] es false y existe caché válida (<30 min), responde al instante desde disco.
     * - Si la caché expiró o se fuerza refresco, descarga de la API del Ministerio y actualiza la caché.
     * - Si falla la red pero existe una caché previa (aunque caducada), devuelve ese respaldo.
     */
    suspend fun loadStations(
        forceRefresh: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
        customEndpointUrl: String = "",
        customHeader: String = "",
        allowStaleFallback: Boolean = true
    ): StationsLoadResult {
        if (!forceRefresh) {
            val validCache = cacheManager.readIfValid(nowEpochMs)
            if (validCache != null) {
                val (fecha, stations) = MitecoStationParser.parseResponse(validCache.rawJson)
                return StationsLoadResult(
                    stations = stations,
                    apiDate = fecha,
                    loadedFromCache = true,
                    isStaleFallback = false,
                    fetchedAtEpochMs = validCache.fetchedAtEpochMs
                )
            }
        }

        return try {
            val rawJson = apiClient.fetchCuencaStationsRawJson(
                customEndpointUrl = customEndpointUrl,
                customHeader = customHeader
            )
            val (fecha, stations) = MitecoStationParser.parseResponse(rawJson)
            if (customEndpointUrl.isNotBlank() && stations.isEmpty()) {
                throw java.io.IOException(
                    "La API respondió pero no devolvió gasolineras con coordenadas y precios válidos."
                )
            }
            cacheManager.save(rawJson = rawJson, fetchedAtEpochMs = nowEpochMs)
            StationsLoadResult(
                stations = stations,
                apiDate = fecha,
                loadedFromCache = false,
                isStaleFallback = false,
                fetchedAtEpochMs = nowEpochMs
            )
        } catch (networkError: Exception) {
            if (allowStaleFallback) {
                val staleCache = cacheManager.readAny()
                if (staleCache != null) {
                    val (fecha, stations) = MitecoStationParser.parseResponse(staleCache.rawJson)
                    return StationsLoadResult(
                        stations = stations,
                        apiDate = fecha,
                        loadedFromCache = true,
                        isStaleFallback = true,
                        fetchedAtEpochMs = staleCache.fetchedAtEpochMs
                    )
                }
            }
            throw networkError
        }
    }
}
