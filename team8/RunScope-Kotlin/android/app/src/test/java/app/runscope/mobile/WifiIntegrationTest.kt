package app.runscope.mobile

import app.runscope.mobile.data.ServerHttp
import app.runscope.mobile.data.parseResult
import org.json.JSONObject
import org.junit.Test
import org.junit.Assume.assumeTrue
import java.io.File

class WifiIntegrationTest {
    @Test fun roundTrip() {
        assumeTrue(System.getenv("RUNSCOPE_WIFI_TEST")=="1")
        val pair = File(System.getenv("LOCALAPPDATA"),"RunScopeTeam/pair")
        val http = kotlinx.coroutines.runBlocking {
            app.runscope.mobile.data.WifiPair(File(pair,"server.crt").readBytes(),
                requireNotNull(System.getenv("TEST_DEVICE"))).discover()
        }
        val file = File("build/synthetic.mp4")
        val data = http.call("videos","POST",file=file,speed=9.5)
        val id = JSONObject(data).getString("video_id")
        val path = "analyses/$id"
        try {
            http.call("analyses","POST",data.toByteArray())
            repeat(50) {
                Thread.sleep(150)
                if (JSONObject(http.call("$path/status")).getString("status")=="COMPLETED") {
                    val result = parseResult(http.call("$path/result"))
                    check(result.jobId == id && result.isDemo)
                    return
                }
            }
            error("Timeout")
        } finally { http.call(path,"DELETE") }
    }
}
