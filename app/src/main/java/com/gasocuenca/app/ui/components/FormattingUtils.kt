package com.gasocuenca.app.ui.components

import com.gasocuenca.app.domain.model.AppliedDiscount
import com.gasocuenca.app.domain.model.BrandDiscountRule
import com.gasocuenca.app.domain.model.DiscountComponent
import com.gasocuenca.app.domain.model.DiscountUnit
import com.gasocuenca.app.domain.model.DiscountsConfig
import com.gasocuenca.app.domain.model.GlobalDiscountConfig
import com.gasocuenca.app.domain.model.KnownFuelBrands
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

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

fun formatDiscountNumber(value: Double): String {
    val rounded = value.roundToLong()
    return if (abs(value - rounded.toDouble()) < 0.005) {
        rounded.toString()
    } else {
        String.format(SPANISH_LOCALE, "%.2f", value)
            .trimEnd('0')
            .trimEnd(',')
    }
}

fun formatDiscountValue(unit: DiscountUnit, value: Double, signed: Boolean = true): String {
    val prefix = if (signed) "-" else ""
    val num = formatDiscountNumber(value)
    return when (unit) {
        DiscountUnit.CENTS_PER_LITER -> "$prefix$num cént./L"
        DiscountUnit.PERCENTAGE -> "$prefix$num%"
    }
}

fun formatDiscountCompact(unit: DiscountUnit, value: Double): String {
    val num = formatDiscountNumber(value)
    return when (unit) {
        DiscountUnit.CENTS_PER_LITER -> "-${num}¢"
        DiscountUnit.PERCENTAGE -> "-$num%"
    }
}

fun formatDiscountEurPerLiter(eurPerLiter: Double): String =
    String.format(SPANISH_LOCALE, "-%.3f €/L", eurPerLiter)

fun formatRuleValueSummary(rule: BrandDiscountRule): String {
    val std = formatDiscountValue(rule.unit, rule.value, signed = true)
    if (!rule.hasDifferentPremiumValue) return std
    val prem = formatDiscountNumber(rule.premiumValue ?: rule.value)
    return when (rule.unit) {
        DiscountUnit.CENTS_PER_LITER ->
            "-${formatDiscountNumber(rule.value)} / -${prem} cént./L (Prem.)"
        DiscountUnit.PERCENTAGE ->
            "-${formatDiscountNumber(rule.value)}% / -${prem}% (Prem.)"
    }
}

fun formatGlobalDiscountSummary(config: GlobalDiscountConfig): String {
    val valueText = formatDiscountValue(config.unit, config.value, signed = true)
    val stackText = if (config.stackWithBrandDiscount) "Acumulable" else "Solo sin dto. de marca"
    return "$valueText · ${config.settlementType.shortLabel} · $stackText"
}

fun formatComponentDetail(component: DiscountComponent): String {
    val rawPart = formatDiscountCompact(component.unit, component.configuredValue)
    val eurPart = formatDiscountEurPerLiter(component.discountEurPerLiter)
    return if (component.unit == DiscountUnit.PERCENTAGE) {
        "${component.label}: $rawPart ($eurPart · ${component.settlementType.shortLabel})"
    } else {
        "${component.label}: $eurPart (${component.settlementType.shortLabel})"
    }
}

fun formatAppliedDiscountCompactBadge(discount: AppliedDiscount): String {
    val amountText = if (discount.isStacked) {
        "-${formatDiscountNumber(discount.totalDiscountEurPerLiter * 100.0)}¢"
    } else {
        val single = discount.components.firstOrNull()
        if (single != null) {
            formatDiscountCompact(single.unit, single.configuredValue)
        } else {
            "-${formatDiscountNumber(discount.totalDiscountEurPerLiter * 100.0)}¢"
        }
    }
    return "$amountText · ${discount.settlementShortLabel}"
}

fun formatDiscountsSettingsSubtitle(config: DiscountsConfig): String {
    if (!config.hasAnyConfigured) {
        return "Por marca o tarjeta (Waylet, Moeve, Carrefour…)"
    }
    if (!config.masterEnabled) {
        val count = config.configuredCount
        val noun = if (count == 1) "configurado" else "configurados"
        return "Pausados ($count $noun)"
    }
    if (config.activeRulesCount == 0) {
        return "Ninguno activo actualmente"
    }
    val parts = buildList {
        config.brandRules
            .filter { it.enabled && it.hasPositiveValue }
            .take(2)
            .forEach { rule ->
                val shortBrand = KnownFuelBrands.findByKey(rule.brandKey)?.shortLabel ?: rule.displayName
                add("$shortBrand ${formatDiscountCompact(rule.unit, rule.value)}")
            }
        val activeBrands = config.brandRules.count { it.enabled && it.hasPositiveValue }
        if (activeBrands > 2) {
            add("+${activeBrands - 2} más")
        }
        if (config.globalDiscount.isActive) {
            add("Global ${formatDiscountCompact(config.globalDiscount.unit, config.globalDiscount.value)}")
        }
    }
    return parts.joinToString(" · ")
}
