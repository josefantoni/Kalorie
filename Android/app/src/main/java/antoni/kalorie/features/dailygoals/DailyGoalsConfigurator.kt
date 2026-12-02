package antoni.kalorie.features.dailygoals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.viewmodel.compose.viewModel
import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.DailyGoalHistory
import antoni.kalorie.core.models.HeightUnit
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import antoni.kalorie.core.usecases.FetchBodyWeightsUseCase
import antoni.kalorie.core.usecases.FetchDailyGoalsUseCase
import antoni.kalorie.core.usecases.SaveBodyWeightUnitUseCase
import antoni.kalorie.core.usecases.SaveBodyWeightUseCase
import antoni.kalorie.core.usecases.SaveDailyGoalUseCase
import antoni.kalorie.core.usecases.SaveHeightUnitUseCase

class DailyGoalsConfigurator(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) {

    // MARK: - Functions

    @Composable
    fun createView(
        history: DailyGoalHistory,
        unit: BodyWeightUnit,
        heightUnit: HeightUnit,
        presentation: DailyGoalsPresentation,
        onChanged: (DailyGoalHistory) -> Unit,
        onUnitChanged: (BodyWeightUnit) -> Unit = {},
        onHeightUnitChanged: (HeightUnit) -> Unit = {},
        key: String? = null,
        highlightsMuscleFocus: Boolean = false,
    ) {
        DailyGoalsView(
            viewModel = createViewModel(history, unit, heightUnit, onChanged, onUnitChanged, onHeightUnitChanged, key, highlightsMuscleFocus),
            presentation = presentation,
        )
    }

    @Composable
    fun createViewModel(
        history: DailyGoalHistory,
        unit: BodyWeightUnit,
        heightUnit: HeightUnit,
        onChanged: (DailyGoalHistory) -> Unit,
        onUnitChanged: (BodyWeightUnit) -> Unit = {},
        onHeightUnitChanged: (HeightUnit) -> Unit = {},
        key: String? = null,
        highlightsMuscleFocus: Boolean = false,
    ): DailyGoalsViewModel {
        val currentOnChanged by rememberUpdatedState(onChanged)
        val currentOnUnitChanged by rememberUpdatedState(onUnitChanged)
        val currentOnHeightUnitChanged by rememberUpdatedState(onHeightUnitChanged)
        return viewModel(key = key) {
            makeViewModel(
                history = history,
                unit = unit,
                heightUnit = heightUnit,
                highlightsMuscleFocus = highlightsMuscleFocus,
                onUnitChanged = { currentOnUnitChanged(it) },
                onHeightUnitChanged = { currentOnHeightUnitChanged(it) },
                onChanged = { currentOnChanged(it) },
            )
        }
    }

    fun makeViewModel(
        history: DailyGoalHistory,
        unit: BodyWeightUnit,
        heightUnit: HeightUnit,
        alwaysLogsWeight: Boolean = false,
        highlightsMuscleFocus: Boolean = false,
        onUnitChanged: (BodyWeightUnit) -> Unit = {},
        onHeightUnitChanged: (HeightUnit) -> Unit = {},
        onChanged: (DailyGoalHistory) -> Unit,
    ) = DailyGoalsViewModel(
        history = history,
        unit = unit,
        heightUnit = heightUnit,
        fetchBodyWeights = FetchBodyWeightsUseCase(dataProvider, authProvider),
        saveDailyGoal = SaveDailyGoalUseCase(
            fetchDailyGoals = FetchDailyGoalsUseCase(dataProvider, authProvider),
            dataProvider = dataProvider,
            authProvider = authProvider,
        ),
        saveBodyWeight = SaveBodyWeightUseCase(dataProvider, authProvider),
        saveBodyWeightUnit = SaveBodyWeightUnitUseCase(dataProvider, authProvider),
        saveHeightUnit = SaveHeightUnitUseCase(dataProvider, authProvider),
        alwaysLogsWeight = alwaysLogsWeight,
        highlightsMuscleFocus = highlightsMuscleFocus,
        onUnitChanged = onUnitChanged,
        onHeightUnitChanged = onHeightUnitChanged,
        onChanged = onChanged,
    )
}
