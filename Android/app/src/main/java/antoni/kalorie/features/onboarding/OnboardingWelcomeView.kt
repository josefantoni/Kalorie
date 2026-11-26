package antoni.kalorie.features.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import antoni.kalorie.R

// MARK: - Body

@Composable
fun OnboardingWelcomeView(isDrawn: Boolean, onDrawn: () -> Unit, onContinue: () -> Unit) {
    OnboardingIntroView(
        greeting = stringResource(R.string.onboarding_welcome_greeting),
        message = stringResource(R.string.onboarding_welcome_introGoal),
        footnote = stringResource(R.string.onboarding_welcome_footnote),
        buttonTitle = stringResource(R.string.onboarding_welcome_button),
        isDrawn = isDrawn,
        onDrawn = onDrawn,
        onContinue = onContinue,
    )
}
