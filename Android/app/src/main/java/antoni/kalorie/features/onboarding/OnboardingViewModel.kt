package antoni.kalorie.features.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import antoni.kalorie.R
import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.DailyGoalHistory
import antoni.kalorie.core.models.HeightUnit
import antoni.kalorie.core.usecases.SaveOnboardingStateUseCaseProtocol
import antoni.kalorie.core.utils.AlertItem
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.Log
import antoni.kalorie.features.dailygoals.DailyGoalsViewModel
import antoni.kalorie.macrokit.onboardingOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

typealias MakeGoalsViewModel = (
    onUnitChanged: (BodyWeightUnit) -> Unit,
    onHeightUnitChanged: (HeightUnit) -> Unit,
    onChanged: (DailyGoalHistory) -> Unit,
) -> DailyGoalsViewModel

enum class OnboardingScreen { WELCOME, BODY_DATA, GOAL }

data class OnboardingContext(
    val history: DailyGoalHistory,
    val appSettings: AppSettingsDomain,
)

class OnboardingViewModel(
    context: OnboardingContext,
    private val makeGoalsViewModel: MakeGoalsViewModel,
    private val saveOnboardingState: SaveOnboardingStateUseCaseProtocol,
    private val onGoalsChanged: (DailyGoalHistory) -> Unit,
    private val onFinished: (AppSettingsDomain) -> Unit,
) : ViewModel() {

    // MARK: - Properties

    private val _screens = MutableStateFlow(emptyList<OnboardingScreen>())
    val screens: StateFlow<List<OnboardingScreen>> = _screens
    private val _isSkipPromptVisible = MutableStateFlow(false)
    val isSkipPromptVisible: StateFlow<Boolean> = _isSkipPromptVisible
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving
    val alertItem = MutableStateFlow<AlertItem?>(null)
    val goalsViewModel: DailyGoalsViewModel by lazy {
        makeGoalsViewModel(
            { unit -> appSettings = appSettings.copy(bodyWeightUnit = unit) },
            { unit -> appSettings = appSettings.copy(heightUnit = unit) },
            { history -> viewModelScope.launch { onGoalSaved(history) } },
        )
    }

    private var appSettings = context.appSettings
    private var isGoalSaved = false

    // MARK: - Functions

    fun onWelcomeContinueTapped() {
        if (_isSaving.value) return
        _screens.value = listOf(OnboardingScreen.BODY_DATA)
    }

    fun onBodyDataContinueTapped() {
        if (_screens.value.lastOrNull() != OnboardingScreen.BODY_DATA) return
        _screens.value += OnboardingScreen.GOAL
    }

    fun onBackTapped() {
        if (_isSaving.value) return
        _screens.value = _screens.value.dropLast(1)
    }

    suspend fun onGoalSaved(savedHistory: DailyGoalHistory) {
        isGoalSaved = true
        onGoalsChanged(savedHistory)
        finish(anyStepSkipped = false)
    }

    fun onGoalSkipTapped() {
        if (_isSaving.value || goalsViewModel.isSaving.value) return
        _isSkipPromptVisible.value = true
    }

    fun onSkipDismissed() {
        _isSkipPromptVisible.value = false
    }

    suspend fun onSkipConfirmed() {
        _isSkipPromptVisible.value = false
        finish(anyStepSkipped = true)
    }

    // MARK: - Private

    private suspend fun finish(anyStepSkipped: Boolean) {
        if (_isSaving.value) return
        _isSaving.value = true
        try {
            val state = onboardingOutcome(anyStepSkipped && !isGoalSaved).wireValue
            saveOnboardingState(state)
            onFinished(appSettings.copy(onboardingState = state))
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.ONBOARDING)
            alertItem.value = AlertItem(titleRes = R.string.settings_error_saveFailed)
        } finally {
            _isSaving.value = false
        }
    }
}
