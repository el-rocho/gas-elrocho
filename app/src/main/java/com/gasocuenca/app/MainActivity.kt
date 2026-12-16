package com.gasocuenca.app

import android.Manifest
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gasocuenca.app.domain.util.DiscountEngine
import com.gasocuenca.app.ui.components.BrandDiscountsSheet
import com.gasocuenca.app.ui.components.DiscountEditorTarget
import com.gasocuenca.app.ui.components.DiscountRuleEditorDialog
import com.gasocuenca.app.ui.components.EvPowerSelectorBar
import com.gasocuenca.app.ui.components.EvStationDetailSheet
import com.gasocuenca.app.ui.components.EvSummaryBar
import com.gasocuenca.app.ui.components.FilterControlsSheet
import com.gasocuenca.app.ui.components.FuelSelectorBar
import com.gasocuenca.app.ui.components.PriceSummaryBar
import com.gasocuenca.app.ui.components.StationDetailSheet
import com.gasocuenca.app.ui.screens.CalculatorScreen
import com.gasocuenca.app.ui.screens.EvMapScreen
import com.gasocuenca.app.ui.screens.EvRankingScreen
import com.gasocuenca.app.ui.screens.MapScreen
import com.gasocuenca.app.ui.screens.TopRankingScreen
import com.gasocuenca.app.ui.state.GasoCuencaUiState
import com.gasocuenca.app.ui.state.GasoCuencaViewModel
import com.gasocuenca.app.ui.state.MainTab
import com.gasocuenca.app.ui.theme.GasoCuencaTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val viewModel: GasoCuencaViewModel = viewModel(
                factory = GasoCuencaViewModel.factory(application)
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val darkTheme = uiState.darkModeOverride ?: isSystemInDarkTheme()

            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
            }

            GasoCuencaTheme(darkTheme = darkTheme) {
                GasoCuencaRoot(
                    viewModel = viewModel,
                    uiState = uiState,
                    isDarkTheme = darkTheme
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GasoCuencaRoot(
    viewModel: GasoCuencaViewModel,
    uiState: GasoCuencaUiState,
    isDarkTheme: Boolean
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var askedLocationOnce by rememberSaveable { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }

    // Solicitud opcional de ubicación al abrir la app por primera vez
    LaunchedEffect(Unit) {
        if (!askedLocationOnce && !uiState.hasLocationPermission) {
            askedLocationOnce = true
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearSnackbar()
    }

    val requestOrRefreshGps: () -> Unit = {
        if (uiState.hasLocationPermission) {
            viewModel.refreshGpsLocation(silent = false)
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_background),
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scale(1.5f)
                            )
                            Image(
                                painter = painterResource(id = R.drawable.ic_launcher_foreground),
                                contentDescription = "gas-elrocho",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scale(1.5f)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "gas-elrocho v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = uiState.locationSummaryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    // Conmutador compacto solo icono: muestra la opción que se ejecutará al pulsarlo
                    IconButton(onClick = viewModel::toggleEnergyMode) {
                        Icon(
                            imageVector = if (uiState.isEvMode) {
                                Icons.Rounded.LocalGasStation
                            } else {
                                Icons.Rounded.EvStation
                            },
                            contentDescription = if (uiState.isEvMode) {
                                "Cambiar a gasolineras"
                            } else {
                                "Cambiar a electrolineras"
                            },
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { viewModel.setDarkMode(!isDarkTheme) }) {
                        Icon(
                            imageVector = if (isDarkTheme) {
                                Icons.Rounded.LightMode
                            } else {
                                Icons.Rounded.DarkMode
                            },
                            contentDescription = if (isDarkTheme) {
                                "Cambiar a modo día"
                            } else {
                                "Cambiar a modo noche"
                            }
                        )
                    }
                    IconButton(onClick = { viewModel.setFiltersSheetVisible(true) }) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Filtros y configuración"
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    val tabEnabled = !(uiState.isEvMode && tab == MainTab.CALCULATOR)
                    NavigationBarItem(
                        selected = uiState.activeTab == tab,
                        enabled = tabEnabled,
                        onClick = { viewModel.selectTab(tab) },
                        icon = {
                            Icon(
                                imageVector = when (tab) {
                                    MainTab.MAP -> Icons.Rounded.Map
                                    MainTab.TOP_10 -> Icons.Rounded.FormatListNumbered
                                    MainTab.CALCULATOR -> Icons.Rounded.Calculate
                                },
                                contentDescription = tab.label
                            )
                        },
                        label = { Text(tab.label) }
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Sección superior fija (selector rápido, barra resumen y avisos) siempre por encima del contenido
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .zIndex(1f)
            ) {
                if (uiState.isEvMode) {
                    EvPowerSelectorBar(
                        selectedFilter = uiState.evState.selectedPowerFilter,
                        onFilterSelected = viewModel::selectEvPowerFilter
                    )

                    EvSummaryBar(
                        summary = uiState.evState.summary,
                        publicationDate = uiState.evState.publicationDate,
                        isRefreshing = uiState.evState.isRefreshing,
                        refreshCooldownSec = uiState.refreshCooldownSec,
                        onRefreshClick = viewModel::refreshNow
                    )
                } else {
                    // Selector rápido de combustible siempre accesible
                    FuelSelectorBar(
                        selectedFuel = uiState.selectedFuel,
                        onFuelSelected = viewModel::selectFuel
                    )

                    // Barra resumen de precios (mín, medio, máx) y fecha oficial + actualización
                    PriceSummaryBar(
                        summary = uiState.priceSummary,
                        apiDate = uiState.apiDate,
                        isRefreshing = uiState.isRefreshing,
                        refreshCooldownSec = uiState.refreshCooldownSec,
                        onRefreshClick = viewModel::refreshNow,
                        isCustomApi = uiState.isCustomApiActive,
                        hasConfiguredDiscounts = uiState.discountsConfig.hasAnyConfigured,
                        discountsMasterEnabled = uiState.discountsConfig.masterEnabled,
                        activeDiscountsCount = uiState.discountsConfig.activeRulesCount,
                        onToggleDiscountsClick = viewModel::toggleDiscountsMasterEnabled,
                        onOpenDiscountsClick = { viewModel.setDiscountsSheetVisible(true) }
                    )
                }

                uiState.activeWarningBanner?.let { warning ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = warning,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            // Contenido principal recortado a sus límites para evitar que el mapa invada la sección superior
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
            ) {
                val activeLoading = if (uiState.isEvMode) uiState.evState.isLoading else uiState.isLoading
                val activeError = if (uiState.isEvMode) uiState.evState.errorMessage else uiState.errorMessage
                val activeEmpty = if (uiState.isEvMode) {
                    uiState.evState.stationsInRadius.isEmpty()
                } else {
                    uiState.stationsInRadius.isEmpty()
                }

                when {
                    activeLoading -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (uiState.isEvMode) {
                                    "Cargando electrolineras de ${uiState.selectedProvince.name}…"
                                } else {
                                    "Cargando precios de ${uiState.selectedProvince.name}…"
                                },
                                style = MaterialTheme.typography.bodyLarge
                            )
                            if (uiState.isEvMode) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Consultando catálogo oficial NAP DGT…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    activeError != null && activeEmpty -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "No se pudieron cargar los datos",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = activeError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(onClick = viewModel::retryLoad) {
                                Text("Reintentar")
                            }
                        }
                    }

                    uiState.isEvMode -> {
                        when (uiState.activeTab) {
                            MainTab.MAP -> EvMapScreen(
                                stations = uiState.evState.stationsInRadius,
                                referenceLocation = uiState.referenceLocation,
                                selectedRadius = uiState.selectedRadius,
                                isLocatingGps = uiState.isLocatingGps,
                                mapCenterTrigger = uiState.mapCenterTrigger,
                                onStationClick = viewModel::selectEvStation,
                                onLongPressMap = { lat, lon ->
                                    viewModel.setCustomReferencePoint(
                                        latitude = lat,
                                        longitude = lon,
                                        fromMapCenter = false
                                    )
                                },
                                onCenterRadiusAtMapCenter = { lat, lon ->
                                    viewModel.setCustomReferencePoint(
                                        latitude = lat,
                                        longitude = lon,
                                        fromMapCenter = true
                                    )
                                },
                                onGpsButtonClick = requestOrRefreshGps
                            )

                            MainTab.TOP_10 -> EvRankingScreen(
                                displayedStations = uiState.evState.displayedRankingStations,
                                totalMatchingCount = uiState.evState.filteredRankingStations.size,
                                sortOrder = uiState.evState.rankingSortOrder,
                                searchQuery = uiState.evState.searchQuery,
                                onlyFavorites = uiState.evState.onlyFavorites,
                                showAll = uiState.evState.showAllRanking,
                                onSortOrderChange = viewModel::setEvRankingSortOrder,
                                onSearchQueryChange = viewModel::setEvSearchQuery,
                                onOnlyFavoritesChange = viewModel::setEvOnlyFavorites,
                                onToggleShowAll = viewModel::setEvShowAllRanking,
                                onStationClick = viewModel::selectEvStation,
                                onToggleFavorite = viewModel::toggleEvFavorite
                            )

                            MainTab.CALCULATOR -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "La calculadora de ahorro es exclusiva para carburantes.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    else -> {
                        when (uiState.activeTab) {
                            MainTab.MAP -> MapScreen(
                                stations = uiState.stationsInRadius,
                                referenceLocation = uiState.referenceLocation,
                                selectedRadius = uiState.selectedRadius,
                                isLocatingGps = uiState.isLocatingGps,
                                mapCenterTrigger = uiState.mapCenterTrigger,
                                onStationClick = viewModel::selectStation,
                                onLongPressMap = { lat, lon ->
                                    viewModel.setCustomReferencePoint(
                                        latitude = lat,
                                        longitude = lon,
                                        fromMapCenter = false
                                    )
                                },
                                onCenterRadiusAtMapCenter = { lat, lon ->
                                    viewModel.setCustomReferencePoint(
                                        latitude = lat,
                                        longitude = lon,
                                        fromMapCenter = true
                                    )
                                },
                                onGpsButtonClick = requestOrRefreshGps
                            )

                            MainTab.TOP_10 -> TopRankingScreen(
                                displayedStations = uiState.displayedRankingStations,
                                totalMatchingCount = uiState.filteredRankingStations.size,
                                sortOrder = uiState.rankingSortOrder,
                                searchQuery = uiState.searchQuery,
                                onlyFavorites = uiState.onlyFavorites,
                                showAll = uiState.showAllRanking,
                                onSortOrderChange = viewModel::setRankingSortOrder,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onOnlyFavoritesChange = viewModel::setOnlyFavorites,
                                onToggleShowAll = viewModel::setShowAllRanking,
                                onStationClick = viewModel::selectStation,
                                onToggleFavorite = viewModel::toggleFavorite
                            )

                            MainTab.CALCULATOR -> CalculatorScreen(
                                stations = uiState.stationsInRadius,
                                settings = uiState.calculatorSettings,
                                baselineStationId = uiState.baselineStationId,
                                targetStationId = uiState.targetStationId,
                                result = uiState.comparisonResult,
                                onSelectBaseline = viewModel::selectBaselineStation,
                                onSelectTarget = viewModel::selectTargetStation,
                                onConsumptionChange = viewModel::updateConsumption,
                                onLitersChange = viewModel::updateLitersToRefuel,
                                onTripModeChange = viewModel::updateTripMode
                            )
                        }
                    }
                }
            }
        }
    }

    // Bottom Sheet de ficha de gasolinera o electrolinera
    if (uiState.isEvMode) {
        uiState.evState.selectedStation?.let { selectedEv ->
            EvStationDetailSheet(
                item = selectedEv,
                hasReveApiKey = uiState.evState.hasReveApiKey,
                liveReveStatus = uiState.evState.liveReveStatus,
                onToggleFavorite = viewModel::toggleEvFavorite,
                onCheckReveLiveStatus = viewModel::fetchReveLiveStatusForSelectedStation,
                onNavigationError = viewModel::showSnackbar,
                onDismiss = { viewModel.selectEvStation(null) }
            )
        }
    } else {
        uiState.selectedStation?.let { selected ->
            StationDetailSheet(
                item = selected,
                selectedFuel = uiState.selectedFuel,
                discountsConfig = uiState.discountsConfig,
                onToggleFavorite = viewModel::toggleFavorite,
                onCompareInCalculator = viewModel::compareStationInCalculator,
                onConfigureBrandDiscount = viewModel::openQuickDiscountEditorForBrand,
                onNavigationError = viewModel::showSnackbar,
                onDismiss = { viewModel.selectStation(null) }
            )
        }
    }

    // Bottom Sheet de filtros y configuración
    if (uiState.showFiltersSheet) {
        FilterControlsSheet(
            energyMode = uiState.energyMode,
            selectedProvince = uiState.selectedProvince,
            selectedRadius = uiState.selectedRadius,
            includeRestricted = uiState.includeRestricted,
            discountsConfig = uiState.discountsConfig,
            selectedEvConnectorFilter = uiState.evState.selectedConnectorFilter,
            onlyEvCardPayment = uiState.evState.onlyCardPayment,
            reveApiKey = uiState.evState.reveApiKey,
            referenceLocation = uiState.referenceLocation,
            customApiUrl = uiState.customApiUrl,
            customApiHeader = uiState.customApiHeader,
            isRefreshingApi = uiState.isRefreshing,
            apiConfigError = uiState.apiConfigError,
            onProvinceSelected = viewModel::selectProvince,
            onRadiusSelected = viewModel::selectRadius,
            onIncludeRestrictedChanged = viewModel::setIncludeRestricted,
            onOpenDiscountsClick = { viewModel.setDiscountsSheetVisible(true) },
            onEvConnectorFilterSelected = viewModel::selectEvConnectorFilter,
            onOnlyEvCardPaymentChanged = viewModel::setOnlyEvCardPayment,
            onSaveReveApiKey = viewModel::saveReveApiKey,
            onUseGpsClick = requestOrRefreshGps,
            onResetProvinceCapitalClick = viewModel::resetToProvinceCapital,
            onSaveCustomApi = viewModel::saveCustomApiConfig,
            onResetCustomApi = viewModel::resetCustomApiConfig,
            onDismiss = { viewModel.setFiltersSheetVisible(false) }
        )
    }

    // Bottom Sheet de gestión de descuentos por marca y descuento global
    if (uiState.showDiscountsSheet && !uiState.isEvMode) {
        BrandDiscountsSheet(
            config = uiState.discountsConfig,
            suggestedCustomBrands = uiState.suggestedCustomBrands,
            onMasterEnabledChange = viewModel::setDiscountsMasterEnabled,
            onSaveBrandRule = viewModel::saveBrandDiscount,
            onToggleBrandRule = viewModel::toggleBrandDiscount,
            onDeleteBrandRule = viewModel::deleteBrandDiscount,
            onSaveGlobalDiscount = viewModel::saveGlobalDiscount,
            onToggleGlobalDiscount = viewModel::toggleGlobalDiscount,
            onClearGlobalDiscount = viewModel::clearGlobalDiscount,
            onDismiss = { viewModel.setDiscountsSheetVisible(false) }
        )
    }

    // Editor rápido abierto desde la ficha de una gasolinera
    uiState.quickDiscountEditorBrand?.let { stationBrand ->
        val existingRule = DiscountEngine.findMatchingRuleForStationBrand(
            rawStationBrand = stationBrand,
            rules = uiState.discountsConfig.brandRules
        )
        val preset = DiscountEngine.findPresetForStationBrand(stationBrand)
        val editorTarget = when {
            existingRule != null && existingRule.isCustom -> DiscountEditorTarget.CustomBrand(
                initialName = existingRule.displayName,
                existing = existingRule,
                suggestedBrands = uiState.suggestedCustomBrands
            )
            preset != null -> DiscountEditorTarget.KnownBrand(
                preset = preset,
                existing = existingRule?.takeIf { it.brandKey == preset.key }
            )
            else -> DiscountEditorTarget.CustomBrand(
                initialName = stationBrand,
                existing = null,
                suggestedBrands = uiState.suggestedCustomBrands
            )
        }
        DiscountRuleEditorDialog(
            target = editorTarget,
            onSaveBrandRule = viewModel::saveBrandDiscount,
            onDeleteBrandRule = viewModel::deleteBrandDiscount,
            onDismiss = viewModel::dismissQuickDiscountEditor
        )
    }

    // Aviso sencillo de nueva versión (comprobación diaria)
    uiState.availableUpdate?.let { update ->
        AlertDialog(
            onDismissRequest = viewModel::dismissUpdateDialog,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Nueva versión disponible") },
            text = {
                Text(
                    text = "Ya está disponible gas-elrocho ${update.latestVersion} (actual: v${BuildConfig.VERSION_NAME}).\n\nPuedes actualizar desde Obtainium o descargarla desde GitHub."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissUpdateDialog()
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(update.releaseUrl)).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }.onFailure {
                            viewModel.showSnackbar("No se pudo abrir el enlace de descarga.")
                        }
                    }
                ) {
                    Text("Ver descarga")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissUpdateDialog) {
                    Text("Más tarde")
                }
            }
        )
    }
}
