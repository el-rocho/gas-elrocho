package com.gasocuenca.app.domain.util

import com.gasocuenca.app.domain.model.CalculatorSettings
import com.gasocuenca.app.domain.model.SavingsComparisonResult
import com.gasocuenca.app.domain.model.StationWithMetrics

object SavingsCalculator {

    /**
     * Calcula si compensa desplazarse a [targetStation] frente a repostar en [baselineStation].
     *
     * Usa la diferencia positiva de distancia desde el punto de referencia (con factor corrector
     * de carretera 1.25 sobre Haversine) y aplica el multiplicador de modo de trayecto
     * (×2 ida y vuelta, ×1 solo desvío / de paso).
     */
    fun calculate(
        baselineStation: StationWithMetrics,
        targetStation: StationWithMetrics,
        settings: CalculatorSettings
    ): SavingsComparisonResult {
        val consumption = settings.consumptionLPer100Km.coerceAtLeast(0.0)
        val liters = settings.litersToRefuel.coerceAtLeast(0.0)

        val extraStraightKm = (targetStation.straightDistanceKm - baselineStation.straightDistanceKm)
            .coerceAtLeast(0.0)
        val extraRoadKm = GeoUtils.estimatedRoadKm(extraStraightKm)
        val effectiveTripKm = extraRoadKm * settings.tripMode.distanceMultiplier

        val litersConsumed = (effectiveTripKm / 100.0) * consumption
        // Valoramos el combustible consumido durante el trayecto al precio de la estación de referencia
        val tripFuelCost = litersConsumed * baselineStation.selectedPrice
        val grossSavings = (baselineStation.selectedPrice - targetStation.selectedPrice) * liters
        val netSavings = grossSavings - tripFuelCost

        return SavingsComparisonResult(
            baselineStation = baselineStation,
            targetStation = targetStation,
            extraStraightDistanceKm = extraStraightKm,
            extraRoadDistanceKm = extraRoadKm,
            effectiveTripKm = effectiveTripKm,
            litersConsumedOnTrip = litersConsumed,
            tripFuelCostEur = tripFuelCost,
            grossRefuelSavingsEur = grossSavings,
            netSavingsEur = netSavings
        )
    }
}
