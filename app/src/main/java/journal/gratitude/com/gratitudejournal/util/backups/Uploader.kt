package journal.gratitude.com.gratitudejournal.util.backups

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.ListenableWorker
import journal.gratitude.com.gratitudejournal.coroutine_utils.AppCoroutineDispatchers
import journal.gratitude.com.gratitudejournal.logging.AnalyticsLogger
import journal.gratitude.com.gratitudejournal.logging.CrashReporter
import journal.gratitude.com.gratitudejournal.settings.BackupStatusStore
import journal.gratitude.com.gratitudejournal.settings.PresentlySettings
import journal.gratitude.com.gratitudejournal.ContainerActivity
import journal.gratitude.com.gratitudejournal.R
import journal.gratitude.com.gratitudejournal.model.*
import journal.gratitude.com.gratitudejournal.repository.EntryRepository
import journal.gratitude.com.gratitudejournal.ui.security.AppLockFragment.Companion.SETTINGS_SCREEN
import journal.gratitude.com.gratitudejournal.util.backups.dropbox.CloudProvider
import journal.gratitude.com.gratitudejournal.util.backups.dropbox.DropboxUploader
import journal.gratitude.com.gratitudejournal.util.backups.status.UploadFailureClassifier
import journal.gratitude.com.gratitudejournal.util.backups.status.UploadFailureType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileWriter
import javax.inject.Inject

/**
 * A class that will handle the backup upload to the cloud. It also handles any errors that
 * the cloud provider may return.
 *
 */
class RealUploader @Inject constructor(
    private val dispatchers: AppCoroutineDispatchers,
    private val repository: EntryRepository,
    private val cloudProvider: CloudProvider,
    private val crashReporter: CrashReporter,
    private val settings: PresentlySettings,
    private val backupStatusStore: BackupStatusStore,
    private val analytics: AnalyticsLogger
) : Uploader {
    override suspend fun uploadEntries(appContext: Context, runAttemptCount: Int): ListenableWorker.Result {
        //users connected before backup status existed get a baseline on their first run
        backupStatusStore.seedDropboxBaselineIfMissing()

        //lets analytics tell "never ran" apart from "ran and failed"; also fires for an empty journal.
        //logged once per scheduled run (not per WorkManager retry) so attempted/failed rates stay
        //comparable with history; a run that fails then succeeds on retry counts as a success
        if (runAttemptCount == 0) {
            analytics.recordEvent(DROPBOX_UPLOAD_ATTEMPTED)
        }

        return uploadMutex.withLock { exportAndUpload(appContext, runAttemptCount) }
    }

    private suspend fun exportAndUpload(appContext: Context, runAttemptCount: Int): ListenableWorker.Result {
        //get items
        val items = repository.getEntries()

        //do not backup data if there is nothing to back up
        if (items.isEmpty()) {
            return ListenableWorker.Result.success()
        }

        //create temp file
        val file = withContext(dispatchers.io) {
            File.createTempFile(
                "tempPresentlyBackup",
                null,
                appContext.cacheDir
            )
        }

        //finally, so a cancelled or failed run does not leave a copy of the journal in the cache
        try {
            //create csv
            val fileExporter = FileExporter(FileWriter(file), dispatchers)

            return when (val csvResult = fileExporter.exportToCSV(items, file)) {
                is CsvFileCreated -> {
                    //upload to cloud
                    when (val result = cloudProvider.uploadToCloud(csvResult.file)) {
                        is UploadError -> {
                            val failureType = UploadFailureClassifier.classify(result.exception)
                            backupStatusStore.recordDropboxUploadFailure(failureType)
                            val willRetry = failureType.isTransient && runAttemptCount < MAX_RETRIES
                            //interim failures are not reported; only the final outcome of a run is
                            if (!willRetry) recordUploadFailed(failureType)
                            when (failureType) {
                                UploadFailureType.AUTH -> {
                                    //flag before deauthorizing, which clears the token
                                    backupStatusStore.markDropboxDisconnectedUnexpectedly()
                                    sendDropboxAuthFailureNotification(appContext)
                                    DropboxUploader.deauthorizeDropboxAccess(appContext, settings, dispatchers.io)
                                }
                                UploadFailureType.STORAGE_FULL -> sendDropboxTooFullNotification(appContext)
                                UploadFailureType.NETWORK,
                                UploadFailureType.TRANSIENT_SERVER,
                                UploadFailureType.OTHER -> Unit
                            }

                            if (!willRetry) crashReporter.logHandledException(result.exception)
                            if (willRetry) {
                                //WorkManager reruns with exponential backoff once the network constraint is met
                                ListenableWorker.Result.retry()
                            } else {
                                ListenableWorker.Result.failure()
                            }
                        }
                        is UploadSuccess -> {
                            backupStatusStore.recordDropboxUploadSuccess()
                            analytics.recordEvent(DROPBOX_UPLOAD_SUCCEEDED)
                            ListenableWorker.Result.success()
                        }
                    }
                }
                is CsvFileError -> {
                    //a local failure; retrying is the only remedy so surface it like any other failure
                    backupStatusStore.recordDropboxUploadFailure(UploadFailureType.OTHER)
                    recordUploadFailed(UploadFailureType.OTHER)
                    ListenableWorker.Result.failure()
                }
            }
        } finally {
            file.delete()
        }
    }

    private fun recordUploadFailed(failureType: UploadFailureType) {
        analytics.recordEvent(DROPBOX_UPLOAD_FAILED, mapOf(FAILURE_TYPE_KEY to failureType.code))
    }

    private fun sendDropboxTooFullNotification(appContext: Context) {
        val helpPageIntent =
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://help.dropbox.com/accounts-billing/space-storage/over-storage-limit")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
        val helpPagePendingIntent: PendingIntent =
            PendingIntent.getActivity(
                appContext,
                0,
                helpPageIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

        val accountPageIntent =
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.dropbox.com/account/plan")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
        val accountPagePendingIntent: PendingIntent =
            PendingIntent.getActivity(
                appContext,
                0,
                accountPageIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

        val notificationBodyText = appContext.getString(R.string.dropbox_too_full_notif_body)

        val builder = NotificationCompat.Builder(
            appContext,
            ContainerActivity.BACKUP_STATUS_CHANNEL
        )
            .setSmallIcon(R.drawable.ic_app_icon)
            .setContentTitle(appContext.getString(R.string.backup_failure_notif_header))
            .setContentText(notificationBodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notificationBodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(accountPagePendingIntent) //open dropbox account settings when tapped
            .addAction(
                R.drawable.ic_faq,
                appContext.getString(R.string.learn_more),
                helpPagePendingIntent
            ) //open dropbox help page
            .setAutoCancel(true)

        val notificationManager = NotificationManagerCompat.from(appContext)
        notificationManager.notify(BACKUP_NOTIFICATION_ID, builder.build())
    }

    private fun sendDropboxAuthFailureNotification(appContext: Context) {
        //Launch the settings screen
        val intent = Intent(appContext, ContainerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        intent.putExtra(ContainerActivity.NOTIFICATION_SCREEN_EXTRA, SETTINGS_SCREEN)
        val pendingIntent: PendingIntent = PendingIntent.getActivity(
            appContext,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

        val notifBody = appContext.getString(R.string.dropbox_sync_error_notif_body)
        val builder = NotificationCompat.Builder(
            appContext,
            ContainerActivity.BACKUP_STATUS_CHANNEL
        )
            .setSmallIcon(R.drawable.ic_app_icon)
            .setContentTitle(appContext.getString(R.string.backup_failure_notif_header))
            .setContentText(notifBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notifBody))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(false) //removed when user re-auths

        val notificationManager = NotificationManagerCompat.from(appContext)
        notificationManager.notify(BACKUP_NOTIFICATION_ID, builder.build())
    }


    companion object {
        val BACKUP_NOTIFICATION_ID = 98104
        const val FAILURE_TYPE_KEY = "failureType"

        /** Retries after the first run, so a transient failure is attempted at most 5 times in total. */
        const val MAX_RETRIES = 4

        /**
         * Every upload overwrites the same Dropbox file, and cancelling a worker does not stop an
         * upload already in flight. Holding this from reading the entries to the end of the upload
         * means a replacement run waits, so an older export can never land after a newer one.
         */
        private val uploadMutex = Mutex()
    }

}

interface Uploader {
    /**
     * @param runAttemptCount how many times WorkManager has already run this work; 0 on the first run
     */
    suspend fun uploadEntries(appContext: Context, runAttemptCount: Int = 0): ListenableWorker.Result
}
