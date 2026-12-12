package app.runscope.mobile

import android.app.Application
import android.database.sqlite.SQLiteException
import android.graphics.Bitmap
import androidx.lifecycle.viewModelScope
import androidx.test.platform.app.InstrumentationRegistry
import app.runscope.mobile.data.*
import app.runscope.mobile.ui.PictureCache
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

class ReportStorageTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val name = "test-${UUID.randomUUID()}"
    private val root = File(app.cacheDir, name)
    private val images = ReportImageStore(root)
    private var history = History(app, name, images)
    private val png = ByteArrayOutputStream().use { out ->
        val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
        bitmap.recycle()
        out.toByteArray()
    }

    private fun add(live: Boolean): SavedReport {
        val json = JSONObject(app.assets.open("example_a.json").bufferedReader().use { it.readText() })
        if (live) json.put("source", "live").put("job_id", "test-job")
        val raw = json.toString()
        return history.add("test", "local", AnalysisPayload(raw, parseResult(raw), Phase.entries.associateWith { png }))
    }

    @After fun clean() {
        history.close()
        app.deleteDatabase(name)
        root.deleteRecursively()
    }

    @Test fun pngRoundTripAndSizeBoundedCache() {
        val report = add(false)
        val files = history.list().reports.single().images.values.map { (it as SceneImage.LocalFile).path }
        assertEquals(4, files.size)
        files.forEach { assertTrue(it.endsWith(".png")); assertArrayEquals(png, File(it).readBytes()) }
        val cache = PictureCache(4096)
        val first = requireNotNull(cache.load(files[0], 1280))
        assertSame(first, cache.load(files[0], 1280))
        assertNull(cache.get(files[0], 320))
        assertNotNull(cache.load(files[1], 1280))
        assertNull(cache.get(files[0], 1280))
        history.remove(report.id)
        assertEquals(PendingDeletes(), history.cleanImagesAndListPending())
        assertFalse(images.directory(report.id).exists())
    }

    @Test fun failedSqlDeleteRetainsImagesAndPriorObligations() {
        val report = add(true)
        history.writableDatabase.execSQL("""CREATE TRIGGER reject_delete BEFORE DELETE ON reports
            BEGIN SELECT RAISE(ABORT, 'test'); END""")
        assertThrows(SQLiteException::class.java) { history.remove(report.id) }
        assertEquals(listOf("test-job"), history.cleanImagesAndListPending().jobs)
        assertEquals(4, images.directory(report.id).listFiles()!!.size)
        assertEquals(report.id, history.list().reports.single().id)
    }

    @Test fun interruptedCleanupRecoversAfterReopeningDatabase() {
        val report = add(true)
        history.remove(report.id)
        history.close()
        history = History(app, name, images)
        assertTrue(history.list().reports.isEmpty())
        assertEquals(listOf("test-job"), history.cleanImagesAndListPending().jobs)
        assertFalse(images.directory(report.id).exists())
        history.confirmRemoteDelete("test-job")
        assertEquals(PendingDeletes(), history.cleanImagesAndListPending())
    }

    @Test fun offlineFailureCanBeRetriedAfterRestart() = runBlocking {
        val report = add(true)
        val attempts = java.util.concurrent.atomic.AtomicInteger()
        val client = object : AnalysisClient {
            override val isDemo = false
            override suspend fun analyze(request: AnalysisRequest, onProgress: (Step, Float?) -> Unit) = error("unused")
            override suspend fun deleteRemote(jobId: String): RemoteDeleteResult {
                check(jobId == "test-job")
                if (attempts.incrementAndGet() == 1) throw java.io.IOException("offline")
                return RemoteDeleteResult.DELETED
            }
        }
        val first = RunViewModel(app, client, history = history)
        try {
            withTimeout(5000) {
                while (first.records == null) delay(20)
                while (attempts.get() == 0 || first.syncing) delay(20)
                assertEquals(report.id, first.records!!.single().id)
                assertTrue(images.directory(report.id).exists())
                assertEquals(listOf("test-job"), first.pending.jobs)
            }
        } finally {
            first.viewModelScope.cancel()
        }
        history.close()
        history = History(app, name, images)
        val reopened = RunViewModel(app, client, history = history)
        try {
            withTimeout(5000) {
                while (attempts.get() < 2 || reopened.syncing) delay(20)
                assertEquals(PendingDeletes(), history.cleanImagesAndListPending())
                assertEquals(2, attempts.get())
                history.remove(report.id)
                assertEquals(PendingDeletes(), history.cleanImagesAndListPending())
            }
        } finally {
            reopened.viewModelScope.cancel()
        }
    }

    @Test fun remoteDelayDoesNotBlockLocalDeletion() = runBlocking {
        val live = add(true)
        val demo = add(false)
        val started = CompletableDeferred<Unit>()
        val response = CompletableDeferred<RemoteDeleteResult>()
        val client = object : AnalysisClient {
            override val isDemo = false
            override suspend fun analyze(request: AnalysisRequest, onProgress: (Step, Float?) -> Unit) = error("unused")
            override suspend fun deleteRemote(jobId: String): RemoteDeleteResult {
                started.complete(Unit)
                return response.await()
            }
        }
        val model = RunViewModel(app, client, history = history)
        try {
            withTimeout(5000) {
                model.delete(live.id)
                started.await()
                model.delete(demo.id)
                while (model.records?.isEmpty() != true || images.directory(demo.id).exists()) delay(20)
                assertEquals(listOf("test-job"), model.pending.jobs)
                response.complete(RemoteDeleteResult.NOT_FOUND)
                while (model.pending.jobs.isNotEmpty()) delay(20)
                assertEquals(PendingDeletes(), history.cleanImagesAndListPending())
            }
        } finally {
            model.viewModelScope.cancel()
        }
    }

    @Test fun editsPersistAndBulkDeleteIsAtomic() {
        val first = add(true)
        val second = add(false)
        assertTrue(history.storageBytes() > 0L)
        history.update(first, "  오후 러닝  ", "속도 유지")
        history.close()
        history = History(app, name, images)
        val edited = history.list().reports.single { it.id == first.id }
        assertEquals("오후 러닝", edited.name)
        assertEquals("속도 유지", edited.memo)
        assertEquals(first.result, edited.result)
        assertTrue(images.directory(first.id).exists())
        try { history.removeAll(1); fail("stale confirmation") } catch (_: IllegalStateException) {}
        assertEquals(2, history.list().reports.size)
        assertEquals(listOf("test-job"), history.cleanImagesAndListPending().jobs)
        assertTrue(images.directory(second.id).exists())
        history.removeAll(2)
        assertEquals(listOf("test-job"), history.cleanImagesAndListPending().jobs)
        assertFalse(images.directory(first.id).exists())
        assertFalse(images.directory(second.id).exists())
        assertTrue(history.list().reports.isEmpty())
    }

    @Test fun checkpointIsRemovedOnlyWhenResultCommits() {
        val id = "a".repeat(32)
        val job = ActiveAnalysis(id, "saved input", "10.0 km/h")
        history.rememberJob(job)
        history.close()
        history = History(app, name, images)
        assertEquals(job, history.activeJob())
        assertTrue(history.cleanImagesAndListPending().jobs.isEmpty())
        val raw = JSONObject(app.assets.open("example_a.json").bufferedReader().use { it.readText() })
            .put("source", "live").put("job_id", id).toString()
        val payload = AnalysisPayload(raw, parseResult(raw), Phase.entries.associateWith { png })
        assertThrows(java.io.IOException::class.java) {
            history.add(job.name, job.conditions, payload.copy(phaseImages = mapOf(Phase.LANDING to byteArrayOf(1))), finishJob = true)
        }
        assertEquals(job, history.activeJob())
        assertTrue(history.list().reports.isEmpty())
        val saved = history.add(job.name, job.conditions, payload, finishJob = true)
        assertNull(history.activeJob())
        assertEquals(listOf(id), history.cleanImagesAndListPending().jobs)
        assertThrows(IllegalStateException::class.java) {
            history.add(job.name, job.conditions, payload, finishJob = true)
        }
        assertEquals(1, history.list().reports.size)
        history.confirmRemoteDelete(id)
        history.remove(saved.id)
        assertEquals(PendingDeletes(), history.cleanImagesAndListPending())
    }

    @Test fun cancelledJobIsQueuedWithoutDeletingOtherReports() {
        add(false)
        val job = ActiveAnalysis("b".repeat(32), "test", "8.0 km/h")
        history.rememberJob(job)
        history.discardJob(job.jobId)
        assertNull(history.activeJob())
        assertEquals(1, history.list().reports.size)
        assertEquals(listOf(job.jobId), history.cleanImagesAndListPending().jobs)
    }

    @Test fun oldUnconfirmedReportsAreQueuedOnUpgrade() {
        val report = add(true)
        history.writableDatabase.apply {
            execSQL("DROP TABLE active_analysis")
            execSQL("DELETE FROM pending_remote")
            version = 3
        }
        history.close()
        history = History(app, name, images)
        assertEquals(listOf("test-job"), history.cleanImagesAndListPending().jobs)
        assertEquals(report.id, history.list().reports.single().id)
        assertEquals(4, images.directory(report.id).listFiles()!!.size)
    }

    @Test fun startupRemovesOnlyUploadFiles() {
        root.mkdirs()
        val upload = File(root, "usb-167.tmp").apply { writeText("partial") }
        val unrelated = File(root, "other.tmp").apply { writeText("other") }
        clearInterruptedUploads(root)
        assertFalse(upload.exists())
        assertTrue(unrelated.exists())
    }
}
