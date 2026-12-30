package io.openjarvis.android.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.openjarvis.android.data.model.ServerSettings
import io.openjarvis.android.data.model.VoiceEngineMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.openJarvisDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "openjarvis_settings"
)

class ServerPreferences(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val API_KEY = stringPreferencesKey("api_key")
        val DEFAULT_MODEL = stringPreferencesKey("default_model")
        val SYSTEM_PROMPT = stringPreferencesKey("system_prompt")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val MAX_TOKENS = intPreferencesKey("max_tokens")
        val STT_MODE = stringPreferencesKey("stt_mode")
        val TTS_MODE = stringPreferencesKey("tts_mode")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_responses")
        val TTS_SPEED = floatPreferencesKey("tts_speed")
    }

    val settingsFlow: Flow<ServerSettings> = context.openJarvisDataStore.data.map { prefs ->
        ServerSettings(
            serverUrl = prefs[Keys.SERVER_URL] ?: ServerSettings.DEFAULT_SERVER_URL,
            apiKey = prefs[Keys.API_KEY] ?: "",
            defaultModel = prefs[Keys.DEFAULT_MODEL] ?: "",
            systemPrompt = prefs[Keys.SYSTEM_PROMPT] ?: "",
            temperature = prefs[Keys.TEMPERATURE] ?: 0.7f,
            maxTokens = prefs[Keys.MAX_TOKENS] ?: 1024,
            sttMode = prefs[Keys.STT_MODE]?.let { name ->
                VoiceEngineMode.entries.firstOrNull { it.name == name }
            } ?: VoiceEngineMode.AUTO,
            ttsMode = prefs[Keys.TTS_MODE]?.let { name ->
                VoiceEngineMode.entries.firstOrNull { it.name == name }
            } ?: VoiceEngineMode.AUTO,
            autoSpeakResponses = prefs[Keys.AUTO_SPEAK] ?: false,
            ttsSpeed = prefs[Keys.TTS_SPEED] ?: 1.0f,
        )
    }

    suspend fun save(settings: ServerSettings) {
        context.openJarvisDataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = settings.serverUrl.trim()
            prefs[Keys.API_KEY] = settings.apiKey.trim()
            prefs[Keys.DEFAULT_MODEL] = settings.defaultModel.trim()
            prefs[Keys.SYSTEM_PROMPT] = settings.systemPrompt
            prefs[Keys.TEMPERATURE] = settings.temperature.coerceIn(0f, 2f)
            prefs[Keys.MAX_TOKENS] = settings.maxTokens.coerceIn(64, 16384)
            prefs[Keys.STT_MODE] = settings.sttMode.name
            prefs[Keys.TTS_MODE] = settings.ttsMode.name
            prefs[Keys.AUTO_SPEAK] = settings.autoSpeakResponses
            prefs[Keys.TTS_SPEED] = settings.ttsSpeed.coerceIn(0.5f, 2.0f)
        }
    }

    suspend fun updateDefaultModel(model: String) {
        context.openJarvisDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_MODEL] = model.trim()
        }
    }

    suspend fun updateAutoSpeak(enabled: Boolean) {
        context.openJarvisDataStore.edit { prefs ->
            prefs[Keys.AUTO_SPEAK] = enabled
        }
    }
}
