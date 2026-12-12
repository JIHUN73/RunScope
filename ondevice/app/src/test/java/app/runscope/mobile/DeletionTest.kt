package app.runscope.mobile

import app.runscope.mobile.data.*
import app.runscope.mobile.ui.formatSeconds
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class DeletionTest {
    private fun client(demo: Boolean = false, action: () -> RemoteDeleteResult) = object : AnalysisClient {
        override val isDemo = demo
        override suspend fun analyze(request: AnalysisRequest, onProgress: (Step, Float?) -> Unit) = error("unused")
        override suspend fun deleteRemote(jobId: String) = action()
    }

    @Test fun unavailableRemoteRetainsQueueEntry() = runBlocking {
        assertFalse(client { throw IOException("offline") }.confirmDeletion("job"))
        assertFalse(client { RemoteDeleteResult.PENDING }.confirmDeletion("job"))
    }

    @Test fun successfulOrAlreadyDeletedJobsAreConfirmed() = runBlocking {
        assertTrue(client { RemoteDeleteResult.DELETED }.confirmDeletion("job"))
        assertTrue(client { RemoteDeleteResult.NOT_FOUND }.confirmDeletion("job"))
    }

    @Test fun demoDoesNotContactServer() = runBlocking {
        assertFalse(client(true) { throw AssertionError("remote call") }.confirmDeletion("job"))
    }

    @Test fun stableSeconds() {
        assertEquals("2.46초", formatSeconds(2460))
        assertEquals("0.20초", formatSeconds(200))
        assertEquals("0.00초", formatSeconds(0))
    }
}
