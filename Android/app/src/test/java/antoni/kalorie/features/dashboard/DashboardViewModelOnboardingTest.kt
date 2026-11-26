package antoni.kalorie.features.dashboard

import antoni.kalorie.application.VersionGateStatus
import antoni.kalorie.application.VersionGateStatusFake
import antoni.kalorie.core.auth.AuthProviderFake
import antoni.kalorie.core.auth.MergeStatusReporting
import antoni.kalorie.core.auth.MergeStatusReportingFake
import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.BodyWeightDomain
import antoni.kalorie.core.models.DailyGoalDomain
import antoni.kalorie.core.models.DailyGoalHistory
import antoni.kalorie.core.models.FoodConsumedDomain
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.models.MealTypeDomain
import antoni.kalorie.core.networking.FirestoreDataProviderFake
import antoni.kalorie.core.usecases.AssignFoodMealTypeUseCaseFake
import antoni.kalorie.core.usecases.ConfirmMealTypesEmptyUseCaseFake
import antoni.kalorie.core.usecases.CopyFoodsConsumedUseCaseFake
import antoni.kalorie.core.usecases.DeleteFoodConsumedUseCaseFake
import antoni.kalorie.core.usecases.FetchAppSettingsUseCaseFake
import antoni.kalorie.core.usecases.FetchAppSettingsUseCaseProtocol
import antoni.kalorie.core.usecases.FetchBodyWeightsUseCaseFake
import antoni.kalorie.core.usecases.FetchDailyGoalsUseCaseFake
import antoni.kalorie.core.usecases.FetchFoodsConsumedForMonthUseCaseFake
import antoni.kalorie.core.usecases.FetchFoodsConsumedForMonthUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodsConsumedInRangeUseCaseFake
import antoni.kalorie.core.usecases.FetchMealTypesUseCaseFake
import antoni.kalorie.core.usecases.SaveBodyWeightUseCaseFake
import antoni.kalorie.core.usecases.SaveOnboardingStateUseCase
import antoni.kalorie.core.usecases.SaveOnboardingStateUseCaseFake
import antoni.kalorie.core.usecases.SaveOnboardingStateUseCaseProtocol
import antoni.kalorie.core.usecases.SetupDefaultMealsUseCaseFake
import antoni.kalorie.core.utils.isSameDay
import antoni.kalorie.features.onboarding.OnboardingContext
import antoni.kalorie.features.onboarding.OnboardingSuppressionStoreFake
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModelOnboardingTest {

    // MARK: - Tests

    @Test
    fun newAccount_opensTheGoalStep() = runTest {
        val sut = makeSUT()

        sut.onAppear()

        assertEquals(onboarding(), sut.launchState.value)
    }

    @Test
    fun accountWithOnlyAWeight_stillOpensTheGoalStep() = runTest {
        val sut = makeSUT(fetchBodyWeights = FetchBodyWeightsUseCaseFake(stubbedWeights = listOf(weight)))

        sut.onAppear()

        assertEquals(onboarding(), sut.launchState.value)
    }

    @Test
    fun anEndedGoalCountsAsAGoal_soTheOnboardingNeverOpens() = runTest {
        val recorder = SaveOnboardingStateRecorder()
        val history = DailyGoalHistory(listOf(DailyGoalDomain.ended("2026-01-01")))
        val sut = makeSUT(goals = FetchDailyGoalsUseCaseFake(stubbedHistory = history), saveOnboardingState = recorder)

        sut.onAppear()

        assertEquals(DashboardLaunchState.Dashboard, sut.launchState.value)
        assertEquals(listOf("completed"), recorder.states)
    }

    @Test
    fun accountWithAGoalButNoWeight_showsTheDashboardAndWritesCompleted() = runTest {
        val recorder = SaveOnboardingStateRecorder()
        val sut = makeSUT(
            goals = FetchDailyGoalsUseCaseFake(stubbedHistory = DailyGoalHistory(listOf(DailyGoalDomain("2026-01-01", kcalGoal = 2000.0)))),
            saveOnboardingState = recorder,
        )

        sut.onAppear()

        assertEquals("a returning user with a goal must not be asked to set up the app", DashboardLaunchState.Dashboard, sut.launchState.value)
        assertEquals(listOf("completed"), recorder.states)
    }

    @Test
    fun accountWithGoalAndWeight_showsTheDashboardAndWritesCompletedSilently() = runTest {
        val recorder = SaveOnboardingStateRecorder()
        val sut = makeSUT(
            goals = FetchDailyGoalsUseCaseFake(stubbedHistory = DailyGoalHistory(listOf(DailyGoalDomain("2026-01-01", kcalGoal = 2000.0)))),
            fetchBodyWeights = FetchBodyWeightsUseCaseFake(stubbedWeights = listOf(weight)),
            saveOnboardingState = recorder,
        )

        sut.onAppear()

        assertEquals(DashboardLaunchState.Dashboard, sut.launchState.value)
        assertEquals(listOf("completed"), recorder.states)
        assertEquals("completed", sut.appSettings.value.onboardingState)
    }

    @Test
    fun silentResolution_sendsOnlyTheOnboardingState_soItCannotUndoASettingsChangeMadeMeanwhile() = runTest {
        val dataProvider = FirestoreDataProviderFake()
        val sut = makeSUT(
            goals = FetchDailyGoalsUseCaseFake(stubbedHistory = DailyGoalHistory(listOf(DailyGoalDomain("2026-01-01", kcalGoal = 2000.0)))),
            fetchBodyWeights = FetchBodyWeightsUseCaseFake(stubbedWeights = listOf(weight)),
            saveOnboardingState = SaveOnboardingStateUseCase(dataProvider, AuthProviderFake(userId = "user-1")),
        )

        sut.onAppear()

        assertEquals(listOf(setOf("onboarding_state")), dataProvider.mergedFields)
    }

    @Test
    fun resolvedAccount_showsTheDashboardAndWritesNothing() = runTest {
        val recorder = SaveOnboardingStateRecorder()
        val sut = makeSUT(settings = FetchAppSettingsUseCaseFake(stubbedSettings = onboardingResolvedSettings), saveOnboardingState = recorder)

        sut.onAppear()

        assertEquals(DashboardLaunchState.Dashboard, sut.launchState.value)
        assertTrue(recorder.states.isEmpty())
    }

    @Test
    fun failedSettingsRead_showsTheDashboardWithoutWriting() = runTest {
        assertFailedReadShowsTheDashboard { recorder -> makeSUT(settings = FetchAppSettingsUseCaseFake(shouldThrow = true), saveOnboardingState = recorder) }
    }

    @Test
    fun failedGoalsRead_showsTheDashboardWithoutWriting() = runTest {
        assertFailedReadShowsTheDashboard { recorder -> makeSUT(goals = FetchDailyGoalsUseCaseFake(shouldThrow = true), saveOnboardingState = recorder) }
    }

    @Test
    fun failedWeightRead_withoutAGoal_stillOpensTheOnboarding() = runTest {
        val sut = makeSUT(fetchBodyWeights = FetchBodyWeightsUseCaseFake(shouldThrow = true))

        sut.onAppear()

        assertEquals(onboarding(), sut.launchState.value)
    }

    @Test
    fun failedWeightRead_withAGoal_showsTheDashboardAndWritesCompleted() = runTest {
        val recorder = SaveOnboardingStateRecorder()
        val sut = makeSUT(
            goals = FetchDailyGoalsUseCaseFake(stubbedHistory = DailyGoalHistory(listOf(DailyGoalDomain("2026-01-01", kcalGoal = 2000.0)))),
            fetchBodyWeights = FetchBodyWeightsUseCaseFake(shouldThrow = true),
            saveOnboardingState = recorder,
        )

        sut.onAppear()

        assertEquals(DashboardLaunchState.Dashboard, sut.launchState.value)
        assertEquals(listOf("completed"), recorder.states)
    }

    @Test
    fun foregroundAfterAFailedLaunchRead_neverOpensTheOnboarding() = runTest {
        val settings = SwitchableFetchAppSettings(shouldThrow = true)
        val sut = makeSUT(settings = settings)
        sut.onAppear()
        settings.shouldThrow = false

        sut.onForeground()
        sut.onRefresh()

        assertEquals(DashboardLaunchState.Dashboard, sut.launchState.value)
    }

    @Test
    fun duringAMerge_nothingIsDecidedUntilItHasFinished() = runTest {
        val merge = SuspendedMergeStatus()
        val settings = SwitchableFetchAppSettings()
        val sut = makeSUT(settings = settings, mergeStatus = merge)

        val launch = launch { sut.onAppear() }
        runCurrent()

        assertEquals(DashboardLaunchState.Deciding, sut.launchState.value)
        assertEquals("a read made during the merge would see the account before the replay", 0, settings.readCount)

        merge.finished.complete(Unit)
        launch.join()

        assertEquals(onboarding(), sut.launchState.value)
    }

    @Test
    fun beforeTheVersionGateHasAnswered_theReadsRunButNothingIsDecided() = runTest {
        val gate = SuspendedVersionGate()
        val settings = SwitchableFetchAppSettings()
        val sut = makeSUT(settings = settings, versionGate = gate)

        val launch = launch { sut.onAppear() }
        runCurrent()

        assertEquals(DashboardLaunchState.Deciding, sut.launchState.value)
        assertEquals("the reads run in parallel with the gate, only the decision waits", 1, settings.readCount)

        gate.isUpdateRequired.complete(false)
        launch.join()

        assertEquals(onboarding(), sut.launchState.value)
    }

    @Test
    fun updateRequired_neitherShowsTheOnboardingNorResolvesItSilently() = runTest {
        val gate = SuspendedVersionGate()
        val recorder = SaveOnboardingStateRecorder()
        val sut = makeSUT(
            goals = FetchDailyGoalsUseCaseFake(stubbedHistory = DailyGoalHistory(listOf(DailyGoalDomain("2026-01-01", kcalGoal = 2000.0)))),
            fetchBodyWeights = FetchBodyWeightsUseCaseFake(stubbedWeights = listOf(weight)),
            saveOnboardingState = recorder,
            versionGate = gate,
        )

        val launch = launch { sut.onAppear() }
        runCurrent()
        gate.isUpdateRequired.complete(true)
        launch.join()

        assertEquals("an outdated client decides nothing", DashboardLaunchState.Deciding, sut.launchState.value)
        assertTrue("an outdated client must not write onboarding_state", recorder.states.isEmpty())
    }

    @Test
    fun updateNoLongerRequired_theSameDashboardDecidesOnItsNextAppearance() = runTest {
        val gate = ToggleableVersionGate(isUpdateRequired = true)
        val sut = makeSUT(versionGate = gate)
        sut.onAppear()

        gate.isUpdateRequired = false
        sut.onAppear()

        assertEquals("a lowered minimum must not cost the onboarding or hang the loader", onboarding(), sut.launchState.value)
    }

    @Test
    fun foregroundDuringTheOnboarding_readsNothing_becauseTheDashboardIsNotShown() = runTest {
        val settings = SwitchableFetchAppSettings()
        val sut = makeSUT(settings = settings)
        sut.onAppear()
        assertEquals(onboarding(), sut.launchState.value)

        sut.onForeground()

        assertEquals(1, settings.readCount)
    }

    @Test
    fun foregroundDuringTheFarewell_showsNoAlertOverIt() = runTest {
        val sut = makeSUT(fetchFoodsInRange = FetchFoodsConsumedInRangeUseCaseFake(stubbedError = RuntimeException("unknown")))
        sut.onAppear()
        sut.onOnboardingFinished(onboardingResolvedSettings)

        sut.onForeground()

        assertNull("nothing may cover the farewell", sut.alertItem.value)
    }

    @Test
    fun onboardingFinished_afterTheDayChanged_movesTheDashboardToToday() = runMainTest {
        val settings = SwitchableFetchAppSettings()
        val sut = makeSUT(settings = settings)
        sut.onAppear()
        sut.selectedDay.value = Instant.now().minus(Duration.ofDays(1))

        sut.onOnboardingFinished(onboardingResolvedSettings)
        sut.onOnboardingFarewellFinished()
        runCurrent()

        assertTrue("the day change skipped during the onboarding must not be lost", sut.selectedDay.value.isSameDay(Instant.now()))
        assertEquals(2, settings.readCount)
    }

    @Test
    fun launchLoadFailure_underTheOnboarding_showsNoAlertOverTheFarewell() = runTest {
        val sut = makeSUT(fetchFoodsForMonth = SwitchableFetchFoodsForMonth(shouldThrow = true))

        sut.onAppear()

        assertNull(sut.alertItem.value)
        sut.onOnboardingFinished(onboardingResolvedSettings)
        assertNull("the failure must not look like a failed save under the farewell", sut.alertItem.value)
    }

    @Test
    fun launchLoadFailure_underTheOnboarding_isRetriedAfterTheFarewell() = runMainTest {
        val foods = SwitchableFetchFoodsForMonth(shouldThrow = true)
        val sut = makeSUT(hasFood = true, fetchFoodsForMonth = foods)
        sut.onAppear()
        foods.shouldThrow = false
        foods.foods = listOf(makeFood())

        sut.onOnboardingFinished(onboardingResolvedSettings)
        sut.onOnboardingFarewellFinished()
        runCurrent()

        assertEquals("nothing else reloads the Dashboard after the onboarding", listOf("f1"), sut.foodsConsumed.value.map { it.id })
        assertNull(sut.alertItem.value)
    }

    @Test
    fun persistingLaunchLoadFailure_isReportedAfterTheFarewell() = runMainTest {
        val sut = makeSUT(fetchFoodsForMonth = SwitchableFetchFoodsForMonth(shouldThrow = true))
        sut.onAppear()

        sut.onOnboardingFinished(onboardingResolvedSettings)
        sut.onOnboardingFarewellFinished()
        runCurrent()

        assertNotNull(sut.alertItem.value)
    }

    @Test
    fun launchLoadFailingAfterTheFarewell_isReported() = runTest {
        val foods = SuspendedFailingFetchFoodsForMonth()
        val sut = makeSUT(fetchFoodsForMonth = foods)
        val launch = launch { sut.onAppear() }
        runCurrent()
        assertEquals(onboarding(), sut.launchState.value)

        sut.onOnboardingFinished(onboardingResolvedSettings)
        sut.onOnboardingFarewellFinished()
        foods.failure.complete(Unit)
        launch.join()

        assertNotNull("a failure that arrives late must not be lost", sut.alertItem.value)
    }

    @Test
    fun reviewCard_waitsForTheFarewellToDisappear() = runTest {
        val reviewStore = ReviewPromptStoreFake(loggingDays = setOf("2026-01-01", "2026-01-02", "2026-01-03"))
        val sut = makeSUT(hasFood = true, reviewPromptStore = reviewStore)

        sut.onAppear()

        assertFalse("the card must not wait under the onboarding", sut.isReviewCardVisible.value)

        sut.onOnboardingFinished(onboardingResolvedSettings)
        sut.onSettingsDismissed()

        assertFalse("the card must not show under the farewell", sut.isReviewCardVisible.value)

        sut.onOnboardingFarewellFinished()

        assertTrue(sut.isReviewCardVisible.value)
    }

    @Test
    fun onboardingFinished_showsTheDashboardWithTheWrittenState() = runTest {
        val sut = makeSUT()
        sut.onAppear()

        sut.onOnboardingFinished(onboardingResolvedSettings)

        assertEquals(DashboardLaunchState.Dashboard, sut.launchState.value)
        assertEquals("completed", sut.appSettings.value.onboardingState)
    }

    @Test
    fun signInSpotlight_waitsForTheOnboardingToClose() = runTest {
        val store = SignInSpotlightStoreFake()
        val sut = makeSUT(isAnonymous = true, hasFood = true, spotlightStore = store)

        sut.onAppear()

        assertFalse(sut.isSignInSpotlightVisible.value)
        assertNull("a spotlight hidden behind the onboarding must not use up its weekly slot", store.lastShownAt)

        sut.onOnboardingFinished(onboardingResolvedSettings)

        assertTrue(sut.isOnboardingFarewellVisible.value)
        assertFalse(sut.isSignInSpotlightVisible.value)
        assertNull("a spotlight under the farewell must not use up its weekly slot", store.lastShownAt)

        sut.onOnboardingFarewellFinished()

        assertFalse(sut.isOnboardingFarewellVisible.value)
        assertTrue(sut.isSignInSpotlightVisible.value)
    }

    @Test
    fun onAppear_resolvedOnboarding_showsNoFarewell() = runTest {
        val sut = makeSUT(settings = FetchAppSettingsUseCaseFake(stubbedSettings = onboardingResolvedSettings))

        sut.onAppear()

        assertFalse("only a launch that went through the onboarding says goodbye to it", sut.isOnboardingFarewellVisible.value)
    }

    @Test
    fun onAppear_anonymousUserAfterSignOut_showsTheDashboardAndWritesNothing() = runTest {
        val recorder = SaveOnboardingStateRecorder()
        val sut = makeSUT(saveOnboardingState = recorder, isAnonymous = true, isSuppressed = true)

        sut.onAppear()

        assertEquals("signing out or deleting the account provisions an empty account, not a new person", DashboardLaunchState.Dashboard, sut.launchState.value)
        assertTrue("a written state would travel with a later merge and hide the onboarding of another account", recorder.states.isEmpty())
    }

    @Test
    fun onAppear_signedInUserAfterSignOut_stillDecidesByTheData() = runTest {
        val sut = makeSUT(isAnonymous = false, isSuppressed = true)

        sut.onAppear()

        assertNotEquals("an account that never passed the onboarding gets it, whatever happened on this device before", DashboardLaunchState.Dashboard, sut.launchState.value)
    }

    // MARK: - Helpers

    private val weight = BodyWeightDomain(dayKey = "2026-01-01", kilograms = 80.0)

    private fun onboarding() = DashboardLaunchState.Onboarding(OnboardingContext(DailyGoalHistory.empty, AppSettingsDomain.defaults))

    private fun runMainTest(body: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            body()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private suspend fun assertFailedReadShowsTheDashboard(makeFailingSUT: (SaveOnboardingStateRecorder) -> DashboardViewModel) {
        val recorder = SaveOnboardingStateRecorder()
        val sut = makeFailingSUT(recorder)

        sut.onAppear()

        assertEquals(DashboardLaunchState.Dashboard, sut.launchState.value)
        assertTrue(recorder.states.isEmpty())
    }

    private fun makeSUT(
        settings: FetchAppSettingsUseCaseProtocol = FetchAppSettingsUseCaseFake(),
        goals: FetchDailyGoalsUseCaseFake = FetchDailyGoalsUseCaseFake(),
        fetchBodyWeights: FetchBodyWeightsUseCaseFake = FetchBodyWeightsUseCaseFake(),
        saveOnboardingState: SaveOnboardingStateUseCaseProtocol = SaveOnboardingStateUseCaseFake(),
        mergeStatus: MergeStatusReporting = MergeStatusReportingFake(),
        versionGate: VersionGateStatus = VersionGateStatusFake(),
        isAnonymous: Boolean = false,
        isSuppressed: Boolean = false,
        hasFood: Boolean = false,
        spotlightStore: SignInSpotlightStoreFake = SignInSpotlightStoreFake(),
        reviewPromptStore: ReviewPromptStoreFake = ReviewPromptStoreFake(),
        fetchFoodsForMonth: FetchFoodsConsumedForMonthUseCaseProtocol? = null,
        fetchFoodsInRange: FetchFoodsConsumedInRangeUseCaseFake? = null,
    ): DashboardViewModel = DashboardViewModel(
        fetchMealTypes = FetchMealTypesUseCaseFake(stubbedTypes = listOf(MealTypeDomain(id = "0", name = "Meal", startMinutes = 0, endMinutes = 23 * 60))),
        fetchFoodsConsumedForMonth = fetchFoodsForMonth ?: FetchFoodsConsumedForMonthUseCaseFake(stubbedFoods = if (hasFood) listOf(makeFood()) else emptyList()),
        fetchFoodsConsumedInRange = fetchFoodsInRange ?: FetchFoodsConsumedInRangeUseCaseFake(stubbedFoods = if (hasFood) listOf(makeFood()) else emptyList()),
        setupDefaultMeals = SetupDefaultMealsUseCaseFake(),
        confirmMealTypesEmpty = ConfirmMealTypesEmptyUseCaseFake(stubbedResult = true),
        deleteFoodConsumed = DeleteFoodConsumedUseCaseFake(),
        copyFoodsConsumed = CopyFoodsConsumedUseCaseFake(),
        assignFoodMealType = AssignFoodMealTypeUseCaseFake(),
        fetchBodyWeights = fetchBodyWeights,
        fetchAppSettings = settings,
        fetchDailyGoals = goals,
        saveBodyWeight = SaveBodyWeightUseCaseFake(),
        saveOnboardingState = saveOnboardingState,
        mergeStatus = mergeStatus,
        versionGate = versionGate,
        authProvider = AuthProviderFake(isAnonymous = isAnonymous),
        signInSpotlightStore = spotlightStore,
        reviewPromptStore = reviewPromptStore,
        onboardingSuppressionStore = OnboardingSuppressionStoreFake(isSuppressedForAnonymousUser = isSuppressed),
    )

    private fun makeFood() = FoodConsumedDomain(
        id = "f1",
        foodItemId = "f1",
        foodItemKind = FoodItemKind.CATALOGUE,
        czName = "Jídlo",
        skName = "Jídlo",
        engName = "Food",
        weight = 100.0,
        date = Instant.now(),
        calories = 200,
        caloriesPerHundredGrams = 200.0,
        energyKJ = 837.0,
        protein = 10.0,
        carbohydrate = 20.0,
        carbohydrateSugar = 5.0,
        fat = 5.0,
        fatSaturated = 1.0,
        fatUnsaturated = 2.0,
        fiber = 1.0,
        salt = 0.2,
        mealTypeId = null,
    )
}

private class SaveOnboardingStateRecorder : SaveOnboardingStateUseCaseProtocol {
    val states = mutableListOf<String>()

    override suspend fun invoke(state: String) {
        states += state
    }
}

private class SwitchableFetchAppSettings(var shouldThrow: Boolean = false) : FetchAppSettingsUseCaseProtocol {
    var readCount = 0

    override suspend fun invoke(): AppSettingsDomain {
        readCount += 1
        if (shouldThrow) throw RuntimeException("unknown")
        return AppSettingsDomain.defaults
    }
}

private class SuspendedMergeStatus : MergeStatusReporting {
    val finished = CompletableDeferred<Unit>()

    override fun beginMerge() = Unit

    override fun endMerge() = Unit

    override suspend fun waitUntilMergeFinished() = finished.await()
}

private class SuspendedVersionGate : VersionGateStatus {
    val isUpdateRequired = CompletableDeferred<Boolean>()

    override suspend fun waitUntilAnswered(): Boolean = isUpdateRequired.await()
}

private class ToggleableVersionGate(var isUpdateRequired: Boolean) : VersionGateStatus {
    override suspend fun waitUntilAnswered(): Boolean = isUpdateRequired
}

private class SwitchableFetchFoodsForMonth(var shouldThrow: Boolean) : FetchFoodsConsumedForMonthUseCaseProtocol {
    var foods = emptyList<FoodConsumedDomain>()

    override suspend fun invoke(month: Instant): List<FoodConsumedDomain> {
        if (shouldThrow) throw RuntimeException("unknown")
        return foods
    }
}

private class SuspendedFailingFetchFoodsForMonth : FetchFoodsConsumedForMonthUseCaseProtocol {
    val failure = CompletableDeferred<Unit>()

    override suspend fun invoke(month: Instant): List<FoodConsumedDomain> {
        failure.await()
        throw RuntimeException("unknown")
    }
}
