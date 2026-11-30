package journal.gratitude.com.gratitudejournal.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.dropbox.core.oauth.DbxCredential
import com.google.common.truth.Truth.assertThat
import journal.gratitude.com.gratitudejournal.logging.AnalyticsLogger
import journal.gratitude.com.gratitudejournal.logging.DROPBOX_AUTH_QUIT
import journal.gratitude.com.gratitudejournal.logging.DROPBOX_AUTH_SUCCESS
import journal.gratitude.com.gratitudejournal.settings.model.PreferenceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalTime
import java.util.Calendar
import java.util.Date

class PresentlySettingsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var recordSelectEventWasCalled = false
    private var recordEventWasCalled = false
    private var recordedEvent = ""
    private var content = ""
    private var contentType = ""
    private var analyticsIsOptedIn = true

    private val fakeAnalyticsLogger = object : AnalyticsLogger {
        override fun recordEvent(event: String) {
            recordEventWasCalled = true
            recordedEvent = event
        }

        override fun recordEvent(event: String, details: Map<String, Any>) {}

        override fun recordSelectEvent(selectedContent: String, selectedContentType: String) {
            recordSelectEventWasCalled = true
            content = selectedContent
            contentType = selectedContentType
        }

        override fun recordEntryAdded(numEntries: Int) {}
        override fun recordView(viewName: String) {}
        override fun optOutOfAnalytics() {
            analyticsIsOptedIn = false
        }
        override fun setUserProperty(name: String, value: String) = Unit
        override fun optIntoAnalytics() {
            analyticsIsOptedIn = true
        }
    }

    private fun createSettings(
        block: (suspend (androidx.datastore.preferences.core.MutablePreferences) -> Unit)? = null
    ): RealPresentlySettings {
        val testFile = tempFolder.newFile("test_settings_${System.nanoTime()}.preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(Dispatchers.Unconfined + Job()),
            produceFile = { testFile }
        )
        if (block != null) {
            runBlocking {
                dataStore.edit { block(it) }
            }
        }
        return RealPresentlySettings(dataStore, fakeAnalyticsLogger)
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN getCurrentTheme is called THEN current theme is returned`() {
        val expected = "currTheme"
        val settings = createSettings { it[PreferenceKey.THEME_PREF] = expected }
        val actual = settings.getCurrentTheme()
        assertThat(actual).isEqualTo(expected)
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN setTheme is called THEN theme is updated and flow emits`() = runTest {
        val expected = "newTheme"
        val settings = createSettings()
        settings.setTheme(expected)

        assertThat(settings.getCurrentTheme()).isEqualTo(expected)
        assertThat(settings.currentThemeFlow.first()).isEqualTo(expected)
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN setTheme is called THEN analytics event is logged`() = runTest {
        content = ""
        val settings = createSettings()
        settings.setTheme("newTheme")

        assertThat(recordSelectEventWasCalled).isTrue()
        assertThat(content).isEqualTo("newTheme")
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN isBiometricsEnabled is called THEN value is returned`() {
        val settings = createSettings { it[PreferenceKey.FINGERPRINT] = true }
        assertThat(settings.isBiometricsEnabled()).isTrue()
    }

    @Test
    fun `GIVEN RealPresentlySettings with more than 5 minutes WHEN shouldLockApp is called THEN return true`() {
        val fiveMinutesInThePast = Date(System.currentTimeMillis() - 360000).time
        val settings = createSettings { it[PreferenceKey.ON_PAUSE_TIME] = fiveMinutesInThePast }
        assertThat(settings.shouldLockApp()).isTrue()
    }

    @Test
    fun `GIVEN RealPresentlySettings with less than 5 minutes WHEN shouldLockApp is called THEN return false`() {
        val now = Date(System.currentTimeMillis()).time
        val settings = createSettings { it[PreferenceKey.ON_PAUSE_TIME] = now }
        assertThat(settings.shouldLockApp()).isFalse()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN setOnPauseTime is called THEN time is updated`() {
        val settings = createSettings()
        settings.setOnPauseTime()
        Thread.sleep(50)
        assertThat(settings.shouldLockApp()).isFalse()
    }

    @Test
    fun `GIVEN RealPresentlySettings and saturday is first day of week WHEN getFirstDayOfWeek is called THEN Calendar SATURDAY is returned`() {
        val settings = createSettings { it[PreferenceKey.FIRST_DAY_OF_WEEK] = "0" }
        assertThat(settings.getFirstDayOfWeek()).isEqualTo(Calendar.SATURDAY)
    }

    @Test
    fun `GIVEN RealPresentlySettings and sunday is first day of week WHEN getFirstDayOfWeek is called THEN Calendar SUNDAY is returned`() {
        val settings = createSettings { it[PreferenceKey.FIRST_DAY_OF_WEEK] = "1" }
        assertThat(settings.getFirstDayOfWeek()).isEqualTo(Calendar.SUNDAY)
    }

    @Test
    fun `GIVEN RealPresentlySettings and monday is first day of week WHEN getFirstDayOfWeek is called THEN Calendar MONDAY is returned`() {
        val settings = createSettings { it[PreferenceKey.FIRST_DAY_OF_WEEK] = "2" }
        assertThat(settings.getFirstDayOfWeek()).isEqualTo(Calendar.MONDAY)
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN shouldShowQuote is called THEN value is returned`() {
        val settings = createSettings { it[PreferenceKey.SHOW_QUOTE] = false }
        assertThat(settings.shouldShowQuote()).isFalse()
    }

    @Test
    fun `GIVEN RealPresentlySettings and daily cadence WHEN getAutomaticBackupCadence is called THEN DAILY is returned`() {
        val settings = createSettings { it[PreferenceKey.BACKUP_CADENCE] = "0" }
        assertThat(settings.getAutomaticBackupCadence()).isEqualTo(BackupCadence.DAILY)
    }

    @Test
    fun `GIVEN RealPresentlySettings and weekly cadence WHEN getAutomaticBackupCadence is called THEN WEEKLY is returned`() {
        val settings = createSettings { it[PreferenceKey.BACKUP_CADENCE] = "1" }
        assertThat(settings.getAutomaticBackupCadence()).isEqualTo(BackupCadence.WEEKLY)
    }

    @Test
    fun `GIVEN RealPresentlySettings and every change cadence WHEN getAutomaticBackupCadence is called THEN EVERY_CHANGE is returned`() {
        val settings = createSettings { it[PreferenceKey.BACKUP_CADENCE] = "2" }
        assertThat(settings.getAutomaticBackupCadence()).isEqualTo(BackupCadence.EVERY_CHANGE)
    }

    @Test
    fun `GIVEN RealPresentlySettings and a valid language pref WHEN getLocale is called THEN that locale is returned`() {
        val expected = "zh-HK"
        val settings = createSettings { it[PreferenceKey.APP_LANGUAGE] = expected }
        assertThat(settings.getLocale()).isEqualTo(expected)
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN hasEnabledNotifications is called THEN value is returned`() {
        val settings = createSettings { it[PreferenceKey.NOTIFS] = true }
        assertThat(settings.hasEnabledNotifications()).isTrue()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN setNotificationsEnabled is called THEN value is updated`() {
        val settings = createSettings()
        settings.setNotificationsEnabled(true)
        Thread.sleep(50)
        assertThat(settings.hasEnabledNotifications()).isTrue()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN getNotificationTime is called THEN time is returned`() {
        val settings = createSettings { it[PreferenceKey.NOTIF_PREF_TIME] = "09:00" }
        assertThat(settings.getNotificationTime()).isEqualTo(LocalTime.of(9, 0))
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN setNotificationTime is called THEN time is updated`() {
        val settings = createSettings()
        val time = LocalTime.of(6, 15)
        settings.setNotificationTime(time)
        Thread.sleep(50)
        assertThat(settings.getNotificationTime()).isEqualTo(time)
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN hasSeenReminderOnboarding is called THEN value is returned`() {
        val settings = createSettings { it[PreferenceKey.REMINDER_ONBOARDING_SEEN] = true }
        assertThat(settings.hasSeenReminderOnboarding()).isTrue()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN markReminderOnboardingSeen is called THEN value is set to true`() {
        val settings = createSettings()
        settings.markReminderOnboardingSeen()
        Thread.sleep(50)
        assertThat(settings.hasSeenReminderOnboarding()).isTrue()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN clearReminderOnboardingSeen is called THEN value is false`() {
        val settings = createSettings { it[PreferenceKey.REMINDER_ONBOARDING_SEEN] = true }
        settings.clearReminderOnboardingSeen()
        Thread.sleep(50)
        assertThat(settings.hasSeenReminderOnboarding()).isFalse()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN hasRequestedNotificationPermission is called THEN value is returned`() {
        val settings = createSettings { it[PreferenceKey.NOTIFICATION_PERMISSION_REQUESTED] = true }
        assertThat(settings.hasRequestedNotificationPermission()).isTrue()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN markNotificationPermissionRequested is called THEN value is true`() {
        val settings = createSettings()
        settings.markNotificationPermissionRequested()
        Thread.sleep(50)
        assertThat(settings.hasRequestedNotificationPermission()).isTrue()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN getLinesPerEntryInTimeline is called THEN lines count is returned`() {
        val settings = createSettings { it[PreferenceKey.LINES_PER_ENTRY_IN_TIMELINE] = 5 }
        assertThat(settings.getLinesPerEntryInTimeline()).isEqualTo(5)
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN shouldShowDayOfWeekInTimeline is called THEN value is returned`() {
        val settings = createSettings { it[PreferenceKey.DAY_OF_WEEK] = true }
        assertThat(settings.shouldShowDayOfWeekInTimeline()).isTrue()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN getTimelineFontScale is called THEN scale is returned`() {
        val settings = createSettings { it[PreferenceKey.TIMELINE_FONT_SCALE] = 110 }
        assertThat(settings.getTimelineFontScale()).isEqualTo(110)
    }

    @Test
    fun `GIVEN RealPresentlySettings and no token WHEN getAccessToken is called THEN null is returned`() {
        val settings = createSettings()
        assertThat(settings.getAccessToken()).isNull()
    }

    @Test
    fun `GIVEN RealPresentlySettings AND a user that attempted to auth with Dropbox WHEN getAccessToken is called THEN null is returned`() {
        val settings = createSettings { it[PreferenceKey.ACCESS_TOKEN] = "attempted" }
        assertThat(settings.getAccessToken()).isNull()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN setAccessToken is called THEN token is saved and analytics logged`() {
        val credential = DbxCredential("newToken")
        val settings = createSettings()
        settings.setAccessToken(credential)
        Thread.sleep(50)

        assertThat(settings.getAccessToken()?.toString()).isEqualTo(credential.toString())
        assertThat(recordEventWasCalled).isTrue()
        assertThat(recordedEvent).isEqualTo(DROPBOX_AUTH_SUCCESS)
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN markDropboxAuthInitiated is called THEN token is set to attempted`() {
        val settings = createSettings()
        settings.markDropboxAuthInitiated()
        Thread.sleep(50)
        assertThat(settings.wasDropboxAuthInitiated()).isTrue()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN markDropboxAuthAsCancelled is called THEN token is cleared and analytics logged`() {
        val settings = createSettings {
            it[PreferenceKey.ACCESS_TOKEN] = "attempted"
            it[PreferenceKey.BACKUP_TOKEN] = true
        }
        settings.markDropboxAuthAsCancelled()
        Thread.sleep(50)

        assertThat(settings.wasDropboxAuthInitiated()).isFalse()
        assertThat(recordEventWasCalled).isTrue()
        assertThat(recordedEvent).isEqualTo(DROPBOX_AUTH_QUIT)
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN clearAccessToken is called THEN token is removed`() {
        val settings = createSettings { it[PreferenceKey.ACCESS_TOKEN] = "someToken" }
        settings.clearAccessToken()
        Thread.sleep(50)
        assertThat(settings.getAccessToken()).isNull()
    }

    @Test
    fun `GIVEN RealPresentlySettings WHEN isOptedIntoAnalytics is called THEN value is returned`() {
        val settings = createSettings { it[PreferenceKey.ANALYTICS_OPT_IN_PREF] = false }
        assertThat(settings.isOptedIntoAnalytics()).isFalse()
    }
}
