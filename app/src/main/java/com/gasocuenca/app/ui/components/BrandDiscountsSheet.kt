package com.gasocuenca.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gasocuenca.app.domain.model.BrandDiscountRule
import com.gasocuenca.app.domain.model.BrandPreset
import com.gasocuenca.app.domain.model.DiscountSettlementType
import com.gasocuenca.app.domain.model.DiscountUnit
import com.gasocuenca.app.domain.model.DiscountsConfig
import com.gasocuenca.app.domain.model.GlobalDiscountConfig
import com.gasocuenca.app.domain.model.KnownFuelBrands
import com.gasocuenca.app.domain.util.DiscountEngine
import com.gasocuenca.app.ui.theme.PriceCheapGreen
import com.gasocuenca.app.ui.theme.PriceMediumAmber
import java.util.Locale
import java.util.UUID

sealed interface DiscountEditorTarget {
    data class KnownBrand(
        val preset: BrandPreset,
        val existing: BrandDiscountRule? = null
    ) : DiscountEditorTarget

    data class CustomBrand(
        val initialName: String = "",
        val existing: BrandDiscountRule? = null,
        val suggestedBrands: List<String> = emptyList()
    ) : DiscountEditorTarget

    data class Global(
        val existing: GlobalDiscountConfig
    ) : DiscountEditorTarget
}

@Composable
fun SettlementTypeBadge(
    settlementType: DiscountSettlementType,
    modifier: Modifier = Modifier,
    useLongLabel: Boolean = false
) {
    val accent = when (settlementType) {
        DiscountSettlementType.DIRECT -> PriceCheapGreen
        DiscountSettlementType.LOYALTY_BALANCE -> PriceMediumAmber
    }
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.15f),
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = if (useLongLabel) settlementType.displayLabel else settlementType.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrandDiscountsSheet(
    config: DiscountsConfig,
    suggestedCustomBrands: List<String>,
    onMasterEnabledChange: (Boolean) -> Unit,
    onSaveBrandRule: (BrandDiscountRule) -> Unit,
    onToggleBrandRule: (ruleId: String, enabled: Boolean) -> Unit,
    onDeleteBrandRule: (ruleId: String, displayName: String) -> Unit,
    onSaveGlobalDiscount: (GlobalDiscountConfig) -> Unit,
    onToggleGlobalDiscount: (Boolean) -> Unit,
    onClearGlobalDiscount: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editorTarget by remember { mutableStateOf<DiscountEditorTarget?>(null) }

    val configuredPresetKeys = remember(config.brandRules) {
        config.brandRules.map { it.brandKey }.toSet()
    }
    val availablePresets = remember(configuredPresetKeys) {
        KnownFuelBrands.ALL.filterNot { it.key in configuredPresetKeys }
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Descuentos",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Se reflejan en mapa, Top 10 y calculadora. El precio oficial del tótem siempre sigue visible en cada ficha.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (config.hasAnyConfigured) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = if (config.masterEnabled) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Aplicar descuentos a los precios",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (config.masterEnabled) {
                                    "${config.activeRulesCount} activos actualmente"
                                } else {
                                    "Pausados · mostrando precios oficiales"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = config.masterEnabled,
                            onCheckedChange = onMasterEnabledChange
                        )
                    }
                }
            }

            // Bloque de descuento global (todas las gasolineras)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Descuento general (todas las gasolineras)",
                    style = MaterialTheme.typography.titleMedium
                )
                val global = config.globalDiscount
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editorTarget = DiscountEditorTarget.Global(global) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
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
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                if (global.isConfigured) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = global.note.ifBlank { "Todas las marcas" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        SettlementTypeBadge(settlementType = global.settlementType)
                                    }
                                    Text(
                                        text = "${formatDiscountValue(global.unit, global.value)} · ${
                                            if (global.stackWithBrandDiscount) "Acumulable" else "Solo sin dto. de marca"
                                        }",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Text(
                                        text = "Añadir descuento general",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "Opcional · ej. tarjeta bancaria con % o cént./L en cualquier estación",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (global.isConfigured) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = global.enabled,
                                onCheckedChange = onToggleGlobalDiscount
                            )
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Configurar descuento general",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            // Lista de descuentos por marca configurados
            if (config.brandRules.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Mis descuentos por marca",
                        style = MaterialTheme.typography.titleMedium
                    )
                    config.brandRules.forEach { rule ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val preset = KnownFuelBrands.findByKey(rule.brandKey)
                                    editorTarget = if (preset != null) {
                                        DiscountEditorTarget.KnownBrand(preset = preset, existing = rule)
                                    } else {
                                        DiscountEditorTarget.CustomBrand(
                                            initialName = rule.displayName,
                                            existing = rule,
                                            suggestedBrands = suggestedCustomBrands
                                        )
                                    }
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = rule.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        SettlementTypeBadge(settlementType = rule.settlementType)
                                    }
                                    val detailLine = buildString {
                                        append(formatRuleValueSummary(rule))
                                        if (rule.note.isNotBlank()) {
                                            append(" · ")
                                            append(rule.note)
                                        }
                                    }
                                    Text(
                                        text = detailLine,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { onToggleBrandRule(rule.id, it) }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()
            }

            // Añadir nuevas marcas
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Añadir descuento por marca",
                    style = MaterialTheme.typography.titleMedium
                )
                if (availablePresets.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availablePresets.forEach { preset ->
                            AssistChip(
                                onClick = {
                                    editorTarget = DiscountEditorTarget.KnownBrand(preset = preset)
                                },
                                label = { Text(preset.shortLabel) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        editorTarget = DiscountEditorTarget.CustomBrand(
                            suggestedBrands = suggestedCustomBrands
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalOffer,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Otra marca o cooperativa")
                }
            }
        }
    }

    editorTarget?.let { target ->
        DiscountRuleEditorDialog(
            target = target,
            onSaveBrandRule = { rule ->
                onSaveBrandRule(rule)
                editorTarget = null
            },
            onDeleteBrandRule = { ruleId, displayName ->
                onDeleteBrandRule(ruleId, displayName)
                editorTarget = null
            },
            onSaveGlobalDiscount = { globalConfig ->
                onSaveGlobalDiscount(globalConfig)
                editorTarget = null
            },
            onClearGlobalDiscount = {
                onClearGlobalDiscount()
                editorTarget = null
            },
            onDismiss = { editorTarget = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscountRuleEditorDialog(
    target: DiscountEditorTarget,
    onSaveBrandRule: (BrandDiscountRule) -> Unit,
    onDeleteBrandRule: (ruleId: String, displayName: String) -> Unit,
    onSaveGlobalDiscount: (GlobalDiscountConfig) -> Unit = {},
    onClearGlobalDiscount: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val isGlobal = target is DiscountEditorTarget.Global
    val isCustomBrand = target is DiscountEditorTarget.CustomBrand
    val existingBrandRule = when (target) {
        is DiscountEditorTarget.KnownBrand -> target.existing
        is DiscountEditorTarget.CustomBrand -> target.existing
        is DiscountEditorTarget.Global -> null
    }
    val isEditingExisting = when (target) {
        is DiscountEditorTarget.KnownBrand -> target.existing != null
        is DiscountEditorTarget.CustomBrand -> target.existing != null
        is DiscountEditorTarget.Global -> target.existing.isConfigured
    }

    val initialBrandName = when (target) {
        is DiscountEditorTarget.KnownBrand -> target.preset.displayName
        is DiscountEditorTarget.CustomBrand -> target.existing?.displayName ?: target.initialName
        is DiscountEditorTarget.Global -> "Descuento general"
    }
    val initialUnit = when (target) {
        is DiscountEditorTarget.KnownBrand -> target.existing?.unit ?: target.preset.defaultUnit
        is DiscountEditorTarget.CustomBrand -> target.existing?.unit ?: DiscountUnit.CENTS_PER_LITER
        is DiscountEditorTarget.Global -> target.existing.unit
    }
    val initialSettlement = when (target) {
        is DiscountEditorTarget.KnownBrand -> target.existing?.settlementType ?: target.preset.defaultSettlementType
        is DiscountEditorTarget.CustomBrand -> target.existing?.settlementType ?: DiscountSettlementType.DIRECT
        is DiscountEditorTarget.Global -> target.existing.settlementType
    }
    val initialValue = when (target) {
        is DiscountEditorTarget.KnownBrand -> target.existing?.value?.takeIf { it > 0.0 }
        is DiscountEditorTarget.CustomBrand -> target.existing?.value?.takeIf { it > 0.0 }
        is DiscountEditorTarget.Global -> target.existing.value.takeIf { it > 0.0 }
    }
    val initialPremium = existingBrandRule?.premiumValue?.takeIf { it > 0.0 }
    val initialNote = when (target) {
        is DiscountEditorTarget.KnownBrand -> target.existing?.note ?: target.preset.suggestedNote
        is DiscountEditorTarget.CustomBrand -> target.existing?.note.orEmpty()
        is DiscountEditorTarget.Global -> target.existing.note
    }

    var customBrandName by remember(target) { mutableStateOf(initialBrandName) }
    var selectedUnit by remember(target) { mutableStateOf(initialUnit) }
    var valueText by remember(target) {
        mutableStateOf(initialValue?.let(::formatInputNumber).orEmpty())
    }
    var hasSeparatePremium by remember(target) {
        mutableStateOf(existingBrandRule?.hasDifferentPremiumValue == true)
    }
    var premiumText by remember(target) {
        mutableStateOf(initialPremium?.let(::formatInputNumber).orEmpty())
    }
    var settlementType by remember(target) { mutableStateOf(initialSettlement) }
    var stackWithBrand by remember(target) {
        mutableStateOf(
            if (target is DiscountEditorTarget.Global) target.existing.stackWithBrandDiscount else true
        )
    }
    var noteText by remember(target) { mutableStateOf(initialNote) }

    val parsedValue = parseDecimalInput(valueText)
    val parsedPremium = if (hasSeparatePremium) parseDecimalInput(premiumText) else null
    val maxAllowed = when (selectedUnit) {
        DiscountUnit.CENTS_PER_LITER -> DiscountEngine.MAX_CENTS_PER_LITER
        DiscountUnit.PERCENTAGE -> DiscountEngine.MAX_PERCENTAGE
    }
    val valueValid = parsedValue != null && parsedValue >= 0.0 && parsedValue <= maxAllowed
    val premiumValid = !hasSeparatePremium || (parsedPremium != null && parsedPremium >= 0.0 && parsedPremium <= maxAllowed)
    val hasAtLeastOnePositive = (parsedValue ?: 0.0) > 0.0 || ((parsedPremium ?: 0.0) > 0.0)
    val brandNameValid = !isCustomBrand || customBrandName.trim().length >= 2
    val canSave = brandNameValid && valueValid && premiumValid && hasAtLeastOnePositive

    val showCentsMagnitudeHint = selectedUnit == DiscountUnit.CENTS_PER_LITER &&
        parsedValue != null && parsedValue > 0.0 && parsedValue < 1.0

    val presets = remember(selectedUnit) {
        when (selectedUnit) {
            DiscountUnit.CENTS_PER_LITER -> listOf(3.0, 5.0, 10.0, 15.0, 20.0, 30.0)
            DiscountUnit.PERCENTAGE -> listOf(2.0, 3.0, 5.0, 8.0, 10.0)
        }
    }

    val sampleOfficialPrice = 1.600
    val previewDiscountEur = parsedValue
        ?.takeIf { it > 0.0 }
        ?.let { DiscountEngine.calculateDiscountEurPerLiter(sampleOfficialPrice, selectedUnit, it) }
    val previewFinalPrice = previewDiscountEur?.let {
        (sampleOfficialPrice - it).coerceAtLeast(DiscountEngine.MIN_FINAL_PRICE_EUR)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when (target) {
                    is DiscountEditorTarget.KnownBrand -> target.preset.displayName
                    is DiscountEditorTarget.CustomBrand -> if (isEditingExisting) "Editar marca" else "Otra marca o cooperativa"
                    is DiscountEditorTarget.Global -> "Descuento general"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (target is DiscountEditorTarget.CustomBrand) {
                    OutlinedTextField(
                        value = customBrandName,
                        onValueChange = { customBrandName = it },
                        label = { Text("Nombre o rótulo de la estación") },
                        placeholder = { Text("Ej. Cooperativa, Meroil, EasyGas…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    val filteredSuggestions = remember(customBrandName, target.suggestedBrands) {
                        val q = DiscountEngine.normalizeBrandText(customBrandName)
                        target.suggestedBrands
                            .filter { suggestion ->
                                q.isEmpty() || DiscountEngine.normalizeBrandText(suggestion).contains(q)
                            }
                            .take(10)
                    }
                    if (filteredSuggestions.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Rótulos detectados en tu provincia",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                filteredSuggestions.forEach { suggestion ->
                                    AssistChip(
                                        onClick = { customBrandName = suggestion },
                                        label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Selector de unidad: cént./L vs %
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Unidad del descuento",
                        style = MaterialTheme.typography.labelLarge
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        DiscountUnit.entries.forEachIndexed { index, unit ->
                            SegmentedButton(
                                selected = selectedUnit == unit,
                                onClick = { selectedUnit = unit },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = DiscountUnit.entries.size
                                )
                            ) {
                                Text(
                                    text = unit.shortLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Campo de importe + presets rápidos
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { valueText = it },
                        label = {
                            Text(
                                if (hasSeparatePremium) {
                                    "Estándar · 95 / Diésel A (${selectedUnit.shortLabel})"
                                } else {
                                    "Descuento (${selectedUnit.shortLabel})"
                                }
                            )
                        },
                        placeholder = {
                            Text(if (selectedUnit == DiscountUnit.CENTS_PER_LITER) "Ej. 10" else "Ej. 8")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = valueText.isNotBlank() && !valueValid,
                        supportingText = when {
                            valueText.isNotBlank() && !valueValid -> {
                                { Text("Introduce un valor entre 0 y ${maxAllowed.toInt()} ${selectedUnit.shortLabel}") }
                            }
                            showCentsMagnitudeHint -> {
                                { Text("Introduce céntimos (ej. 10 para 0,10 €/L)") }
                            }
                            else -> null
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { presetVal ->
                            val isSelected = parsedValue != null && kotlin.math.abs(parsedValue - presetVal) < 0.01
                            FilterChip(
                                selected = isSelected,
                                onClick = { valueText = formatInputNumber(presetVal) },
                                label = {
                                    Text(
                                        if (selectedUnit == DiscountUnit.CENTS_PER_LITER) {
                                            "${presetVal.toInt()}¢"
                                        } else {
                                            "${presetVal.toInt()}%"
                                        }
                                    )
                                }
                            )
                        }
                    }

                    if (previewDiscountEur != null && previewFinalPrice != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Ejemplo a ${formatFuelPrice(sampleOfficialPrice)} → ${formatFuelPrice(previewFinalPrice)} (${formatDiscountEurPerLiter(previewDiscountEur)})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Modalidad explícita: Directo vs Saldo fidelización
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Tipo de descuento",
                        style = MaterialTheme.typography.labelLarge
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        DiscountSettlementType.entries.forEachIndexed { index, type ->
                            SegmentedButton(
                                selected = settlementType == type,
                                onClick = { settlementType = type },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = DiscountSettlementType.entries.size
                                )
                            ) {
                                Text(
                                    text = type.shortLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Text(
                        text = settlementType.helperText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (isGlobal) {
                    // Opción de acumulación con marcas
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Acumular con descuentos de marca",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (stackWithBrand) {
                                        "Se suma al descuento que tengas en la marca."
                                    } else {
                                        "Solo aplica en marcas sin descuento propio."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = stackWithBrand,
                                onCheckedChange = { stackWithBrand = it }
                            )
                        }
                    }
                } else {
                    // Opción colapsada para importe distinto en Premium (98 / Diésel +)
                    val toggleSeparatePremium: (Boolean) -> Unit = { checked ->
                        hasSeparatePremium = checked
                        if (checked && premiumText.isBlank() && valueText.isNotBlank()) {
                            premiumText = valueText
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { toggleSeparatePremium(!hasSeparatePremium) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = hasSeparatePremium,
                            onCheckedChange = toggleSeparatePremium
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Importe distinto en Premium (98 / Diésel +)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }

                    if (hasSeparatePremium) {
                        OutlinedTextField(
                            value = premiumText,
                            onValueChange = { premiumText = it },
                            label = { Text("Premium · 98 / Diésel + (${selectedUnit.shortLabel})") },
                            placeholder = {
                                Text(if (selectedUnit == DiscountUnit.CENTS_PER_LITER) "Ej. 15" else "Ej. 10")
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            isError = premiumText.isNotBlank() && !premiumValid,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // Nota breve opcional
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it.take(28) },
                    label = { Text("Etiqueta opcional") },
                    placeholder = {
                        Text(if (isGlobal) "Ej. Tarjeta banco" else "Ej. Waylet, ChequeAhorro…")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isEditingExisting) {
                    TextButton(
                        onClick = {
                            when (target) {
                                is DiscountEditorTarget.Global -> onClearGlobalDiscount()
                                is DiscountEditorTarget.KnownBrand -> {
                                    target.existing?.let { onDeleteBrandRule(it.id, it.displayName) }
                                }
                                is DiscountEditorTarget.CustomBrand -> {
                                    target.existing?.let { onDeleteBrandRule(it.id, it.displayName) }
                                }
                            }
                        },
                        modifier = Modifier.align(Alignment.Start)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Eliminar descuento",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanValue = DiscountEngine.clampValue(selectedUnit, parsedValue ?: 0.0)
                    val cleanNote = noteText.trim()
                    when (target) {
                        is DiscountEditorTarget.Global -> {
                            onSaveGlobalDiscount(
                                GlobalDiscountConfig(
                                    enabled = true,
                                    unit = selectedUnit,
                                    value = cleanValue,
                                    settlementType = settlementType,
                                    stackWithBrandDiscount = stackWithBrand,
                                    note = cleanNote
                                )
                            )
                        }
                        is DiscountEditorTarget.KnownBrand -> {
                            val cleanPremium = if (hasSeparatePremium) {
                                DiscountEngine.clampValue(selectedUnit, parsedPremium ?: cleanValue)
                            } else {
                                null
                            }
                            onSaveBrandRule(
                                BrandDiscountRule(
                                    id = target.existing?.id ?: target.preset.key,
                                    brandKey = target.preset.key,
                                    displayName = target.preset.displayName,
                                    matchPatterns = target.preset.matchPatterns,
                                    unit = selectedUnit,
                                    value = cleanValue,
                                    premiumValue = cleanPremium,
                                    settlementType = settlementType,
                                    enabled = true,
                                    note = cleanNote
                                )
                            )
                        }
                        is DiscountEditorTarget.CustomBrand -> {
                            val cleanName = customBrandName.trim()
                            val cleanPremium = if (hasSeparatePremium) {
                                DiscountEngine.clampValue(selectedUnit, parsedPremium ?: cleanValue)
                            } else {
                                null
                            }
                            onSaveBrandRule(
                                BrandDiscountRule(
                                    id = target.existing?.id ?: UUID.randomUUID().toString(),
                                    brandKey = target.existing?.brandKey ?: DiscountEngine.buildCustomBrandKey(cleanName),
                                    displayName = cleanName,
                                    matchPatterns = listOf(cleanName),
                                    unit = selectedUnit,
                                    value = cleanValue,
                                    premiumValue = cleanPremium,
                                    settlementType = settlementType,
                                    enabled = true,
                                    note = cleanNote
                                )
                            )
                        }
                    }
                },
                enabled = canSave
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

private fun parseDecimalInput(raw: String): Double? {
    val clean = raw.trim().replace(",", ".")
    if (clean.isEmpty()) return 0.0
    return clean.toDoubleOrNull()?.takeIf { it.isFinite() }
}

private fun formatInputNumber(value: Double): String {
    val rounded = kotlin.math.round(value).toLong()
    return if (kotlin.math.abs(value - rounded.toDouble()) < 0.005) {
        rounded.toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}
