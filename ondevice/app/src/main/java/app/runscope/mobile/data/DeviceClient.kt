package app.runscope.mobile.data

import android.content.Context
import android.graphics.*
import androidx.core.graphics.scale
import android.media.MediaCodec
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.framework.MediaPipeException
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.*

private val landmarks=intArrayOf(0,29,31,27,25,23,11,30,32,28,26,24,12)
private val links=intArrayOf(5,4,3,2,0,1)

private fun jpeg(bitmap:Bitmap, quality:Int) = ByteArrayOutputStream().use {
    check(bitmap.compress(Bitmap.CompressFormat.JPEG,quality,it))
    it.toByteArray()
}

private class Capture {
    val frames=ArrayList<PoseSample>(450)
    val pictures=ArrayList<ByteArray>(450)
    var width=0
    var height=0

    fun append(bitmap:Bitmap,id:Int,ms:Long,task:PoseLandmarker) {
        width=bitmap.width
        height=bitmap.height
        val ratio=min(1.0,400.0/max(width,height))
        val thumb=bitmap.scale(max(1,round(width*ratio).toInt()),max(1,round(height*ratio).toInt()),true)
        pictures+=jpeg(thumb,88)
        if(thumb!==bitmap)thumb.recycle()
        // MPImage owns its bitmap. Keep the decoder's copy for possible repeated timestamps.
        val image=BitmapImageBuilder(bitmap.copy(Bitmap.Config.ARGB_8888,false)).build()
        val coords=DoubleArray(39){ Double.NaN }
        try {
            val result=task.detectForVideo(image,round(frames.size*1000/30.0).toLong())
            val pose=result.landmarks().firstOrNull()
            if(pose!=null)for((i,k) in landmarks.withIndex()) {
                val point=pose[k]
                coords[i*3]=point.x().toDouble()
                coords[i*3+1]=point.y().toDouble()
                coords[i*3+2]=point.visibility().orElse(0f).toDouble()
            }
        } finally { image.close() }
        frames+=PoseSample(id,ms,coords)
    }

    fun draw(scene:DeviceScene):ByteArray {
        val data=pictures[scene.index]
        val bitmap=checkNotNull(BitmapFactory.decodeByteArray(data,0,data.size,BitmapFactory.Options().apply { inMutable=true }))
        try {
            val canvas=Canvas(bitmap)
            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeCap=Paint.Cap.ROUND
                strokeWidth=2.2f
                color=when(scene.score) {
                    100 -> Color.rgb(85,185,75)
                    0 -> Color.rgb(225,70,70)
                    null -> Color.rgb(150,150,150)
                    else -> Color.rgb(245,205,30)
                }
            }
            for(i in 1 until links.size) {
                val a=scene.joints[links[i-1]] ?: continue
                val b=scene.joints[links[i]] ?: continue
                canvas.drawLine(a.x.toFloat()*bitmap.width,a.y.toFloat()*bitmap.height,
                    b.x.toFloat()*bitmap.width,b.y.toFloat()*bitmap.height,paint)
            }
            return jpeg(bitmap,90)
        } finally { bitmap.recycle() }
    }
}

internal class DeviceClient(private val context:Context, private val gpu:Boolean=true):AnalysisClient {
    override val isDemo=false
    private fun capture(video:VideoInfo,delegate:Delegate,tick:(Float)->Unit):Capture {
        val capture=Capture()
        val total=(video.durationMs*.03).coerceIn(90.0,450.0).toFloat()
        val base=BaseOptions.builder().setModelAssetPath("pose.task").setDelegate(delegate).build()
        val opts=PoseLandmarker.PoseLandmarkerOptions.builder().setBaseOptions(base)
            .setRunningMode(RunningMode.VIDEO).setNumPoses(1)
            .setMinPoseDetectionConfidence(.5f).setMinPosePresenceConfidence(.5f).setMinTrackingConfidence(.5f).build()
        PoseLandmarker.createFromOptions(context,opts).use { task ->
            FrameReader.read(context,video,{ tick((capture.frames.size/total).coerceAtMost(1f)) }) { image,id,ms ->
                capture.append(image,id,ms,task)
            }
        }
        return capture
    }

    override suspend fun analyze(request:AnalysisRequest,onProgress:(Step,Float?)->Unit):AnalysisPayload =
        withContext(Dispatchers.Default) {
            val job=coroutineContext.job
            val speed=request.speedKmh?.takeIf { it>0 && it<=40 } ?: throw AnalysisFailure(AnalysisErrorCode.INVALID_SPEED)
            validateVideo(request.video,devicePolicy).hardErrors.firstOrNull()?.let { throw AnalysisFailure(it) }
            var displayed=-1
            fun tick(progress:Float) {
                job.ensureActive()
                val percent=(progress*100).toInt()
                if(displayed!=percent) { displayed=percent;onProgress(Step.POSE,progress) }
            }
            try {
                // All delegate calls run on this worker thread, including creation and close.
                tick(0f)
                val capture=try {
                    capture(request.video,if(gpu)Delegate.GPU else Delegate.CPU,::tick)
                } catch(e: MediaPipeException) {
                    if(!gpu)throw e
                    job.ensureActive()
                    capture(request.video,Delegate.CPU,::tick)
                }
                job.ensureActive()
                onProgress(Step.ANALYZE,0f)
                val assets=context.assets
                val catalog=readGuides(assets.open("running_guides.json").bufferedReader().use { it.readText() })
                val (rows,cycles)=StrideModel(assets.open("stride.json").bufferedReader().use { it.readText() },
                    assets.open("stride.onnx").use { it.readBytes() }).use { model ->
                    makeRows(model,capture.frames,capture.width,capture.height,speed){ i,n ->
                        job.ensureActive()
                        onProgress(Step.ANALYZE,.55f*i/n)
                    }
                }
                val count=rows.sumOf { it.scenes.size }
                var done=0
                buildDeviceReport(rows,cycles,catalog) {
                    job.ensureActive()
                    if(++done%5==0)onProgress(Step.ANALYZE,.55f+.45f*done/count)
                    capture.draw(it)
                }
            } catch (e:CancellationException) { throw e }
            catch (e:AnalysisFailure) { throw e }
            catch (e:MediaCodec.CodecException) { throw AnalysisFailure(AnalysisErrorCode.UNSUPPORTED_FORMAT) }
            catch (e:IOException) { throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED) }
            catch (e:Exception) { throw AnalysisFailure(AnalysisErrorCode.ANALYSIS_FAILED,e.javaClass.simpleName).apply { initCause(e) } }
        }
}
