package app.sirrak

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.speech.ReadAloudController

class MainActivity : ComponentActivity() {

    private lateinit var container: AppContext

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleSupport.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container = (application as SirrakApplication).container
        setContent { SirrakApp(container) }
    }

    override fun onStop() {
        super.onStop()
        // docs/58 TTS-B: leaving the app stops read-aloud. The engine itself is released with the
        // app graph, so returning to the app does not rebind it.
        if (this::container.isInitialized) {
            runCatching { container.service(ReadAloudController::class.java).stop() }
        }
    }
}
