package journal.gratitude.com.gratitudejournal.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import journal.gratitude.com.gratitudejournal.settings.PresentlySettings
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface SettingsEntryPoint {
    val settings: PresentlySettings
    val dataStore: DataStore<Preferences>
}