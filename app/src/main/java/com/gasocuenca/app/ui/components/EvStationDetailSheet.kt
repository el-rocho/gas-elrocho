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
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gasocuenca.app.data.remote.MapaReveApiClient
import com.gasocuenca.app.domain.model.EvStationWithMetrics
import com.gasocuenca.app.domain.model.ReveEvseAvailability
import com.gasocuenca.app.domain.model.ReveStationLiveStatus
import com.gasocuenca.app.domain.model.formatPowerKwLabel
import com.gasocuenca.app.ui.theme.EvFastAmber
import com.gasocuenca.app.ui.theme.PriceCheapGreen
import com.gasocuenca.app.ui.theme.PriceExpensiveRed
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EvStationDetailSheet(
    item: EvStationWithMetrics,
    hasReveApiKey: Boolean,
    liveReveStatus: ReveStationLiveStatus?,
    onToggleFavorite: (String) -> Unit,
    onCheckReveLiveStatus: () -> Unit,
    onNavigationError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val station = item.station
    val powerColor = item.powerTier.toColor()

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
            // Cabecera: Nombre + Operador + Favorito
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
                    if (station.secondaryOperatorLabel.isNotBlank()) {
                        Text(
                            text = station.secondaryOperatorLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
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

            // Etiquetas destacadas (Potencia máx, 24H, Pago con tarjeta)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    color = powerColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ElectricBolt,
                            contentDescription = null,
                            tint = powerColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Hasta ${formatPowerKwLabel(station.maxPowerKw)}",
                            color = powerColor,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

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

                if (station.supportsBankCard) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CreditCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Pago con tarjeta",
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                style = MaterialTheme.typography.labelLarge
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
                        text = station.schedule.ifBlank { "No informado por el operador" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (station.is24Hours) FontWeight.Bold else FontWeight.Normal,
                        color = if (station.is24Hours) PriceCheapGreen else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider()

            // Conectores disponibles
            Text(
                text = "Conectores disponibles (${station.totalSockets} tomas)",
                style = MaterialTheme.typography.titleMedium
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                station.connectors.forEach { group ->
                    val tierColor = com.gasocuenca.app.domain.model.classifyEvPower(group.powerKw).toColor()
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${group.count} × ${group.type.displayName}",
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val techDetail = buildList {
                                    add(group.currentTypeLabel)
                                    group.voltage?.let { add("${it} V") }
                                    group.maxCurrent?.let { add("${it} A") }
                                }.joinToString(" · ")
                                Text(
                                    text = techDetail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = group.powerLabel,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tierColor
                            )
                        }
                    }
                }
            }

            // Métodos de pago y acceso
            if (station.authMethods.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Acceso y pago",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        station.authMethods.forEach { method ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                            ) {
                                Text(
                                    text = method.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Bloque opcional: disponibilidad en tiempo real vía Mapa REVE
            if (hasReveApiKey && station.evseIds.isNotEmpty()) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Disponibilidad en tiempo real (Mapa REVE)",
                        style = MaterialTheme.typography.titleMedium
                    )

                    val status = liveReveStatus?.takeIf { it.stationId == station.id }
                    when {
                        status == null -> {
                            OutlinedButton(
                                onClick = onCheckReveLiveStatus,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Consultar estado en vivo")
                            }
                        }

                        status.isLoading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "Consultando Mapa REVE…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        status.errorMessage != null -> {
                            Text(
                                text = status.errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(
                                onClick = onCheckReveLiveStatus,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Reintentar consulta Mapa REVE")
                            }
                        }

                        else -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                status.evseStatuses.forEachIndexed { index, evse ->
                                    val badgeColor = when (evse.availability) {
                                        ReveEvseAvailability.AVAILABLE -> PriceCheapGreen
                                        ReveEvseAvailability.CHARGING,
                                        ReveEvseAvailability.RESERVED -> EvFastAmber
                                        ReveEvseAvailability.OUTOFORDER,
                                        ReveEvseAvailability.INOPERATIVE,
                                        ReveEvseAvailability.BLOCKED -> PriceExpensiveRed
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = badgeColor.copy(alpha = 0.12f)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Punto #${index + 1} (${evse.evseId.takeLast(12)})",
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Text(
                                                text = evse.availability.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = badgeColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (station.lastUpdated.isNotBlank()) {
                Text(
                    text = "Última actualización del punto: ${station.lastUpdated}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Botones de acción: Cómo llegar + Abrir Mapa REVE
            Button(
                onClick = {
                    val launched = openEvNavigationApp(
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
                onClick = {
                    val intent = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse(MapaReveApiClient.MAPA_REVE_WEB_URL)
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    runCatching { context.startActivity(intent) }.onFailure {
                        onNavigationError("No se pudo abrir Mapa REVE en el navegador.")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ver estado y tarifas en Mapa REVE")
            }
        }
    }
}

private fun openEvNavigationApp(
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
