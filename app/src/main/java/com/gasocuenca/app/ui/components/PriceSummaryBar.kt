package com.gasocuenca.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gasocuenca.app.domain.model.PriceTier
import com.gasocuenca.app.domain.util.PriceSummary
import com.gasocuenca.app.ui.theme.PriceCheapGreen
import com.gasocuenca.app.ui.theme.PriceExpensiveRed
import com.gasocuenca.app.ui.theme.PriceMediumAmber

fun PriceTier.toColor(): Color = when (this) {
    PriceTier.CHEAP -> PriceCheapGreen
    PriceTier.MEDIUM -> PriceMediumAmber
    PriceTier.EXPENSIVE -> PriceExpensiveRed
}

@Composable
fun PriceSummaryBar(
    summary: PriceSummary?,
    apiDate: String,
    loadedFromCache: Boolean,
    isRefreshing: Boolean,
    refreshCooldownSec: Int,
    onRefreshClick: () -> Unit,
    isCustomApi: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (summary != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PriceStatPill(
                        label = "Mín",
                        value = formatFuelPriceCompact(summary.minPrice),
                        accent = PriceCheapGreen
                    )
                    PriceStatPill(
                        label = "Medio",
                        value = formatFuelPriceCompact(summary.averagePrice),
                        accent = PriceMediumAmber
                    )
                    PriceStatPill(
                        label = "Máx",
                        value = formatFuelPriceCompact(summary.maxPrice),
                        accent = PriceExpensiveRed
                    )
                    Text(
                        text = "${summary.stationCount} EESS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Text(
                    text = "Sin gasolineras con precio para este combustible en el radio activo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val sourceTag = if (loadedFromCache) "caché" else "en vivo"
                val providerLabel = if (isCustomApi) "API personalizada" else "MITECO"
                val dateLabel = when {
                    apiDate.isNotBlank() -> "$providerLabel: $apiDate ($sourceTag)"
                    isCustomApi -> "API personalizada ($sourceTag)"
                    else -> "Datos del Ministerio ($sourceTag)"
                }
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                val cooldownActive = refreshCooldownSec > 0
                TextButton(
                    onClick = onRefreshClick,
                    enabled = !isRefreshing && !cooldownActive
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Actualizar ahora",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            isRefreshing -> "Actualizando…"
                            cooldownActive -> "Espera ${refreshCooldownSec}s"
                            else -> "Actualizar ahora"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun PriceStatPill(
    label: String,
    value: String,
    accent: Color
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = accent
        )
    }
}
