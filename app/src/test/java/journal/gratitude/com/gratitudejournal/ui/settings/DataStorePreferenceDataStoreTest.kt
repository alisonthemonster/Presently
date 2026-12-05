package journal.gratitude.com.gratitudejournal.ui.settings

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.common.truth.Truth.assertThat
import journal.gratitude.com.gratitudejournal.testUtils.InMemoryDataStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Test

class DataStorePreferenceDataStoreTest {

    private val bridgeScope = CoroutineScope(Dispatchers.Unconfined + SupervisorJob())

    @After
    fun tearDown() {
        bridgeScope.cancel()
    }

    @Test
    fun `putString writes value to DataStore and triggers callback`() = runBlocking {
        val changedKey = CompletableDeferred<String>()
        val dataStore = InMemoryDataStore()
        val bridge = DataStorePreferenceDataStore(dataStore, bridgeScope) { key ->
            changedKey.complete(key)
        }

        bridge.putString("sample_string_key", "hello_datastore")

        assertThat(withTimeout(2_000) { changedKey.await() }).isEqualTo("sample_string_key")
        assertThat(bridge.getString("sample_string_key", null)).isEqualTo("hello_datastore")
        assertThat(dataStore.data.first()[stringPreferencesKey("sample_string_key")]).isEqualTo("hello_datastore")
    }

    @Test
    fun `putBoolean writes value to DataStore and triggers callback`() = runBlocking {
        val changedKey = CompletableDeferred<String>()
        val dataStore = InMemoryDataStore()
        val bridge = DataStorePreferenceDataStore(dataStore, bridgeScope) { key ->
            changedKey.complete(key)
        }

        bridge.putBoolean("sample_bool_key", true)

        assertThat(withTimeout(2_000) { changedKey.await() }).isEqualTo("sample_bool_key")
        assertThat(bridge.getBoolean("sample_bool_key", false)).isTrue()
        assertThat(dataStore.data.first()[booleanPreferencesKey("sample_bool_key")]).isTrue()
    }

    @Test
    fun `putInt writes value to DataStore and triggers callback`() = runBlocking {
        val changedKey = CompletableDeferred<String>()
        val dataStore = InMemoryDataStore()
        val bridge = DataStorePreferenceDataStore(dataStore, bridgeScope) { key ->
            changedKey.complete(key)
        }

        bridge.putInt("sample_int_key", 42)

        assertThat(withTimeout(2_000) { changedKey.await() }).isEqualTo("sample_int_key")
        assertThat(bridge.getInt("sample_int_key", 0)).isEqualTo(42)
        assertThat(dataStore.data.first()[intPreferencesKey("sample_int_key")]).isEqualTo(42)
    }

    @Test
    fun `putLong writes value to DataStore and triggers callback`() = runBlocking {
        val changedKey = CompletableDeferred<String>()
        val dataStore = InMemoryDataStore()
        val bridge = DataStorePreferenceDataStore(dataStore, bridgeScope) { key ->
            changedKey.complete(key)
        }

        bridge.putLong("sample_long_key", 123456789L)

        assertThat(withTimeout(2_000) { changedKey.await() }).isEqualTo("sample_long_key")
        assertThat(bridge.getLong("sample_long_key", 0L)).isEqualTo(123456789L)
        assertThat(dataStore.data.first()[longPreferencesKey("sample_long_key")]).isEqualTo(123456789L)
    }

    @Test
    fun `getString returns defValue when key not present`() {
        val dataStore = InMemoryDataStore()
        val bridge = DataStorePreferenceDataStore(dataStore, bridgeScope)

        assertThat(bridge.getString("non_existent", "default_val")).isEqualTo("default_val")
        assertThat(bridge.getBoolean("non_existent", true)).isTrue()
        assertThat(bridge.getInt("non_existent", 99)).isEqualTo(99)
    }
}
