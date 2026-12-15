package com.gasocuenca.app.data.repository

import com.gasocuenca.app.data.local.StationCacheManager
import com.gasocuenca.app.data.remote.MitecoApiClient
import com.gasocuenca.app.data.remote.MitecoStationParser
import com.gasocuenca.app.domain.model.GasStation
import com.gasocuenca.app.domain.model.SpanishProvince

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
     * Carga las gasolineras de la provincia seleccionada (por defecto Cuenca, código 16)
     * o de una API personalizada si está configurada.
     * - Si [forceRefresh] es false y existe caché válida (<30 min) para esa provincia/API, responde al instante.
     * - Si la caché expiró o se fuerza refresco, descarga de la API y actualiza la caché.
     * - Si falla la red pero existe una caché previa (aunque caducada), devuelve ese respaldo.
     */
    suspend fun loadStations(
        provinceCode: String = SpanishProvince.DEFAULT.code,
        forceRefresh: Boolean = false,
        nowEpochMs: Long = System.currentTimeMillis(),
        customEndpointUrl: String = "",
        customHeader: String = "",
        allowStaleFallback: Boolean = true
    ): StationsLoadResult {
        val cleanCustomUrl = customEndpointUrl.trim()
        val normalizedProvinceCode = SpanishProvince.fromCode(provinceCode).code
        val cacheKey = if (cleanCustomUrl.isNotEmpty()) {
            StationCacheManager.cacheKeyForCustomUrl(cleanCustomUrl)
        } else {
            StationCacheManager.cacheKeyForProvince(normalizedProvinceCode)
        }

        if (!forceRefresh) {
            val validCache = cacheManager.readIfValid(
                cacheKey = cacheKey,
                nowEpochMs = nowEpochMs
            )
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
            val rawJson = apiClient.fetchStationsRawJson(
                provinceCode = normalizedProvinceCode,
                customEndpointUrl = cleanCustomUrl,
                customHeader = customHeader
            )
            val (fecha, stations) = MitecoStationParser.parseResponse(rawJson)
            if (cleanCustomUrl.isNotBlank() && stations.isEmpty()) {
                throw java.io.IOException(
                    "La API respondió pero no devolvió gasolineras con coordenadas y precios válidos."
                )
            }
            cacheManager.save(
                rawJson = rawJson,
                cacheKey = cacheKey,
                fetchedAtEpochMs = nowEpochMs
            )
            StationsLoadResult(
                stations = stations,
                apiDate = fecha,
                loadedFromCache = false,
                isStaleFallback = false,
                fetchedAtEpochMs = nowEpochMs
            )
        } catch (networkError: Exception) {
            if (allowStaleFallback) {
                val staleCache = cacheManager.readAny(cacheKey = cacheKey)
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
