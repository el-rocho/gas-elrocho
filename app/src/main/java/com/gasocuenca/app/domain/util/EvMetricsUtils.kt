package com.gasocuenca.app.domain.util

import com.gasocuenca.app.domain.model.EvConnectorFilter
import com.gasocuenca.app.domain.model.EvPowerFilter
import com.gasocuenca.app.domain.model.EvRankingSortOrder
import com.gasocuenca.app.domain.model.EvStation
import com.gasocuenca.app.domain.model.EvStationWithMetrics
import com.gasocuenca.app.domain.model.EvSummary
import com.gasocuenca.app.domain.model.RadiusFilter
import com.gasocuenca.app.domain.model.ReferenceLocation

data class EvDerivedResult(
    val stationsInRadius: List<EvStationWithMetrics>,
    val summary: EvSummary?,
    val filteredRankingStations: List<EvStationWithMetrics>
)

object EvMetricsUtils {

    fun computeDerived(
        rawStations: List<EvStation>,
        referenceLocation: ReferenceLocation,
        radiusFilter: RadiusFilter,
        powerFilter: EvPowerFilter,
        connectorFilter: EvConnectorFilter,
        onlyCardPayment: Boolean,
        favoriteIds: Set<String>,
        searchQuery: String,
        onlyFavorites: Boolean,
        sortOrder: EvRankingSortOrder
    ): EvDerivedResult {
        val radiusKm = radiusFilter.radiusKm

        val stationsInRadius = rawStations.mapNotNull { station ->
            if (!station.matchesPowerFilter(powerFilter)) return@mapNotNull null
            if (!station.matchesConnectorFilter(connectorFilter)) return@mapNotNull null
            if (onlyCardPayment && !station.supportsBankCard) return@mapNotNull null

            val straightKm = GeoUtils.haversineKm(
                referenceLocation.latitude,
                referenceLocation.longitude,
                station.latitude,
                station.longitude
            )
            if (radiusKm != null && straightKm > radiusKm) return@mapNotNull null

            EvStationWithMetrics(
                station = station,
                straightDistanceKm = straightKm,
                estimatedRoadDistanceKm = GeoUtils.estimatedRoadKm(straightKm),
                powerTier = station.powerTier,
                isFavorite = station.id in favoriteIds
            )
        }.sortedWith(
            compareByDescending<EvStationWithMetrics> { it.station.maxPowerKw }
                .thenBy { it.straightDistanceKm }
        )

        val summary = if (stationsInRadius.isEmpty()) {
            null
        } else {
            EvSummary(
                maxPowerKw = stationsInRadius.maxOf { it.station.maxPowerKw },
                fastStationCount = stationsInRadius.count { it.station.maxPowerKw >= 50.0 },
                totalSockets = stationsInRadius.sumOf { it.station.totalSockets },
                stationCount = stationsInRadius.size
            )
        }

        val query = searchQuery.trim().lowercase()
        val rankingFiltered = stationsInRadius
            .filter { item ->
                if (onlyFavorites && !item.isFavorite) return@filter false
                if (query.isEmpty()) return@filter true
                item.station.name.lowercase().contains(query) ||
                    item.station.operatorName.lowercase().contains(query) ||
                    item.station.municipality.lowercase().contains(query) ||
                    item.station.address.lowercase().contains(query) ||
                    item.station.primaryConnectorSummary.lowercase().contains(query)
            }
            .let { list ->
                when (sortOrder) {
                    EvRankingSortOrder.POWER -> list.sortedWith(
                        compareByDescending<EvStationWithMetrics> { it.station.maxPowerKw }
                            .thenBy { it.straightDistanceKm }
                    )
                    EvRankingSortOrder.DISTANCE -> list.sortedWith(
                        compareBy<EvStationWithMetrics> { it.straightDistanceKm }
                            .thenByDescending { it.station.maxPowerKw }
                    )
                }
            }

        return EvDerivedResult(
            stationsInRadius = stationsInRadius,
            summary = summary,
            filteredRankingStations = rankingFiltered
        )
    }
}
