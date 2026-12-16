package com.gasocuenca.app.data.remote

import com.gasocuenca.app.domain.model.EvAuthMethod
import com.gasocuenca.app.domain.model.EvConnectorGroup
import com.gasocuenca.app.domain.model.EvConnectorType
import com.gasocuenca.app.domain.model.EvStation
import com.gasocuenca.app.domain.model.SpanishProvince
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.InputStream
import javax.xml.parsers.SAXParserFactory
import kotlin.math.roundToInt

data class NapParseResult(
    val publicationDate: String,
    val stationsByProvince: Map<String, List<EvStation>>
) {
    val totalStations: Int
        get() = stationsByProvince.values.sumOf { it.size }
}

/**
 * Parser XML en streaming (SAX) para el feed oficial DATEX II v3 del NAP DGT / MITERD
 * (EnergyInfrastructureTablePublication / electrolineras.xml).
 *
 * El fichero descomprimido supera los 80 MB; procesarlo en streaming garantiza un uso
 * reducido de memoria y compatibilidad tanto en Android como en tests JVM.
 */
object NapDatexXmlParser {

    fun parseStream(inputStream: InputStream): NapParseResult {
        val factory = SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val parser = factory.newSAXParser()
        val handler = DatexHandler()
        parser.parse(inputStream, handler)
        return NapParseResult(
            publicationDate = formatIsoDateCompact(handler.publicationTime),
            stationsByProvince = handler.byProvince.mapValues { (_, list) -> list.toList() }
        )
    }

    internal fun formatIsoDateCompact(rawIso: String): String {
        val trimmed = rawIso.trim()
        if (trimmed.length < 10) return trimmed
        val datePart = trimmed.substring(0, 10)
        val parts = datePart.split("-")
        if (parts.size != 3) return trimmed
        val formattedDate = "${parts[2]}/${parts[1]}/${parts[0]}"
        val timePart = if (trimmed.length >= 16 && trimmed[10] == 'T') {
            " ${trimmed.substring(11, 16)}"
        } else {
            ""
        }
        return "$formattedDate$timePart"
    }

    internal fun resolveProvinceCode(postcode: String, provinceName: String): String? {
        val digits = postcode.filter { it.isDigit() }
        if (digits.length in 4..5) {
            val padded = digits.padStart(5, '0')
            val prefix = padded.substring(0, 2)
            val prefixInt = prefix.toIntOrNull()
            if (prefixInt != null && prefixInt in 1..52) {
                return prefix
            }
        }
        if (provinceName.isBlank()) return null
        val normalized = SpanishProvince.normalizeForSearch(provinceName)
        val directMatch = SpanishProvince.ALL.firstOrNull { province ->
            val pNorm = SpanishProvince.normalizeForSearch(province.name)
            pNorm == normalized || pNorm.contains(normalized) || normalized.contains(pNorm)
        }
        if (directMatch != null) return directMatch.code

        // Soporta nombres bilingües con "/" (p. ej. "Valencia/València", "Araba/Álava")
        if (provinceName.contains("/")) {
            val slashParts = provinceName.split("/").map { it.trim() }.filter { it.isNotEmpty() }
            for (part in slashParts) {
                val partNorm = SpanishProvince.normalizeForSearch(part)
                SpanishProvince.ALL.firstOrNull { province ->
                    val pNorm = SpanishProvince.normalizeForSearch(province.name)
                    pNorm == partNorm || pNorm.contains(partNorm) || province.matchesQuery(partNorm)
                }?.let { return it.code }
            }
        }

        // Soporta nombres invertidos oficiales tipo "Balears, Illes", "Coruña, A", "Rioja, La"
        if (provinceName.contains(",")) {
            val parts = provinceName.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size == 2) {
                val reordered = SpanishProvince.normalizeForSearch("${parts[1]} ${parts[0]}")
                SpanishProvince.ALL.firstOrNull { province ->
                    SpanishProvince.normalizeForSearch(province.name) == reordered ||
                        province.matchesQuery(reordered)
                }?.let { return it.code }
            }
        }

        return SpanishProvince.ALL.firstOrNull { it.matchesQuery(normalized) }?.code
    }

    private data class RawConnector(
        val type: EvConnectorType,
        val powerKw: Double,
        val isDc: Boolean,
        val voltage: Int?,
        val maxCurrent: Int?
    )

    private class DatexHandler : DefaultHandler() {
        var publicationTime: String = ""
        val byProvince = LinkedHashMap<String, MutableList<EvStation>>()

        private val textBuffer = StringBuilder()
        private var captureText = false

        private var inSite = false
        private var inOperator = false
        private var inAddress = false
        private var inOperatingHours = false
        private var inRefillPoint = false
        private var inConnector = false
        private var inSiteName = false
        private var inOperatorName = false
        private var inRefillPointName = false

        private var siteId = ""
        private var siteName = ""
        private var operatorName = ""
        private var address = ""
        private var municipality = ""
        private var provinceText = ""
        private var postcode = ""
        private var scheduleLabel = ""
        private var operatingHoursId = ""
        private var lastUpdated = ""
        private var lat: Double? = null
        private var lon: Double? = null
        private val authMethods = LinkedHashSet<EvAuthMethod>()
        private val evseIds = LinkedHashSet<String>()
        private val rawConnectors = ArrayList<RawConnector>()

        // Estado del conector actual
        private var connTypeRaw = ""
        private var connModeRaw = ""
        private var connPowerWatts: Double? = null
        private var connVoltage: Int? = null
        private var connMaxCurrent: Int? = null

        override fun startElement(
            uri: String?,
            localName: String?,
            qName: String?,
            attributes: Attributes?
        ) {
            val name = localName?.takeIf { it.isNotEmpty() } ?: stripPrefix(qName.orEmpty())
            textBuffer.setLength(0)

            when (name) {
                "publicationTime" -> captureText = true
                "energyInfrastructureSite" -> {
                    inSite = true
                    resetSite()
                    siteId = attributes?.getValue("id").orEmpty().trim()
                }
                "operator" -> if (inSite) inOperator = true
                "address" -> if (inSite) inAddress = true
                "operatingHours" -> if (inSite) {
                    inOperatingHours = true
                    operatingHoursId = attributes?.getValue("id").orEmpty().trim()
                }
                "refillPoint" -> if (inSite) inRefillPoint = true
                "connector" -> if (inRefillPoint) {
                    inConnector = true
                    connTypeRaw = ""
                    connModeRaw = ""
                    connPowerWatts = null
                    connVoltage = null
                    connMaxCurrent = null
                }
                "name" -> if (inSite) {
                    when {
                        inRefillPoint -> inRefillPointName = true
                        inOperator -> inOperatorName = true
                        !inAddress && !inOperatingHours -> inSiteName = true
                    }
                }
                "value", "postcode", "label", "lastUpdated", "latitude", "longitude",
                "authenticationAndIdentificationMethods", "connectorType", "chargingMode",
                "maxPowerAtSocket", "voltage", "maximumCurrent" -> {
                    if (inSite) captureText = true
                }
            }
        }

        override fun characters(ch: CharArray?, start: Int, length: Int) {
            if (captureText && ch != null) {
                textBuffer.append(ch, start, length)
            }
        }

        override fun endElement(uri: String?, localName: String?, qName: String?) {
            val name = localName?.takeIf { it.isNotEmpty() } ?: stripPrefix(qName.orEmpty())
            val text = if (captureText) textBuffer.toString().trim() else ""
            captureText = false

            when (name) {
                "publicationTime" -> if (text.isNotEmpty()) publicationTime = text
                "name" -> {
                    inSiteName = false
                    inOperatorName = false
                    inRefillPointName = false
                }
                "value" -> if (inSite && text.isNotEmpty()) {
                    when {
                        inRefillPointName -> {
                            if (text.contains("*")) {
                                evseIds.add(text)
                            }
                        }
                        inOperatorName -> if (operatorName.isEmpty()) operatorName = normalizeSpaces(text)
                        inSiteName -> if (siteName.isEmpty()) siteName = normalizeSpaces(text)
                        inAddress -> parseAddressLine(text)
                    }
                }
                "postcode" -> if (inAddress && text.isNotEmpty()) postcode = text
                "label" -> if (inOperatingHours && text.isNotEmpty()) scheduleLabel = normalizeSpaces(text)
                "lastUpdated" -> if (inSite && !inRefillPoint && text.isNotEmpty()) lastUpdated = text
                "latitude" -> if (inSite) lat = text.replace(",", ".").toDoubleOrNull()
                "longitude" -> if (inSite) lon = text.replace(",", ".").toDoubleOrNull()
                "authenticationAndIdentificationMethods" -> if (inSite && text.isNotEmpty()) {
                    EvAuthMethod.fromDatexRaw(text)?.let { authMethods.add(it) }
                }
                "connectorType" -> if (inConnector) connTypeRaw = text
                "chargingMode" -> if (inConnector) connModeRaw = text
                "maxPowerAtSocket" -> if (inConnector) {
                    connPowerWatts = text.replace(",", ".").toDoubleOrNull()
                }
                "voltage" -> if (inConnector) {
                    connVoltage = text.replace(",", ".").toDoubleOrNull()?.roundToInt()
                }
                "maximumCurrent" -> if (inConnector) {
                    connMaxCurrent = text.replace(",", ".").toDoubleOrNull()?.roundToInt()
                }
                "connector" -> if (inConnector) {
                    finalizeConnector()
                    inConnector = false
                }
                "refillPoint" -> inRefillPoint = false
                "operatingHours" -> inOperatingHours = false
                "address" -> inAddress = false
                "operator" -> inOperator = false
                "energyInfrastructureSite" -> {
                    finalizeSite()
                    inSite = false
                }
            }
        }

        private fun parseAddressLine(line: String) {
            val lower = line.lowercase()
            when {
                lower.startsWith("dirección:") || lower.startsWith("direccion:") -> {
                    address = normalizeSpaces(line.substringAfter(":"))
                }
                lower.startsWith("municipio:") -> {
                    municipality = normalizeSpaces(line.substringAfter(":"))
                }
                lower.startsWith("provincia:") -> {
                    provinceText = normalizeSpaces(line.substringAfter(":"))
                }
            }
        }

        private fun finalizeConnector() {
            val type = EvConnectorType.fromDatexRaw(connTypeRaw)
            val watts = connPowerWatts ?: 0.0
            val powerKw = ((watts / 1000.0) * 10.0).roundToInt() / 10.0
            val isDc = connModeRaw.contains("DC", ignoreCase = true) ||
                connModeRaw.contains("mode4", ignoreCase = true) ||
                type.isDcTypical
            rawConnectors.add(
                RawConnector(
                    type = type,
                    powerKw = powerKw.coerceAtLeast(0.0),
                    isDc = isDc,
                    voltage = connVoltage?.takeIf { it > 0 },
                    maxCurrent = connMaxCurrent?.takeIf { it > 0 }
                )
            )
        }

        private fun finalizeSite() {
            val latitude = lat ?: return
            val longitude = lon ?: return
            if (latitude == 0.0 && longitude == 0.0) return
            if (latitude !in 27.0..45.0 || longitude !in -19.0..5.0) return
            if (rawConnectors.isEmpty()) return

            val provinceCode = resolveProvinceCode(postcode, provinceText) ?: return
            val groupedConnectors = rawConnectors
                .groupBy { Triple(it.type, it.powerKw, it.isDc) }
                .map { (key, group) ->
                    EvConnectorGroup(
                        type = key.first,
                        powerKw = key.second,
                        isDc = key.third,
                        count = group.size,
                        voltage = group.firstNotNullOfOrNull { it.voltage },
                        maxCurrent = group.firstNotNullOfOrNull { it.maxCurrent }
                    )
                }
                .sortedWith(
                    compareByDescending<EvConnectorGroup> { it.powerKw }
                        .thenByDescending { it.count }
                )

            val is24Hours = detect24Hours(operatingHoursId, scheduleLabel)
            val cleanSchedule = when {
                is24Hours && scheduleLabel.isBlank() -> "24 horas (L-D)"
                scheduleLabel.isNotBlank() -> scheduleLabel
                operatingHoursId.isNotBlank() && !operatingHoursId.equals("Horario habitual", ignoreCase = true) ->
                    operatingHoursId
                else -> ""
            }
            val cleanPostcode = postcode.filter { it.isDigit() }
                .takeIf { it.length in 4..5 }
                ?.padStart(5, '0')
                ?: postcode.trim()

            val finalId = siteId.ifBlank { "${latitude}_${longitude}_${siteName}" }
            val station = EvStation(
                id = finalId,
                name = siteName,
                operatorName = operatorName,
                address = address,
                municipality = municipality,
                provinceCode = provinceCode,
                postalCode = cleanPostcode,
                schedule = cleanSchedule,
                is24Hours = is24Hours,
                latitude = latitude,
                longitude = longitude,
                connectors = groupedConnectors,
                evseIds = evseIds.take(12),
                authMethods = authMethods.toList(),
                lastUpdated = formatIsoDateCompact(lastUpdated)
            )

            byProvince.getOrPut(provinceCode) { ArrayList() }.add(station)
        }

        private fun detect24Hours(hoursId: String, label: String): Boolean {
            val upperId = hoursId.uppercase()
            if (upperId.contains("24/7") || upperId.contains("24H")) return true
            val upperLabel = label.uppercase()
            if (upperLabel.contains("24H") || upperLabel.contains("24/7") || upperLabel.contains("24 HORAS")) {
                return true
            }
            // Si los 7 días aparecen como 00:00 - 23:59 o 00:00 - 24:00
            val fullDayCount = Regex("00:00\\s*-\\s*(23:59|24:00)").findAll(upperLabel).count()
            return fullDayCount >= 7
        }

        private fun resetSite() {
            inOperator = false
            inAddress = false
            inOperatingHours = false
            inRefillPoint = false
            inConnector = false
            inSiteName = false
            inOperatorName = false
            inRefillPointName = false
            siteId = ""
            siteName = ""
            operatorName = ""
            address = ""
            municipality = ""
            provinceText = ""
            postcode = ""
            scheduleLabel = ""
            operatingHoursId = ""
            lastUpdated = ""
            lat = null
            lon = null
            authMethods.clear()
            evseIds.clear()
            rawConnectors.clear()
        }

        private fun stripPrefix(raw: String): String =
            raw.substringAfter(':', raw)

        private fun normalizeSpaces(value: String): String =
            value.trim().replace(Regex("\\s+"), " ")
    }
}
