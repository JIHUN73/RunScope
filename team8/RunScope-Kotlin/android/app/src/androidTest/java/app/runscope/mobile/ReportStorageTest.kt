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

    @Test fun failedSqlDeleteRetainsImagesAndDoesNotRequestRemoteDeletion() {
        val report = add(true)
        history.writableDatabase.execSQL("""CREATE TRIGGER reject_delete BEFORE DELETE ON reports
            BEGIN SELECT RAISE(ABORT, 'test'); END""")
        assertThrows(SQLiteException::class.java) { history.remove(report.id) }
        assertEquals(PendingDeletes(), history.cleanImagesAndListPending())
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
                first.delete(report.id)
                while (attempts.get() == 0 || first.syncing) delay(20)
                assertTrue(first.records!!.isEmpty())
                assertFalse(images.directory(report.id).exists())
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
}
