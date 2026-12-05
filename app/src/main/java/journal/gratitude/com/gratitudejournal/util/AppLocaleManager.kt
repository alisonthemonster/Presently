package journal.gratitude.com.gratitudejournal.util

import android.content.Context
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import dagger.hilt.android.EntryPointAccessors
import journal.gratitude.com.gratitudejournal.di.SettingsEntryPoint
import journal.gratitude.com.gratitudejournal.settings.model.NO_LANG_PREF
import journal.gratitude.com.gratitudejournal.settings.model.PreferenceKey
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

object AppLocaleManager {

    fun applyStoredApplicationLocales(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return
        }

        val dataStore = EntryPointAccessors
            .fromApplication(context, SettingsEntryPoint::class.java)
            .dataStore
        // Reads synchronously before super.attachBaseContext completes so the Activity gets the stored locale.
        val languagePreference = runBlocking {
            readStoredLanguagePreference(dataStore)
        }
        val locales = localeListFor(languagePreference)
        if (AppCompatDelegate.getApplicationLocales() != locales) {
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }

    internal suspend fun readStoredLanguagePreference(dataStore: DataStore<Preferences>): String {
        return dataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()[PreferenceKey.APP_LANGUAGE] ?: NO_LANG_PREF
    }

    fun localeListFor(languagePreference: String?): LocaleListCompat {
        return if (languagePreference.isNullOrBlank() || languagePreference == NO_LANG_PREF) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(languagePreference)
        }
    }
}
