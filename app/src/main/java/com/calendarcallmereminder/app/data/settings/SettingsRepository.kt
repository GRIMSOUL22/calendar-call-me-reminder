package com.calendarcallmereminder.app.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val ringtoneUri: String? = null,
    val ringtoneTitle: String = "System default",
    val vibrationEnabled: Boolean = true,
    val voiceSpeed: Float = 1.0f,
    val defaultSnoozeMinutes: Int = 5
)

class SettingsRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    fun getCurrent(): AppSettings = _settings.value

    fun setRingtone(uri: String?, title: String) {
        prefs.edit()
            .putString(KEY_RINGTONE_URI, uri)
            .putString(KEY_RINGTONE_TITLE, title.ifBlank { "System default" })
            .apply()
        _settings.value = load()
    }

    fun setVibrationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VIBRATION, enabled).apply()
        _settings.value = load()
    }

    fun setVoiceSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.6f, 1.8f)
        prefs.edit().putFloat(KEY_VOICE_SPEED, clamped).apply()
        _settings.value = load()
    }

    fun setDefaultSnoozeMinutes(minutes: Int) {
        val valid = if (minutes in listOf(5, 10, 15)) minutes else 5
        prefs.edit().putInt(KEY_DEFAULT_SNOOZE, valid).apply()
        _settings.value = load()
    }

    fun replaceAll(newSettings: AppSettings) {
        prefs.edit()
            .putString(KEY_RINGTONE_URI, newSettings.ringtoneUri)
            .putString(KEY_RINGTONE_TITLE, newSettings.ringtoneTitle.ifBlank { "System default" })
            .putBoolean(KEY_VIBRATION, newSettings.vibrationEnabled)
            .putFloat(KEY_VOICE_SPEED, newSettings.voiceSpeed.coerceIn(0.6f, 1.8f))
            .putInt(KEY_DEFAULT_SNOOZE, if (newSettings.defaultSnoozeMinutes in listOf(5, 10, 15)) newSettings.defaultSnoozeMinutes else 5)
            .apply()
        _settings.value = load()
    }

    private fun load(): AppSettings {
        return AppSettings(
            ringtoneUri = prefs.getString(KEY_RINGTONE_URI, null)?.takeIf { it.isNotBlank() },
            ringtoneTitle = prefs.getString(KEY_RINGTONE_TITLE, "System default") ?: "System default",
            vibrationEnabled = prefs.getBoolean(KEY_VIBRATION, true),
            voiceSpeed = prefs.getFloat(KEY_VOICE_SPEED, 1.0f).coerceIn(0.6f, 1.8f),
            defaultSnoozeMinutes = prefs.getInt(KEY_DEFAULT_SNOOZE, 5).let {
                if (it in listOf(5, 10, 15)) it else 5
            }
        )
    }

    companion object {
        private const val PREFS_NAME = "calendar_call_me_settings"
        private const val KEY_RINGTONE_URI = "ringtone_uri"
        private const val KEY_RINGTONE_TITLE = "ringtone_title"
        private const val KEY_VIBRATION = "vibration_enabled"
        private const val KEY_VOICE_SPEED = "voice_speed"
        private const val KEY_DEFAULT_SNOOZE = "default_snooze_minutes"
    }
}
