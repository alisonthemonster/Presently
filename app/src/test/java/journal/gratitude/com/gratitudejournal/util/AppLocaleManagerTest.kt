package journal.gratitude.com.gratitudejournal.util

import androidx.core.os.LocaleListCompat
import androidx.datastore.preferences.core.edit
import com.google.common.truth.Truth.assertThat
import journal.gratitude.com.gratitudejournal.settings.model.NO_LANG_PREF
import journal.gratitude.com.gratitudejournal.settings.model.PreferenceKey
import journal.gratitude.com.gratitudejournal.testUtils.InMemoryDataStore
import kotlinx.coroutines.runBlocking
import org.junit.Test

class AppLocaleManagerTest {

    @Test
    fun `localeListFor returns empty locales when no app language is selected`() {
        val localeList = AppLocaleManager.localeListFor(NO_LANG_PREF)

        assertThat(localeList).isEqualTo(LocaleListCompat.getEmptyLocaleList())
    }

    @Test
    fun `localeListFor returns empty locales when preference is null`() {
        val localeList = AppLocaleManager.localeListFor(null)

        assertThat(localeList).isEqualTo(LocaleListCompat.getEmptyLocaleList())
    }

    @Test
    fun `localeListFor returns selected locale tags`() {
        val localeList = AppLocaleManager.localeListFor("pt-BR")

        assertThat(localeList.toLanguageTags()).isEqualTo("pt-BR")
    }

    @Test
    fun `readStoredLanguagePreference returns NO_LANG_PREF when unset in DataStore`() = runBlocking {
        val dataStore = InMemoryDataStore()

        val language = AppLocaleManager.readStoredLanguagePreference(dataStore)

        assertThat(language).isEqualTo(NO_LANG_PREF)
    }

    @Test
    fun `readStoredLanguagePreference returns stored language tag from DataStore`() = runBlocking {
        val dataStore = InMemoryDataStore()
        dataStore.edit { it[PreferenceKey.APP_LANGUAGE] = "fr" }

        val language = AppLocaleManager.readStoredLanguagePreference(dataStore)

        assertThat(language).isEqualTo("fr")
    }
}
