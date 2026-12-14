package com.gasocuenca.app.domain.model

enum class RadiusFilter(
    val label: String,
    val radiusKm: Double?
) {
    KM_5("5 km", 5.0),
    KM_15("15 km", 15.0),
    KM_25("25 km", 25.0),
    KM_50("50 km", 50.0),
    ALL_PROVINCE("Toda Cuenca", null)
}
