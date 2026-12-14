package com.gasocuenca.app.data.remote

import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.GasStation
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class MitecoResponseDto(
    @SerialName("Fecha") val fecha: String = "",
    @SerialName("ListaEESSPrecio") val stations: List<MitecoStationDto> = emptyList(),
    @SerialName("Nota") val nota: String = "",
    @SerialName("ResultadoConsulta") val result: String = ""
)

@Serializable
data class MitecoStationDto(
    @SerialName("IDEESS") val id: String = "",
    @SerialName("Rótulo") val brand: String = "",
    @SerialName("Dirección") val address: String = "",
    @SerialName("Localidad") val locality: String = "",
    @SerialName("Municipio") val municipality: String = "",
    @SerialName("C.P.") val postalCode: String = "",
    @SerialName("Horario") val schedule: String = "",
    @SerialName("Latitud") val latitude: String = "",
    @SerialName("Longitud (WGS84)") val longitude: String = "",
    @SerialName("Tipo Venta") val saleType: String = "",
    @SerialName("Precio Gasolina 95 E5") val priceGasolina95E5: String = "",
    @SerialName("Precio Gasolina 98 E5") val priceGasolina98E5: String = "",
    @SerialName("Precio Gasoleo A") val priceGasoleoA: String = "",
    @SerialName("Precio Gasoleo Premium") val priceGasoleoPremium: String = "",
    @SerialName("Precio Gasolina 95 E10") val priceGasolina95E10: String = "",
    @SerialName("Precio Gasolina 95 E5 Premium") val priceGasolina95E5Premium: String = "",
    @SerialName("Precio Gasolina 98 E10") val priceGasolina98E10: String = "",
    @SerialName("Precio Gasoleo B") val priceGasoleoB: String = "",
    @SerialName("Precio Diésel Renovable") val priceDieselRenovable: String = "",
    @SerialName("Precio Adblue") val priceAdblue: String = "",
    @SerialName("Precio Gases licuados del petróleo") val priceGlp: String = "",
    @SerialName("Precio Gas Natural Comprimido") val priceGnc: String = ""
)

object MitecoStationParser {

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parseResponse(rawJson: String): Pair<String, List<GasStation>> {
        val dto = json.decodeFromString<MitecoResponseDto>(rawJson)
        val cleanStations = dto.stations.mapNotNull { it.toDomainOrNull() }
        return dto.fecha.trim() to cleanStations
    }

    /**
     * Convierte números en formato español con coma decimal ("1,549", "-2,1374") a Double.
     */
    fun parseSpanishDecimal(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val normalized = raw.trim().replace(",", ".")
        val value = normalized.toDoubleOrNull() ?: return null
        return value.takeIf { it.isFinite() }
    }

    fun parsePositivePrice(raw: String?): Double? {
        val value = parseSpanishDecimal(raw) ?: return null
        return value.takeIf { it > 0.0 }
    }

    fun is24HourSchedule(schedule: String): Boolean {
        val upper = schedule.uppercase()
        return upper.contains("24H") ||
            upper.contains("24 H") ||
            upper.contains("24 HORAS") ||
            upper.contains("00:00-24:00")
    }

    fun MitecoStationDto.toDomainOrNull(): GasStation? {
        val lat = parseSpanishDecimal(latitude) ?: return null
        val lon = parseSpanishDecimal(longitude) ?: return null

        // Descartar coordenadas inválidas, (0,0) o fuera de rango geográfico español
        if (lat == 0.0 && lon == 0.0) return null
        if (lat !in 27.0..45.0 || lon !in -19.0..5.0) return null

        val primaryPrices = buildMap {
            parsePositivePrice(priceGasolina95E5)?.let { put(FuelType.GASOLINA_95_E5, it) }
            parsePositivePrice(priceGasolina98E5)?.let { put(FuelType.GASOLINA_98_E5, it) }
            parsePositivePrice(priceGasoleoA)?.let { put(FuelType.GASOLEO_A, it) }
            parsePositivePrice(priceGasoleoPremium)?.let { put(FuelType.GASOLEO_PREMIUM, it) }
        }

        val extras = buildMap {
            parsePositivePrice(priceGasolina95E5Premium)?.let { put("Gasolina 95 E5 Premium", it) }
            parsePositivePrice(priceGasolina95E10)?.let { put("Gasolina 95 E10", it) }
            parsePositivePrice(priceGasolina98E10)?.let { put("Gasolina 98 E10", it) }
            parsePositivePrice(priceGasoleoB)?.let { put("Gasóleo B", it) }
            parsePositivePrice(priceDieselRenovable)?.let { put("Diésel Renovable", it) }
            parsePositivePrice(priceAdblue)?.let { put("AdBlue", it) }
            parsePositivePrice(priceGlp)?.let { put("GLP", it) }
            parsePositivePrice(priceGnc)?.let { put("GNC", it) }
        }

        val cleanSaleType = saleType.trim().uppercase().ifBlank { "P" }
        val cleanSchedule = normalizeSpaces(schedule)
        val cleanBrand = normalizeSpaces(brand)
        val stationId = id.trim().ifBlank { "${lat}_${lon}_${cleanBrand}" }

        return GasStation(
            id = stationId,
            brand = cleanBrand,
            address = normalizeSpaces(address),
            locality = normalizeSpaces(locality),
            municipality = normalizeSpaces(municipality),
            postalCode = postalCode.trim(),
            schedule = cleanSchedule,
            is24Hours = is24HourSchedule(cleanSchedule),
            latitude = lat,
            longitude = lon,
            saleType = cleanSaleType,
            isRestricted = cleanSaleType == "R",
            prices = primaryPrices,
            extraPrices = extras
        )
    }

    private fun normalizeSpaces(value: String): String =
        value.trim().replace(Regex("\\s+"), " ")
}
