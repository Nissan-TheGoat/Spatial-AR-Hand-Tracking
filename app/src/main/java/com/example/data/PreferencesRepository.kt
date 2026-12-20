package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.airScreensDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "airscreens_preferences"
)

data class UserPreferences(
    val hasAcceptedSafety: Boolean = false,
    val showPlaneMesh: Boolean = true,
    val enableGazeHighlight: Boolean = true,
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val HAS_ACCEPTED_SAFETY = booleanPreferencesKey("has_accepted_safety")
        val SHOW_PLANE_MESH = booleanPreferencesKey("show_plane_mesh")
        val ENABLE_GAZE_HIGHLIGHT = booleanPreferencesKey("enable_gaze_highlight")
    }

    val preferences: Flow<UserPreferences> = context.airScreensDataStore.data.map { prefs ->
        UserPreferences(
            hasAcceptedSafety = prefs[Keys.HAS_ACCEPTED_SAFETY] ?: false,
            showPlaneMesh = prefs[Keys.SHOW_PLANE_MESH] ?: true,
            enableGazeHighlight = prefs[Keys.ENABLE_GAZE_HIGHLIGHT] ?: true,
        )
    }

    suspend fun setSafetyAccepted(accepted: Boolean) {
        context.airScreensDataStore.edit { it[Keys.HAS_ACCEPTED_SAFETY] = accepted }
    }

    suspend fun setShowPlaneMesh(show: Boolean) {
        context.airScreensDataStore.edit { it[Keys.SHOW_PLANE_MESH] = show }
    }

    suspend fun setEnableGazeHighlight(enabled: Boolean) {
        context.airScreensDataStore.edit { it[Keys.ENABLE_GAZE_HIGHLIGHT] = enabled }
    }
}
