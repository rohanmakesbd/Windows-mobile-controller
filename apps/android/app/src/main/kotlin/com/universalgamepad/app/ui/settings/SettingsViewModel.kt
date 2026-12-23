package com.universalgamepad.app.ui.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.universalgamepad.app.UniversalGamepadApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val Context.settingsStore by preferencesDataStore(name = "ug_settings")

private val themeKey = booleanPreferencesKey("dark_theme")

/** The saved "Dark theme" switch, for the activity that draws the whole app. */
fun Context.darkThemeFlow(): Flow<Boolean> = settingsStore.data.map { it[themeKey] ?: true }

private val hapticsKey = booleanPreferencesKey("haptics_enabled")

/** The saved "Haptics" switch, for the controller screen. */
fun Context.hapticsFlow(): Flow<Boolean> = settingsStore.data.map { it[hapticsKey] ?: true }

private val vibrationKey = intPreferencesKey("vibration_strength")

/** How strong a button press buzzes, 1 to 100. */
fun Context.vibrationFlow(): Flow<Int> = settingsStore.data.map { it[vibrationKey] ?: 60 }

enum class UpdateChannel { STABLE, BETA }

data class AppSettings(
    val hapticsEnabled: Boolean = true,
    val darkTheme: Boolean = true,
    val vibration: Int = 60,
    val updateChannel: UpdateChannel = UpdateChannel.STABLE,
)

class SettingsViewModel(private val context: Context) : ViewModel() {

    private val channelKey = stringPreferencesKey("update_channel")

    val settings: StateFlow<AppSettings> = context.settingsStore.data
        .map { prefs ->
            AppSettings(
                hapticsEnabled = prefs[hapticsKey] ?: true,
                darkTheme = prefs[themeKey] ?: true,
                vibration = prefs[vibrationKey] ?: 60,
                updateChannel = (prefs[channelKey]?.let { runCatching { UpdateChannel.valueOf(it) }.getOrNull() })
                    ?: UpdateChannel.STABLE,
            )
        }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Eagerly, AppSettings())

    fun setHaptics(enabled: Boolean) = viewModelScope.launch {
        context.settingsStore.edit { it[hapticsKey] = enabled }
    }

    fun setVibration(strength: Int) = viewModelScope.launch {
        context.settingsStore.edit { it[vibrationKey] = strength.coerceIn(1, 100) }
    }

    fun setDarkTheme(enabled: Boolean) = viewModelScope.launch {
        context.settingsStore.edit { it[themeKey] = enabled }
    }

    fun setUpdateChannel(channel: UpdateChannel) = viewModelScope.launch {
        context.settingsStore.edit { it[channelKey] = channel.name }
    }

    companion object {
        fun factory(app: UniversalGamepadApp) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SettingsViewModel(app.applicationContext) as T
        }
    }
}
