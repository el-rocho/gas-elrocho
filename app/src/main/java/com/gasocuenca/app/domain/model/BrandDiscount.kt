package com.gasocuenca.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class DiscountUnit(
    val shortLabel: String,
    val displayLabel: String
) {
    CENTS_PER_LITER(
        shortLabel = "cént./L",
        displayLabel = "Céntimos / litro"
    ),
    PERCENTAGE(
        shortLabel = "%",
        displayLabel = "Porcentaje (%)"
    )
}

@Serializable
enum class DiscountSettlementType(
    val shortLabel: String,
    val displayLabel: String,
    val helperText: String
) {
    DIRECT(
        shortLabel = "Directo",
        displayLabel = "Descuento directo",
        helperText = "Rebaja directa en surtidor o ticket."
    ),
    LOYALTY_BALANCE(
        shortLabel = "Saldo",
        displayLabel = "Saldo fidelización",
        helperText = "Se acumula en app, cheque ahorro o cashback."
    )
}

@Serializable
data class BrandDiscountRule(
    val id: String,
    val brandKey: String,
    val displayName: String,
    val matchPatterns: List<String>,
    val unit: DiscountUnit = DiscountUnit.CENTS_PER_LITER,
    val value: Double = 0.0,
    val premiumValue: Double? = null,
    val settlementType: DiscountSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
    val enabled: Boolean = true,
    val note: String = ""
) {
    val hasPositiveValue: Boolean
        get() = value > 0.0 || (premiumValue ?: 0.0) > 0.0

    val hasDifferentPremiumValue: Boolean
        get() = premiumValue != null && kotlin.math.abs(premiumValue - value) > 0.0001

    val isCustom: Boolean
        get() = brandKey.startsWith(CUSTOM_KEY_PREFIX)

    fun valueFor(fuelType: FuelType): Double =
        when (fuelType) {
            FuelType.GASOLINA_98_E5,
            FuelType.GASOLEO_PREMIUM -> premiumValue ?: value
            FuelType.GASOLINA_95_E5,
            FuelType.GASOLEO_A -> value
        }.coerceAtLeast(0.0)

    companion object {
        const val CUSTOM_KEY_PREFIX = "custom:"
    }
}

@Serializable
data class GlobalDiscountConfig(
    val enabled: Boolean = false,
    val unit: DiscountUnit = DiscountUnit.PERCENTAGE,
    val value: Double = 0.0,
    val settlementType: DiscountSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
    val stackWithBrandDiscount: Boolean = true,
    val note: String = ""
) {
    val isConfigured: Boolean
        get() = value > 0.0

    val isActive: Boolean
        get() = enabled && value > 0.0
}

data class DiscountsConfig(
    val masterEnabled: Boolean = true,
    val globalDiscount: GlobalDiscountConfig = GlobalDiscountConfig(),
    val brandRules: List<BrandDiscountRule> = emptyList()
) {
    val configuredBrandRules: List<BrandDiscountRule>
        get() = brandRules.filter { it.hasPositiveValue }

    val configuredCount: Int
        get() = configuredBrandRules.size + if (globalDiscount.isConfigured) 1 else 0

    val activeRulesCount: Int
        get() = configuredBrandRules.count { it.enabled } + if (globalDiscount.isActive) 1 else 0

    val hasAnyConfigured: Boolean
        get() = configuredCount > 0

    val isEffectivelyActive: Boolean
        get() = masterEnabled && activeRulesCount > 0
}

data class DiscountComponent(
    val label: String,
    val sourceName: String,
    val unit: DiscountUnit,
    val configuredValue: Double,
    val discountEurPerLiter: Double,
    val settlementType: DiscountSettlementType,
    val isGlobal: Boolean = false
)

data class AppliedDiscount(
    val brandComponent: DiscountComponent? = null,
    val globalComponent: DiscountComponent? = null,
    val totalDiscountEurPerLiter: Double,
    val officialPrice: Double,
    val finalPrice: Double
) {
    val components: List<DiscountComponent>
        get() = listOfNotNull(brandComponent, globalComponent)

    val hasDirect: Boolean
        get() = components.any { it.settlementType == DiscountSettlementType.DIRECT }

    val hasLoyaltyBalance: Boolean
        get() = components.any { it.settlementType == DiscountSettlementType.LOYALTY_BALANCE }

    val isMixedSettlement: Boolean
        get() = hasDirect && hasLoyaltyBalance

    val isStacked: Boolean
        get() = brandComponent != null && globalComponent != null

    val settlementShortLabel: String
        get() = when {
            isMixedSettlement -> "Directo + Saldo"
            hasDirect -> DiscountSettlementType.DIRECT.shortLabel
            else -> DiscountSettlementType.LOYALTY_BALANCE.shortLabel
        }
}

data class BrandPreset(
    val key: String,
    val displayName: String,
    val shortLabel: String,
    val matchPatterns: List<String>,
    val excludedTokens: List<String> = emptyList(),
    val defaultUnit: DiscountUnit = DiscountUnit.CENTS_PER_LITER,
    val defaultSettlementType: DiscountSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
    val suggestedNote: String = "",
    val priority: Int = 20
)

object KnownFuelBrands {
    const val KEY_REPSOL = "repsol"
    const val KEY_MOEVE = "moeve"
    const val KEY_BP = "bp"
    const val KEY_SHELL = "shell"
    const val KEY_GALP = "galp"
    const val KEY_CARREFOUR = "carrefour"
    const val KEY_BALLENOIL = "ballenoil"
    const val KEY_PLENERGY = "plenergy"
    const val KEY_PETROPRIX = "petroprix"
    const val KEY_ALCAMPO = "alcampo"
    const val KEY_EROSKI = "eroski"
    const val KEY_AVIA = "avia"
    const val KEY_Q8 = "q8"
    const val KEY_BONAREA = "bonarea"

    val ALL: List<BrandPreset> = listOf(
        BrandPreset(
            key = KEY_REPSOL,
            displayName = "Repsol (Campsa / Petronor)",
            shortLabel = "Repsol",
            matchPatterns = listOf("REPSOL", "CAMPSA", "PETRONOR"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
            suggestedNote = "Waylet",
            priority = 25
        ),
        BrandPreset(
            key = KEY_MOEVE,
            displayName = "Moeve (antes Cepsa)",
            shortLabel = "Moeve / Cepsa",
            matchPatterns = listOf("MOEVE", "CEPSA"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
            suggestedNote = "Moeve Gow",
            priority = 25
        ),
        BrandPreset(
            key = KEY_BP,
            displayName = "BP",
            shortLabel = "BP",
            matchPatterns = listOf("BP"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
            suggestedNote = "miBP",
            priority = 25
        ),
        BrandPreset(
            key = KEY_SHELL,
            displayName = "Shell / DISA",
            shortLabel = "Shell / DISA",
            matchPatterns = listOf("SHELL", "DISA"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
            suggestedNote = "Mi Energía DISA",
            priority = 25
        ),
        BrandPreset(
            key = KEY_GALP,
            displayName = "Galp",
            shortLabel = "Galp",
            matchPatterns = listOf("GALP"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
            suggestedNote = "Mundo Galp",
            priority = 25
        ),
        BrandPreset(
            key = KEY_CARREFOUR,
            displayName = "Carrefour",
            shortLabel = "Carrefour",
            matchPatterns = listOf("CARREFOUR"),
            // En MITECO existen estaciones "CEPSA-CARREFOUR" o "MOEVE-CARREFOUR" que no son hipermercados Carrefour
            excludedTokens = listOf("CEPSA", "MOEVE"),
            defaultUnit = DiscountUnit.PERCENTAGE,
            defaultSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
            suggestedNote = "ChequeAhorro",
            priority = 15
        ),
        BrandPreset(
            key = KEY_BALLENOIL,
            displayName = "Ballenoil",
            shortLabel = "Ballenoil",
            matchPatterns = listOf("BALLENOIL"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.DIRECT,
            suggestedNote = "App / OCU",
            priority = 20
        ),
        BrandPreset(
            key = KEY_PLENERGY,
            displayName = "Plenergy (Plenoil)",
            shortLabel = "Plenergy",
            matchPatterns = listOf("PLENERGY", "PLENOIL"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.DIRECT,
            suggestedNote = "",
            priority = 20
        ),
        BrandPreset(
            key = KEY_PETROPRIX,
            displayName = "Petroprix",
            shortLabel = "Petroprix",
            matchPatterns = listOf("PETROPRIX"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.DIRECT,
            suggestedNote = "",
            priority = 20
        ),
        BrandPreset(
            key = KEY_ALCAMPO,
            displayName = "Alcampo",
            shortLabel = "Alcampo",
            matchPatterns = listOf("ALCAMPO"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.DIRECT,
            suggestedNote = "",
            priority = 18
        ),
        BrandPreset(
            key = KEY_EROSKI,
            displayName = "Eroski",
            shortLabel = "Eroski",
            matchPatterns = listOf("EROSKI"),
            defaultUnit = DiscountUnit.PERCENTAGE,
            defaultSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
            suggestedNote = "Eroski Club",
            priority = 18
        ),
        BrandPreset(
            key = KEY_AVIA,
            displayName = "Avia",
            shortLabel = "Avia",
            matchPatterns = listOf("AVIA"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
            suggestedNote = "Club Avia",
            priority = 20
        ),
        BrandPreset(
            key = KEY_Q8,
            displayName = "Q8",
            shortLabel = "Q8",
            matchPatterns = listOf("Q8"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.DIRECT,
            suggestedNote = "",
            priority = 20
        ),
        BrandPreset(
            key = KEY_BONAREA,
            displayName = "BonÀrea",
            shortLabel = "BonÀrea",
            matchPatterns = listOf("BONAREA", "BON AREA"),
            defaultUnit = DiscountUnit.CENTS_PER_LITER,
            defaultSettlementType = DiscountSettlementType.DIRECT,
            suggestedNote = "",
            priority = 20
        )
    )

    private val byKey: Map<String, BrandPreset> = ALL.associateBy { it.key }

    fun findByKey(key: String): BrandPreset? = byKey[key]
}
