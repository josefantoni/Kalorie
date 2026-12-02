package antoni.kalorie.features.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.viewmodel.compose.viewModel
import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.DailyGoalHistory
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import antoni.kalorie.core.usecases.SaveOnboardingStateUseCase
import antoni.kalorie.features.dailygoals.DailyGoalsConfigurator

class OnboardingConfigurator(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) {

    // MARK: - Functions

    @Composable
    fun createView(
        context: OnboardingContext,
        key: String,
        onGoalsChanged: (DailyGoalHistory) -> Unit,
        onFinished: (AppSettingsDomain) -> Unit,
    ) {
        val currentOnGoalsChanged by rememberUpdatedState(onGoalsChanged)
        val currentOnFinished by rememberUpdatedState(onFinished)
        val viewModel = viewModel(key = key) {
            OnboardingViewModel(
                context = context,
                makeGoalsViewModel = { onUnitChanged, onHeightUnitChanged, onChanged ->
                    DailyGoalsConfigurator(dataProvider, authProvider).makeViewModel(
                        history = context.history,
                        unit = context.appSettings.bodyWeightUnit,
                        heightUnit = context.appSettings.heightUnit,
                        alwaysLogsWeight = true,
                        onUnitChanged = onUnitChanged,
                        onHeightUnitChanged = onHeightUnitChanged,
                        onChanged = onChanged,
                    )
                },
                saveOnboardingState = SaveOnboardingStateUseCase(dataProvider, authProvider),
                onGoalsChanged = { currentOnGoalsChanged(it) },
                onFinished = { currentOnFinished(it) },
            )
        }
        OnboardingView(viewModel = viewModel)
    }
}
