package com.gasocuenca.app.domain.model

enum class TripMode(
    val label: String,
    val description: String,
    val distanceMultiplier: Double
) {
    ROUND_TRIP(
        label = "Ida y vuelta",
        description = "Multiplica la distancia adicional ×2",
        distanceMultiplier = 2.0
    ),
    DETOUR_ONE_WAY(
        label = "Solo desvío / de paso",
        description = "Cuenta solo el desvío de ida (×1)",
        distanceMultiplier = 1.0
    )
}

data class CalculatorSettings(
    val consumptionLPer100Km: Double = 6.5,
    val litersToRefuel: Double = 45.0,
    val tripMode: TripMode = TripMode.ROUND_TRIP
)

data class SavingsComparisonResult(
    val baselineStation: StationWithMetrics,
    val targetStation: StationWithMetrics,
    val extraStraightDistanceKm: Double,
    val extraRoadDistanceKm: Double,
    val effectiveTripKm: Double,
    val litersConsumedOnTrip: Double,
    val tripFuelCostEur: Double,
    val grossRefuelSavingsEur: Double,
    val netSavingsEur: Double
) {
    val isWorthIt: Boolean
        get() = netSavingsEur > 0.005
}
