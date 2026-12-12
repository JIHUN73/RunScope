package app.runscope.mobile.data

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import android.graphics.ImageFormat
import android.media.*
import android.os.SystemClock
import java.nio.ByteBuffer
import kotlin.math.*

/** Decode in presentation order, sampling the nearest original frame at 30 Hz. */
internal object FrameReader {
    init { System.loadLibrary("runscope_yuv") }
    private external fun convert(output: Bitmap,y:ByteBuffer,u:ByteBuffer,v:ByteBuffer,
        yr:Int,yp:Int,ur:Int,up:Int,vr:Int,vp:Int,left:Int,top:Int,width:Int,height:Int,
        rotation:Int,full:Boolean,hd:Boolean):Boolean

    private fun MediaFormat.intOr(key:String, default:Int=0) =
        if(containsKey(key))getInteger(key) else default

    private fun render(img: Image, format:MediaFormat, rotation:Int): Bitmap {
        if(img.format!=ImageFormat.YUV_420_888)throw AnalysisFailure(AnalysisErrorCode.UNSUPPORTED_FORMAT)
        val box=img.cropRect
        val scale=min(1.0,960.0/max(box.width(),box.height()))
        fun size(d:Int)=max(2,round(d*scale/2).toInt()*2)
        val swap=rotation==90 || rotation==270
        val bitmap=createBitmap(size(if(swap)box.height() else box.width()),
            size(if(swap)box.width() else box.height()),Bitmap.Config.ARGB_8888)
        val (y,u,v)=img.planes
        if(!convert(bitmap,y.buffer.slice(),u.buffer.slice(),v.buffer.slice(),
            y.rowStride,y.pixelStride,u.rowStride,u.pixelStride,v.rowStride,v.pixelStride,
            box.left,box.top,box.width(),box.height(),rotation,
            format.intOr(MediaFormat.KEY_COLOR_RANGE)==MediaFormat.COLOR_RANGE_FULL,
            format.intOr(MediaFormat.KEY_COLOR_STANDARD)==MediaFormat.COLOR_STANDARD_BT709)) {
            bitmap.recycle()
            throw AnalysisFailure(AnalysisErrorCode.UNSUPPORTED_FORMAT)
        }
        return bitmap
    }

    fun read(context:Context, info:VideoInfo, active:()->Unit, accept:(Bitmap,Int,Long)->Unit) {
        val extractor=MediaExtractor()
        try {
            extractor.setDataSource(context,info.uri,null)
            val track=(0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/")==true
            } ?: throw AnalysisFailure(AnalysisErrorCode.UNSUPPORTED_FORMAT)
            extractor.selectTrack(track)
            val format=extractor.getTrackFormat(track)
            val rotation=format.intOr(MediaFormat.KEY_ROTATION)
            if(rotation !in listOf(0,90,180,270)) throw AnalysisFailure(AnalysisErrorCode.UNSUPPORTED_FORMAT)
            format.setInteger(MediaFormat.KEY_ROTATION,0)
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
            val codec=MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
            try {
                codec.configure(format,null,null,0)
                codec.start()
                consume(codec,extractor,rotation,info.fps ?: format.intOr(MediaFormat.KEY_FRAME_RATE,30).toDouble(),active,accept)
            } finally { codec.release() }
        } finally { extractor.release() }
    }

    private fun consume(codec:MediaCodec, stream:MediaExtractor, rotation:Int, fps:Double,
                        active:()->Unit, accept:(Bitmap,Int,Long)->Unit) {
        val buf=MediaCodec.BufferInfo()
        var inputDone=false
        var base=Long.MIN_VALUE
        var last=-1L
        var previous:Bitmap?=null
        var frame=0
        var slots=0
        var idleSince=SystemClock.elapsedRealtime()
        fun submit(b:Bitmap,id:Int,pts:Long) {
            active()
            accept(b,id,round(pts/1000.0).toLong())
            slots++
        }
        try {
            while(slots<450){
                active()
                if(SystemClock.elapsedRealtime()-idleSince>15000)throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
                if(!inputDone){
                    val input=codec.dequeueInputBuffer(3000)
                    if(input>=0){
                        val count=stream.readSampleData(requireNotNull(codec.getInputBuffer(input)),0)
                        if(count<0) {
                            inputDone=true
                            codec.queueInputBuffer(input,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            codec.queueInputBuffer(input,0,count,stream.sampleTime,0)
                            stream.advance()
                        }
                    }
                }
                val index=codec.dequeueOutputBuffer(buf,5000)
                if(index<0)continue
                val end=(buf.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0
                val current=try {
                    if(buf.size>0)codec.getOutputImage(index)?.use { render(it,codec.outputFormat,rotation) }
                        ?: throw AnalysisFailure(AnalysisErrorCode.UNSUPPORTED_FORMAT) else null
                } finally { codec.releaseOutputBuffer(index,false) }
                if(current!=null) {
                    if(base==Long.MIN_VALUE)base=buf.presentationTimeUs
                    val t=buf.presentationTimeUs-base
                    frame++
                    if(t<=last || frame>4000)throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
                    while(slots<450 && slots*1_000_000L<=t*30) {
                        val goal=slots*1_000_000L
                        val prev=previous
                        if(prev!=null && goal-last*30<t*30-goal)submit(prev,frame-1,last)
                        else submit(current,frame,t)
                    }
                    previous?.recycle()
                    previous=current
                    last=t
                }
                idleSince=SystemClock.elapsedRealtime()
                if(end)break
            }
            val finalFrame=previous ?: throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
            val duration=last/1e6 + 1.0/fps.coerceAtLeast(1.0)
            if(duration<2.999)throw AnalysisFailure(AnalysisErrorCode.VIDEO_TOO_SHORT)
            while(slots<450 && slots/30.0<duration-1e-6)submit(finalFrame,frame,last)
        } finally { previous?.recycle() }
    }
}
