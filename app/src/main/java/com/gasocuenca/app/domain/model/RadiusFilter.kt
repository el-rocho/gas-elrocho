package com.gasocuenca.app.domain.model

enum class RadiusFilter(
    val label: String,
    val radiusKm: Double?
) {
    KM_5("5 km", 5.0),
    KM_10("10 km", 10.0),
    KM_15("15 km", 15.0),
    ALL_PROVINCE("Toda la provincia", null)
}
