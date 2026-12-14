package com.gasocuenca.app.domain.util

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {
    private const val EARTH_RADIUS_KM = 6371.0088

    /**
     * Factor corrector sobre la distancia en línea recta (Haversine)
     * para aproximar los kilómetros reales por carretera.
     */
    const val ROAD_DISTANCE_FACTOR = 1.25

    fun haversineKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(rLat1) * cos(rLat2) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun estimatedRoadKm(straightKm: Double): Double {
        return (straightKm.coerceAtLeast(0.0)) * ROAD_DISTANCE_FACTOR
    }
}
