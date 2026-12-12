package app.runscope.mobile.data

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.nio.FloatBuffer
import kotlin.math.*

/** Each frame holds nose, then heel, toe, ankle, knee, hip and shoulder per side, as x/y/visibility. */
internal data class PoseSample(val frame: Int, val ms: Long, val raw: DoubleArray)
internal data class Cycle(val side: Int, val start: Int, val end: Int, val visibility: Double) {
    val duration get() = (end - start) / 30.0
}

private fun JSONArray.vector() = DoubleArray(length()) { getDouble(it) }
private fun JSONObject.matrix(key: String) = getJSONArray(key).let { a -> Array(a.length()) { a.getJSONArray(it).vector() } }

internal fun DoubleArray.sample(position: Double): Double {
    val x = position.coerceIn(0.0, lastIndex.toDouble())
    val l = x.toInt()
    return if (l == lastIndex) last() else this[l] + (x-l)*(this[l+1]-this[l])
}

private fun DoubleArray.robust(): DoubleArray {
    val sorted = sortedArray()
    val center = sorted.sample(lastIndex * .5)
    val spread = max(1e-6, sorted.sample(lastIndex * .75) - sorted.sample(lastIndex * .25))
    return DoubleArray(size) { (this[it]-center)/spread }
}

private fun DoubleArray.fillGaps(): DoubleArray {
    var last = -1
    for (i in indices) if (this[i].isFinite()) {
        for (k in last+1 until i) this[k] = if (last < 0) this[i] else
            this[last] + (this[i]-this[last]) * (k-last)/(i-last)
        last = i
    }
    if (last < 0) throw AnalysisFailure(AnalysisErrorCode.NO_RUNNER_DETECTED)
    for (i in last+1 until size) this[i] = this[last]
    return this
}

internal class Motion(frames: List<PoseSample>) {
    private val n = frames.size
    private val columns = Array(39) { k -> DoubleArray(n) { frames[it].raw[k] }.fillGaps() }
    private fun joint(s: Int, j: Int, k: Int) = columns[(1+s*6+j)*3+k]
    private fun mid(j: Int, k: Int) = DoubleArray(n) { (joint(0,j,k)[it]+joint(1,j,k)[it])*.5 }
    private val x = mid(4,0)
    private val y = mid(4,1)
    private val sx = mid(5,0)
    private val sy = mid(5,1)
    private val torso = DoubleArray(n) { max(1e-4,hypot(sx[it]-x[it],sy[it]-y[it])) }
    val direction = if (DoubleArray(n) { columns[0][it]-x[it] }.sortedArray().sample((n-1)*.5)<0) -1.0 else 1.0

    // Keys 0..11 and 12..23 follow the two foot-specific groups in the TCN training columns.
    val signals = Array(2) { side ->
        Array(26) { index ->
            val s = if (index < 12) side else 1-side
            val col = index % 12
            val j = col/2
            when {
                index == 24 -> DoubleArray(n) { direction*(sx[it]-x[it])/torso[it] }
                index == 25 -> DoubleArray(n) { (sy[it]-y[it])/torso[it] }
                col >= 10 -> joint(s,col-10,2)
                col%2 == 0 -> DoubleArray(n) { direction*(joint(s,j,0)[it]-x[it])/torso[it] }
                else -> DoubleArray(n) { (joint(s,j,1)[it]-y[it])/torso[it] }
            }
        }
    }

    fun cycles(filters: Array<DoubleArray>): List<Cycle> = buildList {
        for (s in 0..1) {
            val heel = DoubleArray(n) { direction*(joint(s,0,0)[it]-x[it]) }.robust()
            val h = DoubleArray(n) { joint(s,0,1)[it]-joint(s,4,1)[it] }.robust()
            val toe = DoubleArray(n) { joint(s,1,1)[it]-joint(s,4,1)[it] }.robust()
            val raw = DoubleArray(n) { .62*heel[it]+.25*h[it]+.13*toe[it] }
            val smooth = DoubleArray(n) { i ->
                val left = (i-4).coerceIn(0,n-9)
                (0..8).sumOf { filters[i-left][it]*raw[left+it] }
            }
            val peaks = contactPeaks(smooth)
            for ((a,b) in peaks.zipWithNext()) {
                if (b-a !in 14..36) continue
                val visibility = (a..b).sumOf { joint(s,0,2)[it]+joint(s,1,2)[it] } / (2*(b-a+1))
                add(Cycle(s,a,b,visibility))
            }
        }
    }.sortedBy { it.start }
}

// Local maxima, distance suppression, then prominence on the original smoothed signal.
internal fun contactPeaks(v: DoubleArray): List<Int> {
    val peaks = mutableListOf<Int>()
    var i = 1
    while (i < v.lastIndex) {
        if (v[i]>v[i-1]) {
            var end=i
            while (end<v.lastIndex && v[end+1]==v[i]) end++
            if (end<v.lastIndex && v[end+1]<v[i]) peaks.add((i+end)/2)
            i=end
        }
        i++
    }
    val keep = mutableListOf<Int>()
    for (p in peaks.sortedByDescending { v[it] }) if (keep.none { abs(it-p)<16 }) keep += p
    return keep.sorted().filter { p ->
        fun drop(step:Int):Double {
            var k=p
            var low=v[p]
            while (k in v.indices && v[k]<=v[p]) { low=min(low,v[k]); k+=step }
            return v[p]-low
        }
        min(drop(-1),drop(1))>=.35
    }
}

internal class StrideModel(json: String, model: ByteArray) : Closeable {
    private val params = JSONObject(json)
    private val filters = params.matrix("filters")
    private val weights = params.matrix("weights")
    private val bias = params.getJSONArray("bias").vector()
    private val center = params.getJSONArray("center").vector()
    private val scale = params.getJSONArray("scale").vector()
    private val mix = params.getJSONArray("mix").vector()
    private val env = OrtEnvironment.getEnvironment()
    private val session = OrtSession.SessionOptions().use {
        it.setIntraOpNumThreads(2)
        env.createSession(model,it)
    }
    override fun close() = session.close()
    fun cycles(motion: Motion) = motion.cycles(filters)

    fun transitions(motion: Motion, c: Cycle, kmh: Double): IntArray {
        val f = motion.signals[c.side]
        val features = DoubleArray(59)
        features[0]=kmh/3.6
        features[1]=c.duration
        features[2]=c.visibility
        intArrayOf(0,1,2,3,4,7,12).forEachIndexed { j,col ->
            for (q in 0..7) features[3+8*j+q]=f[col].sample(c.start+q*(c.end-c.start)/8.0)
        }
        val b = DoubleArray(4) { j -> bias[j]+features.indices.sumOf { weights[j][it]*features[it] } }
        require(b.all { it.isFinite() })
        b[0]=b[0].coerceIn(-.12,.12)
        b[1]=b[1].coerceIn(b[0]+.055,.65)
        b[2]=b[2].coerceIn(b[1]+.07,.85)
        val input = FloatArray(64*26) { k ->
            val col = k%26
            val x = c.start-3.6+(k/26)*(c.end-c.start+3.6)/63
            (f[col].sample(x).toFloat()-center[col].toFloat())/max(1e-4f,scale[col].toFloat())
        }
        val scores = OnnxTensor.createTensor(env,FloatBuffer.wrap(input),longArrayOf(1,64,26)).use { tensor ->
            session.run(mapOf("sequence" to tensor)).use { result ->
                FloatArray(256).also { (result[0] as OnnxTensor).floatBuffer.get(it) }
            }
        }
        require(scores.all { it.isFinite() })
        val logs = Array(64) { i ->
            val t = -.12 + (c.duration+.12)*i/63
            val label = when { t<b[0] -> 3; t<b[0]+.03 -> 0; t<b[1] -> 1; t<b[2] -> 2; else -> 3 }
            val maxScore = (0..3).maxOf { scores[4*i+it] }
            val exp = DoubleArray(4) { exp((scores[4*i+it]-maxScore).toDouble()) }
            val sum = exp.sum()
            DoubleArray(4) { j ->
                val prior = if (j==label) .925 else .025
                ln(max(1e-8, mix[j]*exp[j]/sum+(1-mix[j])*prior))
            }
        }
        return decodePhases(logs)
    }
}

// Log-normalization is constant across paths at a given time step.
internal fun decodePhases(logs: Array<DoubleArray>): IntArray {
    val history = Array(logs.size) { BooleanArray(5) }
    val score = DoubleArray(5) { Double.NEGATIVE_INFINITY }
    score[0]=logs[0][3]
    for (i in 1 until logs.size) for (j in 4 downTo 0) {
        val advance = j>0 && score[j-1]>score[j]
        history[i][j]=advance
        score[j]=score[if (advance) j-1 else j]+logs[i][(j+3)%4]
    }
    val start = IntArray(4)
    var j=4
    for (i in logs.lastIndex downTo 1) if (history[i][j]) { start[j-1]=i; j-- }
    check(j==0)
    return start
}
