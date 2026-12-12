package app.runscope.mobile

import android.app.Application
import java.io.File

class RunScopeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // One process owns uploads. At cold start no live upload can own these files.
        if (BuildConfig.USB_ANALYSIS) clearInterruptedUploads(cacheDir)
    }
}

internal fun clearInterruptedUploads(cache: File) {
    cache.listFiles()?.filter { it.isFile && it.name.startsWith("usb-") && it.name.endsWith(".tmp") }
        ?.forEach { it.delete() }
}
