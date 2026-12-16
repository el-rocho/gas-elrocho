package com.gasocuenca.app

import com.gasocuenca.app.domain.model.CalculatorSettings
import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.GasStation
import com.gasocuenca.app.domain.model.PriceTier
import com.gasocuenca.app.domain.model.StationWithMetrics
import com.gasocuenca.app.domain.model.TripMode
import com.gasocuenca.app.domain.util.GeoUtils
import com.gasocuenca.app.domain.util.PricePercentileUtils
import com.gasocuenca.app.domain.util.SavingsCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingsCalculatorTest {

    private fun fakeStation(
        id: String,
        price: Double,
        straightKm: Double,
        isFavorite: Boolean = false
    ): StationWithMetrics {
        val station = GasStation(
            id = id,
            brand = "Station $id",
            address = "Calle $id",
            locality = "Cuenca",
            municipality = "Cuenca",
            postalCode = "16001",
            schedule = "L-D: 24H",
            is24Hours = true,
            latitude = 40.0704,
            longitude = -2.1374,
            saleType = "P",
            isRestricted = false,
            prices = mapOf(FuelType.GASOLINA_95_E5 to price)
        )
        return StationWithMetrics(
            station = station,
            selectedPrice = price,
            straightDistanceKm = straightKm,
            estimatedRoadDistanceKm = GeoUtils.estimatedRoadKm(straightKm),
            priceTier = PriceTier.CHEAP,
            isFavorite = isFavorite
        )
    }

    @Test
    fun roundTrip_worthItWhenSavingsExceedDetourCost() {
        val near = fakeStation(id = "near", price = 1.650, straightKm = 1.0)
        val cheap = fakeStation(id = "cheap", price = 1.500, straightKm = 5.0)
        val settings = CalculatorSettings(
            consumptionLPer100Km = 6.0,
            litersToRefuel = 50.0,
            tripMode = TripMode.ROUND_TRIP
        )

        val result = SavingsCalculator.calculate(near, cheap, settings)

        // Extra straight = 4.0 km -> road = 5.0 km -> round-trip = 10.0 km
        assertEquals(4.0, result.extraStraightDistanceKm, 0.001)
        assertEquals(5.0, result.extraRoadDistanceKm, 0.001)
        assertEquals(10.0, result.effectiveTripKm, 0.001)
        // Liters burned = 0.6 L * 1.65 €/L = 0.99 €
        assertEquals(0.99, result.tripFuelCostEur, 0.001)
        // Gross savings = (1.65 - 1.50) * 50 = 7.50 €
        assertEquals(7.50, result.grossRefuelSavingsEur, 0.001)
        // Net savings = 7.50 - 0.99 = 6.51 €
        assertEquals(6.51, result.netSavingsEur, 0.001)
        assertTrue(result.isWorthIt)
    }

    @Test
    fun roundTrip_notWorthItWhenStationTooFarForSmallDiscount() {
        val near = fakeStation(id = "near", price = 1.550, straightKm = 1.0)
        val far = fakeStation(id = "far", price = 1.520, straightKm = 21.0)
        val settings = CalculatorSettings(
            consumptionLPer100Km = 7.5,
            litersToRefuel = 40.0,
            tripMode = TripMode.ROUND_TRIP
        )

        val result = SavingsCalculator.calculate(near, far, settings)

        // Extra straight = 20 km -> road = 25 km -> round-trip = 50 km -> 3.75 L * 1.55 = 5.8125 €
        // Gross savings = 0.03 * 40 = 1.20 € -> net = -4.6125 €
        assertFalse(result.isWorthIt)
        assertTrue(result.netSavingsEur < 0.0)
    }

    @Test
    fun detourOneWay_halvesEffectiveDistanceComparedToRoundTrip() {
        val near = fakeStation(id = "near", price = 1.600, straightKm = 2.0)
        val cheap = fakeStation(id = "cheap", price = 1.540, straightKm = 10.0)

        val roundTrip = SavingsCalculator.calculate(
            near,
            cheap,
            CalculatorSettings(consumptionLPer100Km = 6.5, litersToRefuel = 45.0, tripMode = TripMode.ROUND_TRIP)
        )
        val oneWay = SavingsCalculator.calculate(
            near,
            cheap,
            CalculatorSettings(consumptionLPer100Km = 6.5, litersToRefuel = 45.0, tripMode = TripMode.DETOUR_ONE_WAY)
        )

        assertEquals(roundTrip.effectiveTripKm / 2.0, oneWay.effectiveTripKm, 0.001)
        assertEquals(roundTrip.tripFuelCostEur / 2.0, oneWay.tripFuelCostEur, 0.001)
        assertTrue(oneWay.netSavingsEur > roundTrip.netSavingsEur)
    }

    @Test
    fun pricePercentiles_classifyCheapMediumAndExpensive() {
        val prices = listOf(1.40, 1.45, 1.50, 1.55, 1.60, 1.65, 1.70)
        val summary = PricePercentileUtils.summarize(prices)!!

        assertEquals(1.40, summary.minPrice, 0.001)
        assertEquals(1.55, summary.averagePrice, 0.001)
        assertEquals(1.70, summary.maxPrice, 0.001)
        assertEquals(PriceTier.CHEAP, PricePercentileUtils.classifyPrice(1.40, prices))
        assertEquals(PriceTier.MEDIUM, PricePercentileUtils.classifyPrice(1.55, prices))
        assertEquals(PriceTier.EXPENSIVE, PricePercentileUtils.classifyPrice(1.70, prices))

        // Si todos los precios son iguales, todas se muestran como baratas
        val identical = listOf(1.50, 1.50, 1.50)
        assertEquals(PriceTier.CHEAP, PricePercentileUtils.classifyPrice(1.50, identical))
    }

    @Test
    fun resolveDefaultBaseline_usesNearestFavoriteWhenFavoritesExist() {
        val nearestNonFav = fakeStation(id = "moeve", price = 1.799, straightKm = 1.5, isFavorite = false)
        val nearerFav = fakeStation(id = "ballenoil", price = 1.599, straightKm = 3.2, isFavorite = true)
        val fartherFav = fakeStation(id = "alcampo", price = 1.529, straightKm = 5.3, isFavorite = true)

        // Sin favoritas -> elige la más cercana en general
        val noFavsList = listOf(
            nearestNonFav,
            nearerFav.copy(isFavorite = false),
            fartherFav.copy(isFavorite = false)
        )
        assertEquals("moeve", SavingsCalculator.resolveDefaultBaseline(noFavsList)?.station?.id)

        // Con una sola favorita (aunque esté más lejos) -> elige esa favorita
        val singleFavList = listOf(
            nearestNonFav,
            nearerFav.copy(isFavorite = false),
            fartherFav
        )
        assertEquals("alcampo", SavingsCalculator.resolveDefaultBaseline(singleFavList)?.station?.id)

        // Con varias favoritas -> elige la más cercana entre las favoritas
        val multiFavList = listOf(nearestNonFav, fartherFav, nearerFav)
        assertEquals("ballenoil", SavingsCalculator.resolveDefaultBaseline(multiFavList)?.station?.id)
    }

    @Test
    fun resolveDefaultTarget_neverMatchesBaselineWhenAlternativesExist() {
        val cheapest = fakeStation(id = "alcampo", price = 1.529, straightKm = 2.0, isFavorite = true)
        val secondCheapest = fakeStation(id = "ballenoil", price = 1.549, straightKm = 3.5, isFavorite = false)
        val expensive = fakeStation(id = "moeve", price = 1.799, straightKm = 1.0, isFavorite = false)
        val stations = listOf(expensive, cheapest, secondCheapest)

        // Si la habitual no es la más barata, elige la más barata
        assertEquals(
            "alcampo",
            SavingsCalculator.resolveDefaultTarget(stations, baselineStation = expensive)?.station?.id
        )

        // Si la habitual coincide con la más barata, elige la siguiente más barata
        assertEquals(
            "ballenoil",
            SavingsCalculator.resolveDefaultTarget(stations, baselineStation = cheapest)?.station?.id
        )

        // Si solo existe una estación en el radio, no falla y devuelve esa misma
        assertEquals(
            "alcampo",
            SavingsCalculator.resolveDefaultTarget(listOf(cheapest), baselineStation = cheapest)?.station?.id
        )
    }
}
