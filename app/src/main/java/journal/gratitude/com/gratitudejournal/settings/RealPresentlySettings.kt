package journal.gratitude.com.gratitudejournal.settings

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.core.IOException
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.dropbox.core.oauth.DbxCredential
import journal.gratitude.com.gratitudejournal.logging.AnalyticsLogger
import journal.gratitude.com.gratitudejournal.logging.DROPBOX_AUTH_QUIT
import journal.gratitude.com.gratitudejournal.logging.DROPBOX_AUTH_SUCCESS
import journal.gratitude.com.gratitudejournal.logging.updateDropboxBackupProperty
import journal.gratitude.com.gratitudejournal.settings.model.NO_LANG_PREF
import journal.gratitude.com.gratitudejournal.settings.model.PreferenceKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import java.time.LocalTime
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/**
 * Jetpack DataStore-backed implementation of [PresentlySettings].
 * Exposes reactive [Flow]s and suspend/blocking accessors over the injected [DataStore].
 */
class RealPresentlySettings @Inject constructor(
    private val datastorePref: DataStore<Preferences>,
    private val analytics: AnalyticsLogger
) : PresentlySettings {

    private val preferencesFlow: Flow<Preferences> = datastorePref.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }

    // Reactive Flows (for UI & ViewModels)

    override val currentThemeFlow: Flow<String> = preferencesFlow.map { pref ->
        pref[PreferenceKey.THEME_PREF] ?: "original"
    }

    override val showQuoteFlow: Flow<Boolean> = preferencesFlow.map { pref ->
        pref[PreferenceKey.SHOW_QUOTE] ?: true
    }

    override val linesPerEntryFlow: Flow<Int> = preferencesFlow.map { pref ->
        pref[PreferenceKey.LINES_PER_ENTRY_IN_TIMELINE] ?: 10
    }

    override val showDayOfWeekFlow: Flow<Boolean> = preferencesFlow.map { pref ->
        pref[PreferenceKey.DAY_OF_WEEK] ?: false
    }

    override val timelineFontScaleFlow: Flow<Int> = preferencesFlow.map { pref ->
        pref[PreferenceKey.TIMELINE_FONT_SCALE] ?: 100
    }

    override val firstDayOfWeekFlow: Flow<Int> = preferencesFlow.map { pref ->
        when (pref[PreferenceKey.FIRST_DAY_OF_WEEK] ?: "monday") {
            "0" -> Calendar.SATURDAY
            "1" -> Calendar.SUNDAY
            else -> Calendar.MONDAY
        }
    }

    override val biometricsEnabledFlow: Flow<Boolean> = preferencesFlow.map { pref ->
        pref[PreferenceKey.FINGERPRINT] ?: false
    }

    override val notificationsEnabledFlow: Flow<Boolean> = preferencesFlow.map { pref ->
        pref[PreferenceKey.NOTIFS] ?: false
    }

    override val notificationTimeFlow: Flow<LocalTime> = preferencesFlow.map { pref ->
        val prefTime = pref[PreferenceKey.NOTIF_PREF_TIME] ?: "21:00"
        LocalTime.parse(prefTime)
    }

    override val automaticBackupCadenceFlow: Flow<BackupCadence> = preferencesFlow.map { pref ->
        when (pref[PreferenceKey.BACKUP_CADENCE] ?: "0") {
            "0" -> BackupCadence.DAILY
            "1" -> BackupCadence.WEEKLY
            else -> BackupCadence.EVERY_CHANGE
        }
    }

    override val isOptedIntoAnalyticsFlow: Flow<Boolean> = preferencesFlow.map { pref ->
        pref[PreferenceKey.ANALYTICS_OPT_IN_PREF] ?: true
    }

    // Blocking reads (kept synchronous where needed immediately at startup/app-lock)

    override fun getCurrentTheme(): String = runBlocking {
        currentThemeFlow.first()
    }

    override fun isBiometricsEnabled(): Boolean = runBlocking {
        biometricsEnabledFlow.first()
    }

    override fun shouldLockApp(): Boolean {
        val lastDestroyTime = runBlocking {
            preferencesFlow.first()[PreferenceKey.ON_PAUSE_TIME] ?: -1L
        }
        val currentTime = Date(System.currentTimeMillis()).time
        val diff = currentTime - lastDestroyTime
        // if more than 5 minutes (300000ms) have passed since last destroy, lock out user
        return diff > 300000L
    }

    // One-off reads (suspend)

    override suspend fun getAutomaticBackupCadence(): BackupCadence =
        automaticBackupCadenceFlow.first()

    override suspend fun getLocale(): String {
        val languagePref = preferencesFlow.first()[PreferenceKey.APP_LANGUAGE] ?: NO_LANG_PREF
        return if (languagePref == NO_LANG_PREF) {
            getDeviceLanguage()
        } else {
            languagePref
        }
    }

    override suspend fun hasEnabledNotifications(): Boolean =
        notificationsEnabledFlow.first()

    override suspend fun getNotificationTime(): LocalTime =
        notificationTimeFlow.first()

    override suspend fun hasSeenReminderOnboarding(): Boolean =
        preferencesFlow.first()[PreferenceKey.REMINDER_ONBOARDING_SEEN] ?: false

    override suspend fun hasRequestedNotificationPermission(): Boolean =
        preferencesFlow.first()[PreferenceKey.NOTIFICATION_PERMISSION_REQUESTED] ?: false

    override suspend fun getAccessToken(): DbxCredential? {
        val serializedToken = preferencesFlow.first()[PreferenceKey.ACCESS_TOKEN]
        return when {
            serializedToken == "attempted" -> null
            serializedToken == null -> null
            serializedToken.contains("{") -> {
                // this user has a refresh token
                DbxCredential.Reader.readFully(serializedToken)
            }
            else -> {
                // this user has a long-lived access token
                DbxCredential(serializedToken)
            }
        }
    }

    override suspend fun wasDropboxAuthInitiated(): Boolean {
        val token = preferencesFlow.first()[PreferenceKey.ACCESS_TOKEN] ?: return false
        return token == "attempted"
    }

    override suspend fun isOptedIntoAnalytics(): Boolean =
        isOptedIntoAnalyticsFlow.first()

    // Writes (suspend)

    override suspend fun setTheme(themeName: String) {
        datastorePref.edit { preferences ->
            preferences[PreferenceKey.THEME_PREF] = themeName
        }
        analytics.recordSelectEvent(themeName, "theme")
    }

    override suspend fun setOnPauseTime() {
        val date = Date(System.currentTimeMillis())
        datastorePref.edit { preferences ->
            preferences[PreferenceKey.ON_PAUSE_TIME] = date.time
        }
    }

    override suspend fun setNotificationsEnabled(enabled: Boolean) {
        datastorePref.edit { preferences ->
            preferences[PreferenceKey.NOTIFS] = enabled
        }
    }

    override suspend fun setNotificationTime(time: LocalTime) {
        datastorePref.edit { preferences ->
            preferences[PreferenceKey.NOTIF_PREF_TIME] = time.toString()
        }
    }

    override suspend fun markReminderOnboardingSeen() {
        datastorePref.edit { preferences ->
            preferences[PreferenceKey.REMINDER_ONBOARDING_SEEN] = true
        }
    }

    override suspend fun clearReminderOnboardingSeen() {
        datastorePref.edit { preferences ->
            preferences.remove(PreferenceKey.REMINDER_ONBOARDING_SEEN)
        }
    }

    override suspend fun markNotificationPermissionRequested() {
        datastorePref.edit { preferences ->
            preferences[PreferenceKey.NOTIFICATION_PERMISSION_REQUESTED] = true
        }
    }

    override suspend fun setAccessToken(newToken: DbxCredential) {
        analytics.recordEvent(DROPBOX_AUTH_SUCCESS)
        datastorePref.edit { preferences ->
            preferences[PreferenceKey.ACCESS_TOKEN] = newToken.toString()
        }
        analytics.updateDropboxBackupProperty(this)
    }

    override suspend fun markDropboxAuthInitiated() {
        datastorePref.edit { preferences ->
            preferences[PreferenceKey.ACCESS_TOKEN] = "attempted"
        }
    }

    override suspend fun markDropboxAuthAsCancelled() {
        datastorePref.edit { preferences ->
            preferences[PreferenceKey.BACKUP_TOKEN] = false // reset the switch preference
            preferences.remove(PreferenceKey.ACCESS_TOKEN)
        }
        analytics.recordEvent(DROPBOX_AUTH_QUIT)
        analytics.updateDropboxBackupProperty(this)
    }

    override suspend fun clearAccessToken() {
        datastorePref.edit { preferences ->
            preferences.remove(PreferenceKey.ACCESS_TOKEN)
            preferences[PreferenceKey.BACKUP_TOKEN] = false
        }
        analytics.updateDropboxBackupProperty(this)
    }

    // Non-DataStore check (reads system AlarmManager rather than stored settings)

    override fun hasUserDisabledAlarmReminders(context: Context): Boolean {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // the user is on 12+ so we have to check if we still have permission
            !alarmManager.canScheduleExactAlarms()
        } else {
            // a pre 12 user cannot disable exact alarms
            false
        }
    }

    private fun getDeviceLanguage(): String {
        return Locale.getDefault().toLanguageTag()
    }
}