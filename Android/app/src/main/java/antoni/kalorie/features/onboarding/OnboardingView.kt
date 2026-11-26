package antoni.kalorie.features.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import antoni.kalorie.R
import antoni.kalorie.components.DelayedActionPrompt
import antoni.kalorie.components.DelayedActionPromptAction
import antoni.kalorie.components.LoaderIndicator
import antoni.kalorie.features.dailygoals.DailyGoalsPresentation
import antoni.kalorie.features.dailygoals.DailyGoalsView
import kotlinx.coroutines.launch

@Composable
fun OnboardingView(viewModel: OnboardingViewModel) {
    // MARK: - Properties

    val screens by viewModel.screens.collectAsState()
    val screen = screens.lastOrNull() ?: OnboardingScreen.WELCOME
    val isSkipPromptVisible by viewModel.isSkipPromptVisible.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val alertItem by viewModel.alertItem.collectAsState()
    // The welcome leaves the composition on the next step; coming back must not replay the drawing.
    var isWelcomeDrawn by rememberSaveable { mutableStateOf(false) }

    // MARK: - Body

    Box(modifier = Modifier.fillMaxSize()) {
        BackHandler(enabled = screens.isNotEmpty(), onBack = viewModel::onBackTapped)
        when (screen) {
            OnboardingScreen.WELCOME -> OnboardingWelcomeView(
                isDrawn = isWelcomeDrawn,
                onDrawn = { isWelcomeDrawn = true },
                onContinue = viewModel::onWelcomeContinueTapped,
            )
            OnboardingScreen.BODY_DATA -> DailyGoalsView(
                viewModel = viewModel.goalsViewModel,
                presentation = DailyGoalsPresentation.OnboardingBodyData(
                    onContinue = viewModel::onBodyDataContinueTapped,
                    onSkip = viewModel::onGoalSkipTapped,
                    onBack = viewModel::onBackTapped,
                ),
            )
            OnboardingScreen.GOAL -> DailyGoalsView(
                viewModel = viewModel.goalsViewModel,
                presentation = DailyGoalsPresentation.OnboardingGoal(
                    onSkip = viewModel::onGoalSkipTapped,
                    onBack = viewModel::onBackTapped,
                ),
            )
        }
        if (isSaving) {
            BackHandler {}
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                LoaderIndicator()
            }
        }
    }

    if (isSkipPromptVisible) SkipPrompt(viewModel)

    alertItem?.let { item ->
        AlertDialog(
            onDismissRequest = { viewModel.alertItem.value = null },
            title = { Text(stringResource(item.titleRes)) },
            text = item.messageRes?.let { message -> { Text(stringResource(message)) } },
            confirmButton = {
                TextButton(onClick = { viewModel.alertItem.value = null }) { Text(stringResource(R.string.common_ok)) }
            },
        )
    }
}

// MARK: - Sections

@Composable
private fun SkipPrompt(viewModel: OnboardingViewModel) {
    DelayedActionPrompt(
        icon = Icons.Filled.TrackChanges,
        title = stringResource(R.string.onboarding_goalAlert_title),
        message = stringResource(R.string.onboarding_goalAlert_message),
        action = DelayedActionPromptAction(stringResource(R.string.common_ok)) {
            viewModel.viewModelScope.launch { viewModel.onSkipConfirmed() }
        },
        onDismiss = viewModel::onSkipDismissed,
    )
}
