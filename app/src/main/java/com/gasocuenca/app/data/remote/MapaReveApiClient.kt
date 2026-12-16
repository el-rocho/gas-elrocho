package com.gasocuenca.app.data.remote

import com.gasocuenca.app.domain.model.ReveEvseAvailability
import com.gasocuenca.app.domain.model.ReveEvseLiveStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

@Serializable
private data class ReveEvseStatusDto(
    @SerialName("evse_id") val evseId: String = "",
    @SerialName("status") val status: String = "",
    @SerialName("last_status_updated") val lastStatusUpdated: String = ""
)

/**
 * Cliente opcional para complementar la ficha de una electrolinera con disponibilidad
 * en tiempo real desde la API Externa oficial de Mapa REVE (Red Eléctrica / MITECO).
 *
 * Requiere que el usuario configure su propia `x-api-key` gratuita de Mapa REVE en Ajustes.
 * Al consultarse bajo demanda solo para la estación abierta (máx. 4 conectores EVSE),
 * se respeta el límite de 5 peticiones/hora de la API.
 */
class MapaReveApiClient(
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val baseUrl: String = MAPA_REVE_BASE_URL
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun fetchStationEvseStatuses(
        evseIds: List<String>,
        apiKey: String
    ): List<ReveEvseLiveStatus> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            throw IOException("Configura tu API key de Mapa REVE en Filtros para consultar estado en vivo.")
        }

        val targetIds = evseIds
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_EVSE_QUERIES_PER_STATION)

        if (targetIds.isEmpty()) {
            throw IOException("Esta estación no tiene identificadores EVSE compatibles con Mapa REVE.")
        }

        val results = ArrayList<ReveEvseLiveStatus>(targetIds.size)
        for (evseId in targetIds) {
            val encodedId = URLEncoder.encode(evseId, "UTF-8").replace("+", "%20")
            val url = "${baseUrl.trimEnd('/')}/evses/$encodedId/status"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("x-api-key", cleanKey)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                when (response.code) {
                    200 -> {
                        val raw = response.body?.string().orEmpty()
                        val dto = runCatching {
                            json.decodeFromString(ReveEvseStatusDto.serializer(), raw)
                        }.getOrNull()
                        results.add(
                            ReveEvseLiveStatus(
                                evseId = dto?.evseId?.ifBlank { evseId } ?: evseId,
                                availability = ReveEvseAvailability.fromApiValue(dto?.status),
                                lastUpdated = dto?.lastStatusUpdated
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { NapDatexXmlParser.formatIsoDateCompact(it) }
                                    .orEmpty()
                            )
                        )
                    }
                    401, 403 -> throw IOException(
                        "API key de Mapa REVE no válida o sin permisos (HTTP ${response.code})."
                    )
                    429 -> throw IOException(
                        "Límite horario de Mapa REVE alcanzado (5 consultas/hora). Inténtalo en la próxima hora."
                    )
                    404 -> results.add(
                        ReveEvseLiveStatus(
                            evseId = evseId,
                            availability = ReveEvseAvailability.UNKNOWN
                        )
                    )
                    else -> throw IOException(
                        "Error HTTP ${response.code} al consultar Mapa REVE."
                    )
                }
            }
        }
        results
    }

    companion object {
        const val MAPA_REVE_BASE_URL = "https://www.mapareve.es/api/external/v1"
        const val MAPA_REVE_WEB_URL = "https://www.mapareve.es/mapa-puntos-recarga"
        const val MAX_EVSE_QUERIES_PER_STATION = 4

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
