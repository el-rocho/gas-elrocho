package com.gasocuenca.app

import com.gasocuenca.app.data.local.UserPreferencesStore
import com.gasocuenca.app.domain.model.BrandDiscountRule
import com.gasocuenca.app.domain.model.CalculatorSettings
import com.gasocuenca.app.domain.model.DiscountSettlementType
import com.gasocuenca.app.domain.model.DiscountUnit
import com.gasocuenca.app.domain.model.DiscountsConfig
import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.GasStation
import com.gasocuenca.app.domain.model.GlobalDiscountConfig
import com.gasocuenca.app.domain.model.KnownFuelBrands
import com.gasocuenca.app.domain.model.PriceTier
import com.gasocuenca.app.domain.model.StationWithMetrics
import com.gasocuenca.app.domain.model.TripMode
import com.gasocuenca.app.domain.util.DiscountEngine
import com.gasocuenca.app.domain.util.GeoUtils
import com.gasocuenca.app.domain.util.PricePercentileUtils
import com.gasocuenca.app.domain.util.SavingsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BrandDiscountsTest {

    private fun station(
        id: String,
        brand: String,
        price95: Double = 1.600,
        price98: Double = 1.750,
        priceDiesel: Double = 1.500,
        priceDieselPlus: Double = 1.620
    ): GasStation = GasStation(
        id = id,
        brand = brand,
        address = "Calle Test 1",
        locality = "Cuenca",
        municipality = "Cuenca",
        postalCode = "16001",
        schedule = "L-D: 24H",
        is24Hours = true,
        latitude = 40.0704,
        longitude = -2.1374,
        saleType = "P",
        isRestricted = false,
        prices = mapOf(
            FuelType.GASOLINA_95_E5 to price95,
            FuelType.GASOLINA_98_E5 to price98,
            FuelType.GASOLEO_A to priceDiesel,
            FuelType.GASOLEO_PREMIUM to priceDieselPlus
        )
    )

    private fun presetRule(
        key: String,
        unit: DiscountUnit,
        value: Double,
        premiumValue: Double? = null,
        settlementType: DiscountSettlementType = DiscountSettlementType.LOYALTY_BALANCE,
        enabled: Boolean = true,
        note: String = ""
    ): BrandDiscountRule {
        val preset = KnownFuelBrands.findByKey(key)!!
        return BrandDiscountRule(
            id = key,
            brandKey = key,
            displayName = preset.displayName,
            matchPatterns = preset.matchPatterns,
            unit = unit,
            value = value,
            premiumValue = premiumValue,
            settlementType = settlementType,
            enabled = enabled,
            note = note
        )
    }

    @Test
    fun centsAndPercentageDiscounts_calculateExactPricesAndDistinguishPremium() {
        val repsol = station(id = "1", brand = "E.S. CAMPSA CUENCA", price95 = 1.650, price98 = 1.800)
        val bp = station(id = "2", brand = "BP OIL", price95 = 1.640, priceDieselPlus = 1.690)
        val carrefour = station(id = "3", brand = "CARREFOUR", price95 = 1.500)

        val config = DiscountsConfig(
            masterEnabled = true,
            brandRules = listOf(
                presetRule(
                    key = KnownFuelBrands.KEY_REPSOL,
                    unit = DiscountUnit.CENTS_PER_LITER,
                    value = 10.0,
                    settlementType = DiscountSettlementType.LOYALTY_BALANCE,
                    note = "Waylet"
                ),
                presetRule(
                    key = KnownFuelBrands.KEY_BP,
                    unit = DiscountUnit.CENTS_PER_LITER,
                    value = 3.0,
                    premiumValue = 10.0,
                    settlementType = DiscountSettlementType.LOYALTY_BALANCE
                ),
                presetRule(
                    key = KnownFuelBrands.KEY_CARREFOUR,
                    unit = DiscountUnit.PERCENTAGE,
                    value = 8.0,
                    settlementType = DiscountSettlementType.LOYALTY_BALANCE,
                    note = "ChequeAhorro"
                )
            )
        )

        // Campsa coincide con grupo Repsol (Waylet -10 cént./L)
        val repsol95 = DiscountEngine.resolveDiscount(repsol, FuelType.GASOLINA_95_E5, 1.650, config)
        assertNotNull(repsol95)
        assertEquals(0.100, repsol95!!.totalDiscountEurPerLiter, 0.0001)
        assertEquals(1.550, repsol95.finalPrice, 0.0001)
        assertTrue(repsol95.hasLoyaltyBalance)
        assertFalse(repsol95.hasDirect)

        // BP diferencia estándar (3 cént./L) vs Premium (10 cént./L)
        val bp95 = DiscountEngine.resolveDiscount(bp, FuelType.GASOLINA_95_E5, 1.640, config)!!
        assertEquals(0.030, bp95.totalDiscountEurPerLiter, 0.0001)
        assertEquals(1.610, bp95.finalPrice, 0.0001)

        val bpDieselPlus = DiscountEngine.resolveDiscount(bp, FuelType.GASOLEO_PREMIUM, 1.690, config)!!
        assertEquals(0.100, bpDieselPlus.totalDiscountEurPerLiter, 0.0001)
        assertEquals(1.590, bpDieselPlus.finalPrice, 0.0001)

        // Carrefour aplica porcentaje sobre el precio oficial (8% de 1.500 = 0.120 €/L)
        val carrefour95 = DiscountEngine.resolveDiscount(carrefour, FuelType.GASOLINA_95_E5, 1.500, config)!!
        assertEquals(0.120, carrefour95.totalDiscountEurPerLiter, 0.0001)
        assertEquals(1.380, carrefour95.finalPrice, 0.0001)
    }

    @Test
    fun brandMatching_handlesAliasesShortTokensAndCompositeSignsSafely() {
        val bpRule = presetRule(KnownFuelBrands.KEY_BP, DiscountUnit.CENTS_PER_LITER, 5.0)
        val q8Rule = presetRule(KnownFuelBrands.KEY_Q8, DiscountUnit.CENTS_PER_LITER, 5.0)
        val moeveRule = presetRule(KnownFuelBrands.KEY_MOEVE, DiscountUnit.CENTS_PER_LITER, 7.0)
        val carrefourRule = presetRule(KnownFuelBrands.KEY_CARREFOUR, DiscountUnit.PERCENTAGE, 8.0)
        val plenergyRule = presetRule(KnownFuelBrands.KEY_PLENERGY, DiscountUnit.CENTS_PER_LITER, 2.0)

        // Palabras cortas BP / Q8 no generan falsos positivos dentro de otras palabras
        assertTrue(DiscountEngine.matchesBrandName("BP CUENCA", bpRule))
        assertTrue(DiscountEngine.matchesBrandName("E.S. BP-12", bpRule))
        assertFalse(DiscountEngine.matchesBrandName("SUBPRODUCTOS PETROLIFEROS", bpRule))
        assertTrue(DiscountEngine.matchesBrandName("Q8 EASY", q8Rule))
        assertFalse(DiscountEngine.matchesBrandName("AQ800 ENERGIA", q8Rule))

        // Rebrandings Cepsa -> Moeve y Plenoil -> Plenergy
        assertTrue(DiscountEngine.matchesBrandName("CEPSA", moeveRule))
        assertTrue(DiscountEngine.matchesBrandName("MOEVE EXPRESS", moeveRule))
        assertTrue(DiscountEngine.matchesBrandName("PLENOIL CUENCA", plenergyRule))
        assertTrue(DiscountEngine.matchesBrandName("PLENERGY", plenergyRule))

        // Rótulo mixto CEPSA-CARREFOUR corresponde a Moeve/Cepsa, no a hipermercado Carrefour (8%)
        assertTrue(DiscountEngine.matchesBrandName("CEPSA-CARREFOUR", moeveRule))
        assertFalse(DiscountEngine.matchesBrandName("CEPSA-CARREFOUR", carrefourRule))
        assertFalse(DiscountEngine.matchesBrandName("MOEVE CARREFOUR", carrefourRule))
        assertTrue(DiscountEngine.matchesBrandName("CARREFOUR", carrefourRule))
    }

    @Test
    fun globalDiscount_supportsStackableAndNonStackableModesAndDirectVsLoyaltyMath() {
        val galpStation = station(id = "galp", brand = "GALP", price95 = 1.600)
        val lowCostStation = station(id = "low", brand = "PETROPRIX", price95 = 1.450)

        // 1) Marca en SALDO (5 cént./L) + Global ACUMULABLE en SALDO (3%) -> ambos sobre oficial (1.600)
        val stackedLoyaltyConfig = DiscountsConfig(
            masterEnabled = true,
            brandRules = listOf(
                presetRule(
                    key = KnownFuelBrands.KEY_GALP,
                    unit = DiscountUnit.CENTS_PER_LITER,
                    value = 5.0,
                    settlementType = DiscountSettlementType.LOYALTY_BALANCE
                )
            ),
            globalDiscount = GlobalDiscountConfig(
                enabled = true,
                unit = DiscountUnit.PERCENTAGE,
                value = 3.0,
                settlementType = DiscountSettlementType.LOYALTY_BALANCE,
                stackWithBrandDiscount = true,
                note = "ING"
            )
        )
        val galpStacked = DiscountEngine.resolveDiscount(galpStation, FuelType.GASOLINA_95_E5, 1.600, stackedLoyaltyConfig)!!
        assertTrue(galpStacked.isStacked)
        assertEquals(0.050, galpStacked.brandComponent!!.discountEurPerLiter, 0.0001)
        assertEquals(0.048, galpStacked.globalComponent!!.discountEurPerLiter, 0.0001)
        assertEquals(0.098, galpStacked.totalDiscountEurPerLiter, 0.0001)
        assertEquals(1.502, galpStacked.finalPrice, 0.0001)
        assertEquals("Saldo", galpStacked.settlementShortLabel)

        // 2) Marca DIRECTA (5 cént./L -> 1.550 en ticket) + Global ACUMULABLE en % (3% sobre 1.550 = 0.0465)
        val stackedDirectPlusLoyalty = stackedLoyaltyConfig.copy(
            brandRules = listOf(
                presetRule(
                    key = KnownFuelBrands.KEY_GALP,
                    unit = DiscountUnit.CENTS_PER_LITER,
                    value = 5.0,
                    settlementType = DiscountSettlementType.DIRECT
                )
            )
        )
        val galpMixed = DiscountEngine.resolveDiscount(galpStation, FuelType.GASOLINA_95_E5, 1.600, stackedDirectPlusLoyalty)!!
        assertTrue(galpMixed.isMixedSettlement)
        assertEquals("Directo + Saldo", galpMixed.settlementShortLabel)
        assertEquals(0.050, galpMixed.brandComponent!!.discountEurPerLiter, 0.0001)
        assertEquals(0.0465, galpMixed.globalComponent!!.discountEurPerLiter, 0.0001)
        assertEquals(1.5035, galpMixed.finalPrice, 0.0001)

        // 3) Global NO ACUMULABLE -> solo aplica en marcas sin descuento propio
        val nonStackableConfig = stackedLoyaltyConfig.copy(
            globalDiscount = stackedLoyaltyConfig.globalDiscount.copy(stackWithBrandDiscount = false)
        )
        val galpOnlyBrand = DiscountEngine.resolveDiscount(galpStation, FuelType.GASOLINA_95_E5, 1.600, nonStackableConfig)!!
        assertFalse(galpOnlyBrand.isStacked)
        assertNull(galpOnlyBrand.globalComponent)
        assertEquals(1.550, galpOnlyBrand.finalPrice, 0.0001)

        val petroprixGlobalOnly = DiscountEngine.resolveDiscount(lowCostStation, FuelType.GASOLINA_95_E5, 1.450, nonStackableConfig)!!
        assertNull(petroprixGlobalOnly.brandComponent)
        assertNotNull(petroprixGlobalOnly.globalComponent)
        assertEquals(1.450 * 0.97, petroprixGlobalOnly.finalPrice, 0.0001)

        // 4) Interruptor maestro pausado -> devuelve null (precios oficiales)
        val pausedConfig = stackedLoyaltyConfig.copy(masterEnabled = false)
        assertNull(DiscountEngine.resolveDiscount(galpStation, FuelType.GASOLINA_95_E5, 1.600, pausedConfig))
    }

    @Test
    fun discountsAffectPercentilesAndSavingsCalculatorConsistently() {
        val repsolNear = station(id = "repsol", brand = "REPSOL", price95 = 1.680)
        val lowCostFar = station(id = "low", brand = "PLENOIL", price95 = 1.500)
        val expensiveOther = station(id = "other", brand = "OTRA", price95 = 1.670)

        val config = DiscountsConfig(
            masterEnabled = true,
            brandRules = listOf(
                presetRule(
                    key = KnownFuelBrands.KEY_REPSOL,
                    unit = DiscountUnit.CENTS_PER_LITER,
                    value = 25.0,
                    settlementType = DiscountSettlementType.LOYALTY_BALANCE
                )
            )
        )

        val repsolDiscount = DiscountEngine.resolveDiscount(repsolNear, FuelType.GASOLINA_95_E5, 1.680, config)!!
        val effectivePrices = listOf(repsolDiscount.finalPrice, 1.500, 1.670)

        // Repsol pasa de 1.680 a 1.430 €/L -> se clasifica como barata (CHEAP)
        assertEquals(PriceTier.CHEAP, PricePercentileUtils.classifyPrice(repsolDiscount.finalPrice, effectivePrices))

        val baseline = StationWithMetrics(
            station = repsolNear,
            selectedPrice = repsolDiscount.finalPrice,
            officialPrice = 1.680,
            appliedDiscount = repsolDiscount,
            straightDistanceKm = 1.0,
            estimatedRoadDistanceKm = GeoUtils.estimatedRoadKm(1.0),
            priceTier = PriceTier.CHEAP,
            isFavorite = true
        )
        val target = StationWithMetrics(
            station = lowCostFar,
            selectedPrice = 1.500,
            officialPrice = 1.500,
            appliedDiscount = null,
            straightDistanceKm = 6.0,
            estimatedRoadDistanceKm = GeoUtils.estimatedRoadKm(6.0),
            priceTier = PriceTier.MEDIUM,
            isFavorite = false
        )

        val comparison = SavingsCalculator.calculate(
            baselineStation = baseline,
            targetStation = target,
            settings = CalculatorSettings(consumptionLPer100Km = 6.5, litersToRefuel = 45.0, tripMode = TripMode.ROUND_TRIP)
        )
        assertFalse(comparison.isWorthIt)
        assertTrue(comparison.netSavingsEur < 0.0)
        assertEquals(1.670, expensiveOther.priceFor(FuelType.GASOLINA_95_E5)!!, 0.0001)
    }

    @Test
    fun discountPersistenceJson_roundTripsBrandRulesAndGlobalConfig() {
        val rules = listOf(
            presetRule(
                key = KnownFuelBrands.KEY_REPSOL,
                unit = DiscountUnit.CENTS_PER_LITER,
                value = 15.0,
                premiumValue = 20.0,
                settlementType = DiscountSettlementType.LOYALTY_BALANCE,
                note = "Waylet"
            ),
            BrandDiscountRule(
                id = "custom-1",
                brandKey = DiscountEngine.buildCustomBrandKey("Cooperativa San Isidro"),
                displayName = "Cooperativa San Isidro",
                matchPatterns = listOf("Cooperativa San Isidro"),
                unit = DiscountUnit.PERCENTAGE,
                value = 4.5,
                settlementType = DiscountSettlementType.DIRECT,
                enabled = true
            )
        )
        val encodedRules = UserPreferencesStore.encodeBrandRules(rules)
        val decodedRules = UserPreferencesStore.decodeBrandRules(encodedRules)
        assertEquals(rules, decodedRules)

        val global = GlobalDiscountConfig(
            enabled = true,
            unit = DiscountUnit.PERCENTAGE,
            value = 3.0,
            settlementType = DiscountSettlementType.LOYALTY_BALANCE,
            stackWithBrandDiscount = false,
            note = "Tarjeta"
        )
        val encodedGlobal = UserPreferencesStore.encodeGlobalDiscount(global)
        val decodedGlobal = UserPreferencesStore.decodeGlobalDiscount(encodedGlobal)
        assertEquals(global, decodedGlobal)

        // Tolerancia ante JSON corrupto
        assertTrue(UserPreferencesStore.decodeBrandRules("invalid-json").isEmpty())
        assertEquals(GlobalDiscountConfig(), UserPreferencesStore.decodeGlobalDiscount("invalid-json"))
    }
}
