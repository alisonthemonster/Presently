package journal.gratitude.com.gratitudejournal.ui.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.preference.PreferenceDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Bridge that connects AndroidX PreferenceFragmentCompat (preferences.xml)
 * directly to Jetpack DataStore, so user interactions in the settings UI
 * write to DataStore instead of SharedPreferences.
 */
class DataStorePreferenceDataStore(
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val onPreferenceChanged: ((String) -> Unit)? = null
) : PreferenceDataStore() {

    override fun putString(key: String, value: String?) {
        scope.launch {
            dataStore.edit { preferences ->
                val prefKey = stringPreferencesKey(key)
                if (value != null) {
                    preferences[prefKey] = value
                } else {
                    preferences.remove(prefKey)
                }
            }
            onPreferenceChanged?.invoke(key)
        }
    }

    override fun getString(key: String, defValue: String?): String? = runBlocking {
        dataStore.data.first()[stringPreferencesKey(key)] ?: defValue
    }

    override fun putBoolean(key: String, value: Boolean) {
        scope.launch {
            dataStore.edit { preferences ->
                preferences[booleanPreferencesKey(key)] = value
            }
            onPreferenceChanged?.invoke(key)
        }
    }

    override fun getBoolean(key: String, defValue: Boolean): Boolean = runBlocking {
        dataStore.data.first()[booleanPreferencesKey(key)] ?: defValue
    }

    override fun putInt(key: String, value: Int) {
        scope.launch {
            dataStore.edit { preferences ->
                preferences[intPreferencesKey(key)] = value
            }
            onPreferenceChanged?.invoke(key)
        }
    }

    override fun getInt(key: String, defValue: Int): Int = runBlocking {
        dataStore.data.first()[intPreferencesKey(key)] ?: defValue
    }

    override fun putLong(key: String, value: Long) {
        scope.launch {
            dataStore.edit { preferences ->
                preferences[longPreferencesKey(key)] = value
            }
            onPreferenceChanged?.invoke(key)
        }
    }

    override fun getLong(key: String, defValue: Long): Long = runBlocking {
        dataStore.data.first()[longPreferencesKey(key)] ?: defValue
    }
}
