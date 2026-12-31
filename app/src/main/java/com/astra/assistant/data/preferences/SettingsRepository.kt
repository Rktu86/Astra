package com.astra.assistant.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.astra.assistant.data.security.KeystoreCryptoManager
import com.astra.assistant.domain.model.AssistantConfig
import com.astra.assistant.domain.model.AssistantLanguage
import com.astra.assistant.domain.model.Personality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.astraDataStore: DataStore<Preferences> by preferencesDataStore(name = "astra_settings")

class SettingsRepository(
    private val context: Context,
    private val crypto: KeystoreCryptoManager
) {
    private object Keys {
        val ENCRYPTED_API_KEY = stringPreferencesKey("encrypted_api_key")
        val MODEL_NAME = stringPreferencesKey("model_name")
        val VOICE_NAME = stringPreferencesKey("voice_name")
        val LANGUAGE = stringPreferencesKey("language")
        val PERSONALITY = stringPreferencesKey("personality")
        val WAKE_SENSITIVITY = floatPreferencesKey("wake_sensitivity")
        val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
    }

    val configFlow: Flow<AssistantConfig> = context.astraDataStore.data.map { prefs ->
        val encryptedKey = prefs[Keys.ENCRYPTED_API_KEY].orEmpty()
        AssistantConfig(
            apiKey = crypto.decrypt(encryptedKey),
            modelName = prefs[Keys.MODEL_NAME].orEmpty().ifBlank { AssistantConfig.DEFAULT_MODEL },
            voiceName = prefs[Keys.VOICE_NAME].orEmpty().ifBlank { AssistantConfig.DEFAULT_VOICE },
            language = prefs[Keys.LANGUAGE]
                ?.let { runCatching { AssistantLanguage.valueOf(it) }.getOrNull() }
                ?: AssistantLanguage.HINGLISH,
            personality = prefs[Keys.PERSONALITY]
                ?.let { runCatching { Personality.valueOf(it) }.getOrNull() }
                ?: Personality.WITTY,
            wakeWordSensitivity = prefs[Keys.WAKE_SENSITIVITY] ?: 0.5f,
            setupCompleted = prefs[Keys.SETUP_COMPLETED] ?: false
        )
    }

    suspend fun saveApiKey(rawApiKey: String) {
        val encrypted = crypto.encrypt(rawApiKey.trim())
        context.astraDataStore.edit { it[Keys.ENCRYPTED_API_KEY] = encrypted }
    }

    suspend fun saveModelName(modelName: String) {
        val clean = modelName.trim().ifBlank { AssistantConfig.DEFAULT_MODEL }
        context.astraDataStore.edit { it[Keys.MODEL_NAME] = clean }
    }

    suspend fun saveVoiceName(voiceName: String) {
        val clean = voiceName.trim().ifBlank { AssistantConfig.DEFAULT_VOICE }
        context.astraDataStore.edit { it[Keys.VOICE_NAME] = clean }
    }

    suspend fun saveLanguage(language: AssistantLanguage) {
        context.astraDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun savePersonality(personality: Personality) {
        context.astraDataStore.edit { it[Keys.PERSONALITY] = personality.name }
    }

    suspend fun saveWakeWordSensitivity(value: Float) {
        context.astraDataStore.edit { it[Keys.WAKE_SENSITIVITY] = value.coerceIn(0.1f, 1.0f) }
    }

    suspend fun setSetupCompleted(completed: Boolean) {
        context.astraDataStore.edit { it[Keys.SETUP_COMPLETED] = completed }
    }
}
