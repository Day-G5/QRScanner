package com.dextral.qrscanner.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val beep: Boolean = true,
    val vibrate: Boolean = true,
    /** Off by default: opening a link straight from a code is a phishing risk. */
    val autoOpenUrls: Boolean = false,
    val saveScans: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
)

class SettingsRepository(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private fun read() = Settings(
        beep = prefs.getBoolean("beep", true),
        vibrate = prefs.getBoolean("vibrate", true),
        autoOpenUrls = prefs.getBoolean("auto_open_urls", false),
        saveScans = prefs.getBoolean("save_scans", true),
        theme = ThemeMode.entries.firstOrNull { it.name == prefs.getString("theme", null) } ?: ThemeMode.SYSTEM,
    )

    fun update(transform: (Settings) -> Settings) {
        val s = transform(_settings.value)
        prefs.edit()
            .putBoolean("beep", s.beep)
            .putBoolean("vibrate", s.vibrate)
            .putBoolean("auto_open_urls", s.autoOpenUrls)
            .putBoolean("save_scans", s.saveScans)
            .putString("theme", s.theme.name)
            .apply()
        _settings.value = s
    }
}
