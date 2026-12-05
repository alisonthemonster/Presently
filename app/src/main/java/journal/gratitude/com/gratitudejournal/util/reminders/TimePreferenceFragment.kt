package journal.gratitude.com.gratitudejournal.util.reminders

import android.content.Context
import android.view.View
import android.widget.TimePicker
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceDialogFragmentCompat
import dagger.hilt.android.EntryPointAccessors
import journal.gratitude.com.gratitudejournal.di.SettingsEntryPoint
import kotlinx.coroutines.launch
import java.time.LocalTime

class TimePreferenceFragment: PreferenceDialogFragmentCompat() {

    private var timePicker: TimePicker? = null

    override fun onCreateDialogView(context: Context): View {
        timePicker = TimePicker(context)
        return timePicker as TimePicker
    }

    override fun onBindDialogView(view: View) {
        super.onBindDialogView(view)

        timePicker?.setIs24HourView(false)
        val pref = preference as TimePreference
        timePicker?.hour = pref.hour
        timePicker?.minute = pref.minute
    }

    override fun onDialogClosed(positiveResult: Boolean) {
        if (positiveResult) {
            val pref = preference as TimePreference
            pref.hour = timePicker?.hour!!
            pref.minute = timePicker?.minute!!

            val time = LocalTime.of(pref.hour, pref.minute)
            val settings = EntryPointAccessors.fromApplication(
                requireContext(),
                SettingsEntryPoint::class.java
            ).settings

            if (pref.callChangeListener(time)) {
                val appContext = requireContext().applicationContext
                pref.persistStringValue(time.toString())
                // Launch on the parent SettingsFragment scope so dismissing the dialog doesn't cancel the write.
                (parentFragment?.lifecycleScope ?: lifecycleScope).launch {
                    settings.setNotificationTime(time)
                    NotificationScheduler().configureNotifications(appContext, settings)
                }
            }
        }
    }

}
