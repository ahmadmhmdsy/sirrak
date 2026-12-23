package app.sirrak.core.design

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext

/**
 * AC-5 / DESIGN.md Motion: reduced-motion handling for the two authored animations in the app —
 * the inking star while an answer streams, and the destination cross-fade and slide.
 *
 * Android's "Remove animations" accessibility setting (and Developer options' Animator duration
 * scale: off) sets [Settings.Global.ANIMATOR_DURATION_SCALE] to 0. Compose's finite transitions
 * honour the platform's motion duration scale, but the infinite inking rotation would keep
 * spinning, so the app reads the system scale itself and both animations ask these rules what to
 * do. The rules are pure so the JVM suite pins them without a device.
 */
object ReducedMotion {
    /** The system animator scale that means "no animations". */
    const val OFF_SCALE: Float = 0f

    /** The normal system animator scale (1x), and the fallback when the setting is unreadable. */
    const val DEFAULT_SCALE: Float = 1f

    /** True when the system asks the app to reduce or remove motion. */
    fun isReduced(animatorDurationScale: Float): Boolean = animatorDurationScale <= OFF_SCALE

    /** The inking star holds still (0°) under reduced motion; otherwise it turns as animated. */
    fun inkingRotationDegrees(reduced: Boolean, animatedDegrees: Float): Float =
        if (reduced) 0f else animatedDegrees

    /** A destination change is an instant swap under reduced motion; otherwise it fades and slides. */
    fun destinationTransition(reduced: Boolean): MotionTransition =
        if (reduced) MotionTransition.NONE else MotionTransition.ANIMATED

    /**
     * Reads the system animator duration scale. A missing or unreadable setting means the normal
     * 1x, so a device that does not expose it still gets the authored motion.
     */
    fun androidAnimatorScale(resolver: ContentResolver): Float =
        runCatching {
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, DEFAULT_SCALE)
        }.getOrDefault(DEFAULT_SCALE)
}

/** What a destination change does under the current motion preference. */
enum class MotionTransition { ANIMATED, NONE }

/**
 * Whether the host asked for reduced motion. [SirrakShell] provides the live system value; a
 * preview, a test composition, or a host that does not provide it gets the authored motion.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

/**
 * The live system reduced-motion preference: true when Animator duration scale is off
 * ("Remove animations" in Accessibility). Observed through a content observer, so toggling the
 * setting takes effect without restarting the app.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var reduced by remember(resolver) {
        mutableStateOf(ReducedMotion.isReduced(ReducedMotion.androidAnimatorScale(resolver)))
    }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = ReducedMotion.isReduced(ReducedMotion.androidAnimatorScale(resolver))
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}
