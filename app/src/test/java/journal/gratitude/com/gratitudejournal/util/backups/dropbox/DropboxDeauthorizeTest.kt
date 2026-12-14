package journal.gratitude.com.gratitudejournal.util.backups.dropbox

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.dropbox.core.NetworkIOException
import com.dropbox.core.oauth.DbxCredential
import com.google.common.truth.Truth.assertThat
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.mock
import com.nhaarman.mockitokotlin2.verify
import journal.gratitude.com.gratitudejournal.settings.PresentlySettings
import journal.gratitude.com.gratitudejournal.util.backups.UploadToCloudWorker
import journal.gratitude.com.gratitudejournal.util.backups.dropbox.DropboxUploader.Companion.PRESENTLY_BACKUP
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class DropboxDeauthorizeTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var workManager: WorkManager

    private val settings: PresentlySettings = mock {
        on { getAccessToken() } doReturn DbxCredential("token")
    }

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        workManager = WorkManager.getInstance(context)
        //the constraint keeps the work queued rather than running it
        val backup = PeriodicWorkRequestBuilder<UploadToCloudWorker>(1, TimeUnit.DAYS)
            .addTag(PRESENTLY_BACKUP)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        workManager.enqueue(backup).result.get()
    }

    @Test
    fun failedRevokeStillDisconnectsLocally(): Unit = runBlocking {
        DropboxUploader.deauthorizeDropboxAccess(context, settings) {
            throw NetworkIOException(IOException("offline"))
        }

        verify(settings).clearAccessToken()
        val states = workManager.getWorkInfosByTag(PRESENTLY_BACKUP).get().map { it.state }
        assertThat(states).containsExactly(WorkInfo.State.CANCELLED)
    }
}
