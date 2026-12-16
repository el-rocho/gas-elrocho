package com.gasocuenca.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gasocuenca.app.domain.model.CalculatorSettings
import com.gasocuenca.app.domain.model.SavingsComparisonResult
import com.gasocuenca.app.domain.model.StationWithMetrics
import com.gasocuenca.app.domain.model.TripMode
import com.gasocuenca.app.ui.components.formatDiscountEurPerLiter
import com.gasocuenca.app.ui.components.formatDistanceKm
import com.gasocuenca.app.ui.components.formatEuros
import com.gasocuenca.app.ui.components.formatFuelPrice
import com.gasocuenca.app.ui.components.formatLiters
import com.gasocuenca.app.ui.theme.LocalIsDarkTheme
import com.gasocuenca.app.ui.theme.PriceCheapGreen
import com.gasocuenca.app.ui.theme.PriceExpensiveRed
import com.gasocuenca.app.ui.theme.SavingsNegativeBgDark
import com.gasocuenca.app.ui.theme.SavingsNegativeBgLight
import com.gasocuenca.app.ui.theme.SavingsPositiveBgDark
import com.gasocuenca.app.ui.theme.SavingsPositiveBgLight
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorScreen(
    stations: List<StationWithMetrics>,
    settings: CalculatorSettings,
    baselineStationId: String?,
    targetStationId: String?,
    result: SavingsComparisonResult?,
    onSelectBaseline: (String?) -> Unit,
    onSelectTarget: (String?) -> Unit,
    onConsumptionChange: (Double) -> Unit,
    onLitersChange: (Double) -> Unit,
    onTripModeChange: (TripMode) -> Unit,
    modifier: Modifier = Modifier
) {
    if (stations.isEmpty() || result == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No hay suficientes gasolineras en el radio activo para calcular una comparativa. Amplía el radio en los filtros.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    val stationsByDistance = remember(stations) {
        stations.sortedBy { it.straightDistanceKm }
    }
    val stationsByPrice = remember(stations, result.baselineStation.station.id) {
        val sorted = stations.sortedWith(
            compareBy<StationWithMetrics> { it.selectedPrice }
                .thenBy { it.straightDistanceKm }
        )
        val withoutBaseline = sorted.filter { it.station.id != result.baselineStation.station.id }
        withoutBaseline.ifEmpty { sorted }
    }
    val favoriteStations = remember(stations) {
        stations.filter { it.isFavorite }.sortedBy { it.straightDistanceKm }
    }

    var consumptionText by remember {
        mutableStateOf(String.format(Locale.US, "%.1f", settings.consumptionLPer100Km))
    }
    var litersText by remember {
        mutableStateOf(String.format(Locale.US, "%.0f", settings.litersToRefuel))
    }

    LaunchedEffect(settings.consumptionLPer100Km) {
        val parsed = consumptionText.replace(",", ".").toDoubleOrNull()
        if (parsed == null || kotlin.math.abs(parsed - settings.consumptionLPer100Km) > 0.05) {
            consumptionText = String.format(Locale.US, "%.1f", settings.consumptionLPer100Km)
        }
    }
    LaunchedEffect(settings.litersToRefuel) {
        val parsed = litersText.replace(",", ".").toDoubleOrNull()
        if (parsed == null || kotlin.math.abs(parsed - settings.litersToRefuel) > 0.4) {
            litersText = String.format(Locale.US, "%.0f", settings.litersToRefuel)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Tarjeta de resultado neto
        SavingsResultCard(result = result, settings = settings)

        // Selectores de estaciones a comparar
        ElevatedCard(shape = RoundedCornerShape(16.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Estaciones comparadas",
                    style = MaterialTheme.typography.titleMedium
                )

                // Accesos rápidos para estación de referencia (Favoritas)
                if (favoriteStations.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        favoriteStations.forEach { fav ->
                            FilterChip(
                                selected = result.baselineStation.station.id == fav.station.id,
                                onClick = { onSelectBaseline(fav.station.id) },
                                label = {
                                    Text(
                                        text = fav.station.displayName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Favorite,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                StationDropdownPicker(
                    label = "Gasolinera habitual / cercana",
                    selected = result.baselineStation,
                    options = stationsByDistance,
                    onSelected = { onSelectBaseline(it.station.id) }
                )

                StationDropdownPicker(
                    label = "Gasolinera alternativa (más barata)",
                    selected = result.targetStation,
                    options = stationsByPrice,
                    onSelected = { onSelectTarget(it.station.id) }
                )
            }
        }

        // Parámetros de vehículo y repostaje (persistidos en DataStore)
        ElevatedCard(shape = RoundedCornerShape(16.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Datos de tu coche y repostaje",
                    style = MaterialTheme.typography.titleMedium
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = consumptionText,
                        onValueChange = { raw ->
                            consumptionText = raw
                            raw.replace(",", ".").toDoubleOrNull()?.let { value ->
                                if (value in 1.0..30.0) onConsumptionChange(value)
                            }
                        },
                        label = { Text("Consumo (L/100 km)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = litersText,
                        onValueChange = { raw ->
                            litersText = raw
                            raw.replace(",", ".").toDoubleOrNull()?.let { value ->
                                if (value in 5.0..200.0) onLitersChange(value)
                            }
                        },
                        label = { Text("Litros a repostar") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Presets rápidos de litros
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(25.0, 40.0, 50.0, 65.0, 80.0).forEach { preset ->
                        FilterChip(
                            selected = kotlin.math.abs(settings.litersToRefuel - preset) < 0.5,
                            onClick = { onLitersChange(preset) },
                            label = { Text("${preset.toInt()} L") }
                        )
                    }
                }

                // Selector Ida y vuelta vs Solo desvío
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Tipo de desplazamiento",
                        style = MaterialTheme.typography.labelLarge
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        TripMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.tripMode == mode,
                                onClick = { onTripModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = TripMode.entries.size
                                )
                            ) {
                                Text(
                                    text = mode.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Text(
                        text = settings.tripMode.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Nota sobre el factor corrector de carretera 1,25
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Los kilómetros por carretera son aproximados. Los parámetros que se configuren se guardarán automáticamente.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SavingsResultCard(
    result: SavingsComparisonResult,
    settings: CalculatorSettings
) {
    val isDark = LocalIsDarkTheme.current
    val worthIt = result.isWorthIt
    val bgColor = when {
        worthIt && isDark -> SavingsPositiveBgDark
        worthIt && !isDark -> SavingsPositiveBgLight
        !worthIt && isDark -> SavingsNegativeBgDark
        else -> SavingsNegativeBgLight
    }
    val accentColor = if (worthIt) PriceCheapGreen else PriceExpensiveRed

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = bgColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (worthIt) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = if (worthIt) "¡Te compensa ir!" else "No te compensa",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Ahorro neto estimado",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatEuros(result.netSavingsEur, signed = true),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))

            ResultBreakdownRow(
                label = "Ahorro bruto en ${settings.litersToRefuel.toInt()} L",
                value = formatEuros(result.grossRefuelSavingsEur, signed = true)
            )
            ResultBreakdownRow(
                label = "Coste combustible trayecto (${formatLiters(result.litersConsumedOnTrip)})",
                value = formatEuros(-result.tripFuelCostEur, signed = true)
            )
            ResultBreakdownRow(
                label = "Desvío real estimado",
                value = "${formatDistanceKm(result.effectiveTripKm)} (recta: ${formatDistanceKm(result.extraStraightDistanceKm)})"
            )

            val baselineDiscount = result.baselineStation.appliedDiscount
            val targetDiscount = result.targetStation.appliedDiscount
            if (baselineDiscount != null || targetDiscount != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                val discountNotes = buildList {
                    baselineDiscount?.let {
                        add(
                            "Habitual (${result.baselineStation.station.displayName}): ${
                                formatDiscountEurPerLiter(it.totalDiscountEurPerLiter)
                            } · ${it.settlementShortLabel}"
                        )
                    }
                    targetDiscount?.let {
                        add(
                            "Alternativa (${result.targetStation.station.displayName}): ${
                                formatDiscountEurPerLiter(it.totalDiscountEurPerLiter)
                            } · ${it.settlementShortLabel}"
                        )
                    }
                }
                Text(
                    text = "Incluye tus descuentos: ${discountNotes.joinToString(" | ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                )
            }
        }
    }
}

@Composable
private fun ResultBreakdownRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StationDropdownPicker(
    label: String,
    selected: StationWithMetrics,
    options: List<StationWithMetrics>,
    onSelected: (StationWithMetrics) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        val selectedPricePrefix = if (selected.hasDiscount) "↓" else ""
        OutlinedTextField(
            value = "${selected.station.displayName} · $selectedPricePrefix${formatFuelPrice(selected.selectedPrice)} (${formatDistanceKm(selected.estimatedRoadDistanceKm)})",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
            singleLine = true
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.take(30).forEach { option ->
                val optionPricePrefix = if (option.hasDiscount) "↓" else ""
                val discountSuffix = option.appliedDiscount?.let {
                    " · Dto. ${formatDiscountEurPerLiter(it.totalDiscountEurPerLiter)} (${it.settlementShortLabel})"
                }.orEmpty()
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = "${option.station.displayName} — $optionPricePrefix${formatFuelPrice(option.selectedPrice)}",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${option.station.locality.ifBlank { option.station.municipality }} · ~${formatDistanceKm(option.estimatedRoadDistanceKm)}$discountSuffix",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
