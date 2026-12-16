package com.gasocuenca.app.data.remote

import com.gasocuenca.app.domain.model.EvStation
import com.gasocuenca.app.domain.model.SpanishProvince
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit

@Serializable
data class EvProvinceMirrorPayload(
    val publicationDate: String = "",
    val generatedAtUtc: String = "",
    val provinceCode: String = "",
    val stations: List<EvStation> = emptyList()
)

/**
 * Cliente HTTP para electrolineras del NAP DGT / MITERD con estrategia en dos niveles:
 *
 * 1. Ruta rápida por provincia (<0,5 s, ~5-110 KB): descarga el JSON compacto ya particionado
 *    diariamente por GitHub Actions desde la rama `ev-data` del propio repositorio.
 * 2. Fallback directo oficial: si el mirror no está disponible o lleva >48 h sin actualizarse,
 *    descarga y parsea en streaming el XML oficial completo desde `nap.dgt.es`.
 */
class NapDgtApiClient(
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val fastMirrorClient: OkHttpClient = defaultFastMirrorClient(),
    private val mirrorBaseUrl: String = DEFAULT_PROVINCE_MIRROR_BASE_URL,
    private val endpointUrl: String = DEFAULT_NAP_ELECTROLINERAS_URL
) {
    suspend fun fetchProvinceFastJson(
        provinceCode: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): EvProvinceMirrorPayload = withContext(Dispatchers.IO) {
        val code = SpanishProvince.fromCode(provinceCode).code
        val url = "${mirrorBaseUrl.trimEnd('/')}/$code.json"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "gas-elrocho/1.2 (Android)")
            .get()
            .build()

        fastMirrorClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Mirror por provincia no disponible (HTTP ${response.code})")
            }
            val body = response.body?.string()
                ?.takeIf { it.isNotBlank() }
                ?: throw IOException("Respuesta vacía del mirror de electrolineras")

            val payload = parseProvinceMirrorJson(body)
            if (!isMirrorFresh(payload.generatedAtUtc, nowEpochMs = nowEpochMs)) {
                throw IOException("El mirror de electrolineras lleva más de 48 h sin actualizarse")
            }
            payload
        }
    }

    suspend fun fetchAndParseAllSpain(): NapParseResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(endpointUrl)
            .header("Accept", "application/xml, text/xml")
            .header("Accept-Language", "es-ES,es;q=0.9")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) gas-elrocho/1.2"
            )
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException(
                    "Error HTTP ${response.code} al consultar el NAP DGT (electrolineras)"
                )
            }
            val body = response.body
                ?: throw IOException("Respuesta vacía del NAP DGT (electrolineras)")

            BufferedInputStream(body.byteStream(), 64 * 1024).use { stream ->
                val parsed = NapDatexXmlParser.parseStream(stream)
                if (parsed.totalStations == 0) {
                    throw IOException("El feed del NAP DGT no devolvió electrolineras válidas.")
                }
                parsed
            }
        }
    }

    companion object {
        const val DEFAULT_PROVINCE_MIRROR_BASE_URL =
            "https://raw.githubusercontent.com/el-rocho/gas-elrocho/ev-data/provinces"

        const val DEFAULT_NAP_ELECTROLINERAS_URL =
            "https://nap.dgt.es/datex2/v3/miterd/EnergyInfrastructureTablePublication/electrolineras.xml"

        const val MAX_MIRROR_AGE_MS: Long = 48L * 60L * 60L * 1000L // 48 horas

        private val mirrorJson = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        fun parseProvinceMirrorJson(rawJson: String): EvProvinceMirrorPayload =
            mirrorJson.decodeFromString(EvProvinceMirrorPayload.serializer(), rawJson)

        fun isMirrorFresh(
            generatedAtUtc: String,
            nowEpochMs: Long = System.currentTimeMillis(),
            maxAgeMs: Long = MAX_MIRROR_AGE_MS
        ): Boolean {
            val trimmed = generatedAtUtc.trim()
            if (trimmed.isEmpty()) return true
            val generatedMs = runCatching { Instant.parse(trimmed).toEpochMilli() }.getOrNull()
                ?: return true
            val ageMs = nowEpochMs - generatedMs
            // Permite pequeños desfases de reloj del móvil hasta 2h en el futuro
            return ageMs <= maxAgeMs && ageMs >= -(2L * 60L * 60L * 1000L)
        }

        fun defaultFastMirrorClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
