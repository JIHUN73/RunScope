package app.runscope.mobile

import androidx.test.platform.app.InstrumentationRegistry
import app.runscope.mobile.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.Assume.assumeTrue
import android.net.Uri
import java.io.File

class EmulatorConnectionTest {
    @Test fun analyzeOnHost() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("hostTest") == "true")
        check(isAndroidStudioDevice())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val client = WifiClient(context)
        runBlocking {
            val video = client.pcInfo(client.pcVideos().single().first)
            val result = client.analyze(AnalysisRequest(video,10.0)) { _, _ -> }
            check(!result.result.isDemo && result.phaseImages.size == 4)
            check(result.result.score != null && result.result.measurements.all { it.unit == "%" })
            result.phaseImages.values.forEach { check(android.graphics.BitmapFactory.decodeByteArray(it,0,it.size) != null) }
        }
    }
}
