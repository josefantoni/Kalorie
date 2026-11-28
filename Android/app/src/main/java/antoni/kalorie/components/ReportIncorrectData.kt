package antoni.kalorie.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import antoni.kalorie.R
import antoni.kalorie.core.utils.Constants

@Composable
fun ReportIncorrectDataMenu(hasReportedCurrentItem: Boolean, onReportTapped: () -> Unit) {
    // MARK: - Properties

    var isMenuVisible by remember { mutableStateOf(false) }

    // MARK: - Body

    IconButton(onClick = { isMenuVisible = true }) {
        Icon(Icons.Filled.MoreVert, contentDescription = null)
    }
    DropdownMenu(expanded = isMenuVisible, onDismissRequest = { isMenuVisible = false }, shape = RoundedCornerShape(12.dp)) {
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(
                        if (hasReportedCurrentItem) R.string.foodItemReport_button_alreadyReported else R.string.foodItemReport_button_report,
                    ),
                )
            },
            enabled = !hasReportedCurrentItem,
            onClick = {
                isMenuVisible = false
                onReportTapped()
            },
        )
    }
}

@Composable
fun ReportReasonDialog(text: String, onTextChange: (String) -> Unit, onDismiss: () -> Unit, onSend: () -> Unit) {
    PromptAlert(
        icon = Icons.Outlined.Feedback,
        title = stringResource(R.string.foodItemReport_alert_title),
        primary = PromptCardAction(stringResource(R.string.foodItemReport_button_send), onClick = onSend),
        onCancel = onDismiss,
        input = PromptCardInput(
            placeholder = stringResource(R.string.foodItemReport_alert_placeholder),
            text = text,
            onTextChange = onTextChange,
            maxLength = Constants.Firestore.REPORT_REASON_MAX_LENGTH,
        ),
    )
}
