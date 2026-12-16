package com.gasocuenca.app.data.remote

import com.gasocuenca.app.domain.model.EvAuthMethod
import com.gasocuenca.app.domain.model.EvConnectorGroup
import com.gasocuenca.app.domain.model.EvConnectorType
import com.gasocuenca.app.domain.model.EvStation
import com.gasocuenca.app.domain.model.SpanishProvince
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader
import kotlin.math.roundToInt

data class NapParseResult(
    val publicationDate: String,
    val stationsByProvince: Map<String, List<EvStation>>
) {
    val totalStations: Int
        get() = stationsByProvince.values.sumOf { it.size }
}

/**
 * Parser XML en streaming de alto rendimiento para el feed oficial DATEX II v3 del
 * NAP DGT / MITERD (EnergyInfrastructureTablePublication / electrolineras.xml).
 *
 * El fichero descomprimido supera los 80 MB y contiene >1 millón de elementos XML.
 * Este scanner lee sobre un buffer fijo de 64 KB sin crear objetos Attributes,
 * sin compilar Regex y evitando asignar Strings para las >850.000 etiquetas irrelevantes.
 */
object NapDatexXmlParser {

    private const val READ_BUFFER_SIZE = 64 * 1024

    fun parseStream(inputStream: InputStream): NapParseResult {
        val reader = InputStreamReader(inputStream, Charsets.UTF_8)
        return parseReader(reader)
    }

    internal fun parseReader(reader: Reader, bufferSize: Int = READ_BUFFER_SIZE): NapParseResult {
        val state = ParseState()
        val scanner = FastXmlScanner(reader, bufferSize.coerceAtLeast(64), state)
        scanner.parse()
        return NapParseResult(
            publicationDate = formatIsoDateCompact(state.publicationTime),
            stationsByProvince = state.byProvince
        )
    }

    internal fun formatIsoDateCompact(rawIso: String): String {
        val trimmed = rawIso.trim()
        if (trimmed.length < 10) return trimmed
        if (trimmed[4] != '-' || trimmed[7] != '-') return trimmed
        val year = trimmed.substring(0, 4)
        val month = trimmed.substring(5, 7)
        val day = trimmed.substring(8, 10)
        val formattedDate = "$day/$month/$year"
        val timePart = if (trimmed.length >= 16 && trimmed[10] == 'T') {
            " ${trimmed.substring(11, 16)}"
        } else {
            ""
        }
        return "$formattedDate$timePart"
    }

    internal fun resolveProvinceCode(postcode: String, provinceName: String): String? {
        // Ruta rápida O(1): el 100 % de los registros del NAP DGT llevan código postal de 4-5 dígitos
        var digitCount = 0
        var firstDigit = 0
        var secondDigit = 0
        for (i in 0 until postcode.length) {
            val c = postcode[i]
            if (c in '0'..'9') {
                digitCount++
                if (digitCount == 1) firstDigit = c - '0'
                else if (digitCount == 2) secondDigit = c - '0'
            }
        }
        if (digitCount == 5) {
            val codeInt = firstDigit * 10 + secondDigit
            if (codeInt in 1..52) return PROVINCE_CODE_TABLE[codeInt]
        } else if (digitCount == 4) {
            // Códigos postales sin cero inicial (p. ej. "7011" -> "07011" -> provincia "07")
            if (firstDigit in 1..9) return PROVINCE_CODE_TABLE[firstDigit]
        }

        if (provinceName.isBlank()) return null

        val candidates = buildList {
            val trimmed = provinceName.trim()
            add(trimmed)
            if (trimmed.contains("/")) {
                trimmed.split("/").map { it.trim() }.filter { it.isNotEmpty() }.forEach { add(it) }
            }
            if (trimmed.contains(",")) {
                val parts = trimmed.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                if (parts.size == 2) {
                    add("${parts[1]} ${parts[0]}")
                }
            }
        }.map { SpanishProvince.normalizeForSearch(it) }.distinct()

        // 1. Coincidencia exacta contra nombre oficial o cualquiera de sus variantes separadas por "/"
        for (candidate in candidates) {
            NORMALIZED_PROVINCES.firstOrNull { entry ->
                entry.fullNorm == candidate || candidate in entry.slashTokens
            }?.let { return it.code }
        }

        // 2. Respaldo por inclusión solo sobre el nombre oficial de provincia
        for (candidate in candidates) {
            NORMALIZED_PROVINCES.firstOrNull { entry ->
                entry.fullNorm.contains(candidate) || candidate.contains(entry.fullNorm)
            }?.let { return it.code }
        }

        return null
    }

    internal fun normalizeSpacesFast(value: String): String {
        val len = value.length
        var start = 0
        while (start < len && value[start] <= ' ') start++
        var end = len
        while (end > start && value[end - 1] <= ' ') end--
        if (start >= end) return ""

        // Comprobación rápida: si no hay espacios consecutivos ni saltos/tabs, devolver substring directo
        var needsCollapse = false
        var prevSpace = false
        for (i in start until end) {
            val c = value[i]
            if (c <= ' ') {
                if (c != ' ' || prevSpace) {
                    needsCollapse = true
                    break
                }
                prevSpace = true
            } else {
                prevSpace = false
            }
        }
        if (!needsCollapse) {
            return if (start == 0 && end == len) value else value.substring(start, end)
        }

        val sb = StringBuilder(end - start)
        prevSpace = false
        for (i in start until end) {
            val c = value[i]
            if (c <= ' ') {
                if (!prevSpace) {
                    sb.append(' ')
                    prevSpace = true
                }
            } else {
                sb.append(c)
                prevSpace = false
            }
        }
        return sb.toString()
    }

    internal fun unescapeXmlEntities(raw: String): String {
        val firstAmp = raw.indexOf('&')
        if (firstAmp < 0) return raw
        val len = raw.length
        val sb = StringBuilder(len)
        sb.append(raw, 0, firstAmp)
        var i = firstAmp
        while (i < len) {
            val c = raw[i]
            if (c == '&') {
                val semi = raw.indexOf(';', i + 1)
                if (semi > i + 1 && semi - i <= 10) {
                    val entity = raw.substring(i + 1, semi)
                    val decoded = when {
                        entity == "amp" -> "&"
                        entity == "lt" -> "<"
                        entity == "gt" -> ">"
                        entity == "quot" -> "\""
                        entity == "apos" -> "'"
                        entity.startsWith("#x") || entity.startsWith("#X") -> {
                            entity.substring(2).toIntOrNull(16)?.toChar()?.toString()
                        }
                        entity.startsWith("#") -> {
                            entity.substring(1).toIntOrNull(10)?.toChar()?.toString()
                        }
                        else -> null
                    }
                    if (decoded != null) {
                        sb.append(decoded)
                        i = semi + 1
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
        return sb.toString()
    }

    private data class NormalizedProvinceEntry(
        val code: String,
        val fullNorm: String,
        val slashTokens: List<String>
    )

    private val PROVINCE_CODE_TABLE: Array<String> = Array(53) { idx ->
        idx.toString().padStart(2, '0')
    }

    private val NORMALIZED_PROVINCES: List<NormalizedProvinceEntry> by lazy {
        SpanishProvince.ALL.map { province ->
            val fullNorm = SpanishProvince.normalizeForSearch(province.name)
            NormalizedProvinceEntry(
                code = province.code,
                fullNorm = fullNorm,
                slashTokens = fullNorm.split("/").map { it.trim() }.filter { it.isNotEmpty() }
            )
        }
    }

    // Códigos de etiqueta relevantes para comparación sin asignar Strings
    private const val TAG_OTHER = 0
    private const val TAG_PUBLICATION_TIME = 1
    private const val TAG_SITE = 2
    private const val TAG_OPERATOR = 3
    private const val TAG_ADDRESS = 4
    private const val TAG_OPERATING_HOURS = 5
    private const val TAG_REFILL_POINT = 6
    private const val TAG_CONNECTOR = 7
    private const val TAG_NAME = 8
    private const val TAG_VALUE = 9
    private const val TAG_POSTCODE = 10
    private const val TAG_LABEL = 11
    private const val TAG_LAST_UPDATED = 12
    private const val TAG_LATITUDE = 13
    private const val TAG_LONGITUDE = 14
    private const val TAG_AUTH_METHOD = 15
    private const val TAG_CONNECTOR_TYPE = 16
    private const val TAG_CHARGING_MODE = 17
    private const val TAG_MAX_POWER = 18
    private const val TAG_VOLTAGE = 19
    private const val TAG_MAX_CURRENT = 20

    private fun classifyLocalName(buf: CharArray, start: Int, len: Int): Int {
        if (len < 4 || len > 38) return TAG_OTHER
        return when (len) {
            4 -> if (equalsChars(buf, start, "name")) TAG_NAME else TAG_OTHER
            5 -> when (buf[start]) {
                'v' -> if (equalsChars(buf, start, "value")) TAG_VALUE else TAG_OTHER
                'l' -> if (equalsChars(buf, start, "label")) TAG_LABEL else TAG_OTHER
                else -> TAG_OTHER
            }
            7 -> when (buf[start]) {
                'a' -> if (equalsChars(buf, start, "address")) TAG_ADDRESS else TAG_OTHER
                'v' -> if (equalsChars(buf, start, "voltage")) TAG_VOLTAGE else TAG_OTHER
                else -> TAG_OTHER
            }
            8 -> when (buf[start]) {
                'o' -> if (equalsChars(buf, start, "operator")) TAG_OPERATOR else TAG_OTHER
                'p' -> if (equalsChars(buf, start, "postcode")) TAG_POSTCODE else TAG_OTHER
                'l' -> if (equalsChars(buf, start, "latitude")) TAG_LATITUDE else TAG_OTHER
                else -> TAG_OTHER
            }
            9 -> when (buf[start]) {
                'c' -> if (equalsChars(buf, start, "connector")) TAG_CONNECTOR else TAG_OTHER
                'l' -> if (equalsChars(buf, start, "longitude")) TAG_LONGITUDE else TAG_OTHER
                else -> TAG_OTHER
            }
            11 -> when (buf[start]) {
                'r' -> if (equalsChars(buf, start, "refillPoint")) TAG_REFILL_POINT else TAG_OTHER
                'l' -> if (equalsChars(buf, start, "lastUpdated")) TAG_LAST_UPDATED else TAG_OTHER
                else -> TAG_OTHER
            }
            12 -> if (equalsChars(buf, start, "chargingMode")) TAG_CHARGING_MODE else TAG_OTHER
            13 -> if (equalsChars(buf, start, "connectorType")) TAG_CONNECTOR_TYPE else TAG_OTHER
            14 -> when (buf[start]) {
                'o' -> if (equalsChars(buf, start, "operatingHours")) TAG_OPERATING_HOURS else TAG_OTHER
                'm' -> if (equalsChars(buf, start, "maximumCurrent")) TAG_MAX_CURRENT else TAG_OTHER
                else -> TAG_OTHER
            }
            15 -> if (equalsChars(buf, start, "publicationTime")) TAG_PUBLICATION_TIME else TAG_OTHER
            16 -> if (equalsChars(buf, start, "maxPowerAtSocket")) TAG_MAX_POWER else TAG_OTHER
            24 -> if (equalsChars(buf, start, "energyInfrastructureSite")) TAG_SITE else TAG_OTHER
            38 -> if (equalsChars(buf, start, "authenticationAndIdentificationMethods")) TAG_AUTH_METHOD else TAG_OTHER
            else -> TAG_OTHER
        }
    }

    private fun equalsChars(buf: CharArray, start: Int, target: String): Boolean {
        for (i in 0 until target.length) {
            if (buf[start + i] != target[i]) return false
        }
        return true
    }

    private class FastXmlScanner(
        private val reader: Reader,
        bufferSize: Int,
        private val state: ParseState
    ) {
        private val buf = CharArray(bufferSize)
        private var pos = 0
        private var limit = 0
        private var eof = false

        private val tagBuf = CharArray(128)
        private val attrBuf = CharArray(512)
        private val textBuf = StringBuilder(128)

        fun parse() {
            while (true) {
                if (!skipToNextTag()) break
                // Estamos justo después de '<'
                val next = peekChar()
                if (next < 0) break

                when (next.toChar()) {
                    '/' -> {
                        pos++ // consume '/'
                        val tagCode = readClosingTagNameAndSkip()
                        if (tagCode != TAG_OTHER) {
                            state.onEndTag(tagCode, textBuf)
                        }
                        state.captureText = false
                        textBuf.setLength(0)
                    }
                    '?' -> {
                        pos++
                        skipUntil("?>")
                    }
                    '!' -> {
                        pos++
                        handleBangConstruct()
                    }
                    else -> {
                        val tagCode = readOpenTag()
                        val selfClosing = lastTagSelfClosing
                        if (tagCode != TAG_OTHER) {
                            textBuf.setLength(0)
                            state.onStartTag(tagCode, lastIdAttr)
                            if (selfClosing) {
                                state.onEndTag(tagCode, textBuf)
                                state.captureText = false
                                textBuf.setLength(0)
                            }
                        } else if (selfClosing) {
                            state.captureText = false
                            textBuf.setLength(0)
                        }
                    }
                }
            }
        }

        private var lastTagSelfClosing = false
        private var lastIdAttr: String = ""

        private fun skipToNextTag(): Boolean {
            val capture = state.captureText

            while (true) {
                if (pos >= limit) {
                    if (!refill()) return false
                }
                val start = pos
                while (pos < limit) {
                    if (buf[pos] == '<') {
                        if (capture && pos > start) {
                            textBuf.append(buf, start, pos - start)
                        }
                        pos++ // consume '<'
                        return true
                    }
                    pos++
                }
                if (capture && pos > start) {
                    textBuf.append(buf, start, pos - start)
                }
            }
        }

        private fun readOpenTag(): Int {
            lastTagSelfClosing = false
            lastIdAttr = ""

            var tagLen = 0
            var colonIdx = -1
            while (true) {
                val code = readChar()
                if (code < 0) return TAG_OTHER
                val c = code.toChar()
                if (c == '>' || c == '/' || c <= ' ') {
                    val localStart = if (colonIdx >= 0) colonIdx + 1 else 0
                    val localLen = tagLen - localStart
                    val tagCode = if (localLen > 0) classifyLocalName(tagBuf, localStart, localLen) else TAG_OTHER

                    if (c == '>') return tagCode
                    if (c == '/') {
                        lastTagSelfClosing = true
                        skipRestOfTag(needIdAttr = false)
                        return tagCode
                    }
                    // Atributos presentes
                    val needId = (tagCode == TAG_SITE || tagCode == TAG_OPERATING_HOURS)
                    skipRestOfTag(needIdAttr = needId)
                    return tagCode
                }
                if (tagLen < tagBuf.size) {
                    if (c == ':') colonIdx = tagLen
                    tagBuf[tagLen++] = c
                }
            }
        }

        private fun readClosingTagNameAndSkip(): Int {
            var tagLen = 0
            var colonIdx = -1
            while (true) {
                val code = readChar()
                if (code < 0) return TAG_OTHER
                val c = code.toChar()
                if (c == '>' || c <= ' ') {
                    val localStart = if (colonIdx >= 0) colonIdx + 1 else 0
                    val localLen = tagLen - localStart
                    val tagCode = if (localLen > 0) classifyLocalName(tagBuf, localStart, localLen) else TAG_OTHER
                    if (c != '>') {
                        skipRestOfTag(needIdAttr = false)
                    }
                    return tagCode
                }
                if (tagLen < tagBuf.size) {
                    if (c == ':') colonIdx = tagLen
                    tagBuf[tagLen++] = c
                }
            }
        }

        private fun skipRestOfTag(needIdAttr: Boolean) {
            if (!needIdAttr) {
                var quote = 0.toChar()
                var prev = 0.toChar()
                while (true) {
                    if (pos >= limit && !refill()) return
                    while (pos < limit) {
                        val c = buf[pos++]
                        if (quote != 0.toChar()) {
                            if (c == quote) quote = 0.toChar()
                        } else {
                            if (c == '"' || c == '\'') {
                                quote = c
                            } else if (c == '>') {
                                if (prev == '/') lastTagSelfClosing = true
                                return
                            }
                            if (c > ' ') prev = c
                        }
                    }
                }
            }

            // Captura atributos en attrBuf para extraer id="..." en SITE y OPERATING_HOURS
            var attrLen = 0
            var quote = 0.toChar()
            var prev = 0.toChar()
            while (true) {
                val code = readChar()
                if (code < 0) break
                val c = code.toChar()
                if (quote != 0.toChar()) {
                    if (c == quote) quote = 0.toChar()
                    if (attrLen < attrBuf.size) attrBuf[attrLen++] = c
                } else {
                    if (c == '"' || c == '\'') {
                        quote = c
                        if (attrLen < attrBuf.size) attrBuf[attrLen++] = c
                    } else if (c == '>') {
                        if (prev == '/') lastTagSelfClosing = true
                        break
                    } else {
                        if (c > ' ') prev = c
                        if (attrLen < attrBuf.size) attrBuf[attrLen++] = c
                    }
                }
            }
            lastIdAttr = extractIdAttribute(attrBuf, attrLen)
        }

        private fun extractIdAttribute(chars: CharArray, len: Int): String {
            var i = 0
            while (i + 3 < len) {
                val boundaryOk = (i == 0 || chars[i - 1] <= ' ')
                if (boundaryOk && chars[i] == 'i' && chars[i + 1] == 'd') {
                    var j = i + 2
                    while (j < len && chars[j] <= ' ') j++
                    if (j < len && chars[j] == '=') {
                        j++
                        while (j < len && chars[j] <= ' ') j++
                        if (j < len && (chars[j] == '"' || chars[j] == '\'')) {
                            val q = chars[j++]
                            val valStart = j
                            while (j < len && chars[j] != q) j++
                            return String(chars, valStart, j - valStart).trim()
                        }
                    }
                }
                i++
            }
            return ""
        }

        private fun handleBangConstruct() {
            val c1 = readChar()
            if (c1 < 0) return
            if (c1.toChar() == '-') {
                val c2 = readChar()
                if (c2 >= 0 && c2.toChar() == '-') {
                    skipUntil("-->")
                    return
                }
            } else if (c1.toChar() == '[') {
                // Posible <![CDATA[...]]>
                val prefix = StringBuilder(6)
                for (k in 0 until 6) {
                    val code = readChar()
                    if (code < 0) return
                    prefix.append(code.toChar())
                }
                if (prefix.toString() == "CDATA[") {
                    readCdata(capture = state.captureText)
                    return
                }
            }
            skipRestOfTag(needIdAttr = false)
        }

        private fun readCdata(capture: Boolean) {
            var stateIdx = 0 // 0=normal, 1=']', 2=']]'
            while (true) {
                val code = readChar()
                if (code < 0) return
                val c = code.toChar()
                when (stateIdx) {
                    0 -> if (c == ']') stateIdx = 1 else if (capture) textBuf.append(c)
                    1 -> when (c) {
                        ']' -> stateIdx = 2
                        else -> {
                            if (capture) {
                                textBuf.append(']')
                                textBuf.append(c)
                            }
                            stateIdx = 0
                        }
                    }
                    2 -> when (c) {
                        '>' -> return
                        ']' -> if (capture) textBuf.append(']')
                        else -> {
                            if (capture) {
                                textBuf.append("]]")
                                textBuf.append(c)
                            }
                            stateIdx = 0
                        }
                    }
                }
            }
        }

        private fun skipUntil(marker: String) {
            val mLen = marker.length
            var matched = 0
            while (true) {
                val code = readChar()
                if (code < 0) return
                val c = code.toChar()
                if (c == marker[matched]) {
                    matched++
                    if (matched == mLen) return
                } else {
                    matched = if (c == marker[0]) 1 else 0
                }
            }
        }

        private fun peekChar(): Int {
            if (pos >= limit && !refill()) return -1
            return buf[pos].code
        }

        private fun readChar(): Int {
            if (pos >= limit && !refill()) return -1
            return buf[pos++].code
        }

        private fun refill(): Boolean {
            if (eof) return false
            val read = reader.read(buf, 0, buf.size)
            if (read <= 0) {
                eof = true
                pos = 0
                limit = 0
                return false
            }
            pos = 0
            limit = read
            return true
        }
    }

    private data class RawConnector(
        val type: EvConnectorType,
        val powerKw: Double,
        val isDc: Boolean,
        val voltage: Int?,
        val maxCurrent: Int?
    )

    private class ParseState {
        var publicationTime: String = ""
        val byProvince = LinkedHashMap<String, MutableList<EvStation>>(54)
        var captureText = false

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
        private val authMethods = LinkedHashSet<EvAuthMethod>(4)
        private val evseIds = LinkedHashSet<String>(8)
        private val rawConnectors = ArrayList<RawConnector>(6)

        private var connTypeRaw = ""
        private var connModeRaw = ""
        private var connPowerWatts: Double? = null
        private var connVoltage: Int? = null
        private var connMaxCurrent: Int? = null

        fun onStartTag(tagCode: Int, idAttr: String) {
            when (tagCode) {
                TAG_PUBLICATION_TIME -> captureText = true
                TAG_SITE -> {
                    inSite = true
                    resetSite()
                    siteId = idAttr
                }
                TAG_OPERATOR -> if (inSite) inOperator = true
                TAG_ADDRESS -> if (inSite) inAddress = true
                TAG_OPERATING_HOURS -> if (inSite) {
                    inOperatingHours = true
                    operatingHoursId = idAttr
                }
                TAG_REFILL_POINT -> if (inSite) inRefillPoint = true
                TAG_CONNECTOR -> if (inRefillPoint) {
                    inConnector = true
                    connTypeRaw = ""
                    connModeRaw = ""
                    connPowerWatts = null
                    connVoltage = null
                    connMaxCurrent = null
                }
                TAG_NAME -> if (inSite) {
                    when {
                        inRefillPoint -> inRefillPointName = true
                        inOperator -> inOperatorName = true
                        !inAddress && !inOperatingHours -> inSiteName = true
                    }
                }
                TAG_VALUE -> {
                    captureText = inSite && (inRefillPointName || inOperatorName || inSiteName || inAddress)
                }
                TAG_POSTCODE -> captureText = inAddress
                TAG_LABEL -> captureText = inOperatingHours
                TAG_LAST_UPDATED -> captureText = inSite && !inRefillPoint
                TAG_LATITUDE, TAG_LONGITUDE, TAG_AUTH_METHOD -> captureText = inSite
                TAG_CONNECTOR_TYPE, TAG_CHARGING_MODE, TAG_MAX_POWER, TAG_VOLTAGE, TAG_MAX_CURRENT -> {
                    captureText = inConnector
                }
            }
        }

        fun onEndTag(tagCode: Int, textBuf: StringBuilder) {
            val text = if (captureText && textBuf.isNotEmpty()) {
                val raw = textBuf.toString().trim()
                if (raw.indexOf('&') >= 0) unescapeXmlEntities(raw) else raw
            } else {
                ""
            }

            when (tagCode) {
                TAG_PUBLICATION_TIME -> if (text.isNotEmpty()) publicationTime = text
                TAG_NAME -> {
                    inSiteName = false
                    inOperatorName = false
                    inRefillPointName = false
                }
                TAG_VALUE -> if (inSite && text.isNotEmpty()) {
                    when {
                        inRefillPointName -> {
                            if (text.indexOf('*') >= 0 && evseIds.size < 12) {
                                evseIds.add(text)
                            }
                        }
                        inOperatorName -> if (operatorName.isEmpty()) operatorName = normalizeSpacesFast(text)
                        inSiteName -> if (siteName.isEmpty()) siteName = normalizeSpacesFast(text)
                        inAddress -> parseAddressLine(text)
                    }
                }
                TAG_POSTCODE -> if (inAddress && text.isNotEmpty()) postcode = text
                TAG_LABEL -> if (inOperatingHours && text.isNotEmpty()) scheduleLabel = normalizeSpacesFast(text)
                TAG_LAST_UPDATED -> if (inSite && !inRefillPoint && text.isNotEmpty()) lastUpdated = text
                TAG_LATITUDE -> if (inSite && text.isNotEmpty()) lat = parseDecimalFast(text)
                TAG_LONGITUDE -> if (inSite && text.isNotEmpty()) lon = parseDecimalFast(text)
                TAG_AUTH_METHOD -> if (inSite && text.isNotEmpty()) {
                    EvAuthMethod.fromDatexRaw(text)?.let { authMethods.add(it) }
                }
                TAG_CONNECTOR_TYPE -> if (inConnector) connTypeRaw = text
                TAG_CHARGING_MODE -> if (inConnector) connModeRaw = text
                TAG_MAX_POWER -> if (inConnector && text.isNotEmpty()) connPowerWatts = parseDecimalFast(text)
                TAG_VOLTAGE -> if (inConnector && text.isNotEmpty()) connVoltage = parseDecimalFast(text)?.roundToInt()
                TAG_MAX_CURRENT -> if (inConnector && text.isNotEmpty()) connMaxCurrent = parseDecimalFast(text)?.roundToInt()
                TAG_CONNECTOR -> if (inConnector) {
                    finalizeConnector()
                    inConnector = false
                }
                TAG_REFILL_POINT -> inRefillPoint = false
                TAG_OPERATING_HOURS -> inOperatingHours = false
                TAG_ADDRESS -> inAddress = false
                TAG_OPERATOR -> inOperator = false
                TAG_SITE -> {
                    finalizeSite()
                    inSite = false
                }
            }
        }

        private fun parseDecimalFast(text: String): Double? {
            return if (text.indexOf(',') >= 0) {
                text.replace(',', '.').toDoubleOrNull()
            } else {
                text.toDoubleOrNull()
            }
        }

        private fun parseAddressLine(line: String) {
            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) return
            when {
                line.startsWith("Dirección:", ignoreCase = true) ||
                    line.startsWith("Direccion:", ignoreCase = true) -> {
                    address = normalizeSpacesFast(line.substring(colonIdx + 1))
                }
                line.startsWith("Municipio:", ignoreCase = true) -> {
                    municipality = normalizeSpacesFast(line.substring(colonIdx + 1))
                }
                line.startsWith("Provincia:", ignoreCase = true) -> {
                    provinceText = normalizeSpacesFast(line.substring(colonIdx + 1))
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

            // Agrupación rápida de conectores equivalentes (la mayoría de sitios tienen 1-4 conectores)
            val groupedConnectors = if (rawConnectors.size == 1) {
                val c = rawConnectors[0]
                listOf(
                    EvConnectorGroup(
                        type = c.type,
                        powerKw = c.powerKw,
                        isDc = c.isDc,
                        count = 1,
                        voltage = c.voltage,
                        maxCurrent = c.maxCurrent
                    )
                )
            } else {
                val groups = ArrayList<EvConnectorGroup>(rawConnectors.size)
                for (i in 0 until rawConnectors.size) {
                    val c = rawConnectors[i]
                    var merged = false
                    for (gIdx in 0 until groups.size) {
                        val existing = groups[gIdx]
                        if (existing.type == c.type && existing.powerKw == c.powerKw && existing.isDc == c.isDc) {
                            groups[gIdx] = existing.copy(
                                count = existing.count + 1,
                                voltage = existing.voltage ?: c.voltage,
                                maxCurrent = existing.maxCurrent ?: c.maxCurrent
                            )
                            merged = true
                            break
                        }
                    }
                    if (!merged) {
                        groups.add(
                            EvConnectorGroup(
                                type = c.type,
                                powerKw = c.powerKw,
                                isDc = c.isDc,
                                count = 1,
                                voltage = c.voltage,
                                maxCurrent = c.maxCurrent
                            )
                        )
                    }
                }
                if (groups.size > 1) {
                    groups.sortWith(
                        compareByDescending<EvConnectorGroup> { it.powerKw }
                            .thenByDescending { it.count }
                    )
                }
                groups
            }

            val is24Hours = detect24HoursFast(operatingHoursId, scheduleLabel)
            val cleanSchedule = when {
                is24Hours && scheduleLabel.isBlank() -> "24 horas (L-D)"
                scheduleLabel.isNotBlank() -> scheduleLabel
                operatingHoursId.isNotBlank() && !operatingHoursId.equals("Horario habitual", ignoreCase = true) ->
                    operatingHoursId
                else -> ""
            }
            val cleanPostcode = formatPostcodeFast(postcode)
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
                evseIds = if (evseIds.isEmpty()) emptyList() else evseIds.toList(),
                authMethods = if (authMethods.isEmpty()) emptyList() else authMethods.toList(),
                lastUpdated = formatIsoDateCompact(lastUpdated)
            )

            byProvince.getOrPut(provinceCode) { ArrayList() }.add(station)
        }

        private fun formatPostcodeFast(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.length == 5 && trimmed.all { it in '0'..'9' }) return trimmed
            if (trimmed.length == 4 && trimmed.all { it in '0'..'9' }) return "0$trimmed"
            val digits = trimmed.filter { it in '0'..'9' }
            return if (digits.length in 4..5) digits.padStart(5, '0') else trimmed
        }

        private fun detect24HoursFast(hoursId: String, label: String): Boolean {
            if (hoursId.contains("24/7", ignoreCase = true) || hoursId.contains("24H", ignoreCase = true)) {
                return true
            }
            if (label.isEmpty()) return false
            if (label.contains("24H", ignoreCase = true) ||
                label.contains("24/7", ignoreCase = true) ||
                label.contains("24 HORAS", ignoreCase = true)
            ) {
                return true
            }
            // Cuenta ocurrencias de "00:00" acompañadas de "23:59" o "24:00" sin compilar Regex
            var count = 0
            var idx = label.indexOf("00:00")
            while (idx >= 0) {
                val endWindow = (idx + 16).coerceAtMost(label.length)
                val dashIdx = label.indexOf('-', idx + 5)
                if (dashIdx in (idx + 5) until endWindow) {
                    val has2359 = label.indexOf("23:59", dashIdx + 1) in (dashIdx + 1)..(endWindow + 5).coerceAtMost(label.length)
                    val has2400 = !has2359 && label.indexOf("24:00", dashIdx + 1) in (dashIdx + 1)..(endWindow + 5).coerceAtMost(label.length)
                    if (has2359 || has2400) {
                        count++
                        if (count >= 7) return true
                    }
                }
                idx = label.indexOf("00:00", idx + 5)
            }
            return false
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
    }
}
