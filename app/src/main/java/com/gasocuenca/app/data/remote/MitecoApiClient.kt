package com.gasocuenca.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class MitecoApiClient(
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val endpoints: List<String> = DEFAULT_CUENCA_ENDPOINTS
) {
    suspend fun fetchCuencaStationsRawJson(): String = withContext(Dispatchers.IO) {
        var lastError: IOException? = null

        for (endpoint in endpoints) {
            val request = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/json")
                .header("Accept-Language", "es-ES,es;q=0.9")
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) GasoCuenca/1.0"
                )
                .get()
                .build()

            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastError = IOException(
                            "Error HTTP ${response.code} al consultar la API del Ministerio"
                        )
                        return@use
                    }
                    val body = response.body?.string()
                    if (body.isNullOrBlank()) {
                        lastError = IOException("Respuesta vacía de la API del Ministerio")
                        return@use
                    }
                    return@withContext body
                }
            } catch (ioe: IOException) {
                lastError = ioe
            }
        }

        throw lastError ?: IOException("No se pudo conectar con la API del Ministerio")
    }

    companion object {
        const val PRIMARY_CUENCA_ENDPOINT =
            "https://energia.serviciosmin.gob.es/ServiciosRESTCarburantes/PreciosCarburantes/EstacionesTerrestres/FiltroProvincia/16"

        const val FALLBACK_CUENCA_ENDPOINT =
            "https://sedeaplicaciones.minetur.gob.es/ServiciosRESTCarburantes/PreciosCarburantes/EstacionesTerrestres/FiltroProvincia/16"

        val DEFAULT_CUENCA_ENDPOINTS = listOf(
            PRIMARY_CUENCA_ENDPOINT,
            FALLBACK_CUENCA_ENDPOINT
        )

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
