package journal.gratitude.com.gratitudejournal.ui

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.dropbox.core.oauth.DbxCredential
import journal.gratitude.com.gratitudejournal.settings.BackupCadence
import journal.gratitude.com.gratitudejournal.settings.PresentlySettings
import journal.gratitude.com.gratitudejournal.settings.wiring.PresentlySettingsModule
import dagger.Binds
import dagger.Module
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalTime
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * PresentlySettings and DataStore bindings to use in instrumented tests.
 *
 * Hilt will inject [FakePresentlySettings] and an in-memory [FakeDataStore]
 * instead of the production implementations from [PresentlySettingsModule].
 */
@Module
@TestInstallIn(
    components = [SingletonComponent::class],
    replaces = [PresentlySettingsModule::class]
)
abstract class FakeSettingsModule {
    @Singleton
    @Binds
    abstract fun bindSettings(repo: FakePresentlySettings): PresentlySettings

    @Singleton
    @Binds
    abstract fun bindDataStore(fakeDataStore: FakeDataStore): DataStore<Preferences>
}

@Singleton
class FakeDataStore @Inject constructor() : DataStore<Preferences> {
    private val mutex = Mutex()
    private val preferencesFlow = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> = preferencesFlow

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        return mutex.withLock {
            val updated = transform(preferencesFlow.value)
            preferencesFlow.value = updated
            updated
        }
    }
}

@Singleton
class FakePresentlySettings @Inject constructor(): PresentlySettings {
    var notificationsEnabledValue = false
    var notificationTimeValue: LocalTime = LocalTime.parse("21:00")
    var reminderOnboardingSeenValue = false
    var notificationPermissionRequestedValue = false
    var accessTokenValue: DbxCredential? = null
    var cadenceValue = BackupCadence.DAILY

    val themeFlow = MutableStateFlow("Original")
    override val currentThemeFlow: Flow<String> = themeFlow

    val showQuoteMutableFlow = MutableStateFlow(true)
    override val showQuoteFlow: Flow<Boolean> = showQuoteMutableFlow

    val linesPerEntryMutableFlow = MutableStateFlow(10)
    override val linesPerEntryFlow: Flow<Int> = linesPerEntryMutableFlow

    val showDayOfWeekMutableFlow = MutableStateFlow(false)
    override val showDayOfWeekFlow: Flow<Boolean> = showDayOfWeekMutableFlow

    val timelineFontScaleMutableFlow = MutableStateFlow(100)
    override val timelineFontScaleFlow: Flow<Int> = timelineFontScaleMutableFlow

    val firstDayOfWeekMutableFlow = MutableStateFlow(Calendar.MONDAY)
    override val firstDayOfWeekFlow: Flow<Int> = firstDayOfWeekMutableFlow

    val biometricsEnabledMutableFlow = MutableStateFlow(false)
    override val biometricsEnabledFlow: Flow<Boolean> = biometricsEnabledMutableFlow

    val notificationsEnabledMutableFlow = MutableStateFlow(false)
    override val notificationsEnabledFlow: Flow<Boolean> = notificationsEnabledMutableFlow

    val notificationTimeMutableFlow = MutableStateFlow(LocalTime.parse("21:00"))
    override val notificationTimeFlow: Flow<LocalTime> = notificationTimeMutableFlow

    val automaticBackupCadenceMutableFlow = MutableStateFlow(BackupCadence.DAILY)
    override val automaticBackupCadenceFlow: Flow<BackupCadence> = automaticBackupCadenceMutableFlow

    val isOptedIntoAnalyticsMutableFlow = MutableStateFlow(true)
    override val isOptedIntoAnalyticsFlow: Flow<Boolean> = isOptedIntoAnalyticsMutableFlow

    override fun getCurrentTheme(): String {
        return "Original"
    }

    override suspend fun setTheme(themeName: String) {}

    override fun isBiometricsEnabled(): Boolean {
        return false
    }

    override fun shouldLockApp(): Boolean {
        return false
    }

    override fun setOnPauseTime() {}

    override fun getFirstDayOfWeek(): Int {
        return Calendar.MONDAY
    }

    override fun shouldShowQuote(): Boolean {
        return true
    }

    override fun getAutomaticBackupCadence(): BackupCadence {
        return cadenceValue
    }

    override fun getLocale(): String {
        return "en-US"
    }

    override fun hasEnabledNotifications(): Boolean {
        return notificationsEnabledValue
    }

    override fun setNotificationsEnabled(enabled: Boolean) {
        notificationsEnabledValue = enabled
    }

    override fun getNotificationTime(): LocalTime {
        return notificationTimeValue
    }

    override fun setNotificationTime(time: LocalTime) {
        notificationTimeValue = time
    }

    override fun hasUserDisabledAlarmReminders(context: Context): Boolean {
        return false
    }

    override fun hasSeenReminderOnboarding(): Boolean {
        return reminderOnboardingSeenValue
    }

    override fun markReminderOnboardingSeen() {
        reminderOnboardingSeenValue = true
    }

    override fun clearReminderOnboardingSeen() {
        reminderOnboardingSeenValue = false
    }

    override fun hasRequestedNotificationPermission(): Boolean {
        return notificationPermissionRequestedValue
    }

    override fun markNotificationPermissionRequested() {
        notificationPermissionRequestedValue = true
    }

    override fun getLinesPerEntryInTimeline(): Int {
        return 10
    }

    override fun shouldShowDayOfWeekInTimeline(): Boolean {
        return false
    }

    override fun getTimelineFontScale(): Int {
        return 100
    }

    override fun getAccessToken(): DbxCredential? {
        return accessTokenValue
    }

    override fun setAccessToken(newToken: DbxCredential) {}

    override fun wasDropboxAuthInitiated(): Boolean = false

    override fun markDropboxAuthAsCancelled() {}

    override fun markDropboxAuthInitiated() {}

    override fun clearAccessToken() { }

    override fun isOptedIntoAnalytics(): Boolean = true
}
