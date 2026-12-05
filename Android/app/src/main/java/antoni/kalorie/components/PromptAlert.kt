package antoni.kalorie.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.QuestionMark
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import antoni.kalorie.R
import antoni.kalorie.core.extensions.KeyboardDoneContainer
import antoni.kalorie.core.extensions.LocalKeyboardDoneClearance
import antoni.kalorie.core.utils.AlertItem
import antoni.kalorie.core.utils.Constants

// 400 dp of card, as on iOS, plus the 16 dp SectionCard adds on each side.
private val MAX_WIDTH = 432.dp
private const val SCRIM_ALPHA = 0.4f

// The card and the Done button carry invisible padding of their own; overlapping it by this leaves 8 dp between them.
private val DONE_OVERLAP = 6.dp

@Composable
fun PromptAlert(
    icon: ImageVector,
    title: String,
    primary: PromptCardAction,
    message: String? = null,
    secondary: PromptCardAction? = null,
    isPrimaryDelayed: Boolean = false,
    input: PromptCardInput? = null,
    onCancel: (() -> Unit)? = null,
) {
    // MARK: - Body

    val onDismiss = onCancel ?: (secondary ?: primary).onClick

    val content = @Composable {
        PromptAlertContent(
            icon = icon,
            title = title,
            primary = primary,
            message = message,
            secondary = secondary,
            isPrimaryDelayed = isPrimaryDelayed,
            input = input,
            onCancel = onCancel,
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        // A dialog gets the keyboard's insets, which the Done button needs, only when it handles them itself.
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = input == null,
        ),
    ) {
        val dialogView = LocalView.current
        SideEffect {
            (dialogView.parent as? DialogWindowProvider)?.window?.setDimAmount(SCRIM_ALPHA)
        }
        if (input == null) {
            content()
        } else {
            KeyboardDoneContainer(modifier = Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                CenteredOrOnDone(clearance = LocalKeyboardDoneClearance.current, content = content)
            }
        }
    }
}

// Centred while the keyboard is hidden, right on top of the Done button while it is open.
@Composable
private fun CenteredOrOnDone(clearance: Dp, content: @Composable () -> Unit) {
    // MARK: - Properties

    // The clearance drops to zero as soon as the keyboard counts as hidden, which would move a card still on its way.
    var lastDoneHeight by remember { mutableStateOf(0.dp) }
    val doneHeight = if (clearance > 0.dp) clearance else lastDoneHeight
    SideEffect { lastDoneHeight = doneHeight }
    // What imePadding() takes from the height under systemBarsPadding().
    val keyboard = WindowInsets.ime.exclude(WindowInsets.systemBars)

    // MARK: - Body

    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val keyboardHeight = keyboard.getBottom(this)
        val reservedHeight = minOf(keyboardHeight, doneHeight.roundToPx())
        val card = measurables.first().measure(
            constraints.copy(minWidth = 0, minHeight = 0, maxHeight = (constraints.maxHeight - reservedHeight).coerceAtLeast(0)),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            card.place(
                x = (constraints.maxWidth - card.width) / 2,
                y = promptAlertCardY(
                    height = constraints.maxHeight,
                    keyboardHeight = keyboardHeight,
                    doneHeight = doneHeight.roundToPx(),
                    cardHeight = card.height,
                    doneOverlap = DONE_OVERLAP.roundToPx(),
                ),
            )
        }
    }
}

// Apart from the Dialog, so the previews can render it: they do not reliably show a dialog's window.
@Composable
private fun PromptAlertContent(
    icon: ImageVector,
    title: String,
    primary: PromptCardAction,
    message: String? = null,
    secondary: PromptCardAction? = null,
    isPrimaryDelayed: Boolean = false,
    input: PromptCardInput? = null,
    onCancel: (() -> Unit)? = null,
) {
    key(title) {
        // MARK: - Properties

        val viewModel = remember { DelayedActionPromptViewModel() }
        val areButtonsEnabled by viewModel.areButtonsEnabled.collectAsState()
        val textFocusRequester = remember { FocusRequester() }
        val inputFocusRequester = remember { FocusRequester() }
        val isDelayed = isPrimaryDelayed && !areButtonsEnabled
        val cancelDescription = stringResource(R.string.common_button_cancel)

        PromptCard(
            // Scrolls only when the card does not fit, which a text field above the keyboard can cause.
            modifier = Modifier.widthIn(max = MAX_WIDTH).verticalScroll(rememberScrollState()),
            icon = icon,
            title = title,
            message = message,
            actionTitle = primary.title,
            onAction = primary.onClick,
            isActionDestructive = primary.isDestructive,
            isActionDestructiveSecondary = primary.isDestructiveSecondary,
            actionDelayMillis = if (isDelayed) {
                DelayedActionPromptViewModel.BUTTON_DELAY_MILLIS
            } else {
                null
            },
            secondaryAction = secondary,
            close = onCancel?.let { PromptCardClose(cancelDescription, it) },
            textFocusRequester = textFocusRequester,
            input = input,
            inputFocusRequester = inputFocusRequester,
        )

        // Inside the dialog, so the focus request runs once its content is composed. No focus move or
        // announcement when the button appears: either would cut TalkBack off in the middle of the message.
        LaunchedEffect(Unit) {
            if (input == null) textFocusRequester.requestFocus() else inputFocusRequester.requestFocus()
            if (isPrimaryDelayed) viewModel.onAppear()
        }
    }
}

@Composable
fun PromptAlert(item: AlertItem, onDismiss: () -> Unit) {
    PromptAlert(
        icon = Icons.Filled.Warning,
        title = stringResource(item.titleRes),
        message = item.messageRes?.let { stringResource(it) },
        primary = PromptCardAction(stringResource(R.string.common_ok), onClick = onDismiss),
    )
}

// MARK: - Functions

// One continuous function of the keyboard's height, so the card cannot jump while the keyboard moves.
// `height` is what is left above the keyboard.
internal fun promptAlertCardY(height: Int, keyboardHeight: Int, doneHeight: Int, cardHeight: Int, doneOverlap: Int): Int {
    val centred = (height + keyboardHeight - cardHeight) / 2
    val onDone = height - minOf(keyboardHeight, doneHeight) - cardHeight + minOf(keyboardHeight, doneOverlap)
    return minOf(centred, onDone).coerceAtLeast(0)
}

// MARK: - Preview

@PreviewLightDark
@Composable
private fun ErrorPreview() {
    PromptAlertPreview {
        PromptAlertContent(
            icon = Icons.Filled.Warning,
            title = stringResource(R.string.common_error_unknown),
            message = stringResource(R.string.common_error_unknown_message),
            primary = PromptCardAction(stringResource(R.string.common_ok)) {},
        )
    }
}

@PreviewLightDark
@Composable
private fun OneButtonWithMessagePreview() {
    PromptAlertPreview {
        PromptAlertContent(
            icon = Icons.Filled.Info,
            title = "Title of the alert",
            message = "A message that explains what has happened and takes more than a single line of the card.",
            primary = PromptCardAction(stringResource(R.string.common_ok)) {},
        )
    }
}

@PreviewLightDark
@Composable
private fun ConfirmationPreview() {
    PromptAlertPreview {
        PromptAlertContent(
            icon = Icons.Filled.QuestionMark,
            title = "Do you want to continue?",
            primary = PromptCardAction(stringResource(R.string.common_button_yes)) {},
            secondary = PromptCardAction(stringResource(R.string.common_button_no)) {},
        )
    }
}

@PreviewLightDark
@Composable
private fun DestructiveConfirmationPreview() {
    PromptAlertPreview {
        PromptAlertContent(
            icon = Icons.Filled.Delete,
            title = stringResource(R.string.dashboard_confirm_deleteFood),
            primary = PromptCardAction(stringResource(R.string.common_button_yes), isDestructive = true) {},
            secondary = PromptCardAction(stringResource(R.string.common_button_no)) {},
        )
    }
}

@PreviewLightDark
@Composable
private fun CancellablePreview() {
    PromptAlertPreview {
        PromptAlertContent(
            icon = Icons.Filled.Delete,
            title = stringResource(R.string.myCreatedMeal_confirm_delete),
            primary = PromptCardAction(stringResource(R.string.myCreatedMeal_button_delete), isDestructive = true) {},
            onCancel = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun DestructiveSecondaryPreview() {
    PromptAlertPreview {
        PromptAlertContent(
            icon = Icons.Filled.Warning,
            title = "Unsaved changes",
            primary = PromptCardAction("Keep editing") {},
            secondary = PromptCardAction("Discard", isDestructive = true) {},
        )
    }
}

@PreviewLightDark
@Composable
private fun StackedButtonsPreview() {
    PromptAlertPreview {
        PromptAlertContent(
            icon = Icons.Filled.QuestionMark,
            title = "Labels too long for one row",
            primary = PromptCardAction("Yes, replace everything I have") {},
            secondary = PromptCardAction("No, keep what I have now") {},
        )
    }
}

// The countdown runs only in the interactive mode.
@PreviewLightDark
@Composable
private fun DelayedPreview() {
    PromptAlertPreview {
        PromptAlertContent(
            icon = Icons.Filled.TrackChanges,
            title = stringResource(R.string.onboarding_goalAlert_title),
            message = stringResource(R.string.onboarding_goalAlert_message),
            primary = PromptCardAction(stringResource(R.string.onboarding_button_confirmSkip)) {},
            isPrimaryDelayed = true,
            onCancel = {},
        )
    }
}

@PreviewLightDark
@Composable
private fun TextInputWithLimitPreview() {
    ReportReasonPreview(initialText = "")
}

@PreviewLightDark
@Composable
private fun TextInputOverLimitPreview() {
    ReportReasonPreview(initialText = "Wrong protein value. ".repeat(25))
}

@PreviewLightDark
@Composable
private fun DestructiveTextInputPreview() {
    var text by remember { mutableStateOf("The photo does not match the label.") }
    PromptAlertPreview {
        PromptAlertContent(
            icon = Icons.Filled.Block,
            title = stringResource(R.string.moderation_button_reject),
            primary = PromptCardAction(stringResource(R.string.moderation_button_reject), isDestructive = true) {},
            input = PromptCardInput(
                placeholder = stringResource(R.string.moderation_reject_reasonPlaceholder),
                text = text,
                onTextChange = { text = it },
            ),
            onCancel = {},
        )
    }
}

@Composable
private fun ReportReasonPreview(initialText: String) {
    var text by remember { mutableStateOf(initialText) }
    PromptAlertPreview {
        PromptAlertContent(
            icon = Icons.Outlined.Feedback,
            title = stringResource(R.string.foodItemReport_alert_title),
            primary = PromptCardAction(stringResource(R.string.foodItemReport_button_send)) {},
            input = PromptCardInput(
                placeholder = stringResource(R.string.foodItemReport_alert_placeholder),
                text = text,
                onTextChange = { text = it },
                maxLength = Constants.Firestore.REPORT_REASON_MAX_LENGTH,
            ),
            onCancel = {},
        )
    }
}

// Stands in for the dialog's window: the app's background under a scrim.
@Composable
private fun PromptAlertPreview(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = kalorieColorScheme()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .background(Color.Black.copy(alpha = SCRIM_ALPHA)),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}
