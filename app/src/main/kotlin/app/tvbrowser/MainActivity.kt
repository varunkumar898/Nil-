package app.tvbrowser

import android.content.ComponentCallbacks2
import android.content.Intent
import android.os.Bundle
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.tvbrowser.ui.HomeScreen
import app.tvbrowser.ui.HomeViewModel
import app.tvbrowser.ui.theme.TVBrowserTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleViewIntent(intent)
        setContent {
            val settings by viewModel.settings.collectAsState()
            TVBrowserTheme(selectedTheme = settings.theme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(settings.theme.bgHex)
                ) {
                    HomeScreen(viewModel = viewModel)
                }
            }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            runCatching { WebView(this).apply { clearCache(false); destroy() } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleViewIntent(intent)
    }

    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val data = intent.dataString ?: return
            if (data.startsWith("https://") || data.startsWith("http://")) {
                viewModel.navigateToInput(data)
            }
        }
    }
}
