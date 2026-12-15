package com.gasocuenca.app.domain.model

enum class LocationSource(val label: String) {
    PROVINCE_CAPITAL("Capital de provincia"),
    GPS("Tu ubicación GPS"),
    CUSTOM_PIN("Punto en el mapa")
}

data class ReferenceLocation(
    val latitude: Double,
    val longitude: Double,
    val source: LocationSource,
    val label: String = source.label
) {
    companion object {
        const val CUENCA_LAT = 40.0704
        const val CUENCA_LON = -2.1374

        fun forProvinceCapital(province: SpanishProvince): ReferenceLocation = ReferenceLocation(
            latitude = province.capitalLat,
            longitude = province.capitalLon,
            source = LocationSource.PROVINCE_CAPITAL,
            label = province.capitalLabel
        )

        val CuencaCapital = forProvinceCapital(SpanishProvince.CUENCA)
    }
}
