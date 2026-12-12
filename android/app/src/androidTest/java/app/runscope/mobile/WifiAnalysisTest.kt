package app.runscope.mobile

import android.app.Application
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import app.runscope.mobile.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class WifiAnalysisTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    private val dir = File(app.noBackupFilesDir,"checks")
    private val input = File(dir,"wifi-input")

    @Test fun pairAndRestore() {
        assumeTrue(BuildConfig.USB_ANALYSIS && input.exists())
        val (host, code, mode) = input.readLines()
        input.delete()
        runBlocking {
            val client = PcClient(app)
            client.select(Transport.WIFI)
            if (mode=="reject") {
                try {
                    client.pair(if (code[0]=='A') "B"+code.drop(1) else "A"+code.drop(1), host)
                    error("Wrong code accepted")
                } catch (e: PairError) { check(e.explanation.contains("코드")) }
                check(!client.available())
            }
            client.pair(code,if(mode=="manual") host else "")
            check(client.address==host && client.available())
            val reopened = PcClient(app)
            check(reopened.transport==Transport.WIFI && reopened.available())
        }
    }

    @Test fun resumeAndRemove() {
        assumeTrue(BuildConfig.USB_ANALYSIS && File(dir,"test3.mp4").isFile)
        runBlocking {
            val client = PcClient(app)
            check(client.transport==Transport.WIFI && client.available())
            val source = readVideo(app,Uri.fromFile(File(dir,"test3.mp4")))
            var id = ""
            val result = client.tracked(AnalysisRequest(source,10.0),null,{ _,_ -> }) { id = it }
            check(result.result.jobId==id && !result.remoteCleared)
            client.select(Transport.USB)
            check(!client.available())
            client.select(Transport.WIFI)
            val restored = PcClient(app).tracked(null,id,{ _,_ -> }) { error("Unexpected second upload") }
            check(result.result.score==restored.result.score && restored.phaseImages.size==4)
            check(client.deleteRemote(id)==RemoteDeleteResult.DELETED)
        }
    }

    @Test fun disconnect() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("wifiTest")=="true")
        val client = PcClient(app)
        client.forgetWifi()
        client.select(Transport.USB)
        check(client.address==null && PcClient(app).transport==Transport.USB)
    }
}
