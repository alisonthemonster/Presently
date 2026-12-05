package journal.gratitude.com.gratitudejournal.settings

import android.app.Application
import android.content.Context
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import journal.gratitude.com.gratitudejournal.settings.model.ACCESS_TOKEN
import journal.gratitude.com.gratitudejournal.settings.model.ANALYTICS_OPT_IN_PREF
import journal.gratitude.com.gratitudejournal.settings.model.APP_LANGUAGE
import journal.gratitude.com.gratitudejournal.settings.model.BACKUP_CADENCE
import journal.gratitude.com.gratitudejournal.settings.model.BACKUP_TOKEN
import journal.gratitude.com.gratitudejournal.settings.model.DAY_OF_WEEK
import journal.gratitude.com.gratitudejournal.settings.model.FINGERPRINT
import journal.gratitude.com.gratitudejournal.settings.model.FIRST_DAY_OF_WEEK
import journal.gratitude.com.gratitudejournal.settings.model.LINES_PER_ENTRY_IN_TIMELINE
import journal.gratitude.com.gratitudejournal.settings.model.NOTIFICATION_PERMISSION_REQUESTED
import journal.gratitude.com.gratitudejournal.settings.model.NOTIFS
import journal.gratitude.com.gratitudejournal.settings.model.NOTIF_PREF_TIME
import journal.gratitude.com.gratitudejournal.settings.model.ON_PAUSE_TIME
import journal.gratitude.com.gratitudejournal.settings.model.PreferenceKey
import journal.gratitude.com.gratitudejournal.settings.model.REMINDER_ONBOARDING_SEEN
import journal.gratitude.com.gratitudejournal.settings.model.SETTINGS_KEYS_TO_MIGRATE
import journal.gratitude.com.gratitudejournal.settings.model.SHOW_QUOTE
import journal.gratitude.com.gratitudejournal.settings.model.THEME_PREF
import journal.gratitude.com.gratitudejournal.settings.model.TIMELINE_FONT_SCALE
import journal.gratitude.com.gratitudejournal.settings.wiring.PresentlySettingsModule
import journal.gratitude.com.gratitudejournal.util.backups.status.UploadFailure
import journal.gratitude.com.gratitudejournal.util.backups.status.UploadFailureType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class SettingsMigrationTest {

    @Test
    fun `old settings migrate and backup status is left alone`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val oldPrefs = PreferenceManager.getDefaultSharedPreferences(context)
        oldPrefs.edit()
            .putString(THEME_PREF, "moon")
            .putBoolean(FINGERPRINT, true)
            .putLong(ON_PAUSE_TIME, 42L)
            .putString(FIRST_DAY_OF_WEEK, "1")
            .putBoolean(SHOW_QUOTE, false)
            .putString(BACKUP_CADENCE, "2")
            .putString(APP_LANGUAGE, "fr")
            .putBoolean(NOTIFS, true)
            .putString(NOTIF_PREF_TIME, "08:30")
            .putBoolean(REMINDER_ONBOARDING_SEEN, true)
            .putBoolean(NOTIFICATION_PERMISSION_REQUESTED, true)
            .putInt(LINES_PER_ENTRY_IN_TIMELINE, 5)
            .putBoolean(DAY_OF_WEEK, true)
            .putInt(TIMELINE_FONT_SCALE, 120)
            .putString(ACCESS_TOKEN, "token")
            .putBoolean(BACKUP_TOKEN, true)
            .putBoolean(ANALYTICS_OPT_IN_PREF, false)
            .commit()

        val backupStatus = RealBackupStatusStore(oldPrefs) { 123L }
        backupStatus.recordDropboxConnected()
        backupStatus.recordDropboxUploadSuccess()
        backupStatus.recordManualExport()
        backupStatus.recordDropboxUploadFailure(UploadFailureType.NETWORK)
        backupStatus.markDropboxDisconnectedUnexpectedly()

        val migrated = PresentlySettingsModule.providesDatastorePreferences(context).data.first()

        assertThat(migrated[PreferenceKey.THEME_PREF]).isEqualTo("moon")
        assertThat(migrated[PreferenceKey.FINGERPRINT]).isTrue()
        assertThat(migrated[PreferenceKey.ON_PAUSE_TIME]).isEqualTo(42L)
        assertThat(migrated[PreferenceKey.FIRST_DAY_OF_WEEK]).isEqualTo("1")
        assertThat(migrated[PreferenceKey.SHOW_QUOTE]).isFalse()
        assertThat(migrated[PreferenceKey.BACKUP_CADENCE]).isEqualTo("2")
        assertThat(migrated[PreferenceKey.APP_LANGUAGE]).isEqualTo("fr")
        assertThat(migrated[PreferenceKey.NOTIFS]).isTrue()
        assertThat(migrated[PreferenceKey.NOTIF_PREF_TIME]).isEqualTo("08:30")
        assertThat(migrated[PreferenceKey.REMINDER_ONBOARDING_SEEN]).isTrue()
        assertThat(migrated[PreferenceKey.NOTIFICATION_PERMISSION_REQUESTED]).isTrue()
        assertThat(migrated[PreferenceKey.LINES_PER_ENTRY_IN_TIMELINE]).isEqualTo(5)
        assertThat(migrated[PreferenceKey.DAY_OF_WEEK]).isTrue()
        assertThat(migrated[PreferenceKey.TIMELINE_FONT_SCALE]).isEqualTo(120)
        assertThat(migrated[PreferenceKey.ACCESS_TOKEN]).isEqualTo("token")
        assertThat(migrated[PreferenceKey.BACKUP_TOKEN]).isTrue()
        assertThat(migrated[PreferenceKey.ANALYTICS_OPT_IN_PREF]).isFalse()

        // Migrated settings keys are cleaned up from SharedPreferences
        SETTINGS_KEYS_TO_MIGRATE.forEach { key ->
            assertThat(oldPrefs.contains(key)).isFalse()
        }

        // Only settings keys were written to DataStore; backup status keys remain untouched in SharedPreferences
        assertThat(migrated.asMap().keys.map { it.name }).containsExactlyElementsIn(SETTINGS_KEYS_TO_MIGRATE)
        assertThat(backupStatus.getDropboxEnabledAt()).isEqualTo(123L)
        assertThat(backupStatus.getLastDropboxSuccessAt()).isEqualTo(123L)
        assertThat(backupStatus.getLastManualExportAt()).isEqualTo(123L)
        assertThat(backupStatus.getLastUploadFailure()).isEqualTo(UploadFailure(UploadFailureType.NETWORK, 123L))
        assertThat(backupStatus.wasDropboxDisconnectedUnexpectedly()).isTrue()
    }
}
