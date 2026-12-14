package journal.gratitude.com.gratitudejournal.util.backups

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import journal.gratitude.com.gratitudejournal.settings.BackupCadence
import journal.gratitude.com.gratitudejournal.settings.PresentlySettings
import journal.gratitude.com.gratitudejournal.util.backups.dropbox.DropboxUploader.Companion.PRESENTLY_BACKUP
import java.util.concurrent.TimeUnit

/**
 * Single source of truth for how Dropbox backup work is scheduled, so the daily, weekly and
 * every-change requests cannot drift apart. Uploads wait for a network and, when
 * [RealUploader] asks for a retry, back off exponentially.
 */
object BackupWorkRequests {
    const val BACKOFF_DELAY_SECONDS = 30L
    const val ONE_TIME_WORK_NAME = "PRESENTLY_BACKUP_ONE_TIME"
    const val PERIODIC_WORK_NAME = "PRESENTLY_BACKUP_PERIODIC"

    val constraints: Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun periodic(repeatIntervalDays: Long): PeriodicWorkRequest =
        PeriodicWorkRequestBuilder<UploadToCloudWorker>(repeatIntervalDays, TimeUnit.DAYS)
            .addTag(PRESENTLY_BACKUP)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
            .build()

    fun oneTime(): OneTimeWorkRequest =
        OneTimeWorkRequestBuilder<UploadToCloudWorker>()
            .addTag(PRESENTLY_BACKUP)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_DELAY_SECONDS, TimeUnit.SECONDS)
            .build()

    /**
     * Enqueues an every-change upload. Several saves while offline would otherwise queue several
     * identical full-journal uploads; REPLACE keeps one, started fresh so it exports the latest entries.
     */
    fun enqueueOneTime(workManager: WorkManager) {
        workManager.enqueueUniqueWork(ONE_TIME_WORK_NAME, ExistingWorkPolicy.REPLACE, oneTime())
    }

    /** Schedules backups for a newly chosen cadence. Callers cancel the previous cadence's work first. */
    fun schedule(workManager: WorkManager, cadence: BackupCadence) {
        when (cadence) {
            BackupCadence.DAILY -> enqueuePeriodic(workManager, 1)
            BackupCadence.WEEKLY -> enqueuePeriodic(workManager, 7)
            //every change so do an upload now
            BackupCadence.EVERY_CHANGE -> enqueueOneTime(workManager)
        }
    }

    /**
     * Run at app start. WorkManager persists a request's constraints and backoff, so periodic work
     * queued by an older version keeps its old settings until it is re-enqueued.
     *
     * Blocks on WorkManager's database; call off the main thread.
     */
    fun refreshPeriodic(workManager: WorkManager, settings: PresentlySettings) {
        if (settings.getAccessToken() == null) return
        val cadence = settings.getAutomaticBackupCadence()
        if (cadence == BackupCadence.EVERY_CHANGE) return

        val hasUniqueWork = workManager.getWorkInfosForUniqueWork(PERIODIC_WORK_NAME).get()
            .any { !it.state.isFinished }
        //older versions enqueued under the tag only, which UPDATE cannot find
        if (!hasUniqueWork) workManager.cancelAllWorkByTag(PRESENTLY_BACKUP)

        schedule(workManager, cadence)
    }

    //UPDATE keeps the existing schedule, so re-enqueueing on every launch triggers no extra upload
    private fun enqueuePeriodic(workManager: WorkManager, repeatIntervalDays: Long) {
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodic(repeatIntervalDays)
        )
    }
}
