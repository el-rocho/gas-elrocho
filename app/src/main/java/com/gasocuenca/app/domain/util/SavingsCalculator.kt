package com.gasocuenca.app.domain.util

import com.gasocuenca.app.domain.model.CalculatorSettings
import com.gasocuenca.app.domain.model.SavingsComparisonResult
import com.gasocuenca.app.domain.model.StationWithMetrics

object SavingsCalculator {

    /**
     * Resuelve la estación habitual por defecto para la comparativa:
     * - Si el usuario tiene gasolineras favoritas dentro del radio activo, elige la más cercana entre ellas.
     * - Si no hay favoritas, utiliza la gasolinera más cercana en general.
     */
    fun resolveDefaultBaseline(stations: List<StationWithMetrics>): StationWithMetrics? {
        val nearestFavorite = stations
            .filter { it.isFavorite }
            .minByOrNull { it.straightDistanceKm }
        return nearestFavorite ?: stations.minByOrNull { it.straightDistanceKm }
    }

    /**
     * Resuelve la estación alternativa más barata asegurando que nunca coincida con [baselineStation]
     * (si hay más de una estación disponible, elige la siguiente más barata).
     */
    fun resolveDefaultTarget(
        stations: List<StationWithMetrics>,
        baselineStation: StationWithMetrics?
    ): StationWithMetrics? {
        val sortedByPrice = stations.sortedWith(
            compareBy<StationWithMetrics> { it.selectedPrice }
                .thenBy { it.straightDistanceKm }
        )
        if (baselineStation == null) return sortedByPrice.firstOrNull()
        return sortedByPrice.firstOrNull { it.station.id != baselineStation.station.id }
            ?: sortedByPrice.firstOrNull()
    }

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
