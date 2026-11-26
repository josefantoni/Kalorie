//
//  DashboardViewModelOnboardingTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 26.11.2026.
//

import XCTest
@testable import Kalorie

final class DashboardViewModelOnboardingTests: XCTestCase {

    // MARK: - Tests

    @MainActor
    func test_newAccount_opensTheGoalStep() async {
        let sut = makeSUT()

        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .onboarding(context()))
    }

    @MainActor
    func test_accountWithOnlyAWeight_stillOpensTheGoalStep() async {
        let sut = makeSUT(weights: [weight])

        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .onboarding(context()))
    }

    @MainActor
    func test_anEndedGoalCountsAsAGoal_soTheOnboardingNeverOpens() async {
        let recorder = SaveOnboardingStateRecorder()
        let history = DailyGoalHistory(entries: [.ended(validFrom: "2026-01-01")])
        let sut = makeSUT(history: history, saveOnboardingState: recorder)

        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .dashboard)
        XCTAssertEqual(recorder.states, ["completed"])
    }

    @MainActor
    func test_accountWithAGoalButNoWeight_showsTheDashboardAndWritesCompleted() async {
        let recorder = SaveOnboardingStateRecorder()
        let history = DailyGoalHistory(entries: [DailyGoalDomain(validFrom: "2026-01-01", kcalGoal: 2000)])
        let sut = makeSUT(history: history, saveOnboardingState: recorder)

        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .dashboard, "a returning user with a goal must not be asked to set up the app")
        XCTAssertEqual(recorder.states, ["completed"])
    }

    @MainActor
    func test_accountWithGoalAndWeight_showsTheDashboardAndWritesCompletedSilently() async {
        let recorder = SaveOnboardingStateRecorder()
        let history = DailyGoalHistory(entries: [DailyGoalDomain(validFrom: "2026-01-01", kcalGoal: 2000)])
        let sut = makeSUT(history: history, weights: [weight], saveOnboardingState: recorder)

        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .dashboard)
        XCTAssertEqual(recorder.states, ["completed"])
        XCTAssertEqual(sut.appSettings.onboardingState, "completed")
    }

    @MainActor
    func test_silentResolution_sendsOnlyTheOnboardingState_soItCannotUndoASettingsChangeMadeMeanwhile() async {
        let dataProvider = BodyWeightDataProviderFake()
        let history = DailyGoalHistory(entries: [DailyGoalDomain(validFrom: "2026-01-01", kcalGoal: 2000)])
        let sut = makeSUT(
            history: history,
            weights: [weight],
            saveOnboardingState: SaveOnboardingStateUseCase(dataProvider: dataProvider, authProvider: AuthProviderFake(userId: "user-1"))
        )

        await sut.onAppear()

        XCTAssertEqual(dataProvider.mergedFields, [["onboarding_state"]])
    }

    @MainActor
    func test_resolvedAccount_showsTheDashboardAndWritesNothing() async {
        let recorder = SaveOnboardingStateRecorder()
        let sut = makeSUT(
            settings: FetchAppSettingsUseCaseFake(stubbedSettings: .onboardingResolved),
            saveOnboardingState: recorder
        )

        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .dashboard)
        XCTAssertTrue(recorder.states.isEmpty)
    }

    @MainActor
    func test_failedSettingsRead_showsTheDashboardWithoutWriting() async {
        await assertFailedReadShowsTheDashboard(settings: FetchAppSettingsUseCaseFake(shouldThrow: true))
    }

    @MainActor
    func test_failedGoalsRead_showsTheDashboardWithoutWriting() async {
        await assertFailedReadShowsTheDashboard(goals: FetchDailyGoalsUseCaseFake(shouldThrow: true))
    }

    @MainActor
    func test_failedWeightRead_withoutAGoal_stillOpensTheOnboarding() async {
        let sut = makeSUT(fetchBodyWeights: FetchBodyWeightsUseCaseFake(shouldThrow: true))

        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .onboarding(context()))
    }

    @MainActor
    func test_failedWeightRead_withAGoal_showsTheDashboardAndWritesCompleted() async {
        let recorder = SaveOnboardingStateRecorder()
        let history = DailyGoalHistory(entries: [DailyGoalDomain(validFrom: "2026-01-01", kcalGoal: 2000)])
        let sut = makeSUT(
            history: history,
            fetchBodyWeights: FetchBodyWeightsUseCaseFake(shouldThrow: true),
            saveOnboardingState: recorder
        )

        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .dashboard)
        XCTAssertEqual(recorder.states, ["completed"])
    }

    @MainActor
    func test_foregroundAfterAFailedLaunchRead_neverOpensTheOnboarding() async {
        let settings = SwitchableFetchAppSettings()
        settings.shouldThrow = true
        let sut = makeSUT(settings: settings)
        await sut.onAppear()
        settings.shouldThrow = false

        await sut.onForeground()
        await sut.onRefresh()

        XCTAssertEqual(sut.launchState, .dashboard)
    }

    @MainActor
    func test_duringAMerge_nothingIsDecidedUntilItHasFinished() async {
        let merge = SuspendedMergeStatus()
        let settings = SwitchableFetchAppSettings()
        let sut = makeSUT(settings: settings, mergeStatus: merge)

        let launch = Task { await sut.onAppear() }
        await merge.waitUntilAwaited()

        XCTAssertEqual(sut.launchState, .deciding)
        XCTAssertEqual(settings.readCount, 0, "a read made during the merge would see the account before the replay")

        merge.finish()
        await launch.value

        XCTAssertEqual(sut.launchState, .onboarding(context()))
    }

    @MainActor
    func test_beforeTheVersionGateHasAnswered_theReadsRunButNothingIsDecided() async {
        let gate = SuspendedVersionGate()
        let settings = SwitchableFetchAppSettings()
        let sut = makeSUT(settings: settings, versionGate: gate)

        let launch = Task { await sut.onAppear() }
        await fulfillment(of: [gate.awaited], timeout: 2)

        XCTAssertEqual(sut.launchState, .deciding)
        XCTAssertEqual(settings.readCount, 1, "the reads run in parallel with the gate, only the decision waits")

        gate.answer(isUpdateRequired: false)
        await launch.value

        XCTAssertEqual(sut.launchState, .onboarding(context()))
    }

    @MainActor
    func test_updateRequired_neitherShowsTheOnboardingNorResolvesItSilently() async {
        let gate = SuspendedVersionGate()
        let recorder = SaveOnboardingStateRecorder()
        let history = DailyGoalHistory(entries: [DailyGoalDomain(validFrom: "2026-01-01", kcalGoal: 2000)])
        let sut = makeSUT(history: history, weights: [weight], saveOnboardingState: recorder, versionGate: gate)

        let launch = Task { await sut.onAppear() }
        await fulfillment(of: [gate.awaited], timeout: 2)
        gate.answer(isUpdateRequired: true)
        await launch.value

        XCTAssertEqual(sut.launchState, .deciding, "an outdated client decides nothing")
        XCTAssertTrue(recorder.states.isEmpty, "an outdated client must not write onboarding_state")
    }

    @MainActor
    func test_updateNoLongerRequired_theSameDashboardDecidesOnItsNextAppearance() async {
        let gate = VersionGateStatusFake()
        gate.stubbedIsUpdateRequired = true
        let sut = makeSUT(versionGate: gate)
        await sut.onAppear()

        gate.stubbedIsUpdateRequired = false
        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .onboarding(context()), "a lowered minimum must not cost the onboarding or hang the loader")
    }

    @MainActor
    func test_foregroundDuringTheOnboarding_readsNothing_becauseTheDashboardIsNotShown() async {
        let settings = SwitchableFetchAppSettings()
        let sut = makeSUT(settings: settings)
        await sut.onAppear()
        XCTAssertEqual(sut.launchState, .onboarding(context()))

        await sut.onForeground()

        XCTAssertEqual(settings.readCount, 1)
    }

    @MainActor
    func test_foregroundDuringTheFarewell_showsNoAlertOverIt() async {
        let foodsInRange = FetchFoodsConsumedInRangeUseCaseFake(stubbedError: URLError(.unknown))
        let sut = makeSUT(fetchFoodsInRange: foodsInRange)
        await sut.onAppear()
        sut.onOnboardingFinished(.onboardingResolved)

        await sut.onForeground()

        XCTAssertNil(sut.alertItem, "nothing may cover the farewell")
    }

    @MainActor
    func test_onboardingFinished_afterTheDayChanged_movesTheDashboardToToday() async {
        let settings = SwitchableFetchAppSettings()
        let sut = makeSUT(settings: settings)
        await sut.onAppear()
        sut.selectedDay = Date.now.addingTimeInterval(-24 * 60 * 60)

        sut.onOnboardingFinished(.onboardingResolved)
        sut.onOnboardingFarewellFinished()
        await drainMainActor()

        XCTAssertTrue(Calendar.current.isDateInToday(sut.selectedDay), "the day change skipped during the onboarding must not be lost")
        XCTAssertEqual(settings.readCount, 2)
    }

    @MainActor
    func test_launchLoadFailure_underTheOnboarding_showsNoAlertOverTheFarewell() async {
        let foods = FetchFoodsConsumedForMonthUseCaseFake(shouldThrow: true)
        let sut = makeSUT(fetchFoodsForMonth: foods)

        await sut.onAppear()

        XCTAssertNil(sut.alertItem)
        sut.onOnboardingFinished(.onboardingResolved)
        XCTAssertNil(sut.alertItem, "the failure must not look like a failed save under the farewell")
    }

    @MainActor
    func test_launchLoadFailure_underTheOnboarding_isRetriedAfterTheFarewell() async {
        let foods = FetchFoodsConsumedForMonthUseCaseFake(shouldThrow: true)
        let sut = makeSUT(hasFood: true, fetchFoodsForMonth: foods)
        await sut.onAppear()
        foods.shouldThrow = false
        foods.stubbedFoods = [makeFood()]

        sut.onOnboardingFinished(.onboardingResolved)
        sut.onOnboardingFarewellFinished()
        await drainMainActor()

        XCTAssertEqual(sut.foodsConsumed.map(\.id), ["f1"], "nothing else reloads the Dashboard after the onboarding")
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_persistingLaunchLoadFailure_isReportedAfterTheFarewell() async {
        let sut = makeSUT(fetchFoodsForMonth: FetchFoodsConsumedForMonthUseCaseFake(shouldThrow: true))
        await sut.onAppear()

        sut.onOnboardingFinished(.onboardingResolved)
        sut.onOnboardingFarewellFinished()
        await drainMainActor()

        XCTAssertNotNil(sut.alertItem)
    }

    @MainActor
    func test_launchLoadFailingAfterTheFarewell_isReported() async {
        let foods = SuspendedFailingFetchFoodsForMonth()
        let sut = makeSUT(fetchFoodsForMonth: foods)
        let launch = Task { await sut.onAppear() }
        await foods.waitUntilCalled()
        await drainMainActor()
        XCTAssertEqual(sut.launchState, .onboarding(context()))

        sut.onOnboardingFinished(.onboardingResolved)
        sut.onOnboardingFarewellFinished()
        foods.fail()
        await launch.value

        XCTAssertNotNil(sut.alertItem, "a failure that arrives late must not be lost")
    }

    @MainActor
    func test_reviewCard_waitsForTheFarewellToDisappear() async {
        let reviewStore = ReviewPromptStoreFake(loggingDays: ["2026-01-01", "2026-01-02", "2026-01-03"])
        let sut = makeSUT(hasFood: true, reviewPromptStore: reviewStore)

        await sut.onAppear()

        XCTAssertFalse(sut.isReviewCardVisible, "the card must not wait under the onboarding")

        sut.onOnboardingFinished(.onboardingResolved)
        sut.onSettingsDismissed()

        XCTAssertFalse(sut.isReviewCardVisible, "the card must not show under the farewell")

        sut.onOnboardingFarewellFinished()

        XCTAssertTrue(sut.isReviewCardVisible)
    }

    @MainActor
    func test_onboardingFinished_showsTheDashboardWithTheWrittenState() async {
        let sut = makeSUT()
        await sut.onAppear()

        sut.onOnboardingFinished(.onboardingResolved)

        XCTAssertEqual(sut.launchState, .dashboard)
        XCTAssertEqual(sut.appSettings.onboardingState, "completed")
    }

    @MainActor
    func test_signInSpotlight_waitsForTheOnboardingToClose() async {
        let store = SignInSpotlightStoreFake()
        let sut = makeSUT(isAnonymous: true, hasFood: true, spotlightStore: store)

        await sut.onAppear()

        XCTAssertFalse(sut.isSignInSpotlightVisible)
        XCTAssertNil(store.lastShownAt, "a spotlight hidden behind the onboarding must not use up its weekly slot")

        sut.onOnboardingFinished(.onboardingResolved)

        XCTAssertTrue(sut.isOnboardingFarewellVisible)
        XCTAssertFalse(sut.isSignInSpotlightVisible)
        XCTAssertNil(store.lastShownAt, "a spotlight under the farewell must not use up its weekly slot")

        sut.onOnboardingFarewellFinished()

        XCTAssertFalse(sut.isOnboardingFarewellVisible)
        XCTAssertTrue(sut.isSignInSpotlightVisible)
    }

    @MainActor
    func test_onAppear_resolvedOnboarding_showsNoFarewell() async {
        let sut = makeSUT(settings: FetchAppSettingsUseCaseFake(stubbedSettings: .onboardingResolved))

        await sut.onAppear()

        XCTAssertFalse(sut.isOnboardingFarewellVisible, "only a launch that went through the onboarding says goodbye to it")
    }

    // MARK: - Helpers

    private var weight: BodyWeightDomain { BodyWeightDomain(dayKey: "2026-01-01", kilograms: 80) }

    private func context() -> OnboardingContext {
        OnboardingContext(history: .empty, appSettings: .defaults)
    }

    @MainActor
    private func drainMainActor() async {
        for _ in 0..<100 {
            await Task.yield()
        }
    }

    @MainActor
    func test_onAppear_anonymousUserAfterSignOut_showsTheDashboardAndWritesNothing() async {
        let recorder = SaveOnboardingStateRecorder()
        let sut = makeSUT(saveOnboardingState: recorder, isAnonymous: true, isSuppressed: true)

        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .dashboard, "signing out or deleting the account provisions an empty account, not a new person")
        XCTAssertTrue(recorder.states.isEmpty, "a written state would travel with a later merge and hide the onboarding of another account")
    }

    @MainActor
    func test_onAppear_signedInUserAfterSignOut_stillDecidesByTheData() async {
        let sut = makeSUT(isAnonymous: false, isSuppressed: true)

        await sut.onAppear()

        XCTAssertNotEqual(sut.launchState, .dashboard, "an account that never passed the onboarding gets it, whatever happened on this device before")
    }

    @MainActor
    private func assertFailedReadShowsTheDashboard(
        settings: any FetchAppSettingsUseCaseProtocol = FetchAppSettingsUseCaseFake(),
        goals: (any FetchDailyGoalsUseCaseProtocol)? = nil,
        file: StaticString = #filePath,
        line: UInt = #line
    ) async {
        let recorder = SaveOnboardingStateRecorder()
        let sut = makeSUT(settings: settings, goals: goals, saveOnboardingState: recorder)

        await sut.onAppear()

        XCTAssertEqual(sut.launchState, .dashboard, file: file, line: line)
        XCTAssertTrue(recorder.states.isEmpty, file: file, line: line)
    }

    private func makeFood() -> FoodConsumedDomain {
        FoodConsumedDomain(
            id: "f1",
            foodItemId: "f1",
            foodItemKind: .catalogue,
            czName: "Jídlo",
            skName: "Jídlo",
            engName: "Food",
            weight: 100,
            date: .now,
            calories: 200,
            caloriesPerHundredGrams: 200,
            energyKJ: 837,
            protein: 10,
            carbohydrate: 20,
            carbohydrateSugar: 5,
            fat: 5,
            fatSaturated: 1,
            fatUnsaturated: 2,
            fiber: 1,
            salt: 0.2,
            mealTypeId: nil
        )
    }

    private func makeSUT(
        settings: any FetchAppSettingsUseCaseProtocol = FetchAppSettingsUseCaseFake(),
        history: DailyGoalHistory = .empty,
        goals: (any FetchDailyGoalsUseCaseProtocol)? = nil,
        weights: [BodyWeightDomain] = [],
        fetchBodyWeights: (any FetchBodyWeightsUseCaseProtocol)? = nil,
        saveOnboardingState: any SaveOnboardingStateUseCaseProtocol = SaveOnboardingStateUseCaseFake(),
        mergeStatus: any MergeStatusReporting = MergeStatusReportingFake(),
        versionGate: any VersionGateStatus = VersionGateStatusFake(),
        isAnonymous: Bool = false,
        isSuppressed: Bool = false,
        hasFood: Bool = false,
        spotlightStore: SignInSpotlightStoreFake = SignInSpotlightStoreFake(),
        reviewPromptStore: ReviewPromptStoreFake = ReviewPromptStoreFake(),
        fetchFoodsForMonth: (any FetchFoodsConsumedForMonthUseCaseProtocol)? = nil,
        fetchFoodsInRange: (any FetchFoodsConsumedInRangeUseCaseProtocol)? = nil
    ) -> DashboardViewModel {
        let food = makeFood()
        let sut = DashboardViewModel(
            fetchMealTypes: FetchMealTypesUseCaseFake(stubbedTypes: [MealTypeDomain(id: "0", name: "Meal", startMinutes: 0, endMinutes: 23 * 60)]),
            fetchFoodsConsumedForMonth: fetchFoodsForMonth ?? FetchFoodsConsumedForMonthUseCaseFake(stubbedFoods: hasFood ? [food] : []),
            fetchFoodsConsumedInRange: fetchFoodsInRange ?? FetchFoodsConsumedInRangeUseCaseFake(stubbedFoods: hasFood ? [food] : []),
            setupDefaultMeals: SetupDefaultMealsUseCaseFake(),
            confirmMealTypesEmpty: ConfirmMealTypesEmptyUseCaseFake(stubbedResult: true),
            deleteFoodConsumed: DeleteFoodConsumedUseCaseFake(),
            copyFoodsConsumed: CopyFoodsConsumedUseCaseFake(),
            assignFoodMealType: AssignFoodMealTypeUseCaseFake(),
            fetchBodyWeights: fetchBodyWeights ?? FetchBodyWeightsUseCaseFake(stubbedWeights: weights),
            fetchAppSettings: settings,
            fetchDailyGoals: goals ?? FetchDailyGoalsUseCaseFake(stubbedHistory: history),
            saveBodyWeight: SaveBodyWeightUseCaseFake(),
            saveOnboardingState: saveOnboardingState,
            mergeStatus: mergeStatus,
            versionGate: versionGate,
            authProvider: AuthProviderFake(isAnonymous: isAnonymous),
            signInSpotlightStore: spotlightStore,
            reviewPromptStore: reviewPromptStore,
            onboardingSuppressionStore: OnboardingSuppressionStoreFake(isSuppressedForAnonymousUser: isSuppressed)
        )
        addTeardownBlock { [weak sut] in
            XCTAssertNil(sut, "DashboardViewModel leaked — potential retain cycle")
        }
        return sut
    }
}

private final class SaveOnboardingStateRecorder: SaveOnboardingStateUseCaseProtocol {

    // MARK: - Properties

    private(set) var states: [String] = []

    // MARK: - Functions

    func callAsFunction(_ state: String) async throws {
        states.append(state)
    }
}

private final class SwitchableFetchAppSettings: FetchAppSettingsUseCaseProtocol {

    // MARK: - Properties

    var shouldThrow = false
    private(set) var readCount = 0

    // MARK: - Functions

    func callAsFunction() async throws -> AppSettingsDomain {
        readCount += 1
        if shouldThrow { throw URLError(.unknown) }
        return .defaults
    }
}

private final class SuspendedMergeStatus: MergeStatusReporting {

    // MARK: - Properties

    private var continuation: CheckedContinuation<Void, Never>?
    private var awaitedWaiter: CheckedContinuation<Void, Never>?

    // MARK: - Functions

    func beginMerge() {}

    func endMerge() {}

    @MainActor
    func waitUntilMergeFinished() async {
        await withCheckedContinuation {
            continuation = $0
            awaitedWaiter?.resume()
            awaitedWaiter = nil
        }
    }

    @MainActor
    func waitUntilAwaited() async {
        guard continuation == nil else { return }
        await withCheckedContinuation { awaitedWaiter = $0 }
    }

    @MainActor
    func finish() {
        continuation?.resume()
        continuation = nil
    }
}

private final class SuspendedVersionGate: VersionGateStatus {

    // MARK: - Properties

    let awaited = XCTestExpectation(description: "the launch waits for the version gate")
    private var continuation: CheckedContinuation<Bool, Never>?

    // MARK: - Functions

    @MainActor
    func waitUntilAnswered() async -> Bool {
        await withCheckedContinuation {
            continuation = $0
            awaited.fulfill()
        }
    }

    @MainActor
    func answer(isUpdateRequired: Bool) {
        continuation?.resume(returning: isUpdateRequired)
        continuation = nil
    }
}

@MainActor
private final class SuspendedFailingFetchFoodsForMonth: FetchFoodsConsumedForMonthUseCaseProtocol {

    // MARK: - Properties

    private var continuation: CheckedContinuation<Void, any Error>?

    // MARK: - Functions

    func callAsFunction(for month: Date) async throws -> [FoodConsumedDomain] {
        try await withCheckedThrowingContinuation { continuation = $0 }
        return []
    }

    func waitUntilCalled() async {
        while continuation == nil {
            await Task.yield()
        }
    }

    func fail() {
        continuation?.resume(throwing: URLError(.unknown))
        continuation = nil
    }
}
