package antoni.kalorie.features.onboarding

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import antoni.kalorie.R

// MARK: - Body

@Composable
fun OnboardingSkipButton(onClick: () -> Unit, enabled: Boolean = true) {
    TextButton(onClick = onClick, enabled = enabled) {
        Text(stringResource(R.string.onboarding_button_skip))
    }
}
