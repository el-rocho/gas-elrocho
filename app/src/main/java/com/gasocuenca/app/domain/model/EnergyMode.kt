package com.gasocuenca.app.domain.model

enum class EnergyMode(val label: String) {
    FUEL("Gasolineras"),
    EV("Electrolineras");

    fun toggled(): EnergyMode = when (this) {
        FUEL -> EV
        EV -> FUEL
    }
}
