package antoni.kalorie.features.onboarding

import antoni.kalorie.R
import antoni.kalorie.core.auth.AuthProviderFake
import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.DailyGoalDomain
import antoni.kalorie.core.models.DailyGoalHistory
import antoni.kalorie.core.models.HeightUnit
import antoni.kalorie.core.networking.FirestoreDataProviderFake
import antoni.kalorie.core.usecases.FetchBodyWeightsUseCaseFake
import antoni.kalorie.core.usecases.SaveBodyWeightUnitUseCaseFake
import antoni.kalorie.core.usecases.SaveBodyWeightUseCaseFake
import antoni.kalorie.core.usecases.SaveBodyWeightUseCaseProtocol
import antoni.kalorie.core.usecases.SaveDailyGoalUseCaseFake
import antoni.kalorie.core.usecases.SaveDailyGoalUseCaseProtocol
import antoni.kalorie.core.usecases.SaveHeightUnitUseCaseFake
import antoni.kalorie.core.usecases.SaveOnboardingStateUseCase
import antoni.kalorie.core.usecases.SaveOnboardingStateUseCaseProtocol
import antoni.kalorie.features.dailygoals.DailyGoalsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {

    // MARK: - Tests

    @Test
    fun goalPath_startsOnTheWelcomeAndContinuesThroughBodyDataToTheGoal() {
        val (sut, _) = makeSUT()
        assertEquals(emptyList<OnboardingScreen>(), sut.screens.value)

        sut.onWelcomeContinueTapped()
        assertEquals(listOf(OnboardingScreen.BODY_DATA), sut.screens.value)

        sut.onBodyDataContinueTapped()
        assertEquals(listOf(OnboardingScreen.BODY_DATA, OnboardingScreen.GOAL), sut.screens.value)
    }

    @Test
    fun backFromTheGoal_thenContinueAgain_keepsOneScreenPerStep() {
        val (sut, _) = makeSUT()
        sut.onWelcomeContinueTapped()
        sut.onBodyDataContinueTapped()
        sut.onBackTapped()

        sut.onBodyDataContinueTapped()
        sut.onBodyDataContinueTapped()

        assertEquals(listOf(OnboardingScreen.BODY_DATA, OnboardingScreen.GOAL), sut.screens.value)
    }

    @Test
    fun savedGoal_neverLeadsToAWeightStep_andCompletesWithoutAWeight() = runTest {
        val (sut, recorder) = makeSUT()
        sut.onWelcomeContinueTapped()
        sut.onBodyDataContinueTapped()

        sut.onGoalSaved(DailyGoalHistory.empty)

        assertEquals(listOf(OnboardingScreen.BODY_DATA, OnboardingScreen.GOAL), sut.screens.value)
        assertEquals(listOf("completed"), recorder.states)
        assertEquals(listOf("completed"), recorder.finished.map { it.onboardingState })
    }

    @Test
    fun goalSavedAfterASkipWhoseStateWriteFailed_endsAsCompleted() = runTest {
        val (sut, recorder) = makeSUT()
        recorder.shouldThrow = true
        sut.onSkipConfirmed()
        recorder.shouldThrow = false

        sut.onGoalSaved(DailyGoalHistory.empty)

        assertEquals(listOf("completed"), recorder.states)
    }

    @Test
    fun skipAfterTheGoalWasSavedButTheStateWriteFailed_endsAsCompleted() = runTest {
        val (sut, recorder) = makeSUT()
        recorder.shouldThrow = true
        sut.onGoalSaved(DailyGoalHistory.empty)
        recorder.shouldThrow = false

        sut.onGoalSkipTapped()
        sut.onSkipConfirmed()

        assertEquals("an account with a goal must not be stored as skipped", listOf("completed"), recorder.states)
        assertEquals(listOf("completed"), recorder.finished.map { it.onboardingState })
    }

    @Test
    fun goalSkip_showsTheGoalAlertAndConfirmingSkips() = runTest {
        val (sut, recorder) = makeSUT()

        sut.onGoalSkipTapped()
        assertTrue(sut.isSkipPromptVisible.value)

        sut.onSkipConfirmed()
        assertFalse(sut.isSkipPromptVisible.value)
        assertEquals(listOf("skipped"), recorder.states)
    }

    @Test
    fun goalSkip_withAnEditedWeight_writesNoWeight_becauseItIsLoggedOnlyFromTheDashboard() = runTest {
        val goalsWeight = RecordingSaveBodyWeight()
        val (sut, _) = makeSUT(goalsSaveBodyWeight = goalsWeight)
        sut.goalsViewModel.onWeightChanged(82.0)

        sut.onGoalSkipTapped()
        sut.onSkipConfirmed()

        assertEquals(emptyList<Double>(), goalsWeight.loggedKilograms)
    }

    @Test
    fun skipDismissed_writesNothing_soTheUserCanStillFinishTheStep() = runTest {
        val (sut, recorder) = makeSUT()
        sut.onGoalSkipTapped()

        sut.onSkipDismissed()

        assertFalse(sut.isSkipPromptVisible.value)
        assertTrue(recorder.states.isEmpty())
        assertTrue(recorder.finished.isEmpty())
    }

    @Test
    fun failedStateWrite_keepsTheOnboardingOpenAndShowsTheSaveError() = runTest {
        val (sut, recorder) = makeSUT()
        recorder.shouldThrow = true

        sut.onSkipConfirmed()

        assertTrue(recorder.finished.isEmpty())
        assertEquals(R.string.settings_error_saveFailed, sut.alertItem.value?.titleRes)
        assertFalse(sut.isSaving.value)
    }

    @Test
    fun finishedSettings_keepTheOtherSettings_soTheDashboardDoesNotFallBackToDefaults() = runTest {
        val settings = AppSettingsDomain(showBodyWeight = false, bodyWeightUnit = BodyWeightUnit.LB, showGoalBars = false)
        val (sut, recorder) = makeSUT(settings = settings)

        sut.onGoalSaved(DailyGoalHistory.empty)

        assertEquals(listOf(settings.copy(onboardingState = "completed")), recorder.finished)
    }

    @Test
    fun unitsChangedOnTheGoalsScreen_reachTheFinishedSettings_soTheDashboardShowsThem() = runMainTest {
        val (sut, recorder) = makeSUT()

        sut.goalsViewModel.onUnitSelected(BodyWeightUnit.LB)
        sut.goalsViewModel.onHeightUnitSelected(HeightUnit.FT)
        runCurrent()
        sut.onGoalSaved(DailyGoalHistory.empty)

        val finished = recorder.finished.single()
        assertEquals(BodyWeightUnit.LB, finished.bodyWeightUnit)
        assertEquals(HeightUnit.FT, finished.heightUnit)
    }

    @Test
    fun stateWrite_sendsOnlyTheOnboardingState() = runTest {
        val dataProvider = FirestoreDataProviderFake()
        val (sut, _) = makeSUT(saveOnboardingState = SaveOnboardingStateUseCase(dataProvider, AuthProviderFake(userId = "user-1")))

        sut.onSkipConfirmed()

        assertEquals(listOf(setOf("onboarding_state")), dataProvider.mergedFields)
    }

    @Test
    fun skipConfirmedAgainWhileTheWriteIsInFlight_writesAndFinishesOnce() = runTest {
        val save = SuspendedSaveOnboardingState()
        val (sut, recorder) = makeSUT(saveOnboardingState = save)
        val first = launch { sut.onSkipConfirmed() }
        runCurrent()

        sut.onSkipConfirmed()
        save.finished.complete(Unit)
        first.join()

        assertEquals(1, save.callCount)
        assertEquals("a second finish would run the spotlight and review card checks again", 1, recorder.finished.size)
    }

    @Test
    fun skipWhileTheGoalSaves_withASlowSkipWrite_stillEndsAsCompleted() = runMainTest {
        val goalSave = FailableSuspendedSaveDailyGoal()
        val state = SkipHoldingSaveOnboardingState()
        val (sut, recorder) = makeSUT(saveDailyGoal = goalSave, saveOnboardingState = state)
        val saving = startSavingGoal(sut)

        sut.onGoalSkipTapped()
        var skipping: Job? = null
        if (sut.isSkipPromptVisible.value) {
            skipping = launch { sut.onSkipConfirmed() }
            runCurrent()
        }
        goalSave.result.complete(Unit)
        saving.join()
        runCurrent()
        state.skipFinished.complete(Unit)
        skipping?.join()

        assertEquals("an account with a goal must not be stored as skipped", "completed", state.states.last())
        assertEquals(listOf("completed"), recorder.finished.map { it.onboardingState })
    }

    @Test
    fun skipWhileTheGoalSaves_withAFastSkipWrite_finishesOnlyOnce() = runMainTest {
        val goalSave = FailableSuspendedSaveDailyGoal()
        val (sut, recorder) = makeSUT(saveDailyGoal = goalSave)
        val saving = startSavingGoal(sut)

        sut.onGoalSkipTapped()
        if (sut.isSkipPromptVisible.value) sut.onSkipConfirmed()
        goalSave.result.complete(Unit)
        saving.join()
        runCurrent()

        assertEquals(listOf("completed"), recorder.states)
        assertEquals("a closed onboarding must not finish again with its launch settings", 1, recorder.finished.size)
    }

    @Test
    fun goalSkip_isAvailableAgainAfterTheGoalSaveFailed() = runMainTest {
        val goalSave = FailableSuspendedSaveDailyGoal()
        val (sut, _) = makeSUT(saveDailyGoal = goalSave)
        val saving = startSavingGoal(sut)

        goalSave.result.completeExceptionally(RuntimeException("unknown"))
        saving.join()
        sut.onGoalSkipTapped()

        assertTrue(sut.isSkipPromptVisible.value)
    }

    // MARK: - Helpers

    private fun runMainTest(body: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            body()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun TestScope.startSavingGoal(sut: OnboardingViewModel): Job {
        val goals = sut.goalsViewModel
        goals.onBirthYearChanged(1990)
        goals.onHeightChanged(180)
        goals.onWeightChanged(80.0)
        val saving = launch { goals.onSaveTapped() }
        runCurrent()
        assertTrue("the goal save must be in flight", goals.isSaving.value)
        return saving
    }

    private fun makeSUT(
        settings: AppSettingsDomain = AppSettingsDomain.defaults,
        goalsSaveBodyWeight: SaveBodyWeightUseCaseProtocol = SaveBodyWeightUseCaseFake(),
        saveDailyGoal: SaveDailyGoalUseCaseProtocol = SaveDailyGoalUseCaseFake(),
        saveOnboardingState: SaveOnboardingStateUseCaseProtocol? = null,
    ): Pair<OnboardingViewModel, OnboardingRecorder> {
        val recorder = OnboardingRecorder()
        val sut = OnboardingViewModel(
            context = OnboardingContext(DailyGoalHistory.empty, settings),
            makeGoalsViewModel = { onUnitChanged, onHeightUnitChanged, onChanged ->
                DailyGoalsViewModel(
                    history = DailyGoalHistory.empty,
                    unit = settings.bodyWeightUnit,
                    heightUnit = settings.heightUnit,
                    fetchBodyWeights = FetchBodyWeightsUseCaseFake(),
                    saveDailyGoal = saveDailyGoal,
                    saveBodyWeight = goalsSaveBodyWeight,
                    saveBodyWeightUnit = SaveBodyWeightUnitUseCaseFake(),
                    saveHeightUnit = SaveHeightUnitUseCaseFake(),
                    onUnitChanged = onUnitChanged,
                    onHeightUnitChanged = onHeightUnitChanged,
                    onChanged = onChanged,
                )
            },
            saveOnboardingState = saveOnboardingState ?: recorder,
            onGoalsChanged = {},
            onFinished = { recorder.finished += it },
        )
        return sut to recorder
    }
}

private class RecordingSaveBodyWeight : SaveBodyWeightUseCaseProtocol {
    val loggedKilograms = mutableListOf<Double>()

    override suspend fun invoke(kilograms: Double, day: Instant) {
        loggedKilograms += kilograms
    }
}

private class OnboardingRecorder : SaveOnboardingStateUseCaseProtocol {
    var shouldThrow = false
    val finished = mutableListOf<AppSettingsDomain>()
    val states = mutableListOf<String>()

    override suspend fun invoke(state: String) {
        if (shouldThrow) throw RuntimeException("unknown")
        states += state
    }
}

private class SuspendedSaveOnboardingState : SaveOnboardingStateUseCaseProtocol {
    val finished = CompletableDeferred<Unit>()
    var callCount = 0
        private set

    override suspend fun invoke(state: String) {
        callCount += 1
        if (callCount == 1) finished.await()
    }
}

private class FailableSuspendedSaveDailyGoal : SaveDailyGoalUseCaseProtocol {
    val result = CompletableDeferred<Unit>()

    override suspend fun invoke(goal: DailyGoalDomain): DailyGoalHistory {
        result.await()
        return DailyGoalHistory(listOf(goal))
    }
}

private class SkipHoldingSaveOnboardingState : SaveOnboardingStateUseCaseProtocol {
    val skipFinished = CompletableDeferred<Unit>()
    val states = mutableListOf<String>()

    override suspend fun invoke(state: String) {
        if (state == "skipped") skipFinished.await()
        states += state
    }
}
