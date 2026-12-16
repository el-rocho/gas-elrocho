package com.gasocuenca.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.LocationCity
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.gasocuenca.app.domain.model.DiscountsConfig
import com.gasocuenca.app.domain.model.EnergyMode
import com.gasocuenca.app.domain.model.EvConnectorFilter
import com.gasocuenca.app.domain.model.RadiusFilter
import com.gasocuenca.app.domain.model.ReferenceLocation
import com.gasocuenca.app.domain.model.SpanishProvince
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterControlsSheet(
    energyMode: EnergyMode,
    selectedProvince: SpanishProvince,
    selectedRadius: RadiusFilter,
    includeRestricted: Boolean,
    discountsConfig: DiscountsConfig,
    selectedEvConnectorFilter: EvConnectorFilter,
    onlyEvCardPayment: Boolean,
    reveApiKey: String,
    referenceLocation: ReferenceLocation,
    customApiUrl: String,
    customApiHeader: String,
    isRefreshingApi: Boolean,
    apiConfigError: String?,
    onProvinceSelected: (SpanishProvince) -> Unit,
    onRadiusSelected: (RadiusFilter) -> Unit,
    onIncludeRestrictedChanged: (Boolean) -> Unit,
    onOpenDiscountsClick: () -> Unit,
    onEvConnectorFilterSelected: (EvConnectorFilter) -> Unit,
    onOnlyEvCardPaymentChanged: (Boolean) -> Unit,
    onSaveReveApiKey: (String) -> Unit,
    onUseGpsClick: () -> Unit,
    onResetProvinceCapitalClick: () -> Unit,
    onSaveCustomApi: (url: String, header: String) -> Unit,
    onResetCustomApi: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showProvinceDialog by remember { mutableStateOf(false) }
    var apiSectionExpanded by remember(customApiUrl) { mutableStateOf(customApiUrl.isNotBlank()) }
    var reveSectionExpanded by remember(reveApiKey) { mutableStateOf(reveApiKey.isNotBlank()) }
    var apiUrlInput by remember(customApiUrl) { mutableStateOf(customApiUrl) }
    var apiHeaderInput by remember(customApiHeader) { mutableStateOf(customApiHeader) }
    var reveKeyInput by remember(reveApiKey) { mutableStateOf(reveApiKey) }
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

            // Selector de provincia española
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Provincia (España)",
                    style = MaterialTheme.typography.titleMedium
                )
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showProvinceDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = selectedProvince.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Capital: ${selectedProvince.capitalName} · Código ${selectedProvince.code}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Cambiar provincia",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider()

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

            if (energyMode == EnergyMode.FUEL) {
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
                                text = "Incluir estaciones restringidas (R)",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Solo socios / Cooperativa",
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

                // Descuentos por marca y descuento general
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Descuentos",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenDiscountsClick),
                        shape = RoundedCornerShape(14.dp),
                        color = if (discountsConfig.isEffectivelyActive) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (discountsConfig.isEffectivelyActive) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                            }
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalOffer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "Descuentos por marca y tarjeta",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatDiscountsSettingsSubtitle(discountsConfig),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Configurar descuentos",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // Filtros específicos de electrolineras
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tipo de conector",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        EvConnectorFilter.entries.forEach { connector ->
                            FilterChip(
                                selected = connector == selectedEvConnectorFilter,
                                onClick = { onEvConnectorFilterSelected(connector) },
                                label = {
                                    Text(
                                        text = connector.label,
                                        fontWeight = if (connector == selectedEvConnectorFilter) {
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
                            imageVector = Icons.Rounded.CreditCard,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Solo pago con tarjeta",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Estaciones con TPV / contactless sin app obligatoria",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = onlyEvCardPayment,
                        onCheckedChange = onOnlyEvCardPaymentChanged
                    )
                }
            }

            HorizontalDivider()

            // Punto de referencia
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Punto de referencia activo",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "${referenceLocation.label} (${String.format(Locale("es", "ES"), "%.4f", referenceLocation.latitude)}, ${String.format(Locale("es", "ES"), "%.4f", referenceLocation.longitude)})",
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
                        Text(
                            text = "Usar mi GPS",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onResetProvinceCapitalClick()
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
                        Text(
                            text = selectedProvince.capitalName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = "Consejo: mantén pulsado cualquier punto del mapa o usa el botón de diana para centrar el radio donde lo necesites.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()

            if (energyMode == EnergyMode.FUEL) {
                // Fuente de datos / API personalizable (carburantes)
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
                                        "Oficial MITECO · ${selectedProvince.name}"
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
                            text = "Por defecto se consulta la fuente de datos oficial MITECO. Si quieres utilizar otra API JSON compatible, puedes configurarla aquí.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = apiUrlInput,
                            onValueChange = { apiUrlInput = it },
                            label = { Text("URL de la API (GET JSON)") },
                            placeholder = {
                                Text(
                                    text = MitecoApiClient.primaryEndpointForProvince(selectedProvince.code),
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
            } else {
                // Complemento opcional con Mapa REVE (estado en vivo)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { reveSectionExpanded = !reveSectionExpanded }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ElectricBolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Mapa REVE (tiempo real opcional)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (reveApiKey.isNotBlank()) {
                                        "API key configurada · consulta en ficha"
                                    } else {
                                        "Catálogo base NAP DGT · ${selectedProvince.name}"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = if (reveSectionExpanded) {
                                Icons.Rounded.ExpandLess
                            } else {
                                Icons.Rounded.ExpandMore
                            },
                            contentDescription = if (reveSectionExpanded) "Contraer" else "Expandir"
                        )
                    }

                    if (reveSectionExpanded) {
                        Text(
                            text = "El listado filtrado por provincia procede del NAP DGT (abierto, diario). Si dispones de una x-api-key de Mapa REVE (mapareve.es), añádela aquí para consultar disponibilidad en tiempo real bajo demanda en la ficha de cada electrolinera.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = reveKeyInput,
                            onValueChange = { reveKeyInput = it },
                            label = { Text("x-api-key de Mapa REVE") },
                            placeholder = { Text("Introduce tu clave de mapareve.es") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onSaveReveApiKey(reveKeyInput) },
                                enabled = reveKeyInput.trim().isNotEmpty(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Guardar clave")
                            }
                            OutlinedButton(
                                onClick = {
                                    reveKeyInput = ""
                                    onSaveReveApiKey("")
                                },
                                enabled = reveApiKey.isNotBlank() || reveKeyInput.isNotBlank(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Quitar")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }

    if (showProvinceDialog) {
        ProvincePickerDialog(
            selectedProvince = selectedProvince,
            onProvinceSelected = { province ->
                showProvinceDialog = false
                onProvinceSelected(province)
                onDismiss()
            },
            onDismiss = { showProvinceDialog = false }
        )
    }
}

@Composable
private fun ProvincePickerDialog(
    selectedProvince: SpanishProvince,
    onProvinceSelected: (SpanishProvince) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filteredProvinces = remember(query) {
        SpanishProvince.ALL.filter { it.matchesQuery(query) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Selecciona una provincia") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar provincia o capital…") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Limpiar búsqueda"
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (filteredProvinces.isEmpty()) {
                    Text(
                        text = "No se encontró ninguna provincia para \"$query\".",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(
                            items = filteredProvinces,
                            key = { it.code }
                        ) { province ->
                            val isSelected = province.code == selectedProvince.code
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onProvinceSelected(province) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surface
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = province.name,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (province.capitalName.equals(province.name, ignoreCase = true)) {
                                                "Código ${province.code}"
                                            } else {
                                                "Capital: ${province.capitalName} · Código ${province.code}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isSelected) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Seleccionada",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}
