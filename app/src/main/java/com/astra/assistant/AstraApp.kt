package com.astra.assistant

import android.app.Application
import com.astra.assistant.data.preferences.SettingsRepository
import com.astra.assistant.data.security.KeystoreCryptoManager
import com.astra.assistant.live.GeminiLiveClient

class AppContainer(application: Application) {
    val cryptoManager = KeystoreCryptoManager()
    val settingsRepository = SettingsRepository(application.applicationContext, cryptoManager)
    val geminiLiveClient = GeminiLiveClient()
}

class AstraApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
