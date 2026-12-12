package app.runscope.mobile

import app.runscope.mobile.data.*
import org.junit.Assert.*
import org.junit.Test

class DeviceMathTest {
    @Test fun resamplingClampsAtBothEnds() {
        val series = doubleArrayOf(-1.0, 3.0, 1.0)
        assertEquals(-1.0, series.sample(-1.0), 0.0)
        assertEquals(2.0, series.sample(1.5), 0.0)
        assertEquals(1.0, series.sample(3.0), 0.0)
    }

    @Test fun peakDistanceAndProminence() {
        val v = DoubleArray(55)
        v[3] = 0.7
        v[5] = 1.0
        v[21] = 0.6
        v[22] = 0.6
        v[44] = 0.2
        assertEquals(listOf(5,21), contactPeaks(v))
        assertTrue(contactPeaks(DoubleArray(120)).isEmpty())
    }

    @Test fun phaseOrderAndTransitionTimes() {
        val labels = intArrayOf(3,3,0,1,1,2,2,2,3,3)
        val logits = Array(labels.size) { t -> DoubleArray(4) { if (it == labels[t]) 0.0 else -8.0 } }
        assertArrayEquals(intArrayOf(2,3,5,8), decodePhases(logits))
    }

    @Test fun missingRunnerDoesNotProduceAReport() {
        val frames = List(90) { PoseSample(it+1, it*1000L/30, DoubleArray(39) { Double.NaN }) }
        val failure = assertThrows(AnalysisFailure::class.java) { Motion(frames) }
        assertEquals(AnalysisErrorCode.NO_RUNNER_DETECTED, failure.code)
    }
}
