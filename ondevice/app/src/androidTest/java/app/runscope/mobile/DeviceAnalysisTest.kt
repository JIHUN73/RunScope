package app.runscope.mobile

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import app.runscope.mobile.data.*
import kotlinx.coroutines.*
import org.junit.Test
import org.junit.Assume.assumeTrue
import java.io.File
import java.util.UUID

class DeviceAnalysisTest {
    private val app=InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val dir=File(app.noBackupFilesDir,"fixtures")
    private fun fixture(name:String):File = File(dir,name).also { assumeTrue(it.isFile) }
    private fun request(name:String)=AnalysisRequest(readVideo(app,Uri.fromFile(fixture("$name.mp4"))),10.0)
    private fun save(name:String,data:AnalysisPayload) {
        val db="checks-"+UUID.randomUUID()
        val images=ReportImageStore(File(app.cacheDir,db))
        try {
            History(app,db,images).use { it.add("test","",data) }
            History(app,db,images).use {
                val item=it.list().reports.single()
                check(item.result.strideBook!=null && item.images.size==4)
                check(it.cleanImagesAndListPending().jobs.isEmpty())
                it.remove(item.id)
                check(it.list().reports.isEmpty())
            }
        } finally { app.deleteDatabase(db);File(app.cacheDir,db).deleteRecursively() }
        File(dir,"$name.out").writeText(data.rawJson)
    }

    @Test fun parity(){
        for(name in listOf("test3","test2")){
            val frames=fixture("$name.csv").readLines().map { line ->
                val values=line.split(",")
                PoseSample(values[39].toInt(),values[40].toLong(),
                    values.take(39).map { it.toDoubleOrNull() ?: Double.NaN }.toDoubleArray())
            }
            val catalog=readGuides(app.assets.open("running_guides.json").bufferedReader().use { it.readText() })
            val (rows,cycles)=StrideModel(app.assets.open("stride.json").bufferedReader().use { it.readText() },
                app.assets.open("stride.onnx").use { it.readBytes() }).use { model ->
                makeRows(model,frames,472,960,10.0) { _,_ -> }
            }
            val output=buildDeviceReport(rows,cycles,catalog){ byteArrayOf() }
            File(dir,"$name.replay").writeText(output.rawJson)
            val expected=parseResult(fixture("$name.ref").readText())
            val actual=output.result
            check(actual.score!!.compareTo(expected.score!!)==0 && actual.strides==expected.strides)
            check(actual.cadenceSpm!!.compareTo(expected.cadenceSpm!!)==0)
            check(actual.strideSummary!!.eligible == expected.strideSummary!!.eligible)
            check(actual.strideSummary.average.compareTo(expected.strideSummary.average) == 0)
            check(actual.strideBook!!.best.id==expected.strideBook!!.best.id)
            check(actual.recommendations.map { it.phase }==expected.recommendations.map { it.phase })
            for((x,y) in actual.strideBook.rows.zip(expected.strideBook.rows)){
                check(x.id==y.id && x.side==y.side && x.frames.keys==y.frames.keys)
                for((phase,scene) in x.frames){
                    val ref=y.frames.getValue(phase)
                    check(scene.frame==ref.frame && scene.ms==ref.ms)
                    check(scene.checks.map { it.passed }==ref.checks.map { it.passed })
                }
            }
        }
    }

    private fun videos(gpu:Boolean)=runBlocking {
        for(name in listOf("test3","test2")){
            val t=SystemClock.elapsedRealtime()
            val data=DeviceClient(app,gpu).analyze(request(name)){_,_->}
            val prefix=if(gpu)name else name+"cpu"
            File(dir,"$prefix.time").writeText((SystemClock.elapsedRealtime()-t).toString())
            check(!data.result.isDemo && data.phaseImages.size==4)
            check(data.strideImages.keys==data.result.strideBook!!.extraKeys.toSet())
            save(prefix,data)
        }
    }
    @Test fun real()=videos(true)
    @Test fun cpu()=videos(false)
    @Test fun held()=runBlocking {
        for((name,code) in listOf("short" to AnalysisErrorCode.VIDEO_TOO_SHORT,"occluded" to AnalysisErrorCode.LOW_VISIBILITY)){
            try { DeviceClient(app).analyze(request(name)){_,_->}; error("expected $code") }
            catch(e:AnalysisFailure){ check(e.code==code){"unexpected ${e.code}"} }
        }
    }
    @Test fun cancel()=runBlocking {
        val job=launch { DeviceClient(app).analyze(request("test3")){step,pct->
            if(step==Step.POSE && (pct ?: 0f)>.04f) cancel()
        } }
        job.join()
        check(job.isCancelled)
    }

    @Test fun completeWorkflow() = runBlocking {
        val uri = Uri.fromFile(fixture("test3.mp4"))
        val name = "flow-" + UUID.randomUUID()
        val root = File(app.cacheDir, name)
        val history = History(app, name, ReportImageStore(root))
        val model = RunViewModel(app, DeviceClient(app), history = history)
        suspend fun until(timeout: Long = 10_000, done: () -> Boolean) {
            withTimeout(timeout) {
                while (!done()) {
                    check(model.state !is RunState.Failed) { model.state.toString() }
                    delay(40)
                }
            }
        }
        try {
            until { model.records != null }
            withContext(Dispatchers.Main) { model.select(uri) }
            until { model.state == RunState.Ready }
            withContext(Dispatchers.Main) { model.speed="10"; model.start() }
            until(30_000) { (model.state as? RunState.Running)?.step == Step.POSE }
            until(180_000) { model.state is RunState.Done }
            val saved = model.records!!.single()
            check(saved.id == (model.state as RunState.Done).id)
            check(saved.result.strideBook != null && saved.images.size == 4)
            val catalog = readGuides(app.assets.open("running_guides.json").bufferedReader().use { it.readText() })
            val feedback = saved.result.feedback(catalog)
            check(feedback.isNotEmpty() && saved.result.recommendations.all { it.url != null })
            check(history.cleanImagesAndListPending() == PendingDeletes())
            File(dir, "workflow.txt").writeText(listOf(saved.result.score, saved.result.strides,
                saved.result.cadenceSpm, saved.result.recommendations.map { it.phase }).joinToString())
            withContext(Dispatchers.Main) { model.delete(saved.id) }
            until { !model.modifying && model.records!!.isEmpty() }
            check(history.list().reports.isEmpty())
        } finally {
            model.viewModelScope.coroutineContext.job.cancelAndJoin()
            history.close()
            app.deleteDatabase(name)
            root.deleteRecursively()
        }
    }
}
