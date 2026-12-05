package journal.gratitude.com.gratitudejournal.reminders.onboarding.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import journal.gratitude.com.gratitudejournal.settings.PresentlySettings
import journal.gratitude.com.gratitudejournal.util.reminders.NotificationScheduler
import java.time.LocalTime
import javax.inject.Inject

class ReminderOnboardingRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: PresentlySettings
) {

    suspend fun getNotificationTime(): LocalTime {
        return settings.getNotificationTime()
    }

    suspend fun setNotificationTime(time: LocalTime) {
        settings.setNotificationTime(time)
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        settings.setNotificationsEnabled(enabled)
    }

    suspend fun hasSeenReminderOnboarding(): Boolean {
        return settings.hasSeenReminderOnboarding()
    }

    suspend fun markReminderOnboardingSeen() {
        settings.markReminderOnboardingSeen()
    }

    suspend fun clearReminderOnboardingSeen() {
        settings.clearReminderOnboardingSeen()
    }

    suspend fun enableAndScheduleReminders() {
        settings.setNotificationsEnabled(true)
        NotificationScheduler().configureNotifications(context, settings)
    }
}
