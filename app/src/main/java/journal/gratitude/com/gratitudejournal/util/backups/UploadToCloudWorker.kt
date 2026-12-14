package journal.gratitude.com.gratitudejournal.util.backups

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import journal.gratitude.com.gratitudejournal.logging.AnalyticsLogger
import journal.gratitude.com.gratitudejournal.model.DROPBOX_UPLOAD_ATTEMPTED

@HiltWorker
class UploadToCloudWorker @AssistedInject constructor(
    @Assisted val appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val uploader: Uploader,
    private val analytics: AnalyticsLogger
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        //lets analytics tell "never ran" apart from "ran and failed"; also fires for an empty journal.
        //logged once per scheduled run (not per retry) so attempted/failed rates stay comparable with
        //history; a run that fails then succeeds on retry counts as a success
        if (runAttemptCount == 0) {
            analytics.recordEvent(DROPBOX_UPLOAD_ATTEMPTED)
        }
        return uploader.uploadEntries(appContext) { failure ->
            failure.isTransient && runAttemptCount < MAX_RETRIES
        }
    }

    companion object {
        /** Retries after the first run, so a transient failure is attempted at most 5 times in total. */
        const val MAX_RETRIES = 4
    }
}