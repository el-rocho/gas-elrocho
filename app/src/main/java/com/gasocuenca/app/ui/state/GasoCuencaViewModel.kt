package com.gasocuenca.app.ui.state

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.gasocuenca.app.BuildConfig
import com.gasocuenca.app.data.local.StationCacheManager
import com.gasocuenca.app.data.local.UserPreferences
import com.gasocuenca.app.data.local.UserPreferencesStore
import com.gasocuenca.app.data.remote.AppUpdateCheckResult
import com.gasocuenca.app.data.remote.AppUpdateChecker
import com.gasocuenca.app.data.remote.AppUpdateInfo
import com.gasocuenca.app.data.remote.MitecoApiClient
import com.gasocuenca.app.data.repository.FuelStationRepository
import com.gasocuenca.app.domain.model.CalculatorSettings
import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.GasStation
import com.gasocuenca.app.domain.model.LocationSource
import com.gasocuenca.app.domain.model.RadiusFilter
import com.gasocuenca.app.domain.model.ReferenceLocation
import com.gasocuenca.app.domain.model.SavingsComparisonResult
import com.gasocuenca.app.domain.model.SpanishProvince
import com.gasocuenca.app.domain.model.StationWithMetrics
import com.gasocuenca.app.domain.model.TripMode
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

data class GasoCuencaUiState(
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
            return if (includeRestricted) "$base · +R" else base
        }
}

class GasoCuencaViewModel(
    private val repository: FuelStationRepository,
    private val preferencesStore: UserPreferencesStore,
    private val locationProvider: DeviceLocationProvider,
    private val updateChecker: AppUpdateChecker = AppUpdateChecker()
) : ViewModel() {

    private var allRawStations: List<GasStation> = emptyList()
    private var latestPrefs: UserPreferences = UserPreferences()
    private var cooldownJob: Job? = null
    private var provinceLoadJob: Job? = null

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
                updateCooldownTimer(prefs.lastManualRefreshEpochMs)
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
                    recomputeDerivedState(
                        state.copy(
                            selectedFuel = prefs.selectedFuel,
                            selectedRadius = prefs.selectedRadius,
                            selectedProvince = newProvince,
                            referenceLocation = syncedReference,
                            includeRestricted = prefs.includeRestricted,
                            darkModeOverride = prefs.darkModeOverride,
                            customApiUrl = prefs.customApiUrl,
                            customApiHeader = prefs.customApiHeader,
                            calculatorSettings = prefs.calculatorSettings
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
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    selectedProvince = initialProvince,
                    referenceLocation = ReferenceLocation.forProvinceCapital(initialProvince),
                    mapCenterTrigger = System.currentTimeMillis()
                )
            }
            runCatching {
                repository.loadStations(
                    provinceCode = initialProvince.code,
                    forceRefresh = false,
                    customEndpointUrl = initialPrefs.customApiUrl,
                    customHeader = initialPrefs.customApiHeader
                )
            }.onSuccess { result ->
                allRawStations = result.stations
                _uiState.update { state ->
                    recomputeDerivedState(
                        state.copy(
                            isLoading = false,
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
                        errorMessage = error.message
                            ?: "No se pudieron descargar los precios de gasolineras."
                    )
                }
            }

            if (locationProvider.hasLocationPermission()) {
                refreshGpsLocation(silent = true)
            }
        }
    }

    fun refreshNow() {
        val remaining = calculateCooldownRemainingSec(latestPrefs.lastManualRefreshEpochMs)
        if (remaining > 0) {
            showSnackbar("Espera ${remaining} s antes de volver a actualizar.")
            return
        }
        if (_uiState.value.isRefreshing) return

        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, errorMessage = null) }
            val now = System.currentTimeMillis()
            val province = latestPrefs.selectedProvince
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
        loadInitialData()
    }

    fun selectTab(tab: MainTab) {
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
        val previousProvince = _uiState.value.selectedProvince
        if (province == previousProvince && allRawStations.isNotEmpty()) {
            resetToProvinceCapital()
            return
        }

        provinceLoadJob?.cancel()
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
                        isRefreshing = true,
                        errorMessage = null,
                        warningBanner = null,
                        selectedStationId = null,
                        baselineStationId = null,
                        targetStationId = null,
                        searchQuery = "",
                        showAllRanking = false
                    )
                )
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
                val hasNearbyLoadedStation = allRawStations.any { station ->
                    GeoUtils.haversineKm(
                        gpsLocation.latitude,
                        gpsLocation.longitude,
                        station.latitude,
                        station.longitude
                    ) <= 100.0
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
                    if (_uiState.value.stationsInRadius.isEmpty() && distanceToProvinceKm > 150.0) {
                        showSnackbar(
                            "Ubicación centrada en tu GPS. Cambia la provincia en Configuración para ver gasolineras de tu zona."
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

    private fun updateCooldownTimer(lastManualRefreshEpochMs: Long) {
        cooldownJob?.cancel()
        val initialRemaining = calculateCooldownRemainingSec(lastManualRefreshEpochMs)
        _uiState.update { it.copy(refreshCooldownSec = initialRemaining) }
        if (initialRemaining > 0) {
            cooldownJob = viewModelScope.launch {
                while (true) {
                    val remaining = calculateCooldownRemainingSec(lastManualRefreshEpochMs)
                    _uiState.update { it.copy(refreshCooldownSec = remaining) }
                    if (remaining <= 0) break
                    delay(1_000L)
                }
            }
        }
    }

    private fun calculateCooldownRemainingSec(lastManualRefreshEpochMs: Long): Int {
        if (lastManualRefreshEpochMs <= 0L) return 0
        val elapsedMs = System.currentTimeMillis() - lastManualRefreshEpochMs
        val remainingMs = MANUAL_REFRESH_COOLDOWN_MS - elapsedMs
        return if (remainingMs > 0) ((remainingMs + 999L) / 1000L).toInt() else 0
    }

    private fun recomputeDerivedState(state: GasoCuencaUiState): GasoCuencaUiState {
        val fuel = state.selectedFuel
        val ref = state.referenceLocation
        val radiusKm = state.selectedRadius.radiusKm
        val favorites = latestPrefs.favoriteStationIds

        // 1. Filtrar por tipo de venta (P / R), precio disponible y radio activo
        val rawInRadius = allRawStations.mapNotNull { station ->
            if (!state.includeRestricted && station.isRestricted) return@mapNotNull null
            val price = station.priceFor(fuel) ?: return@mapNotNull null
            val straightKm = GeoUtils.haversineKm(
                ref.latitude,
                ref.longitude,
                station.latitude,
                station.longitude
            )
            if (radiusKm != null && straightKm > radiusKm) return@mapNotNull null
            Triple(station, price, straightKm)
        }

        val allPrices = rawInRadius.map { it.second }
        val summary = PricePercentileUtils.summarize(allPrices)

        val stationsWithMetrics = rawInRadius.map { (station, price, straightKm) ->
            StationWithMetrics(
                station = station,
                selectedPrice = price,
                straightDistanceKm = straightKm,
                estimatedRoadDistanceKm = GeoUtils.estimatedRoadKm(straightKm),
                priceTier = PricePercentileUtils.classifyPrice(price, allPrices),
                isFavorite = station.id in favorites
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

        return state.copy(
            stationsInRadius = stationsWithMetrics,
            priceSummary = summary,
            selectedStationId = validSelectedStationId,
            filteredRankingStations = rankingFiltered,
            comparisonResult = comparison
        )
    }

    companion object {
        const val MANUAL_REFRESH_COOLDOWN_MS = 2L * 60L * 1000L // 2 minutos

        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    val repository = FuelStationRepository(
                        apiClient = MitecoApiClient(),
                        cacheManager = StationCacheManager(application.cacheDir)
                    )
                    val prefs = UserPreferencesStore(application)
                    val locationProvider = DeviceLocationProvider(application)
                    return GasoCuencaViewModel(repository, prefs, locationProvider) as T
                }
            }
    }
}
