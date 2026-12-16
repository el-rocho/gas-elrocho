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
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.LightMode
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import com.gasocuenca.app.ui.components.FilterControlsSheet
import com.gasocuenca.app.ui.components.FuelSelectorBar
import com.gasocuenca.app.ui.components.PriceSummaryBar
import com.gasocuenca.app.ui.components.StationDetailSheet
import com.gasocuenca.app.ui.screens.CalculatorScreen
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
                    Switch(
                        checked = isDarkTheme,
                        onCheckedChange = viewModel::setDarkMode,
                        modifier = Modifier.scale(0.82f),
                        thumbContent = {
                            Icon(
                                imageVector = if (isDarkTheme) {
                                    Icons.Rounded.DarkMode
                                } else {
                                    Icons.Rounded.LightMode
                                },
                                contentDescription = if (isDarkTheme) {
                                    "Modo noche activado"
                                } else {
                                    "Modo día activado"
                                },
                                modifier = Modifier.size(SwitchDefaults.IconSize)
                            )
                        }
                    )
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
                    NavigationBarItem(
                        selected = uiState.activeTab == tab,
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
            // Sección superior fija (combustibles, resumen de precios y avisos) siempre por encima del contenido
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .zIndex(1f)
            ) {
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
                    isCustomApi = uiState.isCustomApiActive
                )

                uiState.warningBanner?.let { warning ->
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
                when {
                    uiState.isLoading -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Cargando precios de ${uiState.selectedProvince.name}…",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }

                    uiState.errorMessage != null && uiState.stationsInRadius.isEmpty() -> {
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
                                text = uiState.errorMessage ?: "",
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

    // Bottom Sheet de ficha de gasolinera
    uiState.selectedStation?.let { selected ->
        StationDetailSheet(
            item = selected,
            selectedFuel = uiState.selectedFuel,
            onToggleFavorite = viewModel::toggleFavorite,
            onCompareInCalculator = viewModel::compareStationInCalculator,
            onNavigationError = viewModel::showSnackbar,
            onDismiss = { viewModel.selectStation(null) }
        )
    }

    // Bottom Sheet de filtros y configuración (provincia, radio, restringidas R, punto de referencia y API)
    if (uiState.showFiltersSheet) {
        FilterControlsSheet(
            selectedProvince = uiState.selectedProvince,
            selectedRadius = uiState.selectedRadius,
            includeRestricted = uiState.includeRestricted,
            referenceLocation = uiState.referenceLocation,
            customApiUrl = uiState.customApiUrl,
            customApiHeader = uiState.customApiHeader,
            isRefreshingApi = uiState.isRefreshing,
            apiConfigError = uiState.apiConfigError,
            onProvinceSelected = viewModel::selectProvince,
            onRadiusSelected = viewModel::selectRadius,
            onIncludeRestrictedChanged = viewModel::setIncludeRestricted,
            onUseGpsClick = requestOrRefreshGps,
            onResetProvinceCapitalClick = viewModel::resetToProvinceCapital,
            onSaveCustomApi = viewModel::saveCustomApiConfig,
            onResetCustomApi = viewModel::resetCustomApiConfig,
            onDismiss = { viewModel.setFiltersSheetVisible(false) }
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
