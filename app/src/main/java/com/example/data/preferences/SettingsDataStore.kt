package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AudioQualityPreset
import com.example.ui.theme.FontSizePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "rafiq_settings")

data class UserSettings(
    val audioQuality: AudioQualityPreset = AudioQualityPreset.BALANCED_48K,
    val fontSizePreset: FontSizePreset = FontSizePreset.LARGE,
    val storageTreeUri: String? = null,
    val storageDisplayName: String = "التخزين الداخلي الافتراضي (اضغط لاختيار مجلد في الهاتف)"
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val FONT_SIZE = stringPreferencesKey("font_size")
        val STORAGE_TREE_URI = stringPreferencesKey("storage_tree_uri")
        val STORAGE_DISPLAY_NAME = stringPreferencesKey("storage_display_name")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val quality = prefs[Keys.AUDIO_QUALITY]?.let { name ->
            AudioQualityPreset.entries.firstOrNull { it.name == name }
        } ?: AudioQualityPreset.BALANCED_48K

        val fontSize = prefs[Keys.FONT_SIZE]?.let { name ->
            FontSizePreset.entries.firstOrNull { it.name == name }
        } ?: FontSizePreset.LARGE

        UserSettings(
            audioQuality = quality,
            fontSizePreset = fontSize,
            storageTreeUri = prefs[Keys.STORAGE_TREE_URI],
            storageDisplayName = prefs[Keys.STORAGE_DISPLAY_NAME]
                ?: "التخزين الداخلي الافتراضي (اضغط لاختيار مجلد في الهاتف)"
        )
    }

    suspend fun setAudioQuality(preset: AudioQualityPreset) {
        context.dataStore.edit { it[Keys.AUDIO_QUALITY] = preset.name }
    }

    suspend fun setFontSizePreset(preset: FontSizePreset) {
        context.dataStore.edit { it[Keys.FONT_SIZE] = preset.name }
    }

    suspend fun setStorageTree(uriString: String?, displayName: String) {
        context.dataStore.edit { prefs ->
            if (uriString == null) {
                prefs.remove(Keys.STORAGE_TREE_URI)
            } else {
                prefs[Keys.STORAGE_TREE_URI] = uriString
            }
            prefs[Keys.STORAGE_DISPLAY_NAME] = displayName
        }
    }
}
