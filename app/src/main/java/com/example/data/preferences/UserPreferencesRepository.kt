package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "shimaku_prefs")

enum class AppThemeOption(val displayName: String, val subtitle: String) {
    CATPPUCCIN_MOCHA("Catppuccin Mocha", "Default dark studio palette"),
    CATPPUCCIN_LATTE("Catppuccin Latte", "Soft cool daylight palette"),
    WARM_CREAM("Warm Cream", "Paper-warm study palette"),
    DYNAMIC("Material You", "Follows Android 12+ wallpaper colors")
}

enum class LearningAidMode(val label: String) {
    ALL_SHOWN("All aids shown"),
    HIDE_TRANSLATIONS("Hide full translations"),
    MINIMAL_SCRIPT_ONLY("Script only")
}

data class UserPreferences(
    val theme: AppThemeOption = AppThemeOption.CATPPUCCIN_MOCHA,
    val useOnlineTranslate: Boolean = false,
    val autoPauseOnWordTap: Boolean = true,
    val learningAidMode: LearningAidMode = LearningAidMode.ALL_SHOWN,
    val autoDownloadFullDictionaries: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val captionSyncOffsetMs: Int = 0,
    val reduceMotion: Boolean = false
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("app_theme")
        val USE_ONLINE_TRANSLATE = booleanPreferencesKey("use_online_translate")
        val AUTO_PAUSE_ON_TAP = booleanPreferencesKey("auto_pause_on_tap")
        val LEARNING_AID_MODE = stringPreferencesKey("learning_aid_mode")
        val AUTO_DOWNLOAD_DICTIONARIES = booleanPreferencesKey("auto_download_dictionaries")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val CAPTION_SYNC_OFFSET_MS = intPreferencesKey("caption_sync_offset_ms")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            theme = prefs[Keys.THEME]?.let { name ->
                AppThemeOption.entries.firstOrNull { it.name == name }
            } ?: AppThemeOption.CATPPUCCIN_MOCHA,
            useOnlineTranslate = prefs[Keys.USE_ONLINE_TRANSLATE] ?: false,
            autoPauseOnWordTap = prefs[Keys.AUTO_PAUSE_ON_TAP] ?: true,
            learningAidMode = prefs[Keys.LEARNING_AID_MODE]?.let { name ->
                LearningAidMode.entries.firstOrNull { it.name == name }
            } ?: LearningAidMode.ALL_SHOWN,
            autoDownloadFullDictionaries = prefs[Keys.AUTO_DOWNLOAD_DICTIONARIES] ?: false,
            playbackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.75f, 1.25f),
            captionSyncOffsetMs = (prefs[Keys.CAPTION_SYNC_OFFSET_MS] ?: 0).coerceIn(-300, 300),
            reduceMotion = prefs[Keys.REDUCE_MOTION] ?: false
        )
    }

    suspend fun setTheme(theme: AppThemeOption) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setUseOnlineTranslate(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_ONLINE_TRANSLATE] = enabled }
    }

    suspend fun setAutoPauseOnWordTap(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PAUSE_ON_TAP] = enabled }
    }

    suspend fun cycleLearningAidMode() {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.LEARNING_AID_MODE]?.let { name ->
                LearningAidMode.entries.firstOrNull { it.name == name }
            } ?: LearningAidMode.ALL_SHOWN
            val next = LearningAidMode.entries[(current.ordinal + 1) % LearningAidMode.entries.size]
            prefs[Keys.LEARNING_AID_MODE] = next.name
        }
    }

    suspend fun setLearningAidMode(mode: LearningAidMode) {
        context.dataStore.edit { it[Keys.LEARNING_AID_MODE] = mode.name }
    }

    suspend fun cyclePlaybackSpeed(): Float {
        var nextSpeed = 1.0f
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f
            nextSpeed = when {
                current < 0.9f -> 1.0f
                current < 1.15f -> 1.25f
                else -> 0.75f
            }
            prefs[Keys.PLAYBACK_SPEED] = nextSpeed
        }
        return nextSpeed
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.75f, 1.25f) }
    }

    suspend fun setCaptionSyncOffsetMs(offsetMs: Int) {
        context.dataStore.edit { it[Keys.CAPTION_SYNC_OFFSET_MS] = offsetMs.coerceIn(-300, 300) }
    }

    suspend fun setReduceMotion(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REDUCE_MOTION] = enabled }
    }
}
