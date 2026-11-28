package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class AppThemeMode(val key: String, val label: String) {
  SYSTEM("system", "System"),
  LIGHT("light", "Light"),
  DARK("dark", "Night Dark");

  fun isDarkTheme(systemIsDark: Boolean): Boolean =
    when (this) {
      SYSTEM -> systemIsDark
      LIGHT -> false
      DARK -> true
    }

  companion object {
    fun fromKey(raw: String?): AppThemeMode =
      entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: SYSTEM
  }
}

private val Context.themePreferencesDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "studypulse_theme_prefs")

class ThemePreferencesRepository(context: Context) {
  private val appContext = context.applicationContext
  private val themeModeKey = stringPreferencesKey("app_theme_mode")

  val themeModeFlow: Flow<AppThemeMode> =
    appContext.themePreferencesDataStore.data
      .catch { exception ->
        if (exception is IOException) {
          emit(androidx.datastore.preferences.core.emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs -> AppThemeMode.fromKey(prefs[themeModeKey]) }

  suspend fun setThemeMode(mode: AppThemeMode) {
    appContext.themePreferencesDataStore.edit { prefs ->
      prefs[themeModeKey] = mode.key
    }
  }
}
