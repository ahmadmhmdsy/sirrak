package app.sirrak.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/**
 * 2.9 (UI-7): the model process stopped while answering. With saved text the notice says the model
 * stopped and what it wrote is saved; without text it says the model stopped before it began
 * answering. Both actions reload the selected model first: «متابعة» resumes the saved partial (or
 * asks the question when nothing was written), «أعد السؤال» asks the question again.
 */
@Composable
internal fun ModelProcessNotice(
    partialSaved: Boolean,
    busy: Boolean,
    onContinue: () -> Unit,
    onAskAgain: () -> Unit,
) {
    ChatNotice(
        text = stringResource(
            if (partialSaved) R.string.process_lost_partial else R.string.process_lost_before_answer,
        ),
        actions = listOf(
            NoticeAction(
                label = stringResource(R.string.process_lost_continue),
                enabled = !busy,
                onClick = onContinue,
            ),
            NoticeAction(
                label = stringResource(R.string.process_lost_ask_again),
                enabled = !busy,
                onClick = onAskAgain,
            ),
        ),
    )
}
