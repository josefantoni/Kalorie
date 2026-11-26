package antoni.kalorie.features.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import antoni.kalorie.R

// MARK: - Body

@Composable
fun OnboardingStepTitle(title: String, step: Int, count: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.onboarding_stepIndicator, step, count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
