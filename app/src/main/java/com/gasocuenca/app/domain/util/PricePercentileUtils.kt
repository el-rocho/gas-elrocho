package com.gasocuenca.app.domain.util

import com.gasocuenca.app.domain.model.PriceTier

data class PriceSummary(
    val minPrice: Double,
    val averagePrice: Double,
    val maxPrice: Double,
    val stationCount: Int
)

object PricePercentileUtils {

    fun summarize(prices: List<Double>): PriceSummary? {
        if (prices.isEmpty()) return null
        return PriceSummary(
            minPrice = prices.min(),
            averagePrice = prices.average(),
            maxPrice = prices.max(),
            stationCount = prices.size
        )
    }

    /**
     * Clasifica cada precio por su percentil empírico dentro del conjunto activo:
     * - <= 33%: barato (verde)
     * - 33%..67%: intermedio (amarillo/naranja)
     * - > 67%: caro (rojo)
     */
    fun classifyPrice(price: Double, allPricesInRadius: List<Double>): PriceTier {
        if (allPricesInRadius.size <= 1) return PriceTier.CHEAP
        val min = allPricesInRadius.min()
        val max = allPricesInRadius.max()
        if (max - min < 0.0001) return PriceTier.CHEAP

        val strictlyLowerCount = allPricesInRadius.count { it < price }
        val percentile = strictlyLowerCount.toDouble() / (allPricesInRadius.size - 1).toDouble()

        return when {
            percentile <= 0.33 -> PriceTier.CHEAP
            percentile <= 0.67 -> PriceTier.MEDIUM
            else -> PriceTier.EXPENSIVE
        }
    }
}
