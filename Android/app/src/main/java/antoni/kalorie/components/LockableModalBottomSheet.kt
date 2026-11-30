package antoni.kalorie.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

// MARK: - Body

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockableModalBottomSheet(
    isDismissLocked: Boolean,
    onDismiss: () -> Unit,
    sheetGesturesEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isLocked by rememberUpdatedState(isDismissLocked)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { it != SheetValue.Hidden || !isLocked },
        ),
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = { sheetContentWindowInsets() },
        sheetGesturesEnabled = sheetGesturesEnabled,
    ) {
        SheetSystemBarsAppearance()
        // confirmValueChange does not stop back: Material3 calls onDismissRequest even when it vetoes hide().
        BackHandler(enabled = isDismissLocked) {}
        content()
    }
}
