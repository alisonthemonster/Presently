package journal.gratitude.com.gratitudejournal.util.backups

import androidx.work.BackoffPolicy
import androidx.work.NetworkType
import androidx.work.WorkRequest
import com.google.common.truth.Truth.assertThat
import journal.gratitude.com.gratitudejournal.util.backups.dropbox.DropboxUploader.Companion.PRESENTLY_BACKUP
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupWorkRequestsTest {

    private fun assertResilient(request: WorkRequest) {
        val spec = request.workSpec
        assertThat(spec.constraints.requiredNetworkType).isEqualTo(NetworkType.CONNECTED)
        assertThat(spec.backoffPolicy).isEqualTo(BackoffPolicy.EXPONENTIAL)
        assertThat(spec.backoffDelayDuration).isEqualTo(BackupWorkRequests.BACKOFF_DELAY_SECONDS * 1000)
        assertThat(request.tags).contains(PRESENTLY_BACKUP)
    }

    @Test
    fun dailyRequestIsResilient() = assertResilient(BackupWorkRequests.periodic(1))

    @Test
    fun weeklyRequestIsResilient() = assertResilient(BackupWorkRequests.periodic(7))

    @Test
    fun everyChangeRequestIsResilient() = assertResilient(BackupWorkRequests.oneTime())
}
