package journal.gratitude.com.gratitudejournal.settings

import android.content.Context
import com.dropbox.core.oauth.DbxCredential
import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

interface PresentlySettings {

    // Reactive Flows (for UI & ViewModels)

    val currentThemeFlow: Flow<String>

    val showQuoteFlow: Flow<Boolean>

    val linesPerEntryFlow: Flow<Int>

    val showDayOfWeekFlow: Flow<Boolean>

    val timelineFontScaleFlow: Flow<Int>

    val firstDayOfWeekFlow: Flow<Int>

    val biometricsEnabledFlow: Flow<Boolean>

    val notificationsEnabledFlow: Flow<Boolean>

    val notificationTimeFlow: Flow<LocalTime>

    val automaticBackupCadenceFlow: Flow<BackupCadence>

    val isOptedIntoAnalyticsFlow: Flow<Boolean>

    // Blocking reads (kept synchronous where needed immediately at startup/app-lock)

    fun getCurrentTheme(): String

    fun isBiometricsEnabled(): Boolean

    fun shouldLockApp(): Boolean

    // One-off reads (suspend)

    suspend fun getAutomaticBackupCadence(): BackupCadence

    suspend fun getLocale(): String

    suspend fun hasEnabledNotifications(): Boolean

    suspend fun getNotificationTime(): LocalTime

    suspend fun hasSeenReminderOnboarding(): Boolean

    suspend fun hasRequestedNotificationPermission(): Boolean

    suspend fun getAccessToken(): DbxCredential?

    suspend fun wasDropboxAuthInitiated(): Boolean

    suspend fun isOptedIntoAnalytics(): Boolean

    // Writes (suspend)

    suspend fun setTheme(themeName: String)

    suspend fun setOnPauseTime()

    suspend fun setNotificationsEnabled(enabled: Boolean)

    suspend fun setNotificationTime(time: LocalTime)

    suspend fun markReminderOnboardingSeen()

    suspend fun clearReminderOnboardingSeen()

    suspend fun markNotificationPermissionRequested()

    suspend fun setAccessToken(newToken: DbxCredential)

    suspend fun markDropboxAuthInitiated()

    suspend fun markDropboxAuthAsCancelled()

    suspend fun clearAccessToken()

    // Non-DataStore check (reads system AlarmManager rather than stored settings)

    fun hasUserDisabledAlarmReminders(context: Context): Boolean
}

enum class BackupCadence(val index: Int, val string: String) {
    DAILY(0, "Daily"),
    WEEKLY(1, "Weekly"),
    EVERY_CHANGE(2, "Every change")
}