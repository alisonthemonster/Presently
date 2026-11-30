package journal.gratitude.com.gratitudejournal.settings

import android.content.Context
import com.dropbox.core.oauth.DbxCredential
import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

interface PresentlySettings {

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

    fun getCurrentTheme(): String

    suspend fun setTheme(themeName: String)

    fun isBiometricsEnabled(): Boolean

    fun shouldLockApp(): Boolean

    fun setOnPauseTime()

    fun getFirstDayOfWeek(): Int

    fun shouldShowQuote(): Boolean

    fun getAutomaticBackupCadence(): BackupCadence

    fun getLocale(): String

    fun hasEnabledNotifications(): Boolean

    fun setNotificationsEnabled(enabled: Boolean)

    fun getNotificationTime(): LocalTime

    fun setNotificationTime(time: LocalTime)

    fun hasUserDisabledAlarmReminders(context: Context): Boolean

    fun hasSeenReminderOnboarding(): Boolean

    fun markReminderOnboardingSeen()

    fun clearReminderOnboardingSeen()

    fun hasRequestedNotificationPermission(): Boolean

    fun markNotificationPermissionRequested()

    fun getLinesPerEntryInTimeline(): Int

    fun shouldShowDayOfWeekInTimeline(): Boolean

    fun getTimelineFontScale(): Int

    fun getAccessToken(): DbxCredential?

    fun setAccessToken(newToken: DbxCredential)

    fun wasDropboxAuthInitiated(): Boolean

    fun markDropboxAuthAsCancelled()

    fun markDropboxAuthInitiated()

    fun clearAccessToken()

    fun isOptedIntoAnalytics(): Boolean
}

enum class BackupCadence(val index: Int, val string: String) {
    DAILY(0, "Daily"),
    WEEKLY(1, "Weekly"),
    EVERY_CHANGE(2, "Every change")
}
