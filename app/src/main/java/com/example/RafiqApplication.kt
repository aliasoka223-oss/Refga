package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.preferences.SettingsDataStore
import com.example.data.repository.RafiqRepository
import com.example.recording.AudioPlayerManager
import com.example.storage.RafiqStorageManager

class RafiqApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: RafiqRepository by lazy { RafiqRepository(database) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val storageManager: RafiqStorageManager by lazy { RafiqStorageManager(this) }
    val audioPlayerManager: AudioPlayerManager by lazy { AudioPlayerManager(this) }
}
