package com.gasocuenca.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gasocuenca.app.domain.model.CalculatorSettings
import com.gasocuenca.app.domain.model.EnergyMode
import com.gasocuenca.app.domain.model.EvConnectorFilter
import com.gasocuenca.app.domain.model.EvPowerFilter
import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.RadiusFilter
import com.gasocuenca.app.domain.model.SpanishProvince
import com.gasocuenca.app.domain.model.TripMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.gasoCuencaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gasocuenca_preferences"
)

data class UserPreferences(
    val favoriteStationIds: Set<String> = emptySet(),
    val favoriteEvStationIds: Set<String> = emptySet(),
    val calculatorSettings: CalculatorSettings = CalculatorSettings(),
    val energyMode: EnergyMode = EnergyMode.FUEL,
    val selectedFuel: FuelType = FuelType.GASOLINA_95_E5,
    val selectedEvPowerFilter: EvPowerFilter = EvPowerFilter.ALL,
    val selectedEvConnectorFilter: EvConnectorFilter = EvConnectorFilter.ALL,
    val onlyEvCardPayment: Boolean = false,
    val selectedRadius: RadiusFilter = RadiusFilter.KM_10,
    val selectedProvinceCode: String = SpanishProvince.DEFAULT.code,
    val includeRestricted: Boolean = false,
    val lastManualRefreshEpochMs: Long = 0L,
    val lastUpdateCheckDay: String = "",
    val darkModeOverride: Boolean? = null,
    val customApiUrl: String = "",
    val customApiHeader: String = "",
    val reveApiKey: String = ""
) {
    val selectedProvince: SpanishProvince
        get() = SpanishProvince.fromCode(selectedProvinceCode)
}

class UserPreferencesStore(private val context: Context) {

    private object Keys {
        val FAVORITES = stringSetPreferencesKey("favorite_station_ids")
        val EV_FAVORITES = stringSetPreferencesKey("favorite_ev_station_ids")
        val ENERGY_MODE = stringPreferencesKey("energy_mode")
        val EV_POWER_FILTER = stringPreferencesKey("ev_power_filter")
        val EV_CONNECTOR_FILTER = stringPreferencesKey("ev_connector_filter")
        val EV_ONLY_CARD_PAYMENT = booleanPreferencesKey("ev_only_card_payment")
        val REVE_API_KEY = stringPreferencesKey("reve_api_key")
        val CONSUMPTION = doublePreferencesKey("calc_consumption_l_100")
        val LITERS = doublePreferencesKey("calc_liters_to_refuel")
        val TRIP_MODE = stringPreferencesKey("calc_trip_mode")
        val SELECTED_FUEL = stringPreferencesKey("selected_fuel")
        val SELECTED_RADIUS = stringPreferencesKey("selected_radius")
        val SELECTED_PROVINCE_CODE = stringPreferencesKey("selected_province_code")
        val INCLUDE_RESTRICTED = booleanPreferencesKey("include_restricted")
        val LAST_MANUAL_REFRESH = longPreferencesKey("last_manual_refresh_epoch_ms")
        val LAST_UPDATE_CHECK_DAY = stringPreferencesKey("last_update_check_day")
        val DARK_MODE = booleanPreferencesKey("dark_mode_enabled")
        val CUSTOM_API_URL = stringPreferencesKey("custom_api_url")
        val CUSTOM_API_HEADER = stringPreferencesKey("custom_api_header")
    }

    val preferencesFlow: Flow<UserPreferences> = context.gasoCuencaDataStore.data.map { prefs ->
        val fuel = prefs[Keys.SELECTED_FUEL]
            ?.let { name -> runCatching { FuelType.valueOf(name) }.getOrNull() }
            ?: FuelType.GASOLINA_95_E5

        val radius = prefs[Keys.SELECTED_RADIUS]?.let { name ->
            when (name) {
                "KM_25" -> RadiusFilter.KM_15
                "KM_50" -> RadiusFilter.ALL_PROVINCE
                else -> runCatching { RadiusFilter.valueOf(name) }.getOrNull()
            }
        } ?: RadiusFilter.KM_10

        val provinceCode = SpanishProvince.fromCode(prefs[Keys.SELECTED_PROVINCE_CODE]).code

        val tripMode = prefs[Keys.TRIP_MODE]
            ?.let { name -> runCatching { TripMode.valueOf(name) }.getOrNull() }
            ?: TripMode.ROUND_TRIP

        val energyMode = prefs[Keys.ENERGY_MODE]
            ?.let { name -> runCatching { EnergyMode.valueOf(name) }.getOrNull() }
            ?: EnergyMode.FUEL

        val evPowerFilter = prefs[Keys.EV_POWER_FILTER]
            ?.let { name -> runCatching { EvPowerFilter.valueOf(name) }.getOrNull() }
            ?: EvPowerFilter.ALL

        val evConnectorFilter = prefs[Keys.EV_CONNECTOR_FILTER]
            ?.let { name -> runCatching { EvConnectorFilter.valueOf(name) }.getOrNull() }
            ?: EvConnectorFilter.ALL

        UserPreferences(
            favoriteStationIds = prefs[Keys.FAVORITES] ?: emptySet(),
            favoriteEvStationIds = prefs[Keys.EV_FAVORITES] ?: emptySet(),
            calculatorSettings = CalculatorSettings(
                consumptionLPer100Km = prefs[Keys.CONSUMPTION] ?: 6.5,
                litersToRefuel = prefs[Keys.LITERS] ?: 45.0,
                tripMode = tripMode
            ),
            energyMode = energyMode,
            selectedFuel = fuel,
            selectedEvPowerFilter = evPowerFilter,
            selectedEvConnectorFilter = evConnectorFilter,
            onlyEvCardPayment = prefs[Keys.EV_ONLY_CARD_PAYMENT] ?: false,
            selectedRadius = radius,
            selectedProvinceCode = provinceCode,
            includeRestricted = prefs[Keys.INCLUDE_RESTRICTED] ?: false,
            lastManualRefreshEpochMs = prefs[Keys.LAST_MANUAL_REFRESH] ?: 0L,
            lastUpdateCheckDay = prefs[Keys.LAST_UPDATE_CHECK_DAY].orEmpty().trim(),
            darkModeOverride = prefs[Keys.DARK_MODE],
            customApiUrl = prefs[Keys.CUSTOM_API_URL].orEmpty().trim(),
            customApiHeader = prefs[Keys.CUSTOM_API_HEADER].orEmpty().trim(),
            reveApiKey = prefs[Keys.REVE_API_KEY].orEmpty().trim()
        )
    }

    suspend fun toggleFavorite(stationId: String) {
        context.gasoCuencaDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITES] ?: emptySet()
            prefs[Keys.FAVORITES] = if (stationId in current) {
                current - stationId
            } else {
                current + stationId
            }
        }
    }

    suspend fun toggleEvFavorite(stationId: String) {
        context.gasoCuencaDataStore.edit { prefs ->
            val current = prefs[Keys.EV_FAVORITES] ?: emptySet()
            prefs[Keys.EV_FAVORITES] = if (stationId in current) {
                current - stationId
            } else {
                current + stationId
            }
        }
    }

    suspend fun updateEnergyMode(mode: EnergyMode) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.ENERGY_MODE] = mode.name
        }
    }

    suspend fun updateEvPowerFilter(filter: EvPowerFilter) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.EV_POWER_FILTER] = filter.name
        }
    }

    suspend fun updateEvConnectorFilter(filter: EvConnectorFilter) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.EV_CONNECTOR_FILTER] = filter.name
        }
    }

    suspend fun updateOnlyEvCardPayment(onlyCard: Boolean) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.EV_ONLY_CARD_PAYMENT] = onlyCard
        }
    }

    suspend fun updateReveApiKey(apiKey: String) {
        val clean = apiKey.trim()
        context.gasoCuencaDataStore.edit { prefs ->
            if (clean.isEmpty()) {
                prefs.remove(Keys.REVE_API_KEY)
            } else {
                prefs[Keys.REVE_API_KEY] = clean
            }
        }
    }

    suspend fun updateCalculatorSettings(settings: CalculatorSettings) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.CONSUMPTION] = settings.consumptionLPer100Km
            prefs[Keys.LITERS] = settings.litersToRefuel
            prefs[Keys.TRIP_MODE] = settings.tripMode.name
        }
    }

    suspend fun updateConsumption(consumptionLPer100Km: Double) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.CONSUMPTION] = consumptionLPer100Km
        }
    }

    suspend fun updateLitersToRefuel(litersToRefuel: Double) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.LITERS] = litersToRefuel
        }
    }

    suspend fun updateTripMode(tripMode: TripMode) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.TRIP_MODE] = tripMode.name
        }
    }

    suspend fun updateSelectedFuel(fuelType: FuelType) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.SELECTED_FUEL] = fuelType.name
        }
    }

    suspend fun updateSelectedRadius(radiusFilter: RadiusFilter) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.SELECTED_RADIUS] = radiusFilter.name
        }
    }

    suspend fun updateSelectedProvinceCode(provinceCode: String) {
        val normalized = SpanishProvince.fromCode(provinceCode).code
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.SELECTED_PROVINCE_CODE] = normalized
        }
    }

    suspend fun updateIncludeRestricted(include: Boolean) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.INCLUDE_RESTRICTED] = include
        }
    }

    suspend fun updateLastManualRefresh(epochMs: Long) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.LAST_MANUAL_REFRESH] = epochMs
        }
    }

    suspend fun updateLastUpdateCheckDay(isoDate: String) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.LAST_UPDATE_CHECK_DAY] = isoDate.trim()
        }
    }

    suspend fun updateDarkMode(enabled: Boolean) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = enabled
        }
    }

    suspend fun updateCustomApi(url: String, header: String) {
        val cleanUrl = url.trim()
        val cleanHeader = header.trim()
        context.gasoCuencaDataStore.edit { prefs ->
            if (cleanUrl.isBlank()) {
                prefs.remove(Keys.CUSTOM_API_URL)
                prefs.remove(Keys.CUSTOM_API_HEADER)
            } else {
                prefs[Keys.CUSTOM_API_URL] = cleanUrl
                if (cleanHeader.isBlank()) {
                    prefs.remove(Keys.CUSTOM_API_HEADER)
                } else {
                    prefs[Keys.CUSTOM_API_HEADER] = cleanHeader
                }
            }
        }
    }
}
