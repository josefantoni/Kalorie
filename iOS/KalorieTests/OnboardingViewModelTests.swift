//
//  OnboardingViewModelTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 26.11.2026.
//

import XCTest
@testable import Kalorie

final class OnboardingViewModelTests: XCTestCase {

    // MARK: - Tests

    @MainActor
    func test_goalPath_startsOnTheWelcomeAndContinuesThroughBodyDataToTheGoal() {
        let (sut, _) = makeSUT()
        XCTAssertEqual(sut.screens, [])

        sut.onWelcomeContinueTapped()
        XCTAssertEqual(sut.screens, [.bodyData])

        sut.onBodyDataContinueTapped()
        XCTAssertEqual(sut.screens, [.bodyData, .goal])
    }

    @MainActor
    func test_backFromTheGoal_thenContinueAgain_keepsOneScreenPerStep() {
        let (sut, _) = makeSUT()
        sut.onWelcomeContinueTapped()
        sut.onBodyDataContinueTapped()
        sut.screens.removeLast()

        sut.onBodyDataContinueTapped()
        sut.onBodyDataContinueTapped()

        XCTAssertEqual(sut.screens, [.bodyData, .goal])
    }

    @MainActor
    func test_savedGoal_neverLeadsToAWeightStep_andCompletesWithoutAWeight() async {
        let (sut, recorder) = makeSUT()
        sut.onWelcomeContinueTapped()
        sut.onBodyDataContinueTapped()

        await sut.onGoalSaved(.empty)

        XCTAssertEqual(sut.screens, [.bodyData, .goal])
        XCTAssertEqual(recorder.states, ["completed"])
        XCTAssertEqual(recorder.finished.map(\.onboardingState), ["completed"])
    }

    @MainActor
    func test_goalSavedAfterASkipWhoseStateWriteFailed_endsAsCompleted() async {
        let (sut, recorder) = makeSUT()
        recorder.shouldThrow = true
        await sut.onSkipConfirmed()
        recorder.shouldThrow = false

        await sut.onGoalSaved(.empty)

        XCTAssertEqual(recorder.states, ["completed"])
    }

    @MainActor
    func test_skipAfterTheGoalWasSavedButTheStateWriteFailed_endsAsCompleted() async {
        let (sut, recorder) = makeSUT()
        recorder.shouldThrow = true
        await sut.onGoalSaved(.empty)
        recorder.shouldThrow = false

        sut.onGoalSkipTapped()
        await sut.onSkipConfirmed()

        XCTAssertEqual(recorder.states, ["completed"], "an account with a goal must not be stored as skipped")
        XCTAssertEqual(recorder.finished.map(\.onboardingState), ["completed"])
    }

    @MainActor
    func test_goalSkip_showsTheGoalAlertAndConfirmingSkips() async {
        let (sut, recorder) = makeSUT()

        sut.onGoalSkipTapped()
        XCTAssertTrue(sut.isSkipPromptVisible)

        await sut.onSkipConfirmed()
        XCTAssertFalse(sut.isSkipPromptVisible)
        XCTAssertEqual(recorder.states, ["skipped"])
    }

    @MainActor
    func test_goalSkip_withAnEditedWeight_writesNoWeight_becauseItIsLoggedOnlyFromTheDashboard() async {
        let goalsWeight = SaveBodyWeightRecorder()
        let (sut, recorder) = makeSUT(goalsSaveBodyWeight: goalsWeight)
        sut.goalsViewModel.onWeightChanged(82)

        sut.onGoalSkipTapped()
        await sut.onSkipConfirmed()

        XCTAssertEqual(goalsWeight.loggedKilograms, [])
    }

    @MainActor
    func test_skipDismissed_writesNothing_soTheUserCanStillFinishTheStep() {
        let (sut, recorder) = makeSUT()
        sut.onGoalSkipTapped()

        sut.onSkipDismissed()

        XCTAssertFalse(sut.isSkipPromptVisible)
        XCTAssertTrue(recorder.states.isEmpty)
        XCTAssertTrue(recorder.finished.isEmpty)
    }

    @MainActor
    func test_failedStateWrite_keepsTheOnboardingOpenAndShowsTheSaveError() async {
        let (sut, recorder) = makeSUT()
        recorder.shouldThrow = true

        await sut.onSkipConfirmed()

        XCTAssertTrue(recorder.finished.isEmpty)
        XCTAssertEqual(sut.alertItem?.title, L10n.Settings.errorSaveFailed)
        XCTAssertFalse(sut.isSaving)
    }

    @MainActor
    func test_finishedSettings_keepTheOtherSettings_soTheDashboardDoesNotFallBackToDefaults() async {
        let (sut, recorder) = makeSUT(
            settings: AppSettingsDomain(showBodyWeight: false, bodyWeightUnit: .lb, showGoalBars: false)
        )

        await sut.onGoalSaved(.empty)

        XCTAssertEqual(
            recorder.finished,
            [AppSettingsDomain(showBodyWeight: false, bodyWeightUnit: .lb, showGoalBars: false, onboardingState: "completed")]
        )
    }

    @MainActor
    func test_stateWrite_sendsOnlyTheOnboardingState() async {
        let dataProvider = BodyWeightDataProviderFake()
        let (sut, _) = makeSUT(
            saveOnboardingState: SaveOnboardingStateUseCase(dataProvider: dataProvider, authProvider: AuthProviderFake(userId: "user-1"))
        )

        await sut.onSkipConfirmed()

        XCTAssertEqual(dataProvider.mergedFields, [["onboarding_state"]])
    }

    @MainActor
    func test_skipConfirmedAgainWhileTheWriteIsInFlight_writesAndFinishesOnce() async {
        let save = SuspendedSaveOnboardingState()
        let (sut, recorder) = makeSUT(saveOnboardingState: save)
        let first = Task { await sut.onSkipConfirmed() }
        await save.waitUntilCalled()

        await sut.onSkipConfirmed()
        save.finish()
        await first.value

        XCTAssertEqual(save.callCount, 1)
        XCTAssertEqual(recorder.finished.count, 1, "a second finish would run the spotlight and review card checks again")
    }

    @MainActor
    func test_skipWhileTheGoalSaves_withASlowSkipWrite_stillEndsAsCompleted() async {
        let goalSave = FailableSuspendedSaveDailyGoal()
        let state = SkipHoldingSaveOnboardingState()
        let (sut, recorder) = makeSUT(saveDailyGoal: goalSave, saveOnboardingState: state)
        let saving = await startSavingGoal(of: sut, goalSave)

        sut.onGoalSkipTapped()
        var skipping: Task<Void, Never>?
        if sut.isSkipPromptVisible {
            skipping = Task { await sut.onSkipConfirmed() }
            await state.waitUntilSkipIsInFlight()
        }
        goalSave.finish()
        await saving.value
        await drainMainActor()
        state.finishSkip()
        await skipping?.value

        XCTAssertEqual(state.states.last, "completed", "an account with a goal must not be stored as skipped")
        XCTAssertEqual(recorder.finished.map(\.onboardingState), ["completed"])
    }

    @MainActor
    func test_skipWhileTheGoalSaves_withAFastSkipWrite_finishesOnlyOnce() async {
        let goalSave = FailableSuspendedSaveDailyGoal()
        let (sut, recorder) = makeSUT(saveDailyGoal: goalSave)
        let saving = await startSavingGoal(of: sut, goalSave)

        sut.onGoalSkipTapped()
        if sut.isSkipPromptVisible {
            await sut.onSkipConfirmed()
        }
        goalSave.finish()
        await saving.value
        await drainMainActor()

        XCTAssertEqual(recorder.states, ["completed"])
        XCTAssertEqual(recorder.finished.count, 1, "a closed onboarding must not finish again with its launch settings")
    }

    @MainActor
    func test_goalSkip_isAvailableAgainAfterTheGoalSaveFailed() async {
        let goalSave = FailableSuspendedSaveDailyGoal()
        let (sut, _) = makeSUT(saveDailyGoal: goalSave)
        let saving = await startSavingGoal(of: sut, goalSave)

        goalSave.fail()
        await saving.value
        sut.onGoalSkipTapped()

        XCTAssertTrue(sut.isSkipPromptVisible)
    }

    // MARK: - Helpers

    @MainActor
    private func startSavingGoal(of sut: OnboardingViewModel, _ save: FailableSuspendedSaveDailyGoal) async -> Task<Void, Never> {
        let goals = sut.goalsViewModel
        goals.birthYear = 1990
        goals.heightCm = 180
        goals.weightKilograms = 80
        let saving = Task { await goals.onSaveTapped() }
        await save.waitUntilCalled()
        return saving
    }

    @MainActor
    private func drainMainActor() async {
        for _ in 0..<10 {
            await Task.yield()
        }
    }

    private func makeSUT(
        settings: AppSettingsDomain = .defaults,
        goalsSaveBodyWeight: any SaveBodyWeightUseCaseProtocol = SaveBodyWeightUseCaseFake(),
        saveDailyGoal: any SaveDailyGoalUseCaseProtocol = SaveDailyGoalUseCaseFake(),
        saveOnboardingState: (any SaveOnboardingStateUseCaseProtocol)? = nil
    ) -> (sut: OnboardingViewModel, recorder: OnboardingRecorder) {
        let recorder = OnboardingRecorder()
        let sut = OnboardingViewModel(
            context: OnboardingContext(history: .empty, appSettings: settings),
            makeGoalsViewModel: { _, _, onChanged in
                DailyGoalsViewModel(
                    history: .empty,
                    unit: settings.bodyWeightUnit,
                    heightUnit: settings.heightUnit,
                    fetchBodyWeights: FetchBodyWeightsUseCaseFake(),
                    saveDailyGoal: saveDailyGoal,
                    saveBodyWeight: goalsSaveBodyWeight,
                    saveBodyWeightUnit: SaveBodyWeightUnitUseCaseFake(),
                    saveHeightUnit: SaveHeightUnitUseCaseFake(),
                    onChanged: onChanged
                )
            },
            saveOnboardingState: saveOnboardingState ?? recorder,
            onGoalsChanged: { _ in },
            onFinished: { recorder.finished.append($0) }
        )
        addTeardownBlock { [weak sut] in
            XCTAssertNil(sut, "OnboardingViewModel leaked — potential retain cycle")
        }
        return (sut, recorder)
    }
}

private final class OnboardingRecorder: SaveOnboardingStateUseCaseProtocol {

    // MARK: - Properties

    var shouldThrow = false
    var finished: [AppSettingsDomain] = []
    private(set) var states: [String] = []

    // MARK: - Functions

    func callAsFunction(_ state: String) async throws {
        if shouldThrow { throw URLError(.unknown) }
        states.append(state)
    }
}

private final class SuspendedSaveOnboardingState: SaveOnboardingStateUseCaseProtocol {

    // MARK: - Properties

    private(set) var callCount = 0
    private var continuation: CheckedContinuation<Void, Never>?
    private var calledWaiter: CheckedContinuation<Void, Never>?

    // MARK: - Functions

    @MainActor
    func callAsFunction(_ state: String) async throws {
        callCount += 1
        guard callCount == 1 else { return }
        await withCheckedContinuation {
            continuation = $0
            calledWaiter?.resume()
            calledWaiter = nil
        }
    }

    @MainActor
    func waitUntilCalled() async {
        guard continuation == nil else { return }
        await withCheckedContinuation { calledWaiter = $0 }
    }

    @MainActor
    func finish() {
        continuation?.resume()
        continuation = nil
    }
}

@MainActor
private final class FailableSuspendedSaveDailyGoal: SaveDailyGoalUseCaseProtocol {

    // MARK: - Properties

    private var continuation: CheckedContinuation<Void, any Error>?

    // MARK: - Functions

    func callAsFunction(_ goal: DailyGoalDomain) async throws -> DailyGoalHistory {
        try await withCheckedThrowingContinuation { continuation = $0 }
        return DailyGoalHistory(entries: [goal])
    }

    func waitUntilCalled() async {
        while continuation == nil {
            await Task.yield()
        }
    }

    func finish() {
        continuation?.resume()
    }

    func fail() {
        continuation?.resume(throwing: URLError(.unknown))
    }
}

@MainActor
private final class SkipHoldingSaveOnboardingState: SaveOnboardingStateUseCaseProtocol {

    // MARK: - Properties

    private(set) var states: [String] = []
    private var continuation: CheckedContinuation<Void, Never>?

    // MARK: - Functions

    func callAsFunction(_ state: String) async throws {
        if state == "skipped" {
            await withCheckedContinuation { continuation = $0 }
        }
        states.append(state)
    }

    func waitUntilSkipIsInFlight() async {
        while continuation == nil {
            await Task.yield()
        }
    }

    func finishSkip() {
        continuation?.resume()
        continuation = nil
    }
}
