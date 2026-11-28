package antoni.kalorie.features.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TrackChanges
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
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import antoni.kalorie.R
import antoni.kalorie.components.LoaderIndicator
import antoni.kalorie.components.PromptAlert
import antoni.kalorie.components.PromptCardAction
import antoni.kalorie.components.popTransitionSpec
import antoni.kalorie.components.predictivePopTransitionSpec
import antoni.kalorie.components.pushTransitionSpec
import antoni.kalorie.features.dailygoals.DailyGoalsPresentation
import antoni.kalorie.features.dailygoals.DailyGoalsView
import kotlinx.coroutines.launch

@Composable
fun OnboardingView(viewModel: OnboardingViewModel) {
    // MARK: - Properties

    val screens by viewModel.screens.collectAsState()
    val isSkipPromptVisible by viewModel.isSkipPromptVisible.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val alertItem by viewModel.alertItem.collectAsState()
    // The welcome leaves the composition on the next step; coming back must not replay the drawing.
    var isWelcomeDrawn by rememberSaveable { mutableStateOf(false) }

    // MARK: - Body

    Box(modifier = Modifier.fillMaxSize()) {
        NavDisplay(
            backStack = listOf(OnboardingScreen.WELCOME) + screens,
            onBack = viewModel::onBackTapped,
            transitionSpec = pushTransitionSpec<OnboardingScreen>(),
            popTransitionSpec = popTransitionSpec<OnboardingScreen>(),
            predictivePopTransitionSpec = predictivePopTransitionSpec<OnboardingScreen>(),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = { screen ->
                NavEntry(screen) {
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
                }
            },
        )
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
        PromptAlert(item = item) { viewModel.alertItem.value = null }
    }
}

// MARK: - Sections

@Composable
private fun SkipPrompt(viewModel: OnboardingViewModel) {
    PromptAlert(
        icon = Icons.Filled.TrackChanges,
        title = stringResource(R.string.onboarding_goalAlert_title),
        message = stringResource(R.string.onboarding_goalAlert_message),
        primary = PromptCardAction(
            stringResource(R.string.onboarding_button_confirmSkip),
            onClick = { viewModel.viewModelScope.launch { viewModel.onSkipConfirmed() } },
        ),
        onCancel = viewModel::onSkipDismissed,
        isPrimaryDelayed = true,
    )
}
