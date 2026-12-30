package io.openjarvis.android

import android.app.Application
import io.openjarvis.android.data.local.OpenJarvisDatabase
import io.openjarvis.android.data.prefs.ServerPreferences
import io.openjarvis.android.data.repository.ChatHistoryRepository
import io.openjarvis.android.data.repository.OpenJarvisRepository
import io.openjarvis.android.voice.TtsManager

class AppContainer(app: Application) {
    val preferences = ServerPreferences(app)
    val database = OpenJarvisDatabase.getInstance(app)
    val chatHistoryRepository = ChatHistoryRepository(database.chatDao())
    val repository = OpenJarvisRepository(preferences)
    val ttsManager = TtsManager(app)
}

class OpenJarvisApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
