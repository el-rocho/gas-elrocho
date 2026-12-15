package com.gasocuenca.app.data.remote

import com.gasocuenca.app.domain.model.SpanishProvince
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class MitecoApiClient(
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val overrideEndpoints: List<String>? = null
) {
    suspend fun fetchStationsRawJson(
        provinceCode: String = SpanishProvince.DEFAULT.code,
        customEndpointUrl: String = "",
        customHeader: String = ""
    ): String = withContext(Dispatchers.IO) {
        val trimmedCustomUrl = customEndpointUrl.trim()
        val isCustom = trimmedCustomUrl.isNotEmpty()
        val targetEndpoints = if (isCustom) {
            if (!isValidEndpointUrl(trimmedCustomUrl)) {
                throw IOException("URL de API no válida. Debe empezar por https:// o http://")
            }
            listOf(trimmedCustomUrl)
        } else {
            overrideEndpoints ?: endpointsForProvince(provinceCode)
        }

        val optionalHeader = if (isCustom) parseOptionalHeader(customHeader) else null
        var lastError: IOException? = null

        for (endpoint in targetEndpoints) {
            val requestBuilder = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
                .header("Accept-Language", "es-ES,es;q=0.9")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) gas-elrocho/1.1"
                )
                .get()

            if (optionalHeader != null) {
                try {
                    requestBuilder.header(optionalHeader.first, optionalHeader.second)
                } catch (iae: IllegalArgumentException) {
                    throw IOException("Cabecera HTTP no válida: ${iae.message}", iae)
                }
            }

            val request = requestBuilder.build()

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val sourceName = if (isCustom) "la API personalizada" else "la API del Ministerio"
                        lastError = IOException(
                            "Error HTTP ${response.code} al consultar $sourceName"
                        )
                        return@use
                    }
                    val body = response.body?.string()
                    if (body.isNullOrBlank()) {
                        val sourceName = if (isCustom) "la API personalizada" else "la API del Ministerio"
                        lastError = IOException("Respuesta vacía de $sourceName")
                        return@use
                    }
                    return@withContext body
                }
            } catch (ioe: IOException) {
                lastError = ioe
            }
        }

        throw lastError ?: IOException(
            if (isCustom) {
                "No se pudo conectar con la API personalizada"
            } else {
                "No se pudo conectar con la API del Ministerio"
            }
        )
    }

    companion object {
        const val PRIMARY_PROVINCE_BASE_URL =
            "https://energia.serviciosmin.gob.es/ServiciosRESTCarburantes/PreciosCarburantes/EstacionesTerrestres/FiltroProvincia/"

        const val FALLBACK_PROVINCE_BASE_URL =
            "https://sedeaplicaciones.minetur.gob.es/ServiciosRESTCarburantes/PreciosCarburantes/EstacionesTerrestres/FiltroProvincia/"

        const val PRIMARY_CUENCA_ENDPOINT =
            "${PRIMARY_PROVINCE_BASE_URL}16"

        const val FALLBACK_CUENCA_ENDPOINT =
            "${FALLBACK_PROVINCE_BASE_URL}16"

        val DEFAULT_CUENCA_ENDPOINTS = listOf(
            PRIMARY_CUENCA_ENDPOINT,
            FALLBACK_CUENCA_ENDPOINT
        )

        fun normalizeProvinceCode(provinceCode: String): String =
            SpanishProvince.fromCode(provinceCode).code

        fun primaryEndpointForProvince(provinceCode: String): String =
            "$PRIMARY_PROVINCE_BASE_URL${normalizeProvinceCode(provinceCode)}"

        fun fallbackEndpointForProvince(provinceCode: String): String =
            "$FALLBACK_PROVINCE_BASE_URL${normalizeProvinceCode(provinceCode)}"

        fun endpointsForProvince(provinceCode: String): List<String> = listOf(
            primaryEndpointForProvince(provinceCode),
            fallbackEndpointForProvince(provinceCode)
        )

        fun isValidEndpointUrl(rawUrl: String): Boolean {
            val httpUrl = rawUrl.trim().toHttpUrlOrNull() ?: return false
            return httpUrl.scheme == "https" || httpUrl.scheme == "http"
        }

        /**
         * Acepta formato "Nombre-Cabecera: Valor" (p. ej. "X-API-Key: abc123")
         * o un token directo, que se envía como "Authorization: Bearer <token>".
         */
        fun parseOptionalHeader(rawHeader: String): Pair<String, String>? {
            val trimmed = rawHeader.trim()
            if (trimmed.isEmpty()) return null
            val colonIndex = trimmed.indexOf(':')
            return if (colonIndex > 0) {
                val name = trimmed.substring(0, colonIndex).trim()
                val value = trimmed.substring(colonIndex + 1).trim()
                if (name.isNotEmpty() && value.isNotEmpty()) name to value else null
            } else {
                "Authorization" to "Bearer $trimmed"
            }
        }

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
