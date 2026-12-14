package journal.gratitude.com.gratitudejournal.util.backups

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.dropbox.core.oauth.DbxCredential
import com.google.common.truth.Truth.assertThat
import journal.gratitude.com.gratitudejournal.settings.BackupCadence
import journal.gratitude.com.gratitudejournal.settings.PresentlySettings
import journal.gratitude.com.gratitudejournal.util.backups.dropbox.DropboxUploader.Companion.PRESENTLY_BACKUP
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.nhaarman.mockitokotlin2.doReturn
import com.nhaarman.mockitokotlin2.mock
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class BackupScheduleRefreshTest {

    private lateinit var workManager: WorkManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        workManager = WorkManager.getInstance(context)
    }

    private fun settings(connected: Boolean = true): PresentlySettings = mock {
        on { getAccessToken() } doReturn if (connected) DbxCredential("token") else null
        on { getAutomaticBackupCadence() } doReturn BackupCadence.DAILY
    }

    //how versions before the unique name scheduled backups: tag only, no constraints
    private fun enqueueLegacyWork() = PeriodicWorkRequestBuilder<UploadToCloudWorker>(1, TimeUnit.DAYS)
        .addTag(PRESENTLY_BACKUP)
        .build()
        .also { workManager.enqueue(it).result.get() }

    private fun liveBackupWork(): List<WorkInfo> =
        workManager.getWorkInfosByTag(PRESENTLY_BACKUP).get().filterNot { it.state.isFinished }

    @Test
    fun legacyWorkIsReplacedWithConstrainedWork() {
        val legacy = enqueueLegacyWork()

        runBlocking { BackupWorkRequests.refreshPeriodic(workManager, settings()) }

        val work = liveBackupWork().single()
        assertThat(work.id).isNotEqualTo(legacy.id)
        assertThat(work.constraints.requiredNetworkType).isEqualTo(NetworkType.CONNECTED)
    }

    @Test
    fun laterLaunchesKeepTheSameWork() {
        runBlocking { BackupWorkRequests.refreshPeriodic(workManager, settings()) }
        val first = liveBackupWork().single().id

        runBlocking { BackupWorkRequests.refreshPeriodic(workManager, settings()) }

        assertThat(liveBackupWork().single().id).isEqualTo(first)
    }

    @Test
    fun disconnectedUsersGetNoWork() {
        runBlocking { BackupWorkRequests.refreshPeriodic(workManager, settings(connected = false)) }

        assertThat(liveBackupWork()).isEmpty()
    }
}
