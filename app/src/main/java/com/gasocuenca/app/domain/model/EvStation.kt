package com.gasocuenca.app.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

@Serializable
enum class EvConnectorType(
    val shortLabel: String,
    val displayName: String,
    val isDcTypical: Boolean
) {
    CCS2("CCS2", "CCS2 Combo (DC)", true),
    TYPE_2("Tipo 2", "Tipo 2 (Mennekes)", false),
    CHADEMO("CHAdeMO", "CHAdeMO (DC)", true),
    SCHUKO("Schuko", "Enchufe doméstico (Schuko)", false),
    TYPE_1("Tipo 1", "Tipo 1 (SAE J1772)", false),
    CEE("CEE", "Industrial CEE", false),
    OTHER("Otro", "Otro conector", false);

    companion object {
        fun fromDatexRaw(raw: String): EvConnectorType {
            val normalized = raw.trim().lowercase()
            return when {
                normalized.contains("t2combo") || normalized.contains("ccs") -> CCS2
                normalized.contains("t2") -> TYPE_2
                normalized.contains("chademo") -> CHADEMO
                normalized.startsWith("domestic") -> SCHUKO
                normalized.contains("t1") -> TYPE_1
                normalized.contains("60309") -> CEE
                else -> OTHER
            }
        }
    }
}

@Serializable
enum class EvAuthMethod(val label: String) {
    APPS("App"),
    RFID("RFID"),
    CREDIT_CARD("Tarjeta crédito"),
    DEBIT_CARD("Tarjeta débito"),
    NFC("NFC / Contactless"),
    PINPAD("TPV / Pinpad");

    companion object {
        fun fromDatexRaw(raw: String): EvAuthMethod? = when (raw.trim().lowercase()) {
            "apps", "app" -> APPS
            "rfid" -> RFID
            "creditcard" -> CREDIT_CARD
            "debitcard" -> DEBIT_CARD
            "nfc" -> NFC
            "pinpad" -> PINPAD
            else -> null
        }
    }
}

enum class EvPowerTier {
    ULTRA_FAST, // >= 150 kW
    FAST,       // 50 - 149 kW
    STANDARD    // < 50 kW
}

enum class EvPowerFilter(
    val shortLabel: String,
    val minPowerKw: Double?,
    val maxPowerKw: Double?
) {
    ALL("Todas", null, null),
    FAST_50_PLUS("Rápida ≥50 kW", 50.0, null),
    ULTRA_150_PLUS("Ultra ≥150 kW", 150.0, null),
    AC_UP_TO_22("AC ≤22 kW", null, 22.9)
}

enum class EvConnectorFilter(
    val label: String,
    val matchType: EvConnectorType?
) {
    ALL("Todos", null),
    CCS2("CCS2", EvConnectorType.CCS2),
    TYPE_2("Tipo 2", EvConnectorType.TYPE_2),
    CHADEMO("CHAdeMO", EvConnectorType.CHADEMO)
}

enum class EvRankingSortOrder(val label: String) {
    POWER("Potentes"),
    DISTANCE("Cercanas")
}

@Serializable
data class EvConnectorGroup(
    val type: EvConnectorType,
    val powerKw: Double,
    val isDc: Boolean,
    val count: Int,
    val voltage: Int? = null,
    val maxCurrent: Int? = null
) {
    val powerLabel: String
        get() = formatPowerKwLabel(powerKw)

    val currentTypeLabel: String
        get() = if (isDc) "DC" else "AC"
}

@Serializable
data class EvStation(
    val id: String,
    val name: String,
    val operatorName: String,
    val address: String,
    val municipality: String,
    val provinceCode: String,
    val postalCode: String,
    val schedule: String,
    val is24Hours: Boolean,
    val latitude: Double,
    val longitude: Double,
    val connectors: List<EvConnectorGroup>,
    val evseIds: List<String> = emptyList(),
    val authMethods: List<EvAuthMethod> = emptyList(),
    val lastUpdated: String = ""
) {
    val displayName: String
        get() = name.ifBlank { operatorName.ifBlank { "Electrolinera" } }

    val secondaryOperatorLabel: String
        get() = if (operatorName.isNotBlank() && !operatorName.equals(displayName, ignoreCase = true)) {
            operatorName
        } else {
            ""
        }

    val locationSummary: String
        get() = listOf(municipality, postalCode.takeIf { it.isNotBlank() }?.let { "CP $it" } ?: "")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")

    val maxPowerKw: Double
        get() = connectors.maxOfOrNull { it.powerKw } ?: 0.0

    val totalSockets: Int
        get() = connectors.sumOf { it.count }.coerceAtLeast(connectors.size)

    val powerTier: EvPowerTier
        get() = classifyEvPower(maxPowerKw)

    val supportsBankCard: Boolean
        get() = authMethods.any {
            it == EvAuthMethod.CREDIT_CARD ||
                it == EvAuthMethod.DEBIT_CARD ||
                it == EvAuthMethod.NFC ||
                it == EvAuthMethod.PINPAD
        }

    val primaryConnectorSummary: String
        get() {
            val distinctTypes = connectors
                .sortedByDescending { it.powerKw }
                .map { it.type.shortLabel }
                .distinct()
                .take(2)
            return distinctTypes.joinToString(" · ")
        }

    fun matchesPowerFilter(filter: EvPowerFilter): Boolean {
        val maxKw = maxPowerKw
        val minOk = filter.minPowerKw == null || maxKw >= filter.minPowerKw
        val maxOk = filter.maxPowerKw == null || connectors.any { it.powerKw <= filter.maxPowerKw }
        return minOk && maxOk
    }

    fun matchesConnectorFilter(filter: EvConnectorFilter): Boolean {
        val target = filter.matchType ?: return true
        return connectors.any { it.type == target }
    }
}

data class EvStationWithMetrics(
    val station: EvStation,
    val straightDistanceKm: Double,
    val estimatedRoadDistanceKm: Double,
    val powerTier: EvPowerTier,
    val isFavorite: Boolean
)

data class EvSummary(
    val maxPowerKw: Double,
    val fastStationCount: Int,
    val totalSockets: Int,
    val stationCount: Int
)

enum class ReveEvseAvailability(val label: String) {
    AVAILABLE("Disponible"),
    CHARGING("Cargando"),
    RESERVED("Reservado"),
    BLOCKED("Bloqueado"),
    INOPERATIVE("Inoperativo"),
    OUTOFORDER("Fuera de servicio"),
    PLANNED("Planificado"),
    REMOVED("Retirado"),
    UNKNOWN("Desconocido");

    companion object {
        fun fromApiValue(raw: String?): ReveEvseAvailability {
            val upper = raw.orEmpty().trim().uppercase()
            return entries.firstOrNull { it.name == upper } ?: UNKNOWN
        }
    }
}

data class ReveEvseLiveStatus(
    val evseId: String,
    val availability: ReveEvseAvailability,
    val lastUpdated: String = ""
)

data class ReveStationLiveStatus(
    val stationId: String,
    val isLoading: Boolean = false,
    val evseStatuses: List<ReveEvseLiveStatus> = emptyList(),
    val errorMessage: String? = null
) {
    val availableCount: Int
        get() = evseStatuses.count { it.availability == ReveEvseAvailability.AVAILABLE }

    val chargingCount: Int
        get() = evseStatuses.count { it.availability == ReveEvseAvailability.CHARGING }
}

fun classifyEvPower(powerKw: Double): EvPowerTier = when {
    powerKw >= 150.0 -> EvPowerTier.ULTRA_FAST
    powerKw >= 50.0 -> EvPowerTier.FAST
    else -> EvPowerTier.STANDARD
}

fun formatPowerKwLabel(powerKw: Double): String {
    if (powerKw <= 0.0) return "— kW"
    val rounded = powerKw.roundToInt().toDouble()
    return if (kotlin.math.abs(powerKw - rounded) < 0.15) {
        "${rounded.toInt()} kW"
    } else {
        String.format(java.util.Locale("es", "ES"), "%.1f kW", powerKw)
    }
}
