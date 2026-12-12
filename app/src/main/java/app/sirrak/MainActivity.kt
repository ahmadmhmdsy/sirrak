package app.sirrak

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.sirrak.core.runtime.AppContext
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.GenerationContinuation
import app.sirrak.core.runtime.SharedIntake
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
        // 1.9 T6: a share-sheet launch carries the text in the creating intent, before any screen
        // composes. The intake keeps it as state, so the chat screen can consume it in order.
        ingest(intent)
        // 2.4.0: when the user turned the optional update check on, opening the app asks GitHub for
        // the newest release at most once every 12 hours. Off by default, so a fresh install makes
        // no request here at all.
        runCatching { container.service(UpdateService::class.java).onAppOpened() }
        setContent { SirrakApp(container) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        ingest(intent)
    }

    /**
     * Routes one external entry point into the shared intake and selects the chat destination:
     * SEND text/plain puts the text in a fresh draft, the quick-settings tile asks for a new chat.
     * Nothing is auto-sent, and an intent with no usable text changes nothing.
     */
    private fun ingest(intent: Intent?) {
        if (intent == null || !this::container.isInitialized) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("text/") != true) return
                val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() ?: return
                if (text.isBlank()) return
                container.service(SharedIntake::class.java).offerText(text)
                container.service(AppNavigator::class.java).select(CHAT_DESTINATION)
            }
            ACTION_NEW_CHAT -> {
                container.service(SharedIntake::class.java).requestNewChat()
                container.service(AppNavigator::class.java).select(CHAT_DESTINATION)
            }
            // 1.9 ACTION_ASSIST: the system assistant entry (docs/58 §17). The app is a candidate only
            // while the user has chosen it as the device assistant; the gesture then opens a new chat.
            // Nothing is read from the screen, no overlay or role is requested, and nothing is auto-sent.
            Intent.ACTION_ASSIST -> {
                container.service(SharedIntake::class.java).requestNewChat()
                container.service(AppNavigator::class.java).select(CHAT_DESTINATION)
            }
            // IX-F-10: a download result notification names its landing; the tap selects the Library
            // and pre-requests the Downloads segment, on a cold start (onCreate) and a warm one
            // (onNewIntent) alike. An unknown or absent extra is an ordinary open.
            else -> routeNotificationLanding(intent)
        }
    }

    private fun routeNotificationLanding(intent: Intent) {
        val landing = NotificationLanding.fromKey(
            intent.getStringExtra(DownloadNotifications.EXTRA_LANDING),
        ) ?: return
        landing.segment?.let { segment ->
            container.service(LibrarySegmentRequest::class.java).open(segment)
        }
        container.service(AppNavigator::class.java).select(landing.destination)
    }

    companion object {
        /** The quick-settings tile's entry action; the tile and the Activity share this constant. */
        const val ACTION_NEW_CHAT = "app.sirrak.action.NEW_CHAT"
        private const val CHAT_DESTINATION = "chat"
    }

    override fun onStart() {
        super.onStart()
        // 2.0 B1: the app is visible again, so the process no longer needs the foreground service.
        // The answer keeps streaming in the app-owned scope either way.
        if (this::container.isInitialized) ContinuationService.stop(this)
    }

    override fun onStop() {
        super.onStop()
        // docs/58 TTS-B: leaving the app stops read-aloud. The engine itself is released with the
        // app graph, so returning to the app does not rebind it.
        if (this::container.isInitialized) {
            runCatching { container.service(ReadAloudController::class.java).stop() }
            // 2.0 B1: an answer that is still streaming may finish while the app is away. The service
            // is bounded to five minutes, shows one notification with Stop, and starts no work of its
            // own; a configuration change must not start it.
            if (!isChangingConfigurations) {
                val continuation = runCatching {
                    container.service(GenerationContinuation::class.java)
                }.getOrNull()
                if (continuation?.active?.value == true) {
                    ContinuationService.start(this)
                } else {
                    ContinuationService.stop(this)
                }
            }
        }
    }
}
