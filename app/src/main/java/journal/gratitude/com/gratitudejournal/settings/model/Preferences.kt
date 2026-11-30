package journal.gratitude.com.gratitudejournal.settings.model

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

const val BACKUP_TOKEN = "dropbox_pref"
const val ACCESS_TOKEN = "access-token"
const val BACKUP_CADENCE = "dropbox_cadence"
const val FINGERPRINT = "fingerprint_lock"
const val NOTIFS_CATEGORY = "key_notifs_category"
const val NOTIFS = "notif_parent"
const val NOTIF_PREF_TIME = "pref_time"
const val EXACT_ALARMS = "exact_alarms"
const val NOTIFICATION_TROUBLESHOOTER = "notification_troubleshooter"
const val REMINDER_ONBOARDING_SEEN = "reminder_onboarding_seen"
const val NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested"
const val THEME_PREF = "current_theme"
const val SHOW_QUOTE = "show_quote"
const val LINES_PER_ENTRY_IN_TIMELINE = "lines_per_entry_in_timeline"
const val TIMELINE_FONT_SCALE = "timeline_font_scale"
const val FIRST_DAY_OF_WEEK = "first_day_of_week"
const val APP_LANGUAGE = "app_language"
const val DAY_OF_WEEK = "day_of_week"
const val NO_LANG_PREF = "no_language_selected"
const val ON_PAUSE_TIME = "last_destroy_time"
const val VERSION_PREF = "version"
const val ONE_TIME_EXPORT_PREF = "one_time_export"
const val IMPORT_PREF = "import_entries"
const val ERASE_ALL_PREF = "erase_all_entries"
const val ANALYTICS_OPT_IN_PREF = "analytics_opt_out"

object PreferenceKey {
    val THEME_PREF = stringPreferencesKey("current_theme")
    val FINGERPRINT = booleanPreferencesKey("fingerprint_lock")
    val ON_PAUSE_TIME = longPreferencesKey("last_destroy_time")
    val FIRST_DAY_OF_WEEK = stringPreferencesKey("first_day_of_week")
    val SHOW_QUOTE = booleanPreferencesKey("show_quote")
    val BACKUP_CADENCE = stringPreferencesKey("dropbox_cadence")
    val APP_LANGUAGE = stringPreferencesKey("app_language")
    val NOTIFS = booleanPreferencesKey("notif_parent")
    val NOTIF_PREF_TIME = stringPreferencesKey("pref_time")
    val REMINDER_ONBOARDING_SEEN = booleanPreferencesKey("reminder_onboarding_seen")
    val NOTIFICATION_PERMISSION_REQUESTED =
        booleanPreferencesKey("notification_permission_requested")
    val LINES_PER_ENTRY_IN_TIMELINE = intPreferencesKey("lines_per_entry_in_timeline")
    val DAY_OF_WEEK = booleanPreferencesKey("day_of_week")
    val TIMELINE_FONT_SCALE = intPreferencesKey("timeline_font_scale")
    val ACCESS_TOKEN = stringPreferencesKey("access-token")
    val BACKUP_TOKEN = booleanPreferencesKey("dropbox_pref")
    val ANALYTICS_OPT_IN_PREF = booleanPreferencesKey("analytics_opt_out")
}

/**
 * Set of legacy SharedPreferences keys that belong to [journal.gratitude.com.gratitudejournal.settings.PresentlySettings].
 * Passing these to [androidx.datastore.preferences.SharedPreferencesMigration] ensures that only
 * user-facing settings are migrated and cleaned up, leaving other stores like [journal.gratitude.com.gratitudejournal.settings.RealBackupStatusStore] untouched.
 */
val SETTINGS_KEYS_TO_MIGRATE = setOf(
    THEME_PREF,
    FINGERPRINT,
    ON_PAUSE_TIME,
    FIRST_DAY_OF_WEEK,
    SHOW_QUOTE,
    BACKUP_CADENCE,
    APP_LANGUAGE,
    NOTIFS,
    NOTIF_PREF_TIME,
    REMINDER_ONBOARDING_SEEN,
    NOTIFICATION_PERMISSION_REQUESTED,
    LINES_PER_ENTRY_IN_TIMELINE,
    DAY_OF_WEEK,
    TIMELINE_FONT_SCALE,
    ACCESS_TOKEN,
    BACKUP_TOKEN,
    ANALYTICS_OPT_IN_PREF
)
