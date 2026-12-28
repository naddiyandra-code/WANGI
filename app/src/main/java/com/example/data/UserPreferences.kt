package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.wangiPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "wangi_prefs")

enum class AppLang { ID, EN }

data class UiPrefs(
    val themeMode: ThemeMode = ThemeMode.AUTO,
    val lang: AppLang = AppLang.ID,
    val hideBalance: Boolean = false,
    val biometricEnabled: Boolean = false,
    val autoLogoutMinutes: Int = 120,
    val lastActiveAtMs: Long = 0L,
)

class UserPreferences(private val context: Context) {
    private val keyTheme = stringPreferencesKey("theme_mode")
    private val keyLang = stringPreferencesKey("app_lang")
    private val keyHide = booleanPreferencesKey("hide_balance")
    private val keyBiometric = booleanPreferencesKey("biometric_lock_enabled")
    private val keyAutoLogoutMin = androidx.datastore.preferences.core.intPreferencesKey("auto_logout_minutes")
    private val keyLastActiveMs = androidx.datastore.preferences.core.longPreferencesKey("last_active_at_ms")

    val prefsFlow: Flow<UiPrefs> = context.applicationContext.wangiPrefsDataStore.data.map { prefs ->
        val theme = ThemeMode.entries.firstOrNull { it.name == prefs[keyTheme] } ?: ThemeMode.AUTO
        val lang = AppLang.entries.firstOrNull { it.name == prefs[keyLang] } ?: AppLang.ID
        val hide = prefs[keyHide] ?: false
        val biometric = prefs[keyBiometric] ?: false
        val autoLogoutMin = prefs[keyAutoLogoutMin] ?: 120
        val lastActiveMs = prefs[keyLastActiveMs] ?: 0L
        UiPrefs(
            themeMode = theme,
            lang = lang,
            hideBalance = hide,
            biometricEnabled = biometric,
            autoLogoutMinutes = autoLogoutMin,
            lastActiveAtMs = lastActiveMs,
        )
    }

    suspend fun cycleTheme(current: ThemeMode) {
        val next = when (current) {
            ThemeMode.AUTO -> ThemeMode.LIGHT
            ThemeMode.LIGHT -> ThemeMode.DARK
            ThemeMode.DARK -> ThemeMode.AUTO
        }
        context.applicationContext.wangiPrefsDataStore.edit { it[keyTheme] = next.name }
    }

    suspend fun setLang(lang: AppLang) {
        context.applicationContext.wangiPrefsDataStore.edit { it[keyLang] = lang.name }
    }

    suspend fun setHideBalance(hide: Boolean) {
        context.applicationContext.wangiPrefsDataStore.edit { it[keyHide] = hide }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.applicationContext.wangiPrefsDataStore.edit { it[keyBiometric] = enabled }
    }

    suspend fun setAutoLogoutMinutes(minutes: Int) {
        context.applicationContext.wangiPrefsDataStore.edit { it[keyAutoLogoutMin] = minutes }
    }

    suspend fun setLastActiveAtMs(timestampMs: Long) {
        context.applicationContext.wangiPrefsDataStore.edit { it[keyLastActiveMs] = timestampMs }
    }
}
