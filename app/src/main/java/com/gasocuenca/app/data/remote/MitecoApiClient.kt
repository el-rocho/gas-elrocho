package com.gasocuenca.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class MitecoApiClient(
    private val client: OkHttpClient = defaultOkHttpClient()
) {
    suspend fun fetchCuencaStationsRawJson(): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(CUENCA_ENDPOINT)
            .header("Accept", "application/json")
            .header("User-Agent", "GasoCuenca/1.0 (Android)")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Error HTTP ${response.code} al consultar la API del Ministerio")
            }
            val body = response.body?.string()
            if (body.isNullOrBlank()) {
                throw IOException("Respuesta vacía de la API del Ministerio")
            }
            body
        }
    }

    companion object {
        const val CUENCA_ENDPOINT =
            "https://sedeaplicaciones.minetur.gob.es/ServiciosRESTCarburantes/PreciosCarburantes/EstacionesTerrestres/FiltroProvincia/16"

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
