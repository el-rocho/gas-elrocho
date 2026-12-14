package com.gasocuenca.app.ui.components

import java.util.Locale

private val SPANISH_LOCALE = Locale("es", "ES")

fun formatFuelPrice(price: Double): String =
    String.format(SPANISH_LOCALE, "%.3f €/L", price)

fun formatFuelPriceCompact(price: Double): String =
    String.format(SPANISH_LOCALE, "%.3f €", price)

fun formatEuros(amount: Double, signed: Boolean = false): String {
    val pattern = if (signed) "%+.2f €" else "%.2f €"
    return String.format(SPANISH_LOCALE, pattern, amount)
}

fun formatDistanceKm(km: Double): String =
    if (km < 1.0) {
        "${(km * 1000).toInt()} m"
    } else {
        String.format(SPANISH_LOCALE, "%.1f km", km)
    }

fun formatLiters(liters: Double): String =
    String.format(SPANISH_LOCALE, "%.2f L", liters)
