package com.example.data

import kotlinx.coroutines.flow.Flow

class WindowRepository(
    private val windowDao: WindowDao,
    private val preferencesRepository: PreferencesRepository,
) {
    val windows: Flow<List<WindowConfig>> = windowDao.observeWindows()
    val preferences: Flow<UserPreferences> = preferencesRepository.preferences

    suspend fun saveWindow(window: WindowConfig) {
        windowDao.upsertWindow(window.copy(updatedAtMillis = System.currentTimeMillis()))
    }

    suspend fun saveWindows(windows: List<WindowConfig>) {
        val now = System.currentTimeMillis()
        windowDao.upsertAll(windows.mapIndexed { idx, w -> w.copy(sortOrder = idx, updatedAtMillis = now) })
    }

    suspend fun deleteWindow(id: String) {
        windowDao.deleteById(id)
    }

    suspend fun clearAllWindows() {
        windowDao.clearAll()
    }

    suspend fun setSafetyAccepted(accepted: Boolean) {
        preferencesRepository.setSafetyAccepted(accepted)
    }

    suspend fun setShowPlaneMesh(show: Boolean) {
        preferencesRepository.setShowPlaneMesh(show)
    }

    suspend fun setEnableGazeHighlight(enabled: Boolean) {
        preferencesRepository.setEnableGazeHighlight(enabled)
    }
}
