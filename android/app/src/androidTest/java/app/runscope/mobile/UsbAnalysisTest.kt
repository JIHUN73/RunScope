package app.runscope.mobile

import android.app.Application
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import app.runscope.mobile.data.*
import java.io.File
import java.util.UUID
import kotlinx.coroutines.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class UsbAnalysisTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private fun input(name: String) = readVideo(app, Uri.fromFile(File(app.noBackupFilesDir, "checks/$name.mp4")))
    private fun enabled() = assumeTrue(BuildConfig.USB_ANALYSIS &&
        InstrumentationRegistry.getArguments().getString("usbTest") == "true")

    @Test fun offlineDoesNotFallBackToDemo() {
        assumeTrue(BuildConfig.USB_ANALYSIS && InstrumentationRegistry.getArguments().getString("offlineTest") == "true")
        runBlocking {
            val client = PcClient(app)
            check(!client.available())
            try {
                client.analyze(AnalysisRequest(input("test3"), 10.0)) { _, _ -> }
                error("Unexpected success without a connection")
            } catch (e: AnalysisFailure) { check(e.code == AnalysisErrorCode.PC_NOT_FOUND) }
        }
    }

    @Test fun connectionLostDuringProcessing() {
        assumeTrue(BuildConfig.USB_ANALYSIS && InstrumentationRegistry.getArguments().getString("lossTest") == "true")
        runBlocking {
            val client = PcClient(app)
            check(client.available())
            var processing = false
            try {
                client.analyze(AnalysisRequest(input("test3"), 10.0)) { step, _ ->
                    if (step == Step.ANALYZE) processing = true
                }
                error("Expected the test server to stop")
            } catch (e: AnalysisFailure) {
                check(processing && e.code == AnalysisErrorCode.NETWORK_ERROR) { "Unexpected failure: ${e.code}" }
            }
        }
    }

    @Test fun connectionAndHolds() {
        enabled()
        runBlocking {
            val client = PcClient(app)
            val lines = File(app.noBackupFilesDir, "usb-session").readText().split('\n',limit=2)
            withContext(Dispatchers.IO) {
                ServerHttp(PcSession(lines[1].toByteArray(), lines[0])).call("wifi-ready")
            }
            check(client.available())
            val short = input("short")
            check(AnalysisErrorCode.VIDEO_TOO_SHORT in validateVideo(short, usbPolicy).hardErrors)
            for ((video, code) in listOf(short to AnalysisErrorCode.VIDEO_TOO_SHORT,
                    input("occluded") to AnalysisErrorCode.LOW_VISIBILITY)) {
                try {
                    client.analyze(AnalysisRequest(video, 10.0)) { _, _ -> }
                    error("Expected a hold")
                } catch (e: AnalysisFailure) { check(e.code == code) { "Expected $code, got ${e.code}" } }
            }
        }
    }

    @Test fun saveReopenAndDelete() {
        enabled()
        val db = "usb-test-${UUID.randomUUID()}"
        val root = File(app.cacheDir, db)
        val images = ReportImageStore(root)
        try {
            runBlocking {
                val client = PcClient(app)
                for (name in listOf("test3", "test2")) {
                    val video = input(name)
                    check(validateVideo(video, usbPolicy).hardErrors.isEmpty())
                    val transfers = mutableListOf<Float>()
                    val caller = Thread.currentThread()
                    val result = client.analyze(AnalysisRequest(video, 10.0)) { step, fraction ->
                        check(Thread.currentThread() == caller)
                        if (step == Step.UPLOAD && fraction != null) transfers.add(fraction)
                        if (step == Step.ANALYZE) check(transfers.last() == 1f && fraction == null)
                    }
                    check(transfers.first() == 0f && transfers.last() == 1f)
                    check(transfers.any { it > 0f && it < 1f })
                    check(transfers.zipWithNext().all { (a, b) -> a < b })
                    check(result.remoteCleared && result.phaseImages.size == 4 && !result.result.isDemo)
                    check(result.result.score != null)
                    val book = requireNotNull(result.result.strideBook)
                    check(book.rows.size == result.result.strides)
                    check(result.strideImages.keys == book.extraKeys.toSet())
                    check("stride_images" !in result.rawJson && result.rawJson.length < 250000)
                    History(app, db, images).use { it.add(name, "10 km/h", result) }
                }
            }
            History(app, db, images).use { history ->
                val reports = history.list().reports
                check(reports.size == 2)
                for (record in reports) {
                    check(record.asReport().subtitle.contains("판독 가능"))
                    if (InstrumentationRegistry.getArguments().getString("checkGuides") == "true") {
                        val catalog = readGuides(app.assets.open("running_guides.json").bufferedReader().use { it.readText() })
                        val summary = requireNotNull(record.result.strideSummary)
                        check(summary.eligible == if (record.name == "test3") 30 else 38)
                        check(summary.repeated.first().count == if (record.name == "test3") 28 else 32)
                        check(record.result.cadenceStatus == CadenceStatus.ESTIMATED)
                        check(requireNotNull(record.result.cadenceSpm).signum() > 0)
                        check(requireNotNull(record.result.cadenceIntervals) >= 4)
                        val expectedScore = if (record.name == "test3") "83.3" else "100"
                        check(requireNotNull(record.result.score).compareTo(expectedScore.toBigDecimal()) == 0)
                        val expected = if (record.name == "test3") listOf(Phase.BRAKING, Phase.PROPULSION) else emptyList()
                        check(record.result.recommendations.map { it.phase } == expected)
                        check(record.result.feedback(catalog).map { it.phase } == expected)
                    }
                    val book = requireNotNull(record.result.strideBook)
                    check(book.lowest.score!!.displayNumber() == if (record.name == "test3") "16.7" else "66.7")
                    for (row in book.rows) for (phase in row.frames.keys) {
                        val path = (record.strideScene(row, phase).image as SceneImage.LocalFile).path
                        checkNotNull(android.graphics.BitmapFactory.decodeFile(path)).recycle()
                    }
                    check(record.images.size == 4)
                    for (file in record.images.values) {
                        val path = (file as SceneImage.LocalFile).path
                        checkNotNull(android.graphics.BitmapFactory.decodeFile(path)).recycle()
                    }
                    history.remove(record.id)
                }
                check(history.list().reports.isEmpty())
                check(history.cleanImagesAndListPending() == PendingDeletes())
                check(images.bytes() == 0L)
            }
        } finally { app.deleteDatabase(db); root.deleteRecursively() }
    }

    @Test fun cancelDuringUsbUpload() {
        enabled()
        runBlocking {
            val client = PcClient(app)
            val before = app.cacheDir.listFiles().orEmpty().filter { it.name.startsWith("usb-") }.toSet()
            var interrupted = false
            val task = launch {
                client.analyze(AnalysisRequest(input("test3"), 10.0)) { step, fraction ->
                    check(step != Step.ANALYZE && fraction != 1f)
                    if (step == Step.UPLOAD && fraction != null && fraction > 0f) {
                        interrupted = true
                        cancel()
                    }
                }
            }
            task.join()
            check(interrupted && task.isCancelled)
            check(app.cacheDir.listFiles().orEmpty().none { it.name.startsWith("usb-") && it !in before })
            check(client.available())
        }
    }

    @Test fun cancelWhileRunning() {
        enabled()
        runBlocking {
            val client = PcClient(app)
            val analysis = CompletableDeferred<Unit>()
            val job = launch {
                client.analyze(AnalysisRequest(input("test3"), 10.0)) { step, _ ->
                    if (step == Step.ANALYZE) analysis.complete(Unit)
                }
            }
            withTimeout(20_000) { analysis.await() }
            delay(850)
            job.cancelAndJoin()
            check(job.isCancelled && client.available())
        }
    }
}
