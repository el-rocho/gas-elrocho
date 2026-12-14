package com.gasocuenca.app.domain.model

enum class LocationSource(val label: String) {
    CUENCA_DEFAULT("Cuenca capital"),
    GPS("Tu ubicación GPS"),
    CUSTOM_PIN("Punto en el mapa")
}

data class ReferenceLocation(
    val latitude: Double,
    val longitude: Double,
    val source: LocationSource
) {
    companion object {
        const val CUENCA_LAT = 40.0704
        const val CUENCA_LON = -2.1374

        val CuencaCapital = ReferenceLocation(
            latitude = CUENCA_LAT,
            longitude = CUENCA_LON,
            source = LocationSource.CUENCA_DEFAULT
        )
    }
}
