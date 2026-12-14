package journal.gratitude.com.gratitudejournal.fakes

import android.content.Context
import androidx.work.ListenableWorker
import journal.gratitude.com.gratitudejournal.util.backups.Uploader
import journal.gratitude.com.gratitudejournal.util.backups.status.UploadFailureType
import javax.inject.Inject

class FakeUploader  @Inject constructor(): Uploader{
    override suspend fun uploadEntries(
        appContext: Context,
        shouldRetry: (UploadFailureType) -> Boolean
    ): ListenableWorker.Result {
        return ListenableWorker.Result.success()
    }
}