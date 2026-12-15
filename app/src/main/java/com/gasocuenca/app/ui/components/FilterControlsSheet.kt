package com.gasocuenca.app.ui.components

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gasocuenca.app.data.remote.MitecoApiClient
import com.gasocuenca.app.domain.model.RadiusFilter
import com.gasocuenca.app.domain.model.ReferenceLocation

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterControlsSheet(
    selectedRadius: RadiusFilter,
    includeRestricted: Boolean,
    referenceLocation: ReferenceLocation,
    customApiUrl: String,
    customApiHeader: String,
    isRefreshingApi: Boolean,
    apiConfigError: String?,
    onRadiusSelected: (RadiusFilter) -> Unit,
    onIncludeRestrictedChanged: (Boolean) -> Unit,
    onUseGpsClick: () -> Unit,
    onResetCuencaClick: () -> Unit,
    onSaveCustomApi: (url: String, header: String) -> Unit,
    onResetCustomApi: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var apiSectionExpanded by remember(customApiUrl) { mutableStateOf(customApiUrl.isNotBlank()) }
    var apiUrlInput by remember(customApiUrl) { mutableStateOf(customApiUrl) }
    var apiHeaderInput by remember(customApiHeader) { mutableStateOf(customApiHeader) }
    val trimmedUrl = apiUrlInput.trim()
    val urlInvalid = trimmedUrl.isNotEmpty() && !MitecoApiClient.isValidEndpointUrl(trimmedUrl)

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Filtros y configuración",
                style = MaterialTheme.typography.titleLarge
            )

            // Radio de búsqueda
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Radio de búsqueda desde el punto de referencia",
                    style = MaterialTheme.typography.titleMedium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    RadiusFilter.entries.forEach { radius ->
                        FilterChip(
                            selected = radius == selectedRadius,
                            onClick = { onRadiusSelected(radius) },
                            label = {
                                Text(
                                    text = radius.label,
                                    fontWeight = if (radius == selectedRadius) {
                                        FontWeight.Bold
                                    } else {
                                        FontWeight.Normal
                                    }
                                )
                            }
                        )
                    }
                }
            }

            HorizontalDivider()

            // Filtro de acceso P / R
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Incluir estaciones restringidas",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Muestra también tipo \"R\" marcadas como Solo socios / Cooperativa",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = includeRestricted,
                    onCheckedChange = onIncludeRestrictedChanged
                )
            }

            HorizontalDivider()

            // Punto de referencia
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Punto de referencia activo",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${referenceLocation.source.label} (${String.format(java.util.Locale("es", "ES"), "%.4f", referenceLocation.latitude)}, ${String.format(java.util.Locale("es", "ES"), "%.4f", referenceLocation.longitude)})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onUseGpsClick()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Usar mi GPS")
                    }
                    OutlinedButton(
                        onClick = {
                            onResetCuencaClick()
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationCity,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cuenca capital")
                    }
                }
                Text(
                    text = "Consejo: también puedes mantener pulsado cualquier punto del mapa para calcular distancias desde allí.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            // Fuente de datos / API personalizable
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { apiSectionExpanded = !apiSectionExpanded }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Fuente de datos (API)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (customApiUrl.isNotBlank()) {
                                    "API personalizada activa"
                                } else {
                                    "Oficial MITECO · Provincia de Cuenca"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = if (apiSectionExpanded) {
                            Icons.Rounded.ExpandLess
                        } else {
                            Icons.Rounded.ExpandMore
                        },
                        contentDescription = if (apiSectionExpanded) "Contraer" else "Expandir"
                    )
                }

                if (apiSectionExpanded) {
                    Text(
                        text = "Si el Ministerio cambia de dominio o quieres consultar otra provincia (/FiltroProvincia/XX) o tu propia API JSON compatible, puedes configurarla aquí.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = apiUrlInput,
                        onValueChange = { apiUrlInput = it },
                        label = { Text("URL de la API (GET JSON)") },
                        placeholder = {
                            Text(
                                text = MitecoApiClient.PRIMARY_CUENCA_ENDPOINT,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        isError = urlInvalid,
                        supportingText = if (urlInvalid) {
                            { Text("Introduce una URL válida que empiece por https:// o http://") }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = apiHeaderInput,
                        onValueChange = { apiHeaderInput = it },
                        label = { Text("API Key o cabecera HTTP (opcional)") },
                        placeholder = { Text("X-API-Key: tu_clave o token Bearer") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onSaveCustomApi(apiUrlInput, apiHeaderInput) },
                            enabled = !isRefreshingApi && !urlInvalid && trimmedUrl.isNotEmpty(),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (isRefreshingApi) "Probando…" else "Guardar y probar")
                        }
                        OutlinedButton(
                            onClick = {
                                apiUrlInput = ""
                                apiHeaderInput = ""
                                onResetCustomApi()
                            },
                            enabled = !isRefreshingApi && (customApiUrl.isNotBlank() || apiUrlInput.isNotBlank()),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Usar oficial")
                        }
                    }

                    apiConfigError?.let { errorMsg ->
                        Text(
                            text = errorMsg,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
