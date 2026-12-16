package com.gasocuenca.app.domain.model

data class GasStation(
    val id: String,
    val brand: String,
    val address: String,
    val locality: String,
    val municipality: String,
    val postalCode: String,
    val schedule: String,
    val is24Hours: Boolean,
    val latitude: Double,
    val longitude: Double,
    val saleType: String,
    val isRestricted: Boolean,
    val prices: Map<FuelType, Double>,
    val extraPrices: Map<String, Double> = emptyMap()
) {
    fun priceFor(fuelType: FuelType): Double? = prices[fuelType]

    val displayName: String
        get() = brand.ifBlank { "Estación de servicio" }

    val locationSummary: String
        get() = listOf(locality, municipality)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .joinToString(" · ")
}

enum class PriceTier {
    CHEAP,
    MEDIUM,
    EXPENSIVE
}

data class StationWithMetrics(
    val station: GasStation,
    val selectedPrice: Double,
    val straightDistanceKm: Double,
    val estimatedRoadDistanceKm: Double,
    val priceTier: PriceTier,
    val isFavorite: Boolean,
    val officialPrice: Double = selectedPrice,
    val appliedDiscount: AppliedDiscount? = null
) {
    val hasDiscount: Boolean
        get() = appliedDiscount != null && appliedDiscount.totalDiscountEurPerLiter > 0.0001
}
