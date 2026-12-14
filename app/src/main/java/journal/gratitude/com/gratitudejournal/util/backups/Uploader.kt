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
    override suspend fun uploadEntries(
        appContext: Context,
        shouldRetry: (UploadFailureType) -> Boolean
    ): ListenableWorker.Result {
        //users connected before backup status existed get a baseline on their first run
        backupStatusStore.seedDropboxBaselineIfMissing()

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
                        is UploadError -> handleUploadError(appContext, result.exception, shouldRetry)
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

    private suspend fun handleUploadError(
        appContext: Context,
        exception: Exception,
        shouldRetry: (UploadFailureType) -> Boolean
    ): ListenableWorker.Result {
        val failureType = UploadFailureClassifier.classify(exception)
        backupStatusStore.recordDropboxUploadFailure(failureType)
        val willRetry = shouldRetry(failureType)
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

        if (willRetry) return ListenableWorker.Result.retry()

        crashReporter.logHandledException(exception)
        return ListenableWorker.Result.failure()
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
    }

}

interface Uploader {
    /**
     * @param shouldRetry asked after a failed upload; when true the result is a retry and the
     * failure is not reported as final
     */
    suspend fun uploadEntries(
        appContext: Context,
        shouldRetry: (UploadFailureType) -> Boolean
    ): ListenableWorker.Result
}
