package com.gasocuenca.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.gasocuenca.app.domain.model.DiscountSettlementType
import com.gasocuenca.app.domain.model.DiscountsConfig
import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.StationWithMetrics
import com.gasocuenca.app.domain.util.DiscountEngine
import com.gasocuenca.app.ui.theme.PriceCheapGreen
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StationDetailSheet(
    item: StationWithMetrics,
    selectedFuel: FuelType,
    discountsConfig: DiscountsConfig,
    onToggleFavorite: (String) -> Unit,
    onCompareInCalculator: (String) -> Unit,
    onConfigureBrandDiscount: (String) -> Unit,
    onNavigationError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val station = item.station
    val matchedRule = remember(station.brand, discountsConfig.brandRules) {
        DiscountEngine.findMatchingRuleForStationBrand(station.brand, discountsConfig.brandRules)
    }
    val matchedPreset = remember(station.brand) {
        DiscountEngine.findPresetForStationBrand(station.brand)
    }
    val actionBrandLabel = matchedRule?.displayName
        ?: matchedPreset?.shortLabel
        ?: station.displayName

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Cabecera: Rótulo + Favorito
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = station.displayName,
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (station.locationSummary.isNotBlank()) {
                        Text(
                            text = station.locationSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = { onToggleFavorite(station.id) }) {
                    Icon(
                        imageVector = if (item.isFavorite) {
                            Icons.Rounded.Favorite
                        } else {
                            Icons.Rounded.FavoriteBorder
                        },
                        contentDescription = if (item.isFavorite) {
                            "Quitar de favoritos"
                        } else {
                            "Guardar como favorita"
                        },
                        tint = if (item.isFavorite) {
                            Color(0xFFE11D48)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            // Etiquetas destacadas (24H / Restringida / Tipo de descuento aplicado)
            val hasTags = station.is24Hours || station.isRestricted || item.hasDiscount
            if (hasTags) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (station.is24Hours) {
                        Surface(
                            color = PriceCheapGreen.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "ABIERTA 24H",
                                color = PriceCheapGreen,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (station.isRestricted) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Solo socios / Cooperativa",
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                    item.appliedDiscount?.let { discount ->
                        if (discount.hasDirect) {
                            SettlementTypeBadge(
                                settlementType = DiscountSettlementType.DIRECT,
                                useLongLabel = true
                            )
                        }
                        if (discount.hasLoyaltyBalance) {
                            SettlementTypeBadge(
                                settlementType = DiscountSettlementType.LOYALTY_BALANCE,
                                useLongLabel = true
                            )
                        }
                    }
                }
            }

            // Dirección y distancia
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.Place,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    val fullAddress = buildString {
                        append(station.address.ifBlank { "Dirección no disponible" })
                        if (station.postalCode.isNotBlank()) {
                            append(" (${station.postalCode})")
                        }
                    }
                    Text(
                        text = fullAddress,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Text(
                        text = "Distancia estimada por carretera: ~${formatDistanceKm(item.estimatedRoadDistanceKm)} (línea recta: ${formatDistanceKm(item.straightDistanceKm)})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Horario
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = if (station.is24Hours) PriceCheapGreen else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Horario",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = station.schedule.ifBlank { "No informado por la estación" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (station.is24Hours) FontWeight.Bold else FontWeight.Normal,
                        color = if (station.is24Hours) PriceCheapGreen else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider()

            // Todos los precios disponibles
            Text(
                text = "Precios disponibles",
                style = MaterialTheme.typography.titleMedium
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FuelType.entries.forEach { fuel ->
                    val officialPrice = station.priceFor(fuel) ?: return@forEach
                    val isSelected = fuel == selectedFuel
                    val fuelDiscount = DiscountEngine.resolveDiscount(
                        station = station,
                        fuelType = fuel,
                        officialPrice = officialPrice,
                        config = discountsConfig
                    )
                    val displayPrice = fuelDiscount?.finalPrice ?: officialPrice
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = fuel.displayName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                if (fuelDiscount != null) {
                                    fuelDiscount.components.forEach { component ->
                                        Text(
                                            text = formatComponentDetail(component),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatFuelPrice(displayPrice),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) item.priceTier.toColor() else MaterialTheme.colorScheme.onSurface
                                )
                                if (fuelDiscount != null) {
                                    Text(
                                        text = "Oficial: ${formatFuelPrice(officialPrice)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textDecoration = TextDecoration.LineThrough
                                    )
                                }
                            }
                        }
                    }
                }

                station.extraPrices.forEach { (fuelLabel, price) ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = fuelLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatFuelPrice(price),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Acceso contextual discreto para añadir o ajustar el descuento de esta marca
            if (station.brand.isNotBlank()) {
                TextButton(
                    onClick = { onConfigureBrandDiscount(station.brand) },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalOffer,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (matchedRule != null) {
                            "Ajustar descuento de $actionBrandLabel"
                        } else {
                            "Añadir descuento para $actionBrandLabel"
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Botones de acción: Cómo llegar + Comparar
            Button(
                onClick = {
                    val launched = openNavigationApp(
                        context = context,
                        latitude = station.latitude,
                        longitude = station.longitude,
                        label = station.displayName
                    )
                    if (!launched) {
                        onNavigationError("No se encontró ninguna app de navegación instalada.")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Directions,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Cómo llegar")
            }

            OutlinedButton(
                onClick = { onCompareInCalculator(station.id) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Calculate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Calcular si me compensa venir aquí")
            }
        }
    }
}

private fun openNavigationApp(
    context: Context,
    latitude: Double,
    longitude: Double,
    label: String
): Boolean {
    val latStr = String.format(Locale.US, "%.6f", latitude)
    val lonStr = String.format(Locale.US, "%.6f", longitude)
    val encodedLabel = Uri.encode(label)
    val uri = Uri.parse("geo:$latStr,$lonStr?q=$latStr,$lonStr($encodedLabel)")
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
