package com.gasocuenca.app.domain.util

import com.gasocuenca.app.domain.model.AppliedDiscount
import com.gasocuenca.app.domain.model.BrandDiscountRule
import com.gasocuenca.app.domain.model.BrandPreset
import com.gasocuenca.app.domain.model.DiscountComponent
import com.gasocuenca.app.domain.model.DiscountSettlementType
import com.gasocuenca.app.domain.model.DiscountUnit
import com.gasocuenca.app.domain.model.DiscountsConfig
import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.GasStation
import com.gasocuenca.app.domain.model.KnownFuelBrands
import java.text.Normalizer
import java.util.Locale

object DiscountEngine {

    const val MIN_FINAL_PRICE_EUR = 0.001
    const val MAX_CENTS_PER_LITER = 100.0
    const val MAX_PERCENTAGE = 50.0

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALNUM_REGEX = Regex("[^A-Z0-9]+")

    fun normalizeBrandText(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val withoutAccents = DIACRITICS_REGEX.replace(decomposed, "")
        return NON_ALNUM_REGEX
            .replace(withoutAccents.uppercase(Locale.ROOT), " ")
            .trim()
    }

    fun buildCustomBrandKey(rawName: String): String {
        val normalized = normalizeBrandText(rawName).lowercase(Locale.ROOT).replace(" ", "_")
        return "${BrandDiscountRule.CUSTOM_KEY_PREFIX}${normalized.ifBlank { "custom" }}"
    }

    fun clampValue(unit: DiscountUnit, rawValue: Double): Double {
        if (!rawValue.isFinite() || rawValue <= 0.0) return 0.0
        return when (unit) {
            DiscountUnit.CENTS_PER_LITER -> rawValue.coerceIn(0.0, MAX_CENTS_PER_LITER)
            DiscountUnit.PERCENTAGE -> rawValue.coerceIn(0.0, MAX_PERCENTAGE)
        }
    }

    fun calculateDiscountEurPerLiter(
        basePriceEur: Double,
        unit: DiscountUnit,
        configuredValue: Double
    ): Double {
        if (basePriceEur <= 0.0) return 0.0
        val cleanValue = clampValue(unit, configuredValue)
        if (cleanValue <= 0.0) return 0.0
        return when (unit) {
            DiscountUnit.CENTS_PER_LITER -> cleanValue / 100.0
            DiscountUnit.PERCENTAGE -> basePriceEur * (cleanValue / 100.0)
        }
    }

    fun matchesBrandPattern(
        rawStationBrand: String,
        patterns: List<String>,
        excludedTokens: List<String> = emptyList()
    ): Boolean {
        val normalizedStation = normalizeBrandText(rawStationBrand)
        if (normalizedStation.isEmpty()) return false
        val stationTokens = normalizedStation.split(" ").filter { it.isNotEmpty() }

        if (excludedTokens.isNotEmpty()) {
            val normalizedExcluded = excludedTokens.map(::normalizeBrandText).filter { it.isNotEmpty() }
            if (normalizedExcluded.any { excluded -> stationTokens.any { it == excluded } }) {
                return false
            }
        }

        return patterns.any { rawPattern ->
            matchesSinglePattern(normalizedStation, stationTokens, normalizeBrandText(rawPattern))
        }
    }

    private fun matchesSinglePattern(
        normalizedStation: String,
        stationTokens: List<String>,
        normalizedPattern: String
    ): Boolean {
        if (normalizedPattern.isEmpty()) return false
        val patternTokens = normalizedPattern.split(" ").filter { it.isNotEmpty() }
        if (patternTokens.size == 1) {
            val token = patternTokens[0]
            // Para marcas cortas (BP, Q8, GM) exigimos igualdad exacta de palabra para evitar falsos positivos
            return if (token.length <= 3) {
                stationTokens.any { it == token }
            } else {
                stationTokens.any { it == token || it.startsWith(token) }
            }
        }
        return " $normalizedStation ".contains(" $normalizedPattern ")
    }

    fun matchesStation(station: GasStation, rule: BrandDiscountRule): Boolean =
        matchesBrandName(station.brand, rule)

    fun matchesBrandName(rawStationBrand: String, rule: BrandDiscountRule): Boolean {
        val preset = KnownFuelBrands.findByKey(rule.brandKey)
        val patterns = rule.matchPatterns.ifEmpty {
            preset?.matchPatterns ?: listOf(rule.displayName)
        }
        val excluded = preset?.excludedTokens ?: emptyList()
        return matchesBrandPattern(rawStationBrand, patterns, excluded)
    }

    fun findPresetForStationBrand(rawStationBrand: String): BrandPreset? =
        KnownFuelBrands.ALL
            .sortedByDescending { it.priority }
            .firstOrNull { preset ->
                matchesBrandPattern(
                    rawStationBrand = rawStationBrand,
                    patterns = preset.matchPatterns,
                    excludedTokens = preset.excludedTokens
                )
            }

    fun findMatchingRuleForStationBrand(
        rawStationBrand: String,
        rules: List<BrandDiscountRule>
    ): BrandDiscountRule? =
        rules
            .filter { matchesBrandName(rawStationBrand, it) }
            .sortedWith(
                compareByDescending<BrandDiscountRule> { it.isCustom }
                    .thenByDescending { KnownFuelBrands.findByKey(it.brandKey)?.priority ?: 10 }
                    .thenByDescending { it.matchPatterns.maxOfOrNull { p -> p.length } ?: 0 }
            )
            .firstOrNull()

    /**
     * Resuelve el descuento efectivo para una estación y combustible concretos, combinando:
     * 1. La regla de marca aplicable (si existe y está activa con valor > 0).
     * 2. El descuento global (si está activo y es acumulable, o si no aplicó regla de marca).
     *
     * Cuando se acumula un descuento de marca DIRECTO con un descuento global en %,
     * el porcentaje global se aplica sobre el importe real pagado tras el descuento directo.
     * Si el descuento de marca es en SALDO (en caja se paga el precio oficial), ambos se calculan
     * sobre el precio oficial.
     */
    fun resolveDiscount(
        station: GasStation,
        fuelType: FuelType,
        officialPrice: Double,
        config: DiscountsConfig
    ): AppliedDiscount? {
        if (!config.isEffectivelyActive || officialPrice <= 0.0) return null

        val matchingBrandRule = config.brandRules
            .filter { it.enabled && it.valueFor(fuelType) > 0.0 && matchesStation(station, it) }
            .sortedWith(
                compareByDescending<BrandDiscountRule> { it.isCustom }
                    .thenByDescending { KnownFuelBrands.findByKey(it.brandKey)?.priority ?: 10 }
                    .thenByDescending { rule ->
                        calculateDiscountEurPerLiter(
                            basePriceEur = officialPrice,
                            unit = rule.unit,
                            configuredValue = rule.valueFor(fuelType)
                        )
                    }
            )
            .firstOrNull()

        val brandComponent = matchingBrandRule?.let { rule ->
            val configuredVal = clampValue(rule.unit, rule.valueFor(fuelType))
            val eurDiscount = calculateDiscountEurPerLiter(officialPrice, rule.unit, configuredVal)
            if (eurDiscount > 0.0) {
                val shortBrandName = KnownFuelBrands.findByKey(rule.brandKey)?.shortLabel ?: rule.displayName
                DiscountComponent(
                    label = rule.note.trim().ifEmpty { shortBrandName },
                    sourceName = shortBrandName,
                    unit = rule.unit,
                    configuredValue = configuredVal,
                    discountEurPerLiter = eurDiscount,
                    settlementType = rule.settlementType,
                    isGlobal = false
                )
            } else {
                null
            }
        }

        val globalCfg = config.globalDiscount
        val shouldApplyGlobal = globalCfg.isActive &&
            (brandComponent == null || globalCfg.stackWithBrandDiscount)

        val globalComponent = if (shouldApplyGlobal) {
            val baseForGlobal = if (
                brandComponent != null &&
                brandComponent.settlementType == DiscountSettlementType.DIRECT &&
                globalCfg.unit == DiscountUnit.PERCENTAGE
            ) {
                (officialPrice - brandComponent.discountEurPerLiter).coerceAtLeast(0.0)
            } else {
                officialPrice
            }
            val configuredVal = clampValue(globalCfg.unit, globalCfg.value)
            val eurDiscount = calculateDiscountEurPerLiter(baseForGlobal, globalCfg.unit, configuredVal)
            if (eurDiscount > 0.0) {
                DiscountComponent(
                    label = globalCfg.note.trim().ifEmpty { "Global" },
                    sourceName = "Global",
                    unit = globalCfg.unit,
                    configuredValue = configuredVal,
                    discountEurPerLiter = eurDiscount,
                    settlementType = globalCfg.settlementType,
                    isGlobal = true
                )
            } else {
                null
            }
        } else {
            null
        }

        if (brandComponent == null && globalComponent == null) return null

        val rawTotalDiscount = (brandComponent?.discountEurPerLiter ?: 0.0) +
            (globalComponent?.discountEurPerLiter ?: 0.0)
        val finalPrice = (officialPrice - rawTotalDiscount).coerceAtLeast(MIN_FINAL_PRICE_EUR)
        val effectiveTotalDiscount = (officialPrice - finalPrice).coerceAtLeast(0.0)

        return AppliedDiscount(
            brandComponent = brandComponent,
            globalComponent = globalComponent,
            totalDiscountEurPerLiter = effectiveTotalDiscount,
            officialPrice = officialPrice,
            finalPrice = finalPrice
        )
    }

    /**
     * Extrae rótulos reales de las estaciones cargadas (ordenados por frecuencia) para sugerir
     * marcas locales o cooperativas al añadir un descuento personalizado.
     */
    fun extractSuggestedCustomBrands(
        stations: List<GasStation>,
        limit: Int = 24
    ): List<String> {
        if (stations.isEmpty()) return emptyList()
        val grouped = stations
            .map { it.brand.trim() }
            .filter { it.isNotBlank() && findPresetForStationBrand(it) == null }
            .groupBy { normalizeBrandText(it) }
            .filterKeys { it.isNotBlank() }

        return grouped.values
            .sortedWith(compareByDescending<List<String>> { it.size }.thenBy { it.first().lowercase(Locale.ROOT) })
            .take(limit)
            .map { variants -> variants.first() }
    }
}
