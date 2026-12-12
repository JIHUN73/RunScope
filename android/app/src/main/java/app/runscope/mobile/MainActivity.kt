package app.runscope.mobile

import android.graphics.Color
import android.os.Bundle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.runscope.mobile.data.DemoClient
import app.runscope.mobile.data.PcClient
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.runscope.mobile.ui.RunScopeApp
import app.runscope.mobile.ui.RunScopeTheme

class MainActivity : ComponentActivity() {
    private val model by viewModels<RunViewModel> {
        viewModelFactory {
            initializer { RunViewModel(application, if (BuildConfig.USB_ANALYSIS) PcClient(application) else DemoClient(application)) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent { RunScopeTheme { RunScopeApp(model) } }
    }
}
