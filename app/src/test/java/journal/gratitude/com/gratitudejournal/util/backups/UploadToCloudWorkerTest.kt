package journal.gratitude.com.gratitudejournal.util.backups

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.common.truth.Truth.assertThat
import com.nhaarman.mockitokotlin2.any
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.never
import com.nhaarman.mockitokotlin2.verify
import journal.gratitude.com.gratitudejournal.logging.AnalyticsLogger
import journal.gratitude.com.gratitudejournal.util.backups.status.UploadFailureType
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class UploadToCloudWorkerTest {

    private val analytics: AnalyticsLogger = mock()

    //reports a retry exactly when the worker's rule says to, for the given failure
    private fun uploaderFailingWith(type: UploadFailureType) = object : Uploader {
        override suspend fun uploadEntries(
            appContext: Context,
            shouldRetry: (UploadFailureType) -> Boolean
        ): ListenableWorker.Result =
            if (shouldRetry(type)) ListenableWorker.Result.retry() else ListenableWorker.Result.failure()
    }

    private suspend fun run(type: UploadFailureType, runAttemptCount: Int): ListenableWorker.Result {
        val factory = object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters
            ) = UploadToCloudWorker(appContext, workerParameters, uploaderFailingWith(type), analytics)
        }
        return TestListenableWorkerBuilder<UploadToCloudWorker>(ApplicationProvider.getApplicationContext<Context>())
            .setWorkerFactory(factory)
            .setRunAttemptCount(runAttemptCount)
            .build()
            .doWork()
    }

    @Test
    fun transientFailureRetriesUntilTheCap() = runTest {
        assertThat(run(UploadFailureType.NETWORK, UploadToCloudWorker.MAX_RETRIES - 1))
            .isEqualTo(ListenableWorker.Result.retry())
        assertThat(run(UploadFailureType.NETWORK, UploadToCloudWorker.MAX_RETRIES))
            .isEqualTo(ListenableWorker.Result.failure())
    }

    @Test
    fun nonTransientFailureDoesNotRetry() = runTest {
        assertThat(run(UploadFailureType.AUTH, 0)).isEqualTo(ListenableWorker.Result.failure())
    }

    @Test
    fun attemptedIsLoggedOnTheFirstRun() = runTest {
        run(UploadFailureType.NETWORK, 0)

        verify(analytics).recordEvent("dropboxUploadAttempted")
    }

    @Test
    fun attemptedIsNotLoggedOnARetry() = runTest {
        run(UploadFailureType.NETWORK, 1)

        verify(analytics, never()).recordEvent(any())
    }
}
