package journal.gratitude.com.gratitudejournal.settings.wiring

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import journal.gratitude.com.gratitudejournal.settings.PresentlySettings
import journal.gratitude.com.gratitudejournal.settings.RealPresentlySettings
import dagger.Provides
import androidx.preference.PreferenceManager
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PresentlySettingsModule {

    @Provides
    fun providesPresentlySettings(realPresentlySettings: RealPresentlySettings): PresentlySettings {
        return realPresentlySettings
    }

    //    @Provides
//    fun providesSharedPreferences(@ApplicationContext context: Context): SharedPreferences {
//        return PreferenceManager.getDefaultSharedPreferences(context)
//    }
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
                    sharedPreferencesName = "${context.packageName}_preferences"
                )
            )
        )
    }

}