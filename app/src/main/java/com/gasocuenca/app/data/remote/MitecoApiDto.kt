package com.gasocuenca.app.data.remote

import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.GasStation
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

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
        val root = json.parseToJsonElement(rawJson)

        // 1. Formato oficial MITECO (o mirrors/proxies compatibles con ListaEESSPrecio)
        if (root is JsonObject && root.containsKey("ListaEESSPrecio")) {
            val dto = json.decodeFromJsonElement(MitecoResponseDto.serializer(), root)
            val cleanStations = dto.stations.mapNotNull { it.toDomainOrNull() }
            return dto.fecha.trim() to cleanStations
        }

        // 2. Formato genérico para APIs alternativas (array raíz o claves stations/data/results/items)
        val (genericDate, rawArray) = when (root) {
            is JsonArray -> "" to root
            is JsonObject -> {
                val dateValue = root.firstStringValue(
                    "fecha", "date", "updatedAt", "updated_at", "lastUpdated", "timestamp"
                )
                val array = listOf("stations", "data", "results", "items", "estaciones", "records")
                    .firstNotNullOfOrNull { key -> root.findKeyIgnoreCase(key) as? JsonArray }
                    ?: throw IllegalArgumentException(
                        "Formato JSON no reconocido. Se esperaba ListaEESSPrecio (MITECO) o una lista de gasolineras."
                    )
                dateValue to array
            }
            else -> throw IllegalArgumentException("La respuesta de la API no es un JSON válido.")
        }

        val cleanStations = rawArray.mapNotNull { element ->
            (element as? JsonObject)?.toGenericStationOrNull()
        }
        return genericDate to cleanStations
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

    private fun JsonObject.toGenericStationOrNull(): GasStation? {
        val lat = parseSpanishDecimal(
            firstStringValue("latitud", "latitude", "lat")
        ) ?: return null
        val lon = parseSpanishDecimal(
            firstStringValue("longitud (wgs84)", "longitud", "longitude", "lon", "lng")
        ) ?: return null

        if (lat == 0.0 && lon == 0.0) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null

        val priceContainer = listOf("prices", "precios", "fuels", "combustibles")
            .firstNotNullOfOrNull { key -> findKeyIgnoreCase(key) as? JsonObject }

        fun findFuelPrice(vararg keys: String): Double? {
            val fromNested = priceContainer?.firstStringValue(*keys)
            val raw = fromNested?.takeIf { it.isNotBlank() } ?: firstStringValue(*keys)
            return parsePositivePrice(raw)
        }

        val primaryPrices = buildMap {
            findFuelPrice(
                "precio gasolina 95 e5", "gasolina95", "gasolina_95", "gasolina_95_e5",
                "sp95", "e5", "petrol95", "unleaded95", "95"
            )?.let { put(FuelType.GASOLINA_95_E5, it) }

            findFuelPrice(
                "precio gasolina 98 e5", "gasolina98", "gasolina_98", "gasolina_98_e5",
                "sp98", "petrol98", "unleaded98", "98"
            )?.let { put(FuelType.GASOLINA_98_E5, it) }

            findFuelPrice(
                "precio gasoleo a", "gasoleoa", "gasoleo_a", "diesel", "diesel_a", "b7", "gasoil"
            )?.let { put(FuelType.GASOLEO_A, it) }

            findFuelPrice(
                "precio gasoleo premium", "gasoleopremium", "gasoleo_premium",
                "diesel_premium", "dieselpremium", "diesel+", "b7_premium"
            )?.let { put(FuelType.GASOLEO_PREMIUM, it) }
        }

        if (primaryPrices.isEmpty()) return null

        val cleanBrand = normalizeSpaces(
            firstStringValue("rótulo", "rotulo", "brand", "name", "nombre", "operator")
        )
        val cleanAddress = normalizeSpaces(
            firstStringValue("dirección", "direccion", "address", "street")
        )
        val cleanLocality = normalizeSpaces(
            firstStringValue("localidad", "locality", "city", "town")
        )
        val cleanMunicipality = normalizeSpaces(
            firstStringValue("municipio", "municipality", "city", "province")
        )
        val cleanPostalCode = firstStringValue("c.p.", "cp", "postal_code", "postalCode", "zip").trim()
        val cleanSchedule = normalizeSpaces(
            firstStringValue("horario", "schedule", "hours", "opening_hours", "openingHours")
        )
        val rawSaleType = firstStringValue("tipo venta", "sale_type", "saleType", "access")
            .trim()
            .uppercase()
        val isRestricted = rawSaleType == "R" || rawSaleType == "RESTRICTED" || rawSaleType == "PRIVATE"
        val cleanSaleType = if (isRestricted) "R" else "P"
        val stationId = firstStringValue("ideess", "id", "station_id", "stationId")
            .trim()
            .ifBlank { "${lat}_${lon}_${cleanBrand}" }

        return GasStation(
            id = stationId,
            brand = cleanBrand,
            address = cleanAddress,
            locality = cleanLocality,
            municipality = cleanMunicipality,
            postalCode = cleanPostalCode,
            schedule = cleanSchedule,
            is24Hours = is24HourSchedule(cleanSchedule),
            latitude = lat,
            longitude = lon,
            saleType = cleanSaleType,
            isRestricted = isRestricted,
            prices = primaryPrices
        )
    }

    private fun JsonObject.findKeyIgnoreCase(targetKey: String) =
        entries.firstOrNull { (k, _) -> k.equals(targetKey, ignoreCase = true) }?.value

    private fun JsonObject.firstStringValue(vararg candidateKeys: String): String {
        for (key in candidateKeys) {
            val value = findKeyIgnoreCase(key) as? JsonPrimitive ?: continue
            val text = value.contentOrNull?.trim()
            if (!text.isNullOrEmpty() && !text.equals("null", ignoreCase = true)) {
                return text
            }
        }
        return ""
    }

    private fun normalizeSpaces(value: String): String =
        value.trim().replace(Regex("\\s+"), " ")
}
