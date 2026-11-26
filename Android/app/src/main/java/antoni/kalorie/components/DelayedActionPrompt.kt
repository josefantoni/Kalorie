package antoni.kalorie.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import antoni.kalorie.R

data class DelayedActionPromptAction(
    val title: String,
    val onClick: () -> Unit,
)

@Composable
fun DelayedActionPrompt(
    icon: ImageVector,
    title: String,
    message: String,
    action: DelayedActionPromptAction,
    onDismiss: () -> Unit,
) {
    // MARK: - Properties

    val viewModel = remember { DelayedActionPromptViewModel() }
    val areButtonsEnabled by viewModel.areButtonsEnabled.collectAsState()
    val textFocusRequester = remember { FocusRequester() }

    // MARK: - Body

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(dismissOnClickOutside = false)) {
        PromptCard(
            icon = icon,
            title = title,
            message = message,
            actionTitle = action.title,
            onAction = action.onClick,
            actionDelayMillis = if (areButtonsEnabled) null else DelayedActionPromptViewModel.BUTTON_DELAY_MILLIS,
            close = PromptCardClose(stringResource(R.string.common_button_cancel), onDismiss),
            textFocusRequester = textFocusRequester,
        )

        // Inside the dialog, so the focus request runs once its content is composed. No focus move or
        // announcement when the button appears: either would cut TalkBack off in the middle of the message.
        LaunchedEffect(Unit) {
            textFocusRequester.requestFocus()
            viewModel.onAppear()
        }
    }
}
