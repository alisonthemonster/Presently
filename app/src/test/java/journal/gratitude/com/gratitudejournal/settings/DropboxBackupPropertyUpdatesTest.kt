package journal.gratitude.com.gratitudejournal.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.dropbox.core.oauth.DbxCredential
import com.google.common.truth.Truth.assertThat
import journal.gratitude.com.gratitudejournal.logging.AnalyticsLogger
import journal.gratitude.com.gratitudejournal.settings.model.PreferenceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The dropbox_backup user property must follow every change to the Dropbox token, whichever
 * caller makes it (Settings, or the uploader after a revoked token).
 */
class DropboxBackupPropertyUpdatesTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var settings: RealPresentlySettings
    private val analytics = RecordingAnalytics()

    @Before
    fun setUp() {
        val testFile = tempFolder.newFile("property-updates-test-${System.nanoTime()}.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.Unconfined + Job()),
            produceFile = { testFile }
        )
        settings = RealPresentlySettings(dataStore, analytics)
    }

    @Test
    fun `connecting dropbox sets the property to the cadence`() {
        settings.setAccessToken(DbxCredential("token"))

        assertThat(analytics.properties).containsEntry("dropbox_backup", "daily")
    }

    @Test
    fun `connecting reports the stored cadence`() {
        runBlocking {
            dataStore.edit { it[PreferenceKey.BACKUP_CADENCE] = "1" }
        }

        settings.setAccessToken(DbxCredential("token"))

        assertThat(analytics.properties).containsEntry("dropbox_backup", "weekly")
    }

    @Test
    fun `clearing the token sets the property to off`() {
        settings.setAccessToken(DbxCredential("token"))

        settings.clearAccessToken()

        assertThat(analytics.properties).containsEntry("dropbox_backup", "off")
    }

    @Test
    fun `cancelling the auth flow sets the property to off`() {
        settings.setAccessToken(DbxCredential("token"))

        settings.markDropboxAuthAsCancelled()

        assertThat(analytics.properties).containsEntry("dropbox_backup", "off")
    }

    @Test
    fun `starting the auth flow does not change the property`() {
        settings.markDropboxAuthInitiated()

        assertThat(analytics.properties).isEmpty()
    }

    private class RecordingAnalytics : AnalyticsLogger {
        val properties = mutableMapOf<String, String>()

        override fun setUserProperty(name: String, value: String) {
            properties[name] = value
        }

        override fun recordEvent(event: String) = Unit
        override fun recordEvent(event: String, details: Map<String, Any>) = Unit
        override fun recordSelectEvent(selectedContent: String, selectedContentType: String) = Unit
        override fun recordEntryAdded(numEntries: Int) = Unit
        override fun recordView(viewName: String) = Unit
        override fun optOutOfAnalytics() = Unit
        override fun optIntoAnalytics() = Unit
    }
}
