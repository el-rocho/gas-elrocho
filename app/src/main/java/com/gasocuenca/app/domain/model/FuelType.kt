package com.gasocuenca.app.domain.model

enum class FuelType(
    val shortLabel: String,
    val displayName: String,
    val jsonKey: String
) {
    GASOLINA_95_E5(
        shortLabel = "95 E5",
        displayName = "Gasolina 95 E5",
        jsonKey = "Precio Gasolina 95 E5"
    ),
    GASOLINA_98_E5(
        shortLabel = "98 E5",
        displayName = "Gasolina 98 E5",
        jsonKey = "Precio Gasolina 98 E5"
    ),
    GASOLEO_A(
        shortLabel = "Diésel A",
        displayName = "Gasóleo A (Diésel)",
        jsonKey = "Precio Gasoleo A"
    ),
    GASOLEO_PREMIUM(
        shortLabel = "Diésel +",
        displayName = "Gasóleo Premium",
        jsonKey = "Precio Gasoleo Premium"
    )
}
