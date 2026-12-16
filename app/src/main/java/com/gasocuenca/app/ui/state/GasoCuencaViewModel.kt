package com.gasocuenca.app.ui.state

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gasocuenca.app.BuildConfig
import com.gasocuenca.app.data.local.EvStationCacheManager
import com.gasocuenca.app.data.local.StationCacheManager
import com.gasocuenca.app.data.local.UserPreferences
import com.gasocuenca.app.data.local.UserPreferencesStore
import com.gasocuenca.app.data.remote.AppUpdateCheckResult
import com.gasocuenca.app.data.remote.AppUpdateChecker
import com.gasocuenca.app.data.remote.AppUpdateInfo
import com.gasocuenca.app.data.remote.MapaReveApiClient
import com.gasocuenca.app.data.remote.MitecoApiClient
import com.gasocuenca.app.data.remote.NapDgtApiClient
import com.gasocuenca.app.data.repository.EvStationRepository
import com.gasocuenca.app.data.repository.FuelStationRepository
import com.gasocuenca.app.domain.model.AppliedDiscount
import com.gasocuenca.app.domain.model.BrandDiscountRule
import com.gasocuenca.app.domain.model.CalculatorSettings
import com.gasocuenca.app.domain.model.DiscountsConfig
import com.gasocuenca.app.domain.model.EnergyMode
import com.gasocuenca.app.domain.model.EvConnectorFilter
import com.gasocuenca.app.domain.model.EvPowerFilter
import com.gasocuenca.app.domain.model.EvRankingSortOrder
import com.gasocuenca.app.domain.model.EvStation
import com.gasocuenca.app.domain.model.EvStationWithMetrics
import com.gasocuenca.app.domain.model.EvSummary
import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.GasStation
import com.gasocuenca.app.domain.model.GlobalDiscountConfig
import com.gasocuenca.app.domain.model.LocationSource
import com.gasocuenca.app.domain.model.RadiusFilter
import com.gasocuenca.app.domain.model.ReferenceLocation
import com.gasocuenca.app.domain.model.ReveStationLiveStatus
import com.gasocuenca.app.domain.model.SavingsComparisonResult
import com.gasocuenca.app.domain.model.SpanishProvince
import com.gasocuenca.app.domain.model.StationWithMetrics
import com.gasocuenca.app.domain.model.TripMode
import com.gasocuenca.app.domain.util.DiscountEngine
import com.gasocuenca.app.domain.util.EvMetricsUtils
import com.gasocuenca.app.domain.util.GeoUtils
import com.gasocuenca.app.domain.util.PricePercentileUtils
import com.gasocuenca.app.domain.util.PriceSummary
import com.gasocuenca.app.domain.util.SavingsCalculator
import com.gasocuenca.app.location.DeviceLocationProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class RankingSortOrder(val label: String) {
    PRICE("Baratas"),
    DISTANCE("Cercanas")
}

enum class MainTab(val label: String) {
    MAP("Mapa"),
    TOP_10("Top 10"),
    CALCULATOR("Calculadora")
}

data class EvUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val warningBanner: String? = null,
    val publicationDate: String = "",
    val loadedFromCache: Boolean = false,
    val selectedPowerFilter: EvPowerFilter = EvPowerFilter.ALL,
    val selectedConnectorFilter: EvConnectorFilter = EvConnectorFilter.ALL,
    val onlyCardPayment: Boolean = false,
    val reveApiKey: String = "",
    val stationsInRadius: List<EvStationWithMetrics> = emptyList(),
    val summary: EvSummary? = null,
    val selectedStationId: String? = null,
    val rankingSortOrder: EvRankingSortOrder = EvRankingSortOrder.POWER,
    val searchQuery: String = "",
    val onlyFavorites: Boolean = false,
    val showAllRanking: Boolean = false,
    val filteredRankingStations: List<EvStationWithMetrics> = emptyList(),
    val liveReveStatus: ReveStationLiveStatus? = null
) {
    val selectedStation: EvStationWithMetrics?
        get() = selectedStationId?.let { id ->
            stationsInRadius.firstOrNull { it.station.id == id }
        }

    val displayedRankingStations: List<EvStationWithMetrics>
        get() = if (showAllRanking) filteredRankingStations else filteredRankingStations.take(10)

    val hasReveApiKey: Boolean
        get() = reveApiKey.isNotBlank()
}

data class GasoCuencaUiState(
    val energyMode: EnergyMode = EnergyMode.FUEL,
    val activeTab: MainTab = MainTab.MAP,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val warningBanner: String? = null,
    val apiDate: String = "",
    val loadedFromCache: Boolean = false,
    val selectedFuel: FuelType = FuelType.GASOLINA_95_E5,
    val selectedRadius: RadiusFilter = RadiusFilter.KM_10,
    val selectedProvince: SpanishProvince = SpanishProvince.DEFAULT,
    val includeRestricted: Boolean = false,
    val darkModeOverride: Boolean? = null,
    val customApiUrl: String = "",
    val customApiHeader: String = "",
    val apiConfigError: String? = null,
    val referenceLocation: ReferenceLocation = ReferenceLocation.CuencaCapital,
    val hasLocationPermission: Boolean = false,
    val isLocatingGps: Boolean = false,
    val mapCenterTrigger: Long = 0L,
    val stationsInRadius: List<StationWithMetrics> = emptyList(),
    val priceSummary: PriceSummary? = null,
    val selectedStationId: String? = null,
    val showFiltersSheet: Boolean = false,
    val showDiscountsSheet: Boolean = false,
    val quickDiscountEditorBrand: String? = null,
    val discountsConfig: DiscountsConfig = DiscountsConfig(),
    val suggestedCustomBrands: List<String> = emptyList(),
    val refreshCooldownSec: Int = 0,
    // Top 10
    val rankingSortOrder: RankingSortOrder = RankingSortOrder.PRICE,
    val searchQuery: String = "",
    val onlyFavorites: Boolean = false,
    val showAllRanking: Boolean = false,
    val filteredRankingStations: List<StationWithMetrics> = emptyList(),
    // Calculadora
    val calculatorSettings: CalculatorSettings = CalculatorSettings(),
    val baselineStationId: String? = null,
    val targetStationId: String? = null,
    val comparisonResult: SavingsComparisonResult? = null,
    // Electrolineras (NAP DGT + complemento Mapa REVE)
    val evState: EvUiState = EvUiState(),
    val availableUpdate: AppUpdateInfo? = null,
    val snackbarMessage: String? = null
) {
    val selectedStation: StationWithMetrics?
        get() = selectedStationId?.let { id ->
            stationsInRadius.firstOrNull { it.station.id == id }
        }

    val displayedRankingStations: List<StationWithMetrics>
        get() = if (showAllRanking) filteredRankingStations else filteredRankingStations.take(10)

    val isCustomApiActive: Boolean
        get() = customApiUrl.isNotBlank()

    val isEvMode: Boolean
        get() = energyMode == EnergyMode.EV

    val activeWarningBanner: String?
        get() = if (isEvMode) evState.warningBanner else warningBanner

    val locationSummaryLabel: String
        get() {
            val base = when (referenceLocation.source) {
                LocationSource.PROVINCE_CAPITAL -> {
                    val baseLabel = if (selectedProvince.capitalName.equals(selectedProvince.name, ignoreCase = true)) {
                        selectedProvince.capitalLabel
                    } else {
                        selectedProvince.name
                    }
                    "$baseLabel · ${selectedRadius.label}"
                }
                LocationSource.GPS,
                LocationSource.CUSTOM_PIN ->
                    "${selectedProvince.name} · ${referenceLocation.label} · ${selectedRadius.label}"
            }
            return if (isEvMode) {
                buildString {
                    append(base)
                    append(" · ⚡")
                    if (evState.selectedConnectorFilter != EvConnectorFilter.ALL) {
                        append(" ")
                        append(evState.selectedConnectorFilter.label)
                    }
                    if (evState.onlyCardPayment) {
                        append(" · Tarjeta")
                    }
                }
            } else {
                if (includeRestricted) "$base · +R" else base
            }
        }
}

class GasoCuencaViewModel(
    private val repository: FuelStationRepository,
    private val evRepository: EvStationRepository,
    private val preferencesStore: UserPreferencesStore,
    private val locationProvider: DeviceLocationProvider,
    private val updateChecker: AppUpdateChecker = AppUpdateChecker()
) : ViewModel() {

    private var allRawStations: List<GasStation> = emptyList()
    private var allRawEvStations: List<EvStation> = emptyList()
    private var loadedFuelProvinceCode: String? = null
    private var loadedEvProvinceCode: String? = null
    private var latestPrefs: UserPreferences = UserPreferences()
    private val lastManualRefreshByContext = mutableMapOf<String, Long>()
    private var cooldownJob: Job? = null
    private var provinceLoadJob: Job? = null
    private var evLoadJob: Job? = null
    private var reveStatusJob: Job? = null

    private val _uiState = MutableStateFlow(
        GasoCuencaUiState(hasLocationPermission = locationProvider.hasLocationPermission())
    )
    val uiState: StateFlow<GasoCuencaUiState> = _uiState.asStateFlow()

    init {
        observePreferences()
        loadInitialData()
        checkForUpdatesOncePerDay()
    }

    private fun observePreferences() {
        viewModelScope.launch {
            preferencesStore.preferencesFlow.collectLatest { prefs ->
                latestPrefs = prefs
                _uiState.update { state ->
                    val newProvince = prefs.selectedProvince
                    val syncedReference = if (
                        state.referenceLocation.source == LocationSource.PROVINCE_CAPITAL &&
                        newProvince != state.selectedProvince
                    ) {
                        ReferenceLocation.forProvinceCapital(newProvince)
                    } else {
                        state.referenceLocation
                    }
                    val adjustedTab = if (prefs.energyMode == EnergyMode.EV && state.activeTab == MainTab.CALCULATOR) {
                        MainTab.MAP
                    } else {
                        state.activeTab
                    }
                    recomputeDerivedState(
                        state.copy(
                            energyMode = prefs.energyMode,
                            activeTab = adjustedTab,
                            selectedFuel = prefs.selectedFuel,
                            selectedRadius = prefs.selectedRadius,
                            selectedProvince = newProvince,
                            referenceLocation = syncedReference,
                            includeRestricted = prefs.includeRestricted,
                            darkModeOverride = prefs.darkModeOverride,
                            customApiUrl = prefs.customApiUrl,
                            customApiHeader = prefs.customApiHeader,
                            calculatorSettings = prefs.calculatorSettings,
                            discountsConfig = prefs.discountsConfig,
                            evState = state.evState.copy(
                                selectedPowerFilter = prefs.selectedEvPowerFilter,
                                selectedConnectorFilter = prefs.selectedEvConnectorFilter,
                                onlyCardPayment = prefs.onlyEvCardPayment,
                                reveApiKey = prefs.reveApiKey
                            )
                        )
                    )
                }
            }
        }
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val initialPrefs = preferencesStore.preferencesFlow.first()
            latestPrefs = initialPrefs
            val initialProvince = initialPrefs.selectedProvince
            val initialMode = initialPrefs.energyMode
            _uiState.update {
                it.copy(
                    energyMode = initialMode,
                    activeTab = if (initialMode == EnergyMode.EV && it.activeTab == MainTab.CALCULATOR) {
                        MainTab.MAP
                    } else {
                        it.activeTab
                    },
                    isLoading = initialMode == EnergyMode.FUEL,
                    errorMessage = null,
                    selectedProvince = initialProvince,
                    referenceLocation = ReferenceLocation.forProvinceCapital(initialProvince),
                    discountsConfig = initialPrefs.discountsConfig,
                    mapCenterTrigger = System.currentTimeMillis(),
                    evState = it.evState.copy(
                        isLoading = initialMode == EnergyMode.EV,
                        errorMessage = null,
                        selectedPowerFilter = initialPrefs.selectedEvPowerFilter,
                        selectedConnectorFilter = initialPrefs.selectedEvConnectorFilter,
                        onlyCardPayment = initialPrefs.onlyEvCardPayment,
                        reveApiKey = initialPrefs.reveApiKey
                    )
                )
            }

            if (initialMode == EnergyMode.EV) {
                loadEvStationsInternal(
                    province = initialProvince,
                    forceRefresh = false,
                    showLoadingSpinner = true
                )
            } else {
                loadFuelStationsInternal(
                    province = initialProvince,
                    customUrl = initialPrefs.customApiUrl,
                    customHeader = initialPrefs.customApiHeader,
                    forceRefresh = false,
                    showLoadingSpinner = true
                )
            }

            if (locationProvider.hasLocationPermission()) {
                refreshGpsLocation(silent = true)
            }
        }
    }

    private suspend fun loadFuelStationsInternal(
        province: SpanishProvince,
        customUrl: String,
        customHeader: String,
        forceRefresh: Boolean,
        showLoadingSpinner: Boolean
    ) {
        if (showLoadingSpinner) {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        } else {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
        }
        runCatching {
            repository.loadStations(
                provinceCode = province.code,
                forceRefresh = forceRefresh,
                customEndpointUrl = customUrl,
                customHeader = customHeader
            )
        }.onSuccess { result ->
            allRawStations = result.stations
            loadedFuelProvinceCode = province.code
            _uiState.update { state ->
                recomputeDerivedState(
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = null,
                        apiDate = result.apiDate,
                        loadedFromCache = result.loadedFromCache,
                        warningBanner = if (result.isStaleFallback) {
                            "Sin conexión a la API. Mostrando última caché guardada."
                        } else {
                            null
                        }
                    )
                )
            }
        }.onFailure { error ->
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isRefreshing = false,
                    errorMessage = if (allRawStations.isEmpty()) {
                        error.message ?: "No se pudieron descargar los precios de gasolineras."
                    } else {
                        null
                    }
                )
            }
        }
    }

    private suspend fun loadEvStationsInternal(
        province: SpanishProvince,
        forceRefresh: Boolean,
        showLoadingSpinner: Boolean,
        nowEpochMs: Long = System.currentTimeMillis()
    ): Result<com.gasocuenca.app.data.repository.EvStationsLoadResult> {
        _uiState.update { state ->
            state.copy(
                evState = state.evState.copy(
                    isLoading = showLoadingSpinner && allRawEvStations.isEmpty(),
                    isRefreshing = !showLoadingSpinner || allRawEvStations.isNotEmpty(),
                    errorMessage = null
                )
            )
        }
        val loadResult = runCatching {
            evRepository.loadStations(
                provinceCode = province.code,
                forceRefresh = forceRefresh,
                nowEpochMs = nowEpochMs
            )
        }
        loadResult.onSuccess { result ->
            allRawEvStations = result.stations
            loadedEvProvinceCode = province.code
            _uiState.update { state ->
                recomputeDerivedState(
                    state.copy(
                        evState = state.evState.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                            publicationDate = result.publicationDate,
                            loadedFromCache = result.loadedFromCache,
                            warningBanner = if (result.isStaleFallback) {
                                "Sin conexión al NAP DGT. Mostrando última caché guardada."
                            } else {
                                null
                            }
                        )
                    )
                )
            }
        }.onFailure { error ->
            _uiState.update { state ->
                state.copy(
                    evState = state.evState.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = if (allRawEvStations.isEmpty()) {
                            error.message ?: "No se pudieron descargar las electrolineras del NAP DGT."
                        } else {
                            null
                        }
                    )
                )
            }
        }
        return loadResult
    }

    fun refreshNow() {
        val currentState = _uiState.value
        val activeMode = currentState.energyMode
        val province = currentState.selectedProvince
        val contextKey = cooldownKey(activeMode, province.code)
        val remaining = calculateCooldownRemainingSec(
            lastManualRefreshEpochMs = lastManualRefreshByContext[contextKey] ?: 0L,
            mode = activeMode
        )
        if (remaining > 0) {
            showSnackbar("Espera ${remaining} s antes de volver a actualizar.")
            return
        }
        if (currentState.isEvMode) {
            if (currentState.evState.isRefreshing || currentState.evState.isLoading) return
            viewModelScope.launch {
                val now = System.currentTimeMillis()
                val loadResult = loadEvStationsInternal(
                    province = province,
                    forceRefresh = true,
                    showLoadingSpinner = false,
                    nowEpochMs = now
                )
                loadResult.onSuccess { result ->
                    lastManualRefreshByContext[contextKey] = now
                    updateCooldownForActiveContext(activeMode, province.code)
                    preferencesStore.updateLastManualRefresh(now)
                    showSnackbar(
                        if (result.isStaleFallback) {
                            "No se pudo conectar al NAP DGT. Se mantienen los datos guardados."
                        } else {
                            "Electrolineras de ${province.name} actualizadas (${result.stations.size} puntos)."
                        }
                    )
                }.onFailure { error ->
                    showSnackbar("Error al actualizar electrolineras: ${error.message ?: "comprueba tu conexión"}")
                }
            }
            return
        }

        if (currentState.isRefreshing) return

        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val now = System.currentTimeMillis()
            val customUrl = latestPrefs.customApiUrl
            val customHeader = latestPrefs.customApiHeader
            runCatching {
                repository.loadStations(
                    provinceCode = province.code,
                    forceRefresh = true,
                    nowEpochMs = now,
                    customEndpointUrl = customUrl,
                    customHeader = customHeader
                )
            }.onSuccess { result ->
                allRawStations = result.stations
                loadedFuelProvinceCode = province.code
                lastManualRefreshByContext[contextKey] = now
                updateCooldownForActiveContext(activeMode, province.code)
                preferencesStore.updateLastManualRefresh(now)
                _uiState.update { state ->
                    recomputeDerivedState(
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            apiDate = result.apiDate,
                            loadedFromCache = result.loadedFromCache,
                            warningBanner = if (result.isStaleFallback) {
                                "Sin conexión. Se muestran datos en caché."
                            } else {
                                null
                            }
                        )
                    )
                }
                showSnackbar(
                    when {
                        result.isStaleFallback ->
                            "No se pudo conectar. Se mantienen los datos guardados."
                        customUrl.isNotBlank() ->
                            "Precios actualizados desde la API personalizada."
                        else ->
                            "Precios de ${province.name} actualizados desde el Ministerio."
                    }
                )
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = if (allRawStations.isEmpty()) {
                            error.message ?: "Error al conectar con la API del Ministerio."
                        } else {
                            null
                        }
                    )
                }
                showSnackbar("Error al actualizar: ${error.message ?: "comprueba tu conexión"}")
            }
        }
    }

    fun retryLoad() {
        val state = _uiState.value
        if (state.isEvMode) {
            evLoadJob?.cancel()
            evLoadJob = viewModelScope.launch {
                loadEvStationsInternal(
                    province = state.selectedProvince,
                    forceRefresh = false,
                    showLoadingSpinner = true
                )
            }
        } else {
            loadInitialData()
        }
    }

    fun toggleEnergyMode() {
        val currentState = _uiState.value
        val nextMode = currentState.energyMode.toggled()
        val nextTab = if (nextMode == EnergyMode.EV && currentState.activeTab == MainTab.CALCULATOR) {
            MainTab.MAP
        } else {
            currentState.activeTab
        }

        reveStatusJob?.cancel()
        _uiState.update { state ->
            recomputeDerivedState(
                state.copy(
                    energyMode = nextMode,
                    activeTab = nextTab,
                    selectedStationId = null,
                    evState = state.evState.copy(
                        selectedStationId = null,
                        liveReveStatus = null
                    )
                )
            )
        }

        viewModelScope.launch {
            preferencesStore.updateEnergyMode(nextMode)
        }

        val province = currentState.selectedProvince
        updateCooldownForActiveContext(nextMode, province.code)
        if (nextMode == EnergyMode.EV) {
            if (loadedEvProvinceCode != province.code || allRawEvStations.isEmpty()) {
                evLoadJob?.cancel()
                evLoadJob = viewModelScope.launch {
                    loadEvStationsInternal(
                        province = province,
                        forceRefresh = false,
                        showLoadingSpinner = allRawEvStations.isEmpty()
                    )
                }
            }
            showSnackbar("Mostrando electrolineras (NAP DGT)")
        } else {
            if (loadedFuelProvinceCode != province.code || allRawStations.isEmpty()) {
                provinceLoadJob?.cancel()
                provinceLoadJob = viewModelScope.launch {
                    loadFuelStationsInternal(
                        province = province,
                        customUrl = latestPrefs.customApiUrl,
                        customHeader = latestPrefs.customApiHeader,
                        forceRefresh = false,
                        showLoadingSpinner = allRawStations.isEmpty()
                    )
                }
            }
            showSnackbar("Mostrando gasolineras (MITECO)")
        }
    }

    fun selectTab(tab: MainTab) {
        if (tab == MainTab.CALCULATOR && _uiState.value.isEvMode) {
            showSnackbar("La calculadora es exclusiva para carburantes.")
            return
        }
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectFuel(fuelType: FuelType) {
        viewModelScope.launch {
            preferencesStore.updateSelectedFuel(fuelType)
        }
    }

    fun selectRadius(radiusFilter: RadiusFilter) {
        viewModelScope.launch {
            preferencesStore.updateSelectedRadius(radiusFilter)
        }
    }

    fun selectProvince(province: SpanishProvince) {
        val currentState = _uiState.value
        val previousProvince = currentState.selectedProvince
        val hasCurrentModeData = if (currentState.isEvMode) {
            loadedEvProvinceCode == province.code
        } else {
            allRawStations.isNotEmpty() && loadedFuelProvinceCode == province.code
        }
        if (province == previousProvince && hasCurrentModeData) {
            resetToProvinceCapital()
            return
        }

        provinceLoadJob?.cancel()
        evLoadJob?.cancel()
        reveStatusJob?.cancel()
        updateCooldownForActiveContext(currentState.energyMode, province.code)
        provinceLoadJob = viewModelScope.launch {
            preferencesStore.updateSelectedProvinceCode(province.code)
            val customUrl = latestPrefs.customApiUrl
            val customHeader = latestPrefs.customApiHeader

            _uiState.update { state ->
                recomputeDerivedState(
                    state.copy(
                        selectedProvince = province,
                        referenceLocation = ReferenceLocation.forProvinceCapital(province),
                        mapCenterTrigger = System.currentTimeMillis(),
                        isRefreshing = !state.isEvMode,
                        errorMessage = null,
                        warningBanner = null,
                        selectedStationId = null,
                        baselineStationId = null,
                        targetStationId = null,
                        searchQuery = "",
                        showAllRanking = false,
                        evState = state.evState.copy(
                            isRefreshing = state.isEvMode,
                            errorMessage = null,
                            warningBanner = null,
                            selectedStationId = null,
                            liveReveStatus = null,
                            searchQuery = "",
                            showAllRanking = false
                        )
                    )
                )
            }

            if (_uiState.value.isEvMode) {
                val evResult = loadEvStationsInternal(
                    province = province,
                    forceRefresh = false,
                    showLoadingSpinner = false
                )
                evResult.onSuccess { result ->
                    showSnackbar(
                        "Provincia cambiada a ${province.name} (${result.stations.size} electrolineras)."
                    )
                }.onFailure { error ->
                    showSnackbar(
                        "Error al cargar electrolineras de ${province.name}: ${error.message ?: "comprueba tu conexión"}"
                    )
                }
                return@launch
            }

            runCatching {
                repository.loadStations(
                    provinceCode = province.code,
                    forceRefresh = false,
                    customEndpointUrl = customUrl,
                    customHeader = customHeader
                )
            }.onSuccess { result ->
                allRawStations = result.stations
                loadedFuelProvinceCode = province.code
                _uiState.update { state ->
                    recomputeDerivedState(
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = null,
                            apiDate = result.apiDate,
                            loadedFromCache = result.loadedFromCache,
                            warningBanner = if (result.isStaleFallback) {
                                "Sin conexión a la API. Mostrando última caché guardada de ${province.name}."
                            } else {
                                null
                            }
                        )
                    )
                }
                showSnackbar(
                    if (customUrl.isNotBlank()) {
                        "Mapa centrado en ${province.name}. La API personalizada sigue activa."
                    } else {
                        "Provincia cambiada a ${province.name} (${result.stations.size} EESS)."
                    }
                )
            }.onFailure { error ->
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        errorMessage = if (allRawStations.isEmpty()) {
                            error.message ?: "No se pudieron cargar los datos de ${province.name}."
                        } else {
                            null
                        }
                    )
                }
                showSnackbar(
                    "Error al cargar ${province.name}: ${error.message ?: "comprueba tu conexión"}"
                )
            }
        }
    }

    fun setIncludeRestricted(include: Boolean) {
        viewModelScope.launch {
            preferencesStore.updateIncludeRestricted(include)
        }
    }

    fun setDarkMode(enabled: Boolean) {
        _uiState.update { it.copy(darkModeOverride = enabled) }
        viewModelScope.launch {
            preferencesStore.updateDarkMode(enabled)
        }
    }

    fun saveCustomApiConfig(url: String, header: String) {
        val cleanUrl = url.trim()
        val cleanHeader = header.trim()
        if (cleanUrl.isNotEmpty() && !MitecoApiClient.isValidEndpointUrl(cleanUrl)) {
            _uiState.update {
                it.copy(apiConfigError = "URL no válida. Debe empezar por https:// o http://")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRefreshing = true,
                    errorMessage = null,
                    apiConfigError = null
                )
            }
            preferencesStore.updateCustomApi(cleanUrl, cleanHeader)
            val now = System.currentTimeMillis()
            val activeProvince = latestPrefs.selectedProvince
            runCatching {
                repository.loadStations(
                    provinceCode = activeProvince.code,
                    forceRefresh = true,
                    nowEpochMs = now,
                    customEndpointUrl = cleanUrl,
                    customHeader = cleanHeader,
                    allowStaleFallback = false
                )
            }.onSuccess { result ->
                allRawStations = result.stations
                loadedFuelProvinceCode = activeProvince.code
                _uiState.update { state ->
                    recomputeDerivedState(
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            apiDate = result.apiDate,
                            loadedFromCache = false,
                            warningBanner = null,
                            apiConfigError = null,
                            showFiltersSheet = false
                        )
                    )
                }
                showSnackbar(
                    if (cleanUrl.isEmpty()) {
                        "Restaurada la API oficial · ${activeProvince.name} (${result.stations.size} EESS)."
                    } else {
                        "API personalizada guardada y verificada (${result.stations.size} EESS)."
                    }
                )
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isRefreshing = false,
                        apiConfigError = error.message ?: "No se pudo conectar con la API indicada."
                    )
                }
            }
        }
    }

    fun resetCustomApiConfig() {
        saveCustomApiConfig(url = "", header = "")
    }

    fun setFiltersSheetVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                showFiltersSheet = visible,
                apiConfigError = if (visible) it.apiConfigError else null
            )
        }
    }

    fun setDiscountsSheetVisible(visible: Boolean) {
        _uiState.update {
            it.copy(
                showDiscountsSheet = visible,
                showFiltersSheet = if (visible) false else it.showFiltersSheet
            )
        }
    }

    fun openQuickDiscountEditorForBrand(rawBrand: String) {
        _uiState.update {
            it.copy(quickDiscountEditorBrand = rawBrand.trim().ifBlank { null })
        }
    }

    fun dismissQuickDiscountEditor() {
        _uiState.update { it.copy(quickDiscountEditorBrand = null) }
    }

    fun toggleDiscountsMasterEnabled() {
        val next = !_uiState.value.discountsConfig.masterEnabled
        setDiscountsMasterEnabled(next)
    }

    fun setDiscountsMasterEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.updateDiscountsMasterEnabled(enabled)
            showSnackbar(
                if (enabled) {
                    "Descuentos activados en los precios."
                } else {
                    "Descuentos pausados. Mostrando precios oficiales."
                }
            )
        }
    }

    fun saveBrandDiscount(rule: BrandDiscountRule) {
        viewModelScope.launch {
            preferencesStore.saveBrandDiscount(rule)
            _uiState.update { it.copy(quickDiscountEditorBrand = null) }
            showSnackbar("Descuento guardado para ${rule.displayName}.")
        }
    }

    fun toggleBrandDiscount(ruleId: String, enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.toggleBrandDiscount(ruleId, enabled)
        }
    }

    fun deleteBrandDiscount(ruleId: String, displayName: String) {
        viewModelScope.launch {
            preferencesStore.deleteBrandDiscount(ruleId)
            _uiState.update { it.copy(quickDiscountEditorBrand = null) }
            showSnackbar("Descuento de $displayName eliminado.")
        }
    }

    fun saveGlobalDiscount(config: GlobalDiscountConfig) {
        viewModelScope.launch {
            preferencesStore.saveGlobalDiscount(config)
            showSnackbar("Descuento general guardado.")
        }
    }

    fun toggleGlobalDiscount(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.toggleGlobalDiscount(enabled)
        }
    }

    fun clearGlobalDiscount() {
        viewModelScope.launch {
            preferencesStore.clearGlobalDiscount()
            showSnackbar("Descuento general eliminado.")
        }
    }

    fun selectStation(stationId: String?) {
        _uiState.update { it.copy(selectedStationId = stationId) }
    }

    fun toggleFavorite(stationId: String) {
        _uiState.update { it.copy(baselineStationId = null) }
        viewModelScope.launch {
            preferencesStore.toggleFavorite(stationId)
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            refreshGpsLocation(silent = false)
        } else {
            val province = _uiState.value.selectedProvince
            showSnackbar("Usando ${province.capitalLabel}. Pulsa largo en el mapa para cambiar de punto.")
        }
    }

    fun refreshGpsLocation(silent: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLocatingGps = true) }
            val gpsLocation = locationProvider.getCurrentLocationOrNull()
            if (gpsLocation != null) {
                val activeProvince = _uiState.value.selectedProvince
                val distanceToProvinceKm = GeoUtils.haversineKm(
                    gpsLocation.latitude,
                    gpsLocation.longitude,
                    activeProvince.capitalLat,
                    activeProvince.capitalLon
                )
                val isEv = _uiState.value.isEvMode
                val hasNearbyLoadedStation = if (isEv) {
                    allRawEvStations.any { station ->
                        GeoUtils.haversineKm(
                            gpsLocation.latitude,
                            gpsLocation.longitude,
                            station.latitude,
                            station.longitude
                        ) <= 100.0
                    }
                } else {
                    allRawStations.any { station ->
                        GeoUtils.haversineKm(
                            gpsLocation.latitude,
                            gpsLocation.longitude,
                            station.latitude,
                            station.longitude
                        ) <= 100.0
                    }
                }

                // En el centrado silencioso al abrir la app, no desplazamos el mapa si el usuario
                // tiene seleccionada una provincia distinta a la de su ubicación GPS actual.
                if (silent && distanceToProvinceKm > 220.0 && !hasNearbyLoadedStation) {
                    _uiState.update {
                        it.copy(
                            isLocatingGps = false,
                            hasLocationPermission = true
                        )
                    }
                    return@launch
                }

                _uiState.update { state ->
                    recomputeDerivedState(
                        state.copy(
                            isLocatingGps = false,
                            hasLocationPermission = true,
                            referenceLocation = gpsLocation,
                            mapCenterTrigger = System.currentTimeMillis()
                        )
                    )
                }
                if (!silent) {
                    val activeStationsEmpty = if (_uiState.value.isEvMode) {
                        _uiState.value.evState.stationsInRadius.isEmpty()
                    } else {
                        _uiState.value.stationsInRadius.isEmpty()
                    }
                    if (activeStationsEmpty && distanceToProvinceKm > 150.0) {
                        val stationWord = if (_uiState.value.isEvMode) "electrolineras" else "gasolineras"
                        showSnackbar(
                            "Ubicación centrada en tu GPS. Cambia la provincia en Configuración para ver $stationWord de tu zona."
                        )
                    } else {
                        showSnackbar("Ubicación centrada en tu GPS actual.")
                    }
                }
            } else {
                _uiState.update { it.copy(isLocatingGps = false) }
                if (!silent) {
                    showSnackbar("No se pudo obtener señal GPS. Se mantiene la referencia actual.")
                }
            }
        }
    }

    fun setCustomReferencePoint(
        latitude: Double,
        longitude: Double,
        fromMapCenter: Boolean = false
    ) {
        _uiState.update { state ->
            recomputeDerivedState(
                state.copy(
                    referenceLocation = ReferenceLocation(
                        latitude = latitude,
                        longitude = longitude,
                        source = LocationSource.CUSTOM_PIN
                    ),
                    mapCenterTrigger = System.currentTimeMillis()
                )
            )
        }
        showSnackbar(
            if (fromMapCenter) {
                "Radio de búsqueda centrado en esta zona del mapa."
            } else {
                "Punto de referencia fijado en el mapa."
            }
        )
    }

    fun resetToProvinceCapital() {
        val province = _uiState.value.selectedProvince
        _uiState.update { state ->
            recomputeDerivedState(
                state.copy(
                    referenceLocation = ReferenceLocation.forProvinceCapital(province),
                    mapCenterTrigger = System.currentTimeMillis()
                )
            )
        }
        showSnackbar("Referencia restablecida a ${province.capitalLabel}.")
    }

    // --- Electrolineras (EV + complemento Mapa REVE) ---
    fun selectEvPowerFilter(filter: EvPowerFilter) {
        viewModelScope.launch {
            preferencesStore.updateEvPowerFilter(filter)
        }
    }

    fun selectEvConnectorFilter(filter: EvConnectorFilter) {
        viewModelScope.launch {
            preferencesStore.updateEvConnectorFilter(filter)
        }
    }

    fun setOnlyEvCardPayment(onlyCard: Boolean) {
        viewModelScope.launch {
            preferencesStore.updateOnlyEvCardPayment(onlyCard)
        }
    }

    fun saveReveApiKey(apiKey: String) {
        val clean = apiKey.trim()
        viewModelScope.launch {
            preferencesStore.updateReveApiKey(clean)
            showSnackbar(
                if (clean.isEmpty()) {
                    "API key de Mapa REVE eliminada."
                } else {
                    "API key de Mapa REVE guardada. Ya puedes consultar disponibilidad en vivo en cada ficha."
                }
            )
        }
    }

    fun selectEvStation(stationId: String?) {
        reveStatusJob?.cancel()
        _uiState.update { state ->
            val keepLive = stationId != null && state.evState.liveReveStatus?.stationId == stationId
            state.copy(
                evState = state.evState.copy(
                    selectedStationId = stationId,
                    liveReveStatus = if (keepLive) state.evState.liveReveStatus else null
                )
            )
        }
    }

    fun toggleEvFavorite(stationId: String) {
        viewModelScope.launch {
            preferencesStore.toggleEvFavorite(stationId)
        }
    }

    fun setEvRankingSortOrder(sortOrder: EvRankingSortOrder) {
        _uiState.update { state ->
            recomputeDerivedState(
                state.copy(evState = state.evState.copy(rankingSortOrder = sortOrder))
            )
        }
    }

    fun setEvSearchQuery(query: String) {
        _uiState.update { state ->
            recomputeDerivedState(
                state.copy(evState = state.evState.copy(searchQuery = query, showAllRanking = false))
            )
        }
    }

    fun setEvOnlyFavorites(onlyFavorites: Boolean) {
        _uiState.update { state ->
            recomputeDerivedState(
                state.copy(evState = state.evState.copy(onlyFavorites = onlyFavorites, showAllRanking = false))
            )
        }
    }

    fun setEvShowAllRanking(showAll: Boolean) {
        _uiState.update { state ->
            state.copy(evState = state.evState.copy(showAllRanking = showAll))
        }
    }

    fun fetchReveLiveStatusForSelectedStation() {
        val station = _uiState.value.evState.selectedStation?.station ?: return
        val apiKey = latestPrefs.reveApiKey.trim()
        if (apiKey.isEmpty()) {
            showSnackbar("Configura tu API key de Mapa REVE en Filtros para consultar estado en vivo.")
            return
        }
        reveStatusJob?.cancel()
        reveStatusJob = viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    evState = state.evState.copy(
                        liveReveStatus = ReveStationLiveStatus(
                            stationId = station.id,
                            isLoading = true
                        )
                    )
                )
            }
            runCatching {
                evRepository.fetchLiveReveStatuses(
                    evseIds = station.evseIds,
                    reveApiKey = apiKey
                )
            }.onSuccess { statuses ->
                _uiState.update { state ->
                    if (state.evState.selectedStationId != station.id) return@update state
                    state.copy(
                        evState = state.evState.copy(
                            liveReveStatus = ReveStationLiveStatus(
                                stationId = station.id,
                                isLoading = false,
                                evseStatuses = statuses
                            )
                        )
                    )
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    if (state.evState.selectedStationId != station.id) return@update state
                    state.copy(
                        evState = state.evState.copy(
                            liveReveStatus = ReveStationLiveStatus(
                                stationId = station.id,
                                isLoading = false,
                                errorMessage = error.message ?: "No se pudo consultar Mapa REVE."
                            )
                        )
                    )
                }
            }
        }
    }

    // --- Top 10 ---
    fun setRankingSortOrder(sortOrder: RankingSortOrder) {
        _uiState.update { state ->
            recomputeDerivedState(state.copy(rankingSortOrder = sortOrder))
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { state ->
            recomputeDerivedState(state.copy(searchQuery = query, showAllRanking = false))
        }
    }

    fun setOnlyFavorites(onlyFavorites: Boolean) {
        _uiState.update { state ->
            recomputeDerivedState(state.copy(onlyFavorites = onlyFavorites, showAllRanking = false))
        }
    }

    fun setShowAllRanking(showAll: Boolean) {
        _uiState.update { it.copy(showAllRanking = showAll) }
    }

    // --- Calculadora ---
    fun selectBaselineStation(stationId: String?) {
        _uiState.update { state ->
            val adjustedTargetId = if (stationId != null && stationId == state.targetStationId) {
                null
            } else {
                state.targetStationId
            }
            recomputeDerivedState(
                state.copy(
                    baselineStationId = stationId,
                    targetStationId = adjustedTargetId
                )
            )
        }
    }

    fun selectTargetStation(stationId: String?) {
        _uiState.update { state ->
            recomputeDerivedState(state.copy(targetStationId = stationId))
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(availableUpdate = null) }
    }

    private fun checkForUpdatesOncePerDay() {
        viewModelScope.launch {
            val prefs = preferencesStore.preferencesFlow.first()
            val today = LocalDate.now().toString()
            if (prefs.lastUpdateCheckDay == today) return@launch

            when (val result = updateChecker.checkForUpdate(BuildConfig.VERSION_NAME)) {
                is AppUpdateCheckResult.UpdateAvailable -> {
                    preferencesStore.updateLastUpdateCheckDay(today)
                    _uiState.update { it.copy(availableUpdate = result.info) }
                }
                AppUpdateCheckResult.UpToDate -> {
                    preferencesStore.updateLastUpdateCheckDay(today)
                }
                AppUpdateCheckResult.Failed -> Unit
            }
        }
    }

    fun compareStationInCalculator(stationId: String) {
        _uiState.update { state ->
            recomputeDerivedState(
                state.copy(
                    targetStationId = stationId,
                    selectedStationId = null,
                    activeTab = MainTab.CALCULATOR
                )
            )
        }
    }

    fun updateConsumption(consumptionLPer100: Double) {
        val clamped = consumptionLPer100.coerceIn(1.0, 30.0)
        viewModelScope.launch {
            preferencesStore.updateConsumption(clamped)
        }
    }

    fun updateLitersToRefuel(liters: Double) {
        val clamped = liters.coerceIn(5.0, 200.0)
        viewModelScope.launch {
            preferencesStore.updateLitersToRefuel(clamped)
        }
    }

    fun updateTripMode(tripMode: TripMode) {
        viewModelScope.launch {
            preferencesStore.updateTripMode(tripMode)
        }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun cooldownKey(mode: EnergyMode, provinceCode: String): String =
        "${mode.name}_${provinceCode.trim().padStart(2, '0')}"

    private fun updateCooldownForActiveContext(mode: EnergyMode, provinceCode: String) {
        val lastMs = lastManualRefreshByContext[cooldownKey(mode, provinceCode)] ?: 0L
        updateCooldownTimer(lastMs, mode)
    }

    private fun updateCooldownTimer(lastManualRefreshEpochMs: Long, mode: EnergyMode) {
        cooldownJob?.cancel()
        val initialRemaining = calculateCooldownRemainingSec(lastManualRefreshEpochMs, mode)
        _uiState.update { it.copy(refreshCooldownSec = initialRemaining) }
        if (initialRemaining > 0) {
            cooldownJob = viewModelScope.launch {
                while (true) {
                    val remaining = calculateCooldownRemainingSec(lastManualRefreshEpochMs, mode)
                    _uiState.update { it.copy(refreshCooldownSec = remaining) }
                    if (remaining <= 0) break
                    delay(1_000L)
                }
            }
        }
    }

    private fun calculateCooldownRemainingSec(
        lastManualRefreshEpochMs: Long,
        mode: EnergyMode
    ): Int {
        if (lastManualRefreshEpochMs <= 0L) return 0
        val cooldownMs = if (mode == EnergyMode.EV) {
            EV_MANUAL_REFRESH_COOLDOWN_MS
        } else {
            MANUAL_REFRESH_COOLDOWN_MS
        }
        val elapsedMs = System.currentTimeMillis() - lastManualRefreshEpochMs
        val remainingMs = cooldownMs - elapsedMs
        return if (remainingMs > 0) ((remainingMs + 999L) / 1000L).toInt() else 0
    }

    private fun recomputeDerivedState(state: GasoCuencaUiState): GasoCuencaUiState {
        val fuel = state.selectedFuel
        val ref = state.referenceLocation
        val radiusKm = state.selectedRadius.radiusKm
        val favorites = latestPrefs.favoriteStationIds

        // 1. Filtrar por tipo de venta (P / R), precio disponible y radio activo
        val discountsConfig = state.discountsConfig
        val rawInRadius = allRawStations.mapNotNull { station ->
            if (!state.includeRestricted && station.isRestricted) return@mapNotNull null
            val officialPrice = station.priceFor(fuel) ?: return@mapNotNull null
            val straightKm = GeoUtils.haversineKm(
                ref.latitude,
                ref.longitude,
                station.latitude,
                station.longitude
            )
            if (radiusKm != null && straightKm > radiusKm) return@mapNotNull null
            val appliedDiscount = DiscountEngine.resolveDiscount(
                station = station,
                fuelType = fuel,
                officialPrice = officialPrice,
                config = discountsConfig
            )
            val effectivePrice = appliedDiscount?.finalPrice ?: officialPrice
            RawStationInRadius(
                station = station,
                officialPrice = officialPrice,
                effectivePrice = effectivePrice,
                appliedDiscount = appliedDiscount,
                straightKm = straightKm
            )
        }

        val allPrices = rawInRadius.map { it.effectivePrice }
        val summary = PricePercentileUtils.summarize(allPrices)

        val stationsWithMetrics = rawInRadius.map { entry ->
            StationWithMetrics(
                station = entry.station,
                selectedPrice = entry.effectivePrice,
                straightDistanceKm = entry.straightKm,
                estimatedRoadDistanceKm = GeoUtils.estimatedRoadKm(entry.straightKm),
                priceTier = PricePercentileUtils.classifyPrice(entry.effectivePrice, allPrices),
                isFavorite = entry.station.id in favorites,
                officialPrice = entry.officialPrice,
                appliedDiscount = entry.appliedDiscount
            )
        }.sortedWith(compareBy<StationWithMetrics> { it.selectedPrice }.thenBy { it.straightDistanceKm })

        // 2. Lista de Top 10 / Ranking con búsqueda y filtro de favoritos
        val query = state.searchQuery.trim().lowercase()
        val rankingFiltered = stationsWithMetrics
            .filter { item ->
                if (state.onlyFavorites && !item.isFavorite) return@filter false
                if (query.isEmpty()) return@filter true
                item.station.brand.lowercase().contains(query) ||
                    item.station.locality.lowercase().contains(query) ||
                    item.station.municipality.lowercase().contains(query) ||
                    item.station.address.lowercase().contains(query)
            }
            .let { list ->
                when (state.rankingSortOrder) {
                    RankingSortOrder.PRICE ->
                        list.sortedWith(compareBy<StationWithMetrics> { it.selectedPrice }.thenBy { it.straightDistanceKm })
                    RankingSortOrder.DISTANCE ->
                        list.sortedWith(compareBy<StationWithMetrics> { it.straightDistanceKm }.thenBy { it.selectedPrice })
                }
            }

        // 3. Calculadora realista: comparar favorita más cercana (o más cercana si no hay favoritas)
        // vs la más barata distinta de la habitual
        val defaultBaseline = SavingsCalculator.resolveDefaultBaseline(stationsWithMetrics)

        val resolvedBaseline = state.baselineStationId
            ?.let { id -> stationsWithMetrics.firstOrNull { it.station.id == id } }
            ?: defaultBaseline

        val explicitTarget = state.targetStationId
            ?.let { id -> stationsWithMetrics.firstOrNull { it.station.id == id } }
            ?.takeIf { target ->
                resolvedBaseline == null ||
                    target.station.id != resolvedBaseline.station.id ||
                    stationsWithMetrics.size <= 1
            }

        val resolvedTarget = explicitTarget
            ?: SavingsCalculator.resolveDefaultTarget(stationsWithMetrics, resolvedBaseline)

        val comparison = if (resolvedBaseline != null && resolvedTarget != null) {
            SavingsCalculator.calculate(
                baselineStation = resolvedBaseline,
                targetStation = resolvedTarget,
                settings = state.calculatorSettings
            )
        } else {
            null
        }

        val validSelectedStationId = state.selectedStationId
            ?.takeIf { id -> stationsWithMetrics.any { it.station.id == id } }

        // 4. Derivados de electrolineras (NAP DGT)
        val evDerived = EvMetricsUtils.computeDerived(
            rawStations = allRawEvStations,
            referenceLocation = ref,
            radiusFilter = state.selectedRadius,
            powerFilter = state.evState.selectedPowerFilter,
            connectorFilter = state.evState.selectedConnectorFilter,
            onlyCardPayment = state.evState.onlyCardPayment,
            favoriteIds = latestPrefs.favoriteEvStationIds,
            searchQuery = state.evState.searchQuery,
            onlyFavorites = state.evState.onlyFavorites,
            sortOrder = state.evState.rankingSortOrder
        )
        val validSelectedEvId = state.evState.selectedStationId
            ?.takeIf { id -> evDerived.stationsInRadius.any { it.station.id == id } }

        val suggestedBrands = DiscountEngine.extractSuggestedCustomBrands(allRawStations)

        return state.copy(
            stationsInRadius = stationsWithMetrics,
            priceSummary = summary,
            selectedStationId = validSelectedStationId,
            filteredRankingStations = rankingFiltered,
            comparisonResult = comparison,
            suggestedCustomBrands = suggestedBrands,
            evState = state.evState.copy(
                stationsInRadius = evDerived.stationsInRadius,
                summary = evDerived.summary,
                selectedStationId = validSelectedEvId,
                filteredRankingStations = evDerived.filteredRankingStations
            )
        )
    }

    private data class RawStationInRadius(
        val station: GasStation,
        val officialPrice: Double,
        val effectivePrice: Double,
        val appliedDiscount: AppliedDiscount?,
        val straightKm: Double
    )

    companion object {
        const val MANUAL_REFRESH_COOLDOWN_MS = 60L * 1000L // 60 segundos para MITECO
        const val EV_MANUAL_REFRESH_COOLDOWN_MS = 15L * 1000L // 15 segundos para electrolineras

        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val repository = FuelStationRepository(
                        apiClient = MitecoApiClient(),
                        cacheManager = StationCacheManager(application.cacheDir)
                    )
                    val evRepository = EvStationRepository(
                        napApiClient = NapDgtApiClient(),
                        cacheManager = EvStationCacheManager(application.cacheDir),
                        reveApiClient = MapaReveApiClient()
                    )
                    val prefs = UserPreferencesStore(application)
                    val locationProvider = DeviceLocationProvider(application)
                    return GasoCuencaViewModel(repository, evRepository, prefs, locationProvider) as T
                }
            }
    }
}
