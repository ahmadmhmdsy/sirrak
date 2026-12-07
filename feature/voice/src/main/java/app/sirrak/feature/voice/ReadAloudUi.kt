package app.sirrak.feature.voice

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.LocalChatAnswerContext
import app.sirrak.core.design.SettingsNote
import app.sirrak.core.design.SettingsRow
import app.sirrak.core.design.SettingsSection
import app.sirrak.core.speech.ReadAloudActionKind
import app.sirrak.core.speech.ReadAloudController
import app.sirrak.core.speech.ReadAloudState
import app.sirrak.core.speech.ReadAloudUnavailable
import app.sirrak.core.speech.actionFor

/**
 * M13 read-aloud action on [app.sirrak.core.runtime.Slots.ChatAnswerActions]. It reads the answer
 * from [LocalChatAnswerContext] and shows nothing at all when the device has no Arabic system
 * voice — docs/58 TTS-B forbids a spinner or a dead button. The visible "synthetic speech" line
 * lives in the Settings card below.
 */
@Composable
fun ReadAloudButton(controller: ReadAloudController, modifier: Modifier = Modifier) {
    val answer = LocalChatAnswerContext.current ?: return
    val state by controller.state.collectAsStateWithLifecycle()
    when (state.actionFor(answer.messageId)) {
        ReadAloudActionKind.Hidden -> Unit
        ReadAloudActionKind.Play -> IconButton(
            onClick = { controller.speak(answer.messageId, answer.answerText) },
            modifier = modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.VolumeUp,
                contentDescription = stringResource(R.string.read_aloud_play),
                modifier = Modifier.size(20.dp),
            )
        }
        ReadAloudActionKind.Stop -> IconButton(
            onClick = { controller.stop() },
            modifier = modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Stop,
                contentDescription = stringResource(R.string.read_aloud_stop),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * Settings > Voice: the read-aloud state machine made visible. Ready names the installed engine,
 * unavailable names the fix (install an engine or Arabic voice data), and the note carries the
 * synthetic-speech disclosure and the no-shipped-voice limit. "Re-check" re-binds the engine after
 * the user installs a voice in the system settings.
 */
@Composable
fun ReadAloudSettingsSection(controller: ReadAloudController, modifier: Modifier = Modifier) {
    val state by controller.state.collectAsStateWithLifecycle()
    Column(modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        SettingsSection(title = stringResource(R.string.read_aloud_section_title)) {
            SettingsRow(
                label = stringResource(R.string.read_aloud_status),
                value = readAloudStatus(state),
            )
            if (state is ReadAloudState.Unavailable) {
                SettingsRow(
                    label = stringResource(R.string.read_aloud_recheck),
                    onClick = { controller.refresh() },
                )
            }
            if (state is ReadAloudState.Speaking) {
                SettingsRow(
                    label = stringResource(R.string.read_aloud_stop),
                    onClick = { controller.stop() },
                )
            }
            SettingsNote(stringResource(R.string.read_aloud_note))
        }
    }
}

@Composable
private fun readAloudStatus(state: ReadAloudState): String = when (state) {
    ReadAloudState.Checking -> stringResource(R.string.read_aloud_status_checking)
    is ReadAloudState.Ready -> stringResource(R.string.read_aloud_status_ready, state.engineLabel)
    is ReadAloudState.Speaking -> stringResource(R.string.read_aloud_status_ready, state.engineLabel)
    is ReadAloudState.Unavailable -> when (state.reason) {
        ReadAloudUnavailable.NO_ENGINE -> stringResource(R.string.read_aloud_status_no_engine)
        ReadAloudUnavailable.NO_ARABIC_VOICE -> stringResource(R.string.read_aloud_status_no_arabic)
        ReadAloudUnavailable.NO_OFFLINE_ARABIC_VOICE ->
            stringResource(R.string.read_aloud_status_no_offline_arabic)
    }
}
