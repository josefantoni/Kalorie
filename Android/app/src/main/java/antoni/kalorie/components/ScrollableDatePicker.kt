package antoni.kalorie.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

// MARK: - Body

// A dialog lower than the picker squeezes the calendar into overlapping rows unless the picker scrolls.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScrollableDatePicker(state: DatePickerState) {
    DatePicker(state = state, modifier = Modifier.verticalScroll(rememberScrollState()))
}
