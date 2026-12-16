package com.gasocuenca.app.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Cliente HTTP para el feed oficial abierto de electrolineras del NAP DGT / MITERD (DATEX II v3).
 *
 * OkHttp negocia gzip de forma transparente (~2,5 MB comprimidos) y el parser SAX lee
 * directamente el stream descomprimido sin cargar los ~80 MB del XML en memoria.
 */
class NapDgtApiClient(
    private val client: OkHttpClient = defaultOkHttpClient(),
    private val endpointUrl: String = DEFAULT_NAP_ELECTROLINERAS_URL
) {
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

            BufferedInputStream(body.byteStream(), 32 * 1024).use { stream ->
                val parsed = NapDatexXmlParser.parseStream(stream)
                if (parsed.totalStations == 0) {
                    throw IOException("El feed del NAP DGT no devolvió electrolineras válidas.")
                }
                parsed
            }
        }
    }

    companion object {
        const val DEFAULT_NAP_ELECTROLINERAS_URL =
            "https://nap.dgt.es/datex2/v3/miterd/EnergyInfrastructureTablePublication/electrolineras.xml"

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }
}
