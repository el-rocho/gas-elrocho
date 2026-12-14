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
import com.gasocuenca.app.domain.model.FuelType
import com.gasocuenca.app.domain.model.RadiusFilter
import com.gasocuenca.app.domain.model.TripMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.gasoCuencaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "gasocuenca_preferences"
)

data class UserPreferences(
    val favoriteStationIds: Set<String> = emptySet(),
    val calculatorSettings: CalculatorSettings = CalculatorSettings(),
    val selectedFuel: FuelType = FuelType.GASOLINA_95_E5,
    val selectedRadius: RadiusFilter = RadiusFilter.KM_25,
    val includeRestricted: Boolean = false,
    val lastManualRefreshEpochMs: Long = 0L
)

class UserPreferencesStore(private val context: Context) {

    private object Keys {
        val FAVORITES = stringSetPreferencesKey("favorite_station_ids")
        val CONSUMPTION = doublePreferencesKey("calc_consumption_l_100")
        val LITERS = doublePreferencesKey("calc_liters_to_refuel")
        val TRIP_MODE = stringPreferencesKey("calc_trip_mode")
        val SELECTED_FUEL = stringPreferencesKey("selected_fuel")
        val SELECTED_RADIUS = stringPreferencesKey("selected_radius")
        val INCLUDE_RESTRICTED = booleanPreferencesKey("include_restricted")
        val LAST_MANUAL_REFRESH = longPreferencesKey("last_manual_refresh_epoch_ms")
    }

    val preferencesFlow: Flow<UserPreferences> = context.gasoCuencaDataStore.data.map { prefs ->
        val fuel = prefs[Keys.SELECTED_FUEL]
            ?.let { name -> runCatching { FuelType.valueOf(name) }.getOrNull() }
            ?: FuelType.GASOLINA_95_E5

        val radius = prefs[Keys.SELECTED_RADIUS]
            ?.let { name -> runCatching { RadiusFilter.valueOf(name) }.getOrNull() }
            ?: RadiusFilter.KM_25

        val tripMode = prefs[Keys.TRIP_MODE]
            ?.let { name -> runCatching { TripMode.valueOf(name) }.getOrNull() }
            ?: TripMode.ROUND_TRIP

        UserPreferences(
            favoriteStationIds = prefs[Keys.FAVORITES] ?: emptySet(),
            calculatorSettings = CalculatorSettings(
                consumptionLPer100Km = prefs[Keys.CONSUMPTION] ?: 6.5,
                litersToRefuel = prefs[Keys.LITERS] ?: 45.0,
                tripMode = tripMode
            ),
            selectedFuel = fuel,
            selectedRadius = radius,
            includeRestricted = prefs[Keys.INCLUDE_RESTRICTED] ?: false,
            lastManualRefreshEpochMs = prefs[Keys.LAST_MANUAL_REFRESH] ?: 0L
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

    suspend fun updateCalculatorSettings(settings: CalculatorSettings) {
        context.gasoCuencaDataStore.edit { prefs ->
            prefs[Keys.CONSUMPTION] = settings.consumptionLPer100Km
            prefs[Keys.LITERS] = settings.litersToRefuel
            prefs[Keys.TRIP_MODE] = settings.tripMode.name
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
}
