package journal.gratitude.com.gratitudejournal.settings.wiring

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import journal.gratitude.com.gratitudejournal.settings.PresentlySettings
import journal.gratitude.com.gratitudejournal.settings.RealPresentlySettings
import journal.gratitude.com.gratitudejournal.settings.model.SETTINGS_KEYS_TO_MIGRATE
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PresentlySettingsModule {

    @Provides
    fun providesPresentlySettings(realPresentlySettings: RealPresentlySettings): PresentlySettings {
        return realPresentlySettings
    }

    @Provides
    @Singleton
    fun providesDatastorePreferences(@ApplicationContext context: Context): DataStore<Preferences> {
        return PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            produceFile = {
                context.preferencesDataStoreFile("presently_settings")
            },
            migrations = listOf(
                SharedPreferencesMigration(
                    context = context,
                    sharedPreferencesName = "${context.packageName}_preferences",
                    keysToMigrate = SETTINGS_KEYS_TO_MIGRATE
                )
            )
        )
    }
}
