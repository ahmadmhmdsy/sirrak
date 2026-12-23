package app.sirrak.core.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sirrak.core.runtime.AppNavigator
import app.sirrak.core.runtime.Destination
import app.sirrak.core.runtime.NavIcon
import app.sirrak.core.runtime.PageRoute
import androidx.compose.animation.core.tween

private fun iconFor(icon: NavIcon) = when (icon) {
    NavIcon.CHAT -> Icons.Outlined.ChatBubbleOutline
    NavIcon.LIBRARY -> Icons.Outlined.LocalLibrary
    NavIcon.LAB -> Icons.Outlined.Science
    NavIcon.SETTINGS -> Icons.Outlined.Tune
}

/**
 * The app shell: bottom navigation built only from contributed destinations, one AnimatedContent
 * host. No route names live here; removing a feature removes its tab.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SirrakShell(
    destinations: List<Destination>,
    navigator: AppNavigator,
    modifier: Modifier = Modifier,
    /**
     * Renders a page the navigator pushed. The host resolves the page id through its registry, so the
     * shell never names a page and a feature can add one without touching this file. When null, pages
     * are not supported by this composition and only destinations render.
     */
    pageContent: (@Composable (PageRoute) -> Unit)? = null,
) {
    // AC-5: read the system reduced-motion preference once for the shell and hand it to every
    // destination below (the chat surface's inking star is the other reader). Called before the
    // empty-destinations early return so the composable call order stays stable.
    val reducedMotion = rememberReducedMotion()
    if (destinations.isEmpty()) {
        Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }
    val current = destinations.firstOrNull { it.id == navigator.currentId } ?: destinations.first()
    val page = navigator.currentPage
    val motion = LocalSirrakTokens.current.motion
    // U-02/M9: hide the bottom bar only when the IME actually covers the bottom of the window.
    // [WindowInsets.Companion.isImeVisible] is a visibility *flag*: while the input method is being
    // requested but its view has not been laid out yet (a hardware keyboard, or the first frame of
    // the show animation), it reads true with a zero-height IME inset. Hiding on that flag alone
    // dropped the bar's bottom padding while nothing covered the navigation strip, so the composer
    // was painted under it. Requiring a positive height keeps the bar — and its padding — until the
    // keyboard really occupies that space.
    val imeCovering = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    // 2.6.0 a11y P1-04: at a raised font scale the nav label must stay complete. labelMedium
    // overflows its item at 2.0× and ellipsises the destination name; one role down keeps the same
    // words on one line. The label still ellipsises below as a last-resort guard.
    val largeText = LocalDensity.current.fontScale >= 1.5f
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // While the keyboard is up the bottom bar is covered by it, so keeping it composed only
        // reserves its height above the keyboard and leaves a blank band under the composer.
        // Hiding it gives the transcript that height back exactly when the user is typing.
        bottomBar = {
            // A page is a focused surface: it covers the whole window and takes the bottom bar with
            // it, so a half-visible tab bar can never be mistaken for a way out.
            if (!imeCovering && page == null) {
                Column {
                    Hairline()
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                    ) {
                        destinations.forEach { destination ->
                            val selected = destination.id == current.id
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigator.select(destination.id) },
                                icon = { Icon(iconFor(destination.icon), contentDescription = null) },
                                label = {
                                    Text(
                                        text = stringResource(destination.labelRes),
                                        style = if (largeText) {
                                            MaterialTheme.typography.labelSmall
                                        } else {
                                            MaterialTheme.typography.labelMedium
                                        },
                                        maxLines = 1,
                                        // P1-22: a nav label at 200 % must ellipsise, not clip.
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())) {
            CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
                if (page != null && pageContent != null) {
                    Box(Modifier.fillMaxSize()) { pageContent.invoke(page) }
                } else if (ReducedMotion.destinationTransition(reducedMotion) == MotionTransition.NONE) {
                    // AC-5: reduced motion swaps destinations with no fade and no slide. Keyed by
                    // destination so a switch still disposes the old screen's state.
                    key(current.id) {
                        Box(Modifier.fillMaxSize()) { current.content() }
                    }
                } else {
                    AnimatedContent(
                        targetState = current,
                        transitionSpec = {
                            (fadeIn(tween(motion.standard)) +
                                slideInVertically(tween(motion.standard)) { height -> height / 28 })
                                .togetherWith(fadeOut(tween(motion.quick)))
                        },
                        label = "destination",
                    ) { destination ->
                        Box(Modifier.fillMaxSize()) { destination.content() }
                    }
                }
            }
        }
    }
}
