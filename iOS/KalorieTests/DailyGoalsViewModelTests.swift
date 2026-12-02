//
//  DailyGoalsViewModelTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 08.11.2026.
//

import XCTest
@testable import Kalorie

final class DailyGoalsViewModelTests: XCTestCase {

    // MARK: - Prefill

    func test_init_percentGoalWithTwoDecimals_prefillsLosslessAndCanSave() {
        var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: 2000, macroMode: .percent)
        goal.proteinPercent = 33.33
        goal.carbsPercent = 33.33
        goal.fatPercent = 33.34
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        XCTAssertEqual(sut.protein, 33.33)
        XCTAssertEqual(sut.fat, 33.34)
        XCTAssertFalse(sut.isPercentSumInvalid)
        XCTAssertFalse(sut.canSave, "nothing has changed yet")
        sut.kcalText = "2100"
        XCTAssertTrue(sut.canSave)
    }

    func test_canContinueFromBodyData_waitsForEveryFieldTheEstimateNeeds_soTheGoalStepAlwaysShowsIt() {
        let sut = makeSUT()
        XCTAssertFalse(sut.canContinueFromBodyData)

        sut.birthYear = 1990
        XCTAssertFalse(sut.canContinueFromBodyData)

        sut.heightCm = 180
        XCTAssertFalse(sut.canContinueFromBodyData)

        sut.onWeightChanged(80)
        XCTAssertTrue(sut.canContinueFromBodyData)
        XCTAssertNotNil(sut.estimate)
    }

    @MainActor
    func test_canSave_isDisabledUntilAnInputChangesAndAgainWhenItIsChangedBack() {
        var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: 2000, macroMode: .percent)
        goal.proteinPercent = 20
        goal.carbsPercent = 50
        goal.fatPercent = 30
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        XCTAssertFalse(sut.canSave)
        sut.kcalText = "2100"
        XCTAssertTrue(sut.canSave)
        sut.kcalText = "2000"
        XCTAssertFalse(sut.canSave)
        sut.activityLevel = .high
        XCTAssertTrue(sut.canSave)
    }

    func test_canSave_prefillingTheLatestWeightDoesNotCountAsAChange() async {
        var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: 2000, macroMode: .percent)
        goal.proteinPercent = 20
        goal.carbsPercent = 50
        goal.fatPercent = 30
        let sut = makeSUT(
            history: DailyGoalHistory(entries: [goal]),
            fetchBodyWeights: FetchBodyWeightsUseCaseFake(stubbedWeights: [BodyWeightDomain(dayKey: "2026-10-01", kilograms: 81.3)])
        )
        await sut.onAppear()
        XCTAssertEqual(sut.weightKilograms, 81.3)
        XCTAssertFalse(sut.canSave)
    }

    func test_canSave_prefillingTheLatestWeightWithoutAnActiveGoalDoesNotCountAsAChange() async {
        var entry = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: nil)
        entry.sex = .male
        entry.birthYear = 1990
        entry.heightCm = 180
        let sut = makeSUT(
            history: DailyGoalHistory(entries: [entry]),
            fetchBodyWeights: FetchBodyWeightsUseCaseFake(stubbedWeights: [BodyWeightDomain(dayKey: "2026-10-01", kilograms: 81.3)])
        )
        await sut.onAppear()
        XCTAssertEqual(sut.weightKilograms, 81.3)
        XCTAssertNotNil(sut.estimate)
        XCTAssertFalse(sut.canSave)
    }

    func test_canSave_prefillingTheLatestWeightAfterTypingKcalStaysEnabledAndKeepsTheTypedValue() async {
        var entry = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: nil)
        entry.sex = .male
        entry.birthYear = 1990
        entry.heightCm = 180
        let sut = makeSUT(
            history: DailyGoalHistory(entries: [entry]),
            fetchBodyWeights: FetchBodyWeightsUseCaseFake(stubbedWeights: [BodyWeightDomain(dayKey: "2026-10-01", kilograms: 81.3)])
        )
        sut.kcalText = "2345"
        await sut.onAppear()
        XCTAssertEqual(sut.kcalText, "2345")
        XCTAssertTrue(sut.canSave)
    }

    // MARK: - Weight logging

    func test_save_withoutTouchingTheWeight_doesNotLogItAsTodaysMeasurement() async {
        let recorder = SaveBodyWeightRecorder()
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent, kcal: 2600)]), saveBodyWeight: recorder)
        sut.kcalText = "2700"
        await sut.onSaveTapped()
        XCTAssertTrue(sut.didFinish)
        XCTAssertTrue(recorder.loggedKilograms.isEmpty)
    }

    func test_save_afterEditingTheWeight_logsTheNewWeight() async {
        let recorder = SaveBodyWeightRecorder()
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent, kcal: 2600)]), saveBodyWeight: recorder)
        sut.weightKilograms = 88
        await sut.onSaveTapped()
        XCTAssertEqual(recorder.loggedKilograms, [88])
    }

    func test_save_afterOpeningThePickerOnTheDefaultWeight_doesNotLogIt() async {
        let recorder = SaveBodyWeightRecorder()
        let sut = makeSUT(saveBodyWeight: recorder)
        sut.onWeightTapped()
        await sut.onSaveTapped()
        XCTAssertTrue(sut.didFinish)
        XCTAssertTrue(recorder.loggedKilograms.isEmpty)
    }

    func test_save_alwaysLoggingWeight_withTheDefaultWeightLeftOnTheWheel_logsIt() async {
        let recorder = SaveBodyWeightRecorder()
        let sut = makeSUT(saveBodyWeight: recorder, alwaysLogsWeight: true)
        sut.onWeightTapped()
        await sut.onSaveTapped()
        XCTAssertEqual(recorder.loggedKilograms, [Constants.BodyWeight.defaultKilograms])
    }

    func test_save_alwaysLoggingWeight_withAWeightPrefilledFromAnOlderEntry_logsItForToday() async {
        let recorder = SaveBodyWeightRecorder()
        let sut = makeSUT(
            fetchBodyWeights: FetchBodyWeightsUseCaseFake(stubbedWeights: [BodyWeightDomain(dayKey: "2026-10-01", kilograms: 81.3)]),
            saveBodyWeight: recorder,
            alwaysLogsWeight: true
        )
        await sut.onAppear()
        sut.kcalText = "2100"
        await sut.onSaveTapped()
        XCTAssertEqual(recorder.loggedKilograms, [81.3])
    }

    func test_save_alwaysLoggingWeight_whenTodayAlreadyHasAnEntry_logsNothing() async {
        let recorder = SaveBodyWeightRecorder()
        let today = BodyWeightDayKey.make(from: Date())
        let sut = makeSUT(
            fetchBodyWeights: FetchBodyWeightsUseCaseFake(stubbedWeights: [BodyWeightDomain(dayKey: today, kilograms: 81.3)]),
            saveBodyWeight: recorder,
            alwaysLogsWeight: true
        )
        await sut.onAppear()
        sut.kcalText = "2100"
        await sut.onSaveTapped()
        XCTAssertTrue(sut.didFinish)
        XCTAssertTrue(recorder.loggedKilograms.isEmpty)
    }

    func test_save_afterPickingTheDefaultWeight_logsIt() async {
        let recorder = SaveBodyWeightRecorder()
        let sut = makeSUT(saveBodyWeight: recorder)
        sut.onWeightTapped()
        sut.onWeightChanged(Constants.BodyWeight.defaultKilograms)
        await sut.onSaveTapped()
        XCTAssertEqual(recorder.loggedKilograms, [Constants.BodyWeight.defaultKilograms])
    }

    func test_onAppear_weightTappedBeforeTheFetchReturns_prefillsTheLatestWeightAndDoesNotLogIt() async {
        let recorder = SaveBodyWeightRecorder()
        let fetch = SuspendedFetchBodyWeights(weights: [BodyWeightDomain(dayKey: "2026-11-09", kilograms: 82.5)])
        let sut = makeSUT(fetchBodyWeights: fetch, saveBodyWeight: recorder)
        let task = Task { await sut.onAppear() }
        await fetch.waitUntilRequested()
        sut.onWeightTapped()
        fetch.resume()
        await task.value
        XCTAssertEqual(sut.weightKilograms, 82.5)
        await sut.onSaveTapped()
        XCTAssertTrue(recorder.loggedKilograms.isEmpty)
    }

    func test_onAppear_weightPickedBeforeTheFetchReturns_keepsThePickedWeight() async {
        let fetch = SuspendedFetchBodyWeights(weights: [BodyWeightDomain(dayKey: "2026-11-09", kilograms: 82.5)])
        let sut = makeSUT(fetchBodyWeights: fetch)
        let task = Task { await sut.onAppear() }
        await fetch.waitUntilRequested()
        sut.onWeightTapped()
        sut.onWeightChanged(91)
        fetch.resume()
        await task.value
        XCTAssertEqual(sut.weightKilograms, 91)
    }

    func test_save_poundsWeightRoundTrippedThroughThePicker_doesNotLogIt() async {
        let recorder = SaveBodyWeightRecorder()
        let sut = makeSUT(
            history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent, kcal: 2600)]),
            unit: .lb,
            saveBodyWeight: recorder
        )
        sut.onWeightChanged(BodyWeightUnit.lb.kilograms(from: Double(BodyWeightUnit.lb.tenths(kilograms: 80)) / 10))
        sut.kcalText = "2700"
        await sut.onSaveTapped()
        XCTAssertTrue(sut.didFinish)
        XCTAssertTrue(recorder.loggedKilograms.isEmpty)
    }

    func test_save_kilogramWeightRoundedToTheDisplayedTenth_doesNotLogIt() async {
        var goal = profileGoal(macroMode: .percent, kcal: 2600)
        goal.weightKg = 80.25
        let recorder = SaveBodyWeightRecorder()
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]), saveBodyWeight: recorder)
        sut.onWeightChanged(80.3)
        sut.kcalText = "2700"
        await sut.onSaveTapped()
        XCTAssertTrue(recorder.loggedKilograms.isEmpty)
    }

    func test_save_weightMovedByOneTenth_logsIt() async {
        let recorder = SaveBodyWeightRecorder()
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent, kcal: 2600)]), saveBodyWeight: recorder)
        sut.onWeightChanged(80.1)
        await sut.onSaveTapped()
        XCTAssertEqual(recorder.loggedKilograms, [80.1])
    }

    func test_init_gramsGoalWithTwoDecimals_prefillsLossless() {
        var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: 2000, macroMode: .grams)
        goal.proteinGrams = 152.25
        goal.carbsGrams = 200
        goal.fatGrams = 60
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        XCTAssertEqual(sut.protein, 152.25)
    }

    func test_init_afterEndedGoal_prefillsProfileFromEarlierEntry() {
        var goal = DailyGoalDomain(validFrom: "2026-01-01", kcalGoal: 1900, macroMode: .percent)
        goal.sex = .female
        goal.birthYear = 1990
        goal.heightCm = 165
        goal.weightKg = 60
        goal.activityLevel = .light
        let history = DailyGoalHistory(entries: [goal, .ended(validFrom: "2026-02-01")])
        let sut = makeSUT(history: history)
        XCTAssertFalse(sut.hasActiveGoal)
        XCTAssertEqual(sut.sex, .female)
        XCTAssertEqual(sut.birthYear, 1990)
        XCTAssertEqual(sut.heightCm, 165)
        XCTAssertEqual(sut.weightKilograms, 60)
        XCTAssertEqual(sut.activityLevel, .light)
    }

    // MARK: - Macro mode

    func test_macroModeToGrams_withEmptyKcal_keepsPercentModeAndTexts() {
        let sut = makeSUT()
        sut.kcalText = ""
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroMode, .percent)
        XCTAssertEqual(sut.proteinText, "20")
        XCTAssertEqual(sut.carbsText, "50")
        XCTAssertEqual(sut.fatText, "30")
    }

    func test_macroModeToGrams_withEmptyKcal_publishesChangeSoTheControlSnapsBack() {
        let sut = makeSUT()
        sut.kcalText = ""
        var changeCount = 0
        let cancellable = sut.objectWillChange.sink { changeCount += 1 }
        sut.onMacroModeChanged(.grams)
        XCTAssertGreaterThanOrEqual(changeCount, 1)
        cancellable.cancel()
    }

    func test_macroModeHint_isNilUntilASwitchIsRejected() {
        let sut = makeSUT()
        sut.carbsText = ""
        XCTAssertNil(sut.macroModeHint)
    }

    func test_macroModeHint_afterRejectedSwitchWithOneEmptyMacro_asksForAllThreeMacros() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.carbsText = ""
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroModeHint, L10n.Goals.hintMacroModeIncomplete)
    }

    func test_macroModeHint_afterRejectedSwitchToGramsWithEmptyKcal_asksForKcal() {
        let sut = makeSUT()
        sut.kcalText = ""
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroModeHint, L10n.Goals.hintMacroModeNeedsKcal)
    }

    func test_macroModeHint_inGramsModeWithKcalCleared_showsAfterSwitchingToPercentAndBack() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.onMacroModeChanged(.grams)
        sut.kcalText = ""
        sut.onMacroModeChanged(.percent)
        XCTAssertEqual(sut.macroMode, .percent)
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroMode, .percent)
        XCTAssertEqual(sut.macroModeHint, L10n.Goals.hintMacroModeNeedsKcal)
    }

    func test_rejectedMacroModeSwitch_requestsKcalFocusOnEveryRejection() {
        let sut = makeSUT()
        sut.kcalText = ""
        sut.onMacroModeChanged(.grams)
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.kcalFocusRequestCount, 2)
    }

    func test_acceptedMacroModeSwitch_doesNotRequestKcalFocus() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.kcalFocusRequestCount, 0)
    }

    func test_macroModeHint_disappearsOnceTheBlockingFieldIsFilled() {
        let sut = makeSUT()
        sut.kcalText = ""
        sut.onMacroModeChanged(.grams)
        sut.kcalText = "2000"
        XCTAssertNil(sut.macroModeHint)
    }

    func test_macroModeHint_disappearsAfterASuccessfulSwitch() {
        let sut = makeSUT()
        sut.kcalText = ""
        sut.onMacroModeChanged(.grams)
        sut.kcalText = "2000"
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroMode, .grams)
        XCTAssertNil(sut.macroModeHint)
    }

    func test_macroModeHint_doesNotReturnWithoutANewSwitchAttempt() {
        let sut = makeSUT()
        sut.kcalText = ""
        sut.onMacroModeChanged(.grams)
        sut.kcalText = "2000"
        sut.kcalText = ""
        XCTAssertNil(sut.macroModeHint)
    }

    func test_macroModeHint_incompleteMacrosDoesNotReturnWithoutANewSwitchAttempt() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.carbsText = ""
        sut.onMacroModeChanged(.grams)
        sut.carbsText = "50"
        sut.carbsText = ""
        XCTAssertNil(sut.macroModeHint)
    }

    func test_macroModeHint_needsKcalWithAnInvalidSplit_disappearsWhenKcalIsTyped() {
        let sut = makeSUT()
        sut.kcalText = ""
        sut.proteinText = "30"
        sut.carbsText = "30"
        sut.fatText = "30"
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroModeHint, L10n.Goals.hintMacroModeNeedsKcal)

        sut.kcalText = "2000"
        XCTAssertNil(sut.macroModeHint)
    }

    func test_macroModeHint_doesNotTurnIntoTheNeedsKcalMessageWhenTheLastMacroIsFilled() {
        let sut = makeSUT()
        sut.kcalText = ""
        sut.proteinText = "20"
        sut.carbsText = "50"
        sut.fatText = ""
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroModeHint, L10n.Goals.hintMacroModeIncomplete)

        sut.fatText = "30"
        XCTAssertNil(sut.macroModeHint)
        XCTAssertEqual(sut.kcalFocusRequestCount, 0)
    }

    func test_rejectedMacroModeSwitch_withIncompleteMacros_doesNotRequestKcalFocus() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.carbsText = ""
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroModeHint, L10n.Goals.hintMacroModeIncomplete)
        XCTAssertEqual(sut.kcalFocusRequestCount, 0)
    }

    func test_macroModeToGrams_withPercentsNotSummingTo100_convertsTheTypedPercentsAndMovesTheKcalGoal() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.proteinText = "20"
        sut.carbsText = "50"
        sut.fatText = "20"

        sut.onMacroModeChanged(.grams)

        XCTAssertEqual(sut.macroMode, .grams)
        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["100", "250", "44"])
        XCTAssertEqual(sut.kcalText, "1796")
        XCTAssertNil(sut.macroModeHint)
    }

    func test_macroModeBackToPercent_afterAnInvalidSplit_matchesTheGrams() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.fatText = "20"
        sut.onMacroModeChanged(.grams)

        sut.onMacroModeChanged(.percent)

        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["22", "56", "22"])
        XCTAssertEqual(sut.kcalText, "1796")
    }

    func test_macroModeToGrams_withAllZeroPercents_keepsTheKcalGoal() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.proteinText = "0"
        sut.carbsText = "0"
        sut.fatText = "0"

        sut.onMacroModeChanged(.grams)

        XCTAssertEqual(sut.kcalText, "2000")
    }

    func test_macroModeToGrams_withEmptyKcalAndPercentsNotSummingTo100_asksForKcalFirst() {
        let sut = makeSUT()
        sut.kcalText = ""
        sut.fatText = "20"
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroModeHint, L10n.Goals.hintMacroModeNeedsKcal)
    }

    func test_kcalOfEnteredGramsDifferingFromGoal_gramsMatchingTheGoal_isNil() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.onMacroModeChanged(.grams)
        sut.proteinText = "100"
        sut.carbsText = "200"
        sut.fatText = "100"
        XCTAssertEqual(sut.kcalText, "2100")
        XCTAssertNil(sut.kcalOfEnteredGramsDifferingFromGoal)
    }

    func test_kcalOfEnteredGramsDifferingFromGoal_storedGoalNotMatchingItsGrams_isTheGramsKcal() {
        let sut = makeSUT(history: gramsHistory(kcal: 2500))
        XCTAssertEqual(sut.kcalOfEnteredGramsDifferingFromGoal, 2100)
    }

    func test_kcalTyped_inGramsMode_rescalesTheGramsInTheSameRatio() {
        let sut = makeSUT(history: gramsHistory(kcal: 2100))
        sut.kcalText = "4200"
        sut.onKcalEditingEnded()
        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["200", "400", "200"])
        XCTAssertNil(sut.kcalOfEnteredGramsDifferingFromGoal)
    }

    func test_kcalTyped_inGramsModeKeyByKey_scalesFromTheSplitBeforeTheFirstKey() {
        let sut = makeSUT(history: gramsHistory(kcal: 2100))
        for text in ["210", "21", "2", "", "4", "42", "420", "4200"] {
            sut.kcalText = text
        }
        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["100", "200", "100"])
        sut.onKcalEditingEnded()
        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["200", "400", "200"])
    }

    func test_kcalErased_inGramsMode_thenMacroStepped_keepsTheOtherGrams() {
        let sut = makeSUT(history: gramsHistory(kcal: 2100))
        for text in ["210", "21", "2", ""] {
            sut.kcalText = text
        }
        sut.onStep(.protein, direction: 1)
        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["105", "200", "100"])
    }

    func test_macroStep_withTypedKcalStillBeingEdited_rescalesBeforeStepping() {
        let sut = makeSUT(history: gramsHistory(kcal: 2100))
        sut.kcalText = "4200"
        sut.onStep(.protein, direction: 1)
        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["205", "400", "200"])
        XCTAssertEqual(sut.kcalText, "4220")
    }

    func test_canSave_typedKcalThatWillRescaleGramsOutOfRange_isDisabledBeforeEditingEnds() {
        let sut = makeSUT(history: gramsHistory(kcal: 2100))
        (sut.proteinText, sut.carbsText, sut.fatText) = ("150", "400", "80")
        sut.kcalText = "8000"
        XCTAssertFalse(sut.canSave)
    }

    func test_canSave_typedKcalThatWillRescaleGramsBackIntoRange_isEnabledBeforeEditingEnds() {
        let sut = makeSUT(history: gramsHistory(kcal: 2100))
        (sut.proteinText, sut.carbsText, sut.fatText) = ("150", "400", "80")
        sut.kcalText = "8000"
        sut.onKcalEditingEnded()
        sut.kcalText = "2500"
        XCTAssertTrue(sut.canSave)
    }

    func test_canSave_typedKcalThatWillRestoreTheStoredGoal_isDisabledBeforeEditingEnds() {
        let sut = makeSUT(history: gramsHistory(kcal: 2100))
        sut.kcalText = "4200"
        sut.onKcalEditingEnded()
        sut.kcalText = "2100"
        XCTAssertFalse(sut.canSave)
    }

    func test_kcalAssignedUnchanged_inGramsMode_keepsAStoredMismatch() {
        let sut = makeSUT(history: gramsHistory(kcal: 2500))
        sut.kcalText = sut.kcalText
        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["100", "200", "100"])
    }

    func test_macroEdited_inGramsMode_doesNotRescaleTheOtherGrams() {
        let sut = makeSUT(history: gramsHistory(kcal: 2100))
        sut.proteinText = "150"
        XCTAssertEqual(sut.kcalText, "2300")
        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["150", "200", "100"])
    }

    func test_kcalOfEnteredGramsDifferingFromGoal_afterSwitchingASplitToGrams_ignoresTheRoundingOfWholeGrams() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.proteinText = "20"
        sut.carbsText = "50"
        sut.fatText = "30"
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroMode, .grams)
        XCTAssertEqual(sut.kcalOfEnteredGrams, 2003)
        XCTAssertNil(sut.kcalOfEnteredGramsDifferingFromGoal)
    }

    func test_kcalOfEnteredGramsDifferingFromGoal_justBeyondTheTolerance_isTheGramsKcal() {
        XCTAssertNil(makeSUT(history: gramsHistory(kcal: 2090)).kcalOfEnteredGramsDifferingFromGoal)
        XCTAssertEqual(makeSUT(history: gramsHistory(kcal: 2089)).kcalOfEnteredGramsDifferingFromGoal, 2100)
    }

    func test_kcalOfEnteredGramsDifferingFromGoal_withEmptyKcalGoal_isNil() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.onMacroModeChanged(.grams)
        sut.kcalText = ""
        XCTAssertNil(sut.kcalOfEnteredGramsDifferingFromGoal)
    }

    func test_kcalOfEnteredGramsDifferingFromGoal_inPercentMode_isNil() {
        let sut = makeSUT()
        sut.kcalText = "2500"
        XCTAssertNil(sut.kcalOfEnteredGramsDifferingFromGoal)
    }

    func test_onEndConfirmed_whileSaving_isIgnored() async {
        let save = SuspendedSaveDailyGoal()
        let sut = makeSUT(saveDailyGoal: save)
        sut.kcalText = "2100"
        let saving = Task { await sut.onSaveTapped() }
        await save.waitUntilRequested()
        await sut.onEndConfirmed()
        save.resume()
        await saving.value
        XCTAssertEqual(save.goals.count, 1)
        XCTAssertEqual(save.goals.first?.kcalGoal, 2100)
    }

    func test_macroModeToGrams_withOneEmptyMacro_keepsPercentModeAndTexts() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.carbsText = ""
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroMode, .percent)
        XCTAssertEqual(sut.proteinText, "20")
        XCTAssertEqual(sut.carbsText, "")
    }

    func test_macroModeToPercent_withOneEmptyMacro_keepsGramsModeAndTexts() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.onMacroModeChanged(.grams)
        sut.fatText = ""
        sut.onMacroModeChanged(.percent)
        XCTAssertEqual(sut.macroMode, .grams)
        XCTAssertEqual(sut.proteinText, "100")
        XCTAssertEqual(sut.fatText, "")
    }

    func test_macroModeToGrams_withKcal_convertsTexts() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.onMacroModeChanged(.grams)
        XCTAssertEqual(sut.macroMode, .grams)
        XCTAssertEqual(sut.proteinText, "100")
    }

    // MARK: - Validation

    func test_canSave_negativeMacroSummingTo100_isFalse() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.proteinText = "120"
        sut.carbsText = "-20"
        sut.fatText = "0"
        XCTAssertFalse(sut.isPercentSumInvalid)
        XCTAssertFalse(sut.canSave)
    }

    func test_canSave_gramsModeAboveLimit_isFalse() {
        let sut = makeSUT()
        sut.kcalText = "2000"
        sut.onMacroModeChanged(.grams)
        sut.proteinText = "1500"
        sut.carbsText = "0"
        sut.fatText = "0"
        XCTAssertTrue(SaveDailyGoalUseCase.kcalRange.contains(sut.kcal ?? 0))
        XCTAssertFalse(sut.canSave)
        sut.proteinText = "150"
        XCTAssertTrue(sut.canSave)
    }

    // MARK: - Collapsible sections

    func test_sections_withStoredBodyDataAndActivity_startCollapsedAndToggle() {
        var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: 2000, macroMode: .percent)
        goal.sex = .female
        goal.birthYear = 1990
        goal.heightCm = 165
        goal.weightKg = 60
        goal.activityLevel = .light
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        XCTAssertTrue(sut.isBodyDataRemembered)
        XCTAssertTrue(sut.isActivityRemembered)
        XCTAssertTrue(sut.isBodyDataCollapsed)
        XCTAssertTrue(sut.isActivityCollapsed)

        sut.onBodyDataToggled()
        sut.onActivityToggled()
        XCTAssertFalse(sut.isBodyDataCollapsed)
        XCTAssertFalse(sut.isActivityCollapsed)
    }

    func test_highlightingTheMuscleFocus_expandsARememberedActivitySectionAndShowsTheSpotlight() {
        var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: 2_000, macroMode: .percent)
        goal.activityLevel = .light

        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]), highlightsMuscleFocus: true)

        XCTAssertTrue(sut.isActivityRemembered)
        XCTAssertFalse(sut.isActivityCollapsed, "the switch the bubble points at is hidden while the section is collapsed")
        XCTAssertTrue(sut.isMuscleFocusSpotlightVisible)
    }

    func test_withoutHighlightingTheMuscleFocus_aRememberedActivitySectionStaysCollapsedWithoutASpotlight() {
        var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: 2_000, macroMode: .percent)
        goal.activityLevel = .light

        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))

        XCTAssertTrue(sut.isActivityCollapsed)
        XCTAssertFalse(sut.isMuscleFocusSpotlightVisible)
    }

    func test_onMuscleFocusSpotlightDismissed_hidesTheSpotlightWithoutTouchingTheSwitch() {
        let sut = makeSUT(highlightsMuscleFocus: true)

        sut.onMuscleFocusSpotlightDismissed()

        XCTAssertFalse(sut.isMuscleFocusSpotlightVisible)
        XCTAssertFalse(sut.isMuscleFocused, "flipping it rewrites the macros, so only the user may do that")
    }

    func test_sections_withoutStoredValues_areNotCollapsible() {
        let sut = makeSUT()
        XCTAssertFalse(sut.isBodyDataRemembered)
        XCTAssertFalse(sut.isActivityRemembered)
        XCTAssertFalse(sut.isBodyDataCollapsed)
        XCTAssertFalse(sut.isActivityCollapsed)
    }

    func test_activity_withoutStoredValue_defaultsToLightWithoutCountingAsAChange() {
        let sut = makeSUT()
        XCTAssertEqual(sut.activityLevel, .light)
        XCTAssertFalse(sut.isActivityRemembered, "the default must not collapse the section")
        XCTAssertFalse(sut.canSave)
    }

    func test_sections_withPartialBodyData_keepBodyDataOpenButCollapseKnownActivity() {
        var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: 2000, macroMode: .percent)
        goal.sex = .male
        goal.activityLevel = .high
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        XCTAssertFalse(sut.isBodyDataCollapsed)
        XCTAssertTrue(sut.isActivityCollapsed)
    }

    func test_sexChange_inGramsMode_rescalesGramsToTheNewReferenceKcal() throws {
        let sut = makeSUT()
        sut.onMacroModeChanged(.grams)
        sut.sex = .female
        XCTAssertEqual(sut.kcalText, "1900")
        let kcalOfGrams = try XCTUnwrap(sut.kcalOfEnteredGrams)
        XCTAssertEqual(kcalOfGrams, 1900, accuracy: 10)
    }

    func test_variantSliderReleased_withoutMatchingVariant_appliesTheVariantUnderTheThumb() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        let variants = try XCTUnwrap(sut.estimate?.variants)
        sut.kcalText = "1234"
        sut.onVariantSliderReleased()
        let index = Int(sut.selectedVariantIndex)
        XCTAssertEqual(sut.kcal, Double(variants[index].kcal))
        XCTAssertEqual(sut.matchingVariantIndex, index)
    }

    func test_variantSliderReleased_afterBodyDataMovedTheThumb_appliesTheVariantUnderTheThumb() async throws {
        let sut = makeSUTAwaitingTheLatestWeight(50)
        let variants = try XCTUnwrap(sut.estimate?.variants)
        sut.kcalText = String(variants[3].kcal + 10)
        XCTAssertEqual(sut.selectedVariantIndex, 3)

        await sut.onAppear()
        let newVariants = try XCTUnwrap(sut.estimate?.variants)
        XCTAssertGreaterThan(try XCTUnwrap(sut.kcal), Double(newVariants[4].kcal))
        XCTAssertEqual(sut.variantSliderPosition, 4)

        sut.onVariantSliderReleased()
        XCTAssertEqual(sut.kcal, Double(newVariants[4].kcal))
    }

    func test_variantSliderReleased_withMatchingVariant_keepsKcal() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.onVariantSelected(0)
        let kcal = sut.kcal
        sut.onVariantSliderReleased()
        XCTAssertEqual(sut.kcal, kcal)
    }

    // MARK: - Variants

    func test_variantSelected_writesTheVariantKcalAtOnceAndOnlyThenMatches() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        let variants = try XCTUnwrap(sut.estimate?.variants)
        XCTAssertNil(sut.matchingVariantIndex, "a goal typed by hand matches no variant")

        sut.onVariantSelected(0)
        XCTAssertEqual(sut.kcal, Double(variants[0].kcal))
        XCTAssertEqual(sut.matchingVariantIndex, 0)
        XCTAssertLessThan(variants[0].kcal, variants[2].kcal)

        sut.kcalText = "1234"
        XCTAssertNil(sut.matchingVariantIndex)
    }

    func test_variantSelected_inGramsMode_keepsTheMacroSplitAndRescalesTheGrams() throws {
        var goal = profileGoal(macroMode: .grams)
        goal.proteinGrams = 150
        goal.carbsGrams = 250
        goal.fatGrams = 67
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        let variants = try XCTUnwrap(sut.estimate?.variants)
        let before = try XCTUnwrap(sut.protein)

        sut.onVariantSelected(4)
        XCTAssertEqual(sut.kcal, Double(variants[4].kcal))
        XCTAssertGreaterThan(try XCTUnwrap(sut.protein), before)
        let kcalOfGrams = try XCTUnwrap(sut.kcalOfEnteredGrams)
        XCTAssertEqual(kcalOfGrams, Double(variants[4].kcal), accuracy: 30)
    }

    func test_variantSelected_inGramsMode_returningToAVariantRestoresTheSameGrams() throws {
        var goal = profileGoal(macroMode: .grams)
        goal.proteinGrams = 10
        goal.carbsGrams = 20
        goal.fatGrams = 3
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))

        sut.onVariantSelected(2)
        let expected = [sut.proteinText, sut.carbsText, sut.fatText]
        sut.onVariantSelected(0)
        sut.onVariantSelected(4)
        sut.onVariantSelected(1)
        sut.onVariantSelected(2)
        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], expected)
    }

    func test_variantSelected_inGramsMode_afterEditingAMacro_rescalesFromTheEditedSplit() throws {
        var goal = profileGoal(macroMode: .grams)
        goal.proteinGrams = 10
        goal.carbsGrams = 20
        goal.fatGrams = 3
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))

        sut.onVariantSelected(0)
        sut.proteinText = "400"
        let carbs = try XCTUnwrap(sut.carbs)
        let fat = try XCTUnwrap(sut.fat)
        let expectedShare = 1600 / (1600 + carbs * 4 + fat * 9)
        sut.onVariantSelected(4)
        let protein = try XCTUnwrap(sut.protein) * 4
        let total = try XCTUnwrap(sut.kcalOfEnteredGrams)
        XCTAssertEqual(protein / total, expectedShare, accuracy: 0.02)
    }

    func test_variantSliderMoved_withPercentSumNot100_rescalesTheSplit() {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.fatText = "40"

        sut.onVariantSliderMoved(0)

        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["18", "46", "36"])
    }

    func test_variantSliderMoved_withAMissingPercent_restoresTheDefaultSplit() {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.fatText = ""

        sut.onVariantSliderMoved(0)

        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["20", "50", "30"])
    }

    func test_variantStep_withPercentSumNot100_rescalesTheSplit() {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.fatText = "40"

        sut.onVariantStep(direction: 1)

        XCTAssertEqual(sut.percentSum, 100)
    }

    func test_activityChange_withPercentSumNot100_keepsTheTypedSplit() {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.fatText = "40"

        sut.activityLevel = .high

        XCTAssertEqual([sut.proteinText, sut.carbsText, sut.fatText], ["20", "50", "40"])
    }

    func test_activityChange_reappliesTheVariantUnderTheSlider() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.onVariantSelected(3)
        let before = try XCTUnwrap(sut.kcal)

        sut.activityLevel = .high
        let variants = try XCTUnwrap(sut.estimate?.variants)
        XCTAssertEqual(sut.kcal, Double(variants[3].kcal))
        XCTAssertGreaterThan(try XCTUnwrap(sut.kcal), before)
        XCTAssertEqual(sut.matchingVariantIndex, 3)
    }

    func test_step_inGramsMode_movesTheSliderOffTheVariantTowardsTheNewKcal() throws {
        var goal = profileGoal(macroMode: .grams)
        goal.proteinGrams = 150
        goal.carbsGrams = 250
        goal.fatGrams = 67
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        sut.onVariantSelected(2)

        sut.onStep(.protein, direction: 1)
        XCTAssertNil(sut.matchingVariantIndex)
        XCTAssertGreaterThan(sut.variantSliderPosition, 2)
        XCTAssertLessThan(sut.variantSliderPosition, 3)
        XCTAssertEqual(sut.selectedVariantIndex, 2)
    }

    func test_variantSliderPosition_kcalHalfwayBetweenVariants_isHalfway() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        let variants = try XCTUnwrap(sut.estimate?.variants)
        sut.kcalText = String(Double(variants[1].kcal + variants[2].kcal) / 2)
        XCTAssertEqual(sut.variantSliderPosition, 1.5, accuracy: 0.001)
    }

    func test_activityChange_afterTypingKcalNearAVariant_appliesTheVariantTheSliderIsClosestTo() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.kcalText = String(try XCTUnwrap(sut.estimate?.variants[3].kcal) + 10)
        sut.activityLevel = .high
        XCTAssertEqual(sut.matchingVariantIndex, 3)
    }

    func test_kcalOutsideTheVariants_showsTheRangeAndDisablesSave() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        let range = try XCTUnwrap(sut.kcalRangeOfVariants)
        for (kcal, position) in [(range.lowerBound - 1, 0.0), (range.upperBound + 1, 4.0)] {
            sut.kcalText = String(kcal)
            XCTAssertEqual(sut.kcalRangeExceededByGoal, range)
            XCTAssertEqual(sut.variantSliderPosition, position)
            XCTAssertFalse(sut.canSave)
        }
    }

    func test_kcalOutsideTheVariants_accepted_allowsSaveUntilTheKcalChanges() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        let range = try XCTUnwrap(sut.kcalRangeOfVariants)
        sut.kcalText = String(range.lowerBound - 100)
        sut.onKcalOutsideRangeAcceptanceToggled()
        XCTAssertTrue(sut.canSave)

        sut.kcalText = String(range.lowerBound - 200)
        XCTAssertFalse(sut.isKcalOutsideRangeAccepted)
        XCTAssertFalse(sut.canSave)
    }

    func test_kcalOutsideTheVariants_accepted_isClearedWhenBodyDataMovesTheRange() async throws {
        let sut = makeSUTAwaitingTheLatestWeight(120)
        let range = try XCTUnwrap(sut.kcalRangeOfVariants)
        sut.kcalText = String(range.lowerBound - 100)
        sut.onKcalOutsideRangeAcceptanceToggled()
        XCTAssertTrue(sut.canSave)

        await sut.onAppear()
        XCTAssertNotEqual(sut.kcalRangeOfVariants, range)
        XCTAssertNotNil(sut.kcalRangeExceededByGoal)
        XCTAssertFalse(sut.isKcalOutsideRangeAccepted)
        XCTAssertFalse(sut.canSave)
    }

    func test_kcalOutsideTheHardRange_doesNotOfferTheAcceptance() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        XCTAssertNotNil(sut.estimate)
        for kcal in ["400", "12000"] {
            sut.kcalText = kcal
            XCTAssertNil(sut.kcalRangeExceededByGoal)
            XCTAssertFalse(sut.canSave)
        }
    }

    func test_variantStep_onAVariant_movesToTheNeighbour() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.onVariantSelected(2)

        sut.onVariantStep(direction: 1)
        XCTAssertEqual(sut.matchingVariantIndex, 3)
        sut.onVariantStep(direction: -1)
        sut.onVariantStep(direction: -1)
        XCTAssertEqual(sut.matchingVariantIndex, 1)
    }

    func test_variantStep_betweenVariants_movesToTheNextVariantInThatDirection() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        let variants = try XCTUnwrap(sut.estimate?.variants)
        sut.kcalText = String(variants[3].kcal + 10)

        sut.onVariantStep(direction: 1)
        XCTAssertEqual(sut.matchingVariantIndex, 4)

        sut.kcalText = String(variants[3].kcal + 10)
        sut.onVariantStep(direction: -1)
        XCTAssertEqual(sut.matchingVariantIndex, 3)
    }

    func test_variantStep_pastTheOuterVariants_keepsOrReturnsIntoTheRange() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        let range = try XCTUnwrap(sut.kcalRangeOfVariants)
        sut.kcalText = String(range.upperBound + 100)

        sut.onVariantStep(direction: 1)
        XCTAssertEqual(sut.kcal, Double(range.upperBound + 100))
        sut.onVariantStep(direction: -1)
        XCTAssertEqual(sut.matchingVariantIndex, 4)

        sut.onVariantSelected(0)
        sut.onVariantStep(direction: -1)
        XCTAssertEqual(sut.matchingVariantIndex, 0)
    }

    func test_kcalOutsideTheVariants_acceptanceTakenBack_disablesSave() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.kcalText = String(try XCTUnwrap(sut.kcalRangeOfVariants).upperBound + 100)
        sut.onKcalOutsideRangeAcceptanceToggled()
        sut.onKcalOutsideRangeAcceptanceToggled()
        XCTAssertFalse(sut.canSave)
    }

    func test_kcalOnTheOuterVariants_isAllowed() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        let range = try XCTUnwrap(sut.kcalRangeOfVariants)
        for kcal in [range.lowerBound, range.upperBound] {
            sut.kcalText = String(kcal)
            XCTAssertNil(sut.kcalRangeExceededByGoal)
            XCTAssertTrue(sut.canSave)
        }
    }

    func test_kcalWithoutAnEstimate_isNotLimited() {
        let sut = makeSUT()
        sut.kcalText = "1200"
        XCTAssertNil(sut.kcalRangeExceededByGoal)
        XCTAssertTrue(sut.canSave)
    }

    func test_activityChange_afterReopeningAGoalSavedAtAVariant_keepsThatVariant() throws {
        var goal = profileGoal(macroMode: .percent)
        let probe = makeSUT(history: DailyGoalHistory(entries: [goal]))
        goal.kcalGoal = Double(try XCTUnwrap(probe.estimate?.variants[3].kcal))
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        XCTAssertEqual(sut.matchingVariantIndex, 3)

        sut.activityLevel = .high
        XCTAssertEqual(sut.matchingVariantIndex, 3)
    }

    func test_activityChange_afterTypingAKcalThatMatchesAVariant_appliesThatVariant() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.onVariantSelected(4)
        sut.kcalText = String(try XCTUnwrap(sut.estimate?.variants[1].kcal))
        XCTAssertEqual(sut.matchingVariantIndex, 1)

        sut.activityLevel = .high
        XCTAssertEqual(sut.matchingVariantIndex, 1)
    }

    func test_activityChange_inGramsMode_scalesTheGramsWithTheNewKcal() throws {
        var goal = profileGoal(macroMode: .grams)
        goal.proteinGrams = 150
        goal.carbsGrams = 250
        goal.fatGrams = 67
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        sut.onVariantSelected(3)
        let proteinBefore = try XCTUnwrap(sut.protein)

        sut.activityLevel = .high
        let variants = try XCTUnwrap(sut.estimate?.variants)
        XCTAssertEqual(sut.kcal, Double(variants[3].kcal))
        XCTAssertGreaterThan(try XCTUnwrap(sut.protein), proteinBefore)
        XCTAssertEqual(try XCTUnwrap(sut.kcalOfEnteredGrams), Double(variants[3].kcal), accuracy: 30)
    }

    func test_activityChange_withoutEstimate_keepsTheKcalGoal() {
        let sut = makeSUT()
        sut.kcalText = "2345"
        sut.activityLevel = .high
        XCTAssertEqual(sut.kcalText, "2345")
    }

    func test_sexChange_reappliesTheVariantUnderTheSliderToTheNewEstimate() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.onVariantSelected(3)
        let before = try XCTUnwrap(sut.kcal)

        sut.sex = .female
        let variants = try XCTUnwrap(sut.estimate?.variants)
        XCTAssertEqual(sut.kcal, Double(variants[3].kcal))
        XCTAssertLessThan(try XCTUnwrap(sut.kcal), before)
        XCTAssertEqual(sut.matchingVariantIndex, 3)
    }

    func test_sexChange_overwritesAKcalTypedByHand() throws {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.kcalText = "1234"

        sut.sex = .female
        XCTAssertNotNil(sut.matchingVariantIndex)
        XCTAssertNotEqual(sut.kcalText, "1234")
    }

    func test_sexChange_withoutEstimate_overwritesATypedKcalWithTheReference() {
        let sut = makeSUT()
        sut.kcalText = "1900"
        sut.sex = .female
        sut.kcalText = "1900"
        sut.sex = .male
        XCTAssertEqual(sut.kcalText, "2400")
    }

    func test_sexChange_inGramsModeWithEstimate_scalesTheGramsWithTheNewKcal() throws {
        var goal = profileGoal(macroMode: .grams)
        goal.proteinGrams = 150
        goal.carbsGrams = 250
        goal.fatGrams = 67
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        sut.onVariantSelected(3)
        let proteinBefore = try XCTUnwrap(sut.protein)

        sut.sex = .female
        let variants = try XCTUnwrap(sut.estimate?.variants)
        XCTAssertEqual(sut.kcal, Double(variants[3].kcal))
        XCTAssertLessThan(try XCTUnwrap(sut.protein), proteinBefore)
        XCTAssertEqual(try XCTUnwrap(sut.kcalOfEnteredGrams), Double(variants[3].kcal), accuracy: 30)
    }

    func test_macroModeSwitch_withNonPositiveOrNonFiniteMacro_isRejected() {
        for invalid in ["-10", "nan", "inf"] {
            let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
            sut.proteinText = invalid
            sut.carbsText = "60"
            sut.fatText = "50"
            sut.onMacroModeChanged(.grams)
            XCTAssertEqual(sut.macroMode, .percent, "\(invalid) must not pass as a macro")
            XCTAssertEqual(sut.rejectedMacroMode, .grams)
        }
    }

    func test_init_afterAnEndedGoalWithAProfile_prefillsTheMaintainingEstimateInsteadOfTheReference() throws {
        let history = DailyGoalHistory(entries: [
            profileGoal(macroMode: .percent),
            .ended(validFrom: "2026-11-05")
        ])
        let sut = makeSUT(history: history)
        XCTAssertFalse(sut.hasActiveGoal)
        let variants = try XCTUnwrap(sut.estimate?.variants)
        let maintaining = try XCTUnwrap(GoalEstimate.percentChanges.firstIndex(of: 0))
        XCTAssertEqual(sut.kcal, Double(variants[maintaining].kcal))
        XCTAssertEqual(sut.matchingVariantIndex, maintaining)
        XCTAssertNotEqual(sut.kcalText, "2400")
    }

    func test_bodyDataCompleted_withTheReferencePrefill_appliesTheVariantUnderTheSlider() throws {
        let sut = makeSUT()
        XCTAssertEqual(sut.kcalText, "2400")
        sut.birthYear = 1990
        sut.heightCm = 180
        XCTAssertEqual(sut.kcalText, "2400")
        sut.weightKilograms = 80

        let variants = try XCTUnwrap(sut.estimate?.variants)
        let index = Int(sut.selectedVariantIndex)
        XCTAssertEqual(sut.kcal, Double(variants[index].kcal))
        XCTAssertEqual(sut.matchingVariantIndex, index)
    }

    func test_bodyDataCompleted_afterTypingKcal_replacesItWithTheEstimate() throws {
        let sut = makeSUT()
        sut.kcalText = "1999"
        sut.birthYear = 1990
        sut.heightCm = 180
        sut.onWeightChanged(80)
        XCTAssertEqual(sut.matchingVariantIndex, Int(sut.selectedVariantIndex))
    }

    func test_bodyDataChange_overAnActiveGoalAndATypedKcal_appliesTheVariantUnderTheSlider() throws {
        let changes: [(DailyGoalsViewModel) -> Void] = [
            { $0.onWeightChanged(100) },
            { $0.heightCm = 190 },
            { $0.birthYear = 1970 }
        ]
        for change in changes {
            let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
            sut.onVariantSliderMoved(3)
            sut.kcalText = "\(try XCTUnwrap(sut.kcal) + 1)"
            let previousEstimate = sut.estimate

            change(sut)

            XCTAssertNotEqual(sut.estimate?.variants.map(\.kcal), previousEstimate?.variants.map(\.kcal))
            XCTAssertEqual(sut.matchingVariantIndex, 3)
        }
    }

    func test_weightMovedFromTheDefault_keepsMaintainingAndSuggestsNoLosingProtein() throws {
        let sut = makeSUT()
        sut.birthYear = 1990
        sut.heightCm = 180
        sut.isMuscleFocused = true
        sut.onWeightTapped()

        sut.onWeightChanged(100)

        XCTAssertEqual(sut.selectedVariant?.percentChange, 0, "a goal left behind by the old weight would read as losing")
    }

    func test_onAppear_latestWeightReplacingTheTappedDefault_movesTheKcalWithIt() async {
        let sut = makeSUT(fetchBodyWeights: FetchBodyWeightsUseCaseFake(stubbedWeights: [
            BodyWeightDomain(dayKey: "2026-11-01", kilograms: 100)
        ]))
        sut.birthYear = 1990
        sut.heightCm = 180
        sut.onWeightTapped()

        await sut.onAppear()

        XCTAssertEqual(sut.selectedVariant?.percentChange, 0)
    }

    func test_bodyDataCompleted_inGramsMode_scalesTheGramsWithTheNewKcal() throws {
        let sut = makeSUT()
        sut.onMacroModeChanged(.grams)
        sut.birthYear = 1990
        sut.heightCm = 180
        sut.weightKilograms = 80
        let kcal = try XCTUnwrap(sut.kcal)
        XCTAssertEqual(try XCTUnwrap(sut.kcalOfEnteredGrams), kcal, accuracy: 30)
    }

    func test_init_withoutAnyProfile_prefillsTheReference() {
        let sut = makeSUT()
        XCTAssertEqual(sut.kcalText, "2400")
    }

    // MARK: - Suggested split

    func test_suggestedSplit_beforeTheEstimate_staysAtTheDefaultEvenWhenKcalChanges() {
        let sut = makeSUT()
        sut.kcalText = "1500"
        sut.onWeightChanged(90)
        XCTAssertEqual(splitTexts(of: sut), ["20", "50", "30"])
    }

    func test_suggestedSplit_onceTheEstimateExists_followsWeightActivityAndKcal() {
        let sut = makeSedentarySUT()
        sut.onVariantSliderMoved(0)
        XCTAssertEqual(sut.kcalText, "1976")
        XCTAssertEqual(splitTexts(of: sut), ["21", "49", "30"])

        sut.kcalText = "1200"
        XCTAssertEqual(splitTexts(of: sut), ["35", "35", "30"], "a typed kcal goal does not lock the split")

        sut.activityLevel = .veryHigh
        sut.kcalText = "4000"
        XCTAssertEqual(splitTexts(of: sut), ["16", "54", "30"])

        sut.onWeightChanged(60)
        XCTAssertEqual(sut.matchingVariantIndex, 4)
        XCTAssertEqual(splitTexts(of: sut), ["14", "56", "30"])
    }

    func test_suggestedSplit_whileTheKcalGoalIsOutsideTheStorableRange_keepsTheLastSplit() {
        let sut = makeSedentarySUT()
        sut.kcalText = "1976"
        for text in ["", "400", "12000"] {
            sut.kcalText = text
            XCTAssertEqual(splitTexts(of: sut), ["21", "49", "30"])
        }
    }

    func test_suggestedSplit_afterAPercentIsStepped_isNotRecomputed() {
        let sut = makeSedentarySUT()
        sut.kcalText = "1976"
        sut.onStep(.protein, direction: 1)

        sut.kcalText = "1200"
        XCTAssertEqual(splitTexts(of: sut), ["22", "49", "30"])
    }

    func test_suggestedSplit_afterAPercentIsTyped_isNotRecomputed() {
        let sut = makeSedentarySUT()
        sut.kcalText = "1976"
        sut.fatText = "25"

        sut.kcalText = "1200"
        XCTAssertEqual(splitTexts(of: sut), ["21", "49", "25"])
    }

    func test_suggestedSplit_afterSwitchingToGramsAndBack_isNotRecomputed() {
        let sut = makeSedentarySUT()
        sut.kcalText = "1976"
        sut.onMacroModeChanged(.grams)
        sut.onMacroModeChanged(.percent)
        let split = splitTexts(of: sut)

        sut.kcalText = "1200"
        XCTAssertEqual(splitTexts(of: sut), split)
    }

    func test_suggestedSplit_withAnActiveGoal_keepsTheSavedSplit() {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent)]))
        sut.activityLevel = .veryHigh
        sut.kcalText = "1200"
        XCTAssertEqual(splitTexts(of: sut), ["20", "50", "30"])
    }

    func test_suggestedSplit_afterAnEndedGoalWithAProfile_isPrefilledWithoutCountingAsAChange() {
        var goal = profileGoal(macroMode: .percent)
        goal.weightKg = 90
        goal.activityLevel = .veryHigh
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal, .ended(validFrom: "2026-11-05")]))
        XCTAssertNotEqual(splitTexts(of: sut), ["20", "50", "30"])
        XCTAssertFalse(sut.canSave)
    }

    func test_suggestedSplit_prefilledByTheLatestWeight_doesNotCountAsAChange() async {
        var entry = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: nil)
        entry.sex = .male
        entry.birthYear = 1990
        entry.heightCm = 180
        entry.activityLevel = .veryHigh
        let sut = makeSUT(
            history: DailyGoalHistory(entries: [entry]),
            fetchBodyWeights: FetchBodyWeightsUseCaseFake(stubbedWeights: [BodyWeightDomain(dayKey: "2026-10-01", kilograms: 90)])
        )
        await sut.onAppear()
        XCTAssertNotEqual(splitTexts(of: sut), ["20", "50", "30"])
        XCTAssertFalse(sut.canSave)
    }

    func test_suggestedSplit_afterAnEditedSplitIsRescaledOntoTheSuggestion_isNotRecomputed() {
        let sut = makeSedentarySUT()
        sut.kcalText = "1976"
        sut.onStep(.carbs, direction: 1)
        sut.onVariantSliderMoved(0)
        XCTAssertEqual(splitTexts(of: sut), ["21", "49", "30"])

        sut.kcalText = "1200"
        XCTAssertEqual(splitTexts(of: sut), ["21", "49", "30"])
    }

    func test_suggestedSplit_afterARescaledSplitIsSteppedBackToTheSuggestion_isRecomputedAgain() {
        let sut = makeSedentarySUT()
        sut.kcalText = "1976"
        sut.onStep(.carbs, direction: 1)
        sut.onVariantSliderMoved(0)
        sut.onStep(.carbs, direction: 1)
        sut.onStep(.carbs, direction: -1)

        sut.kcalText = "1200"
        XCTAssertEqual(splitTexts(of: sut), ["35", "35", "30"])
    }

    func test_suggestedSplit_latestWeightArrivingAfterAKcalEdit_isNotAChangeOnceTheEditIsUndone() async {
        var entry = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: nil)
        entry.sex = .male
        entry.birthYear = 1990
        entry.heightCm = 180
        entry.activityLevel = .sedentary
        let fetch = SuspendedFetchBodyWeights(weights: [BodyWeightDomain(dayKey: "2026-10-01", kilograms: 90)])
        let sut = makeSUT(history: DailyGoalHistory(entries: [entry]), fetchBodyWeights: fetch)
        let prefilledKcal = sut.kcalText
        let task = Task { await sut.onAppear() }
        await fetch.waitUntilRequested()
        sut.kcalText = "2200"
        fetch.resume()
        await task.value
        XCTAssertTrue(sut.canSave)

        sut.kcalText = prefilledKcal
        XCTAssertNotEqual(splitTexts(of: sut), ["20", "50", "30"])
        XCTAssertFalse(sut.canSave)
    }

    func test_variantSliderMoved_withAMissingPercentAndAnEstimate_restoresTheSuggestedSplit() {
        let sut = makeSedentarySUT()
        sut.fatText = ""
        sut.onVariantSliderMoved(0)
        XCTAssertEqual(splitTexts(of: sut), ["21", "49", "30"])
    }

    func test_muscleFocus_withoutAnActiveGoal_recomputesAnUntouchedSplit() {
        let sut = makeSedentarySUT()
        sut.kcalText = "2400"
        XCTAssertEqual(splitTexts(of: sut), ["17", "53", "30"])

        sut.isMuscleFocused = true
        XCTAssertEqual(splitTexts(of: sut), ["23", "47", "30"])

        sut.isMuscleFocused = false
        XCTAssertEqual(splitTexts(of: sut), ["17", "53", "30"])
    }

    func test_muscleFocus_withoutAnActiveGoal_overwritesAnEditedSplitWhichFollowsTheKcalAgain() {
        let sut = makeSedentarySUT()
        sut.kcalText = "2400"
        sut.fatText = "25"

        sut.isMuscleFocused = true
        XCTAssertEqual(splitTexts(of: sut), ["23", "47", "30"])

        sut.kcalText = "1200"
        XCTAssertEqual(splitTexts(of: sut), ["35", "35", "30"])
    }

    func test_muscleFocus_withoutAnActiveGoalInGramsMode_writesTheGrams() {
        let sut = makeSedentarySUT()
        sut.kcalText = "2400"
        sut.onMacroModeChanged(.grams)

        sut.isMuscleFocused = true
        XCTAssertEqual(splitTexts(of: sut), ["138", "282", "80"])
        XCTAssertEqual(sut.kcalText, "2400")
    }

    func test_muscleFocus_withoutAnActiveGoal_isNotAnUnsavedChange() {
        var goal = profileGoal(macroMode: .percent)
        goal.weightKg = 90
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal, .ended(validFrom: "2026-11-05")]))
        let before = splitTexts(of: sut)

        sut.isMuscleFocused = true
        XCTAssertNotEqual(splitTexts(of: sut), before)
        XCTAssertFalse(sut.canSave)
    }

    func test_muscleFocus_flippedWhileTheWeightIsEdited_isNotAChangeOnceTheEditIsUndone() {
        var goal = profileGoal(macroMode: .percent)
        goal.weightKg = 90
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal, .ended(validFrom: "2026-11-05")]))

        sut.onWeightChanged(60)
        sut.isMuscleFocused = true
        sut.onWeightChanged(90)
        XCTAssertFalse(sut.canSave)
    }

    func test_muscleFocus_flippedWhileTheKcalIsEmpty_isNotAChangeOnceTheKcalReturns() {
        var entry = profileGoal(macroMode: .percent)
        entry.kcalGoal = nil
        let sut = makeSUT(history: DailyGoalHistory(entries: [entry]))
        let maintaining = Int(sut.selectedVariantIndex)
        sut.kcalText = ""

        sut.isMuscleFocused = true
        sut.onVariantSliderMoved(maintaining)

        XCTAssertFalse(sut.canSave)
    }

    func test_onAppear_latestWeightAfterAnActivityChange_isNotAChangeOnceTheActivityIsPutBack() async {
        var entry = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: nil)
        entry.sex = .male
        entry.birthYear = 1990
        entry.heightCm = 180
        let sut = makeSUT(
            history: DailyGoalHistory(entries: [entry]),
            fetchBodyWeights: FetchBodyWeightsUseCaseFake(stubbedWeights: [
                BodyWeightDomain(dayKey: "2026-10-01", kilograms: 90)
            ])
        )
        sut.activityLevel = .high

        await sut.onAppear()
        sut.activityLevel = .light

        XCTAssertFalse(sut.canSave)
    }

    func test_heightChange_recomputesAnUntouchedSplit() {
        let sut = makeSedentarySUT()
        sut.onVariantSliderMoved(0)

        sut.heightCm = 160
        XCTAssertEqual(splitTexts(of: sut), ["18", "52", "30"])
    }

    func test_muscleFocus_withAnActiveGoal_overwritesAnEditedSplitAndEnablesSave() {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent, kcal: 2800)]))
        sut.fatText = "25"
        sut.carbsText = "55"

        sut.isMuscleFocused = true
        XCTAssertEqual(splitTexts(of: sut), ["23", "47", "30"])
        XCTAssertTrue(sut.canSave)
    }

    func test_muscleFocus_withAnActiveGoalInGramsMode_writesTheGramsAndEnablesSave() {
        var goal = profileGoal(macroMode: .grams, kcal: 2800)
        goal.proteinGrams = 150
        goal.carbsGrams = 325
        goal.fatGrams = 100
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))

        sut.isMuscleFocused = true
        XCTAssertEqual(splitTexts(of: sut), ["161", "329", "93"])
        XCTAssertEqual(sut.kcalText, "2800", "the suggestion follows the kcal goal, not the other way round")
        XCTAssertTrue(sut.canSave)
    }

    func test_muscleFocus_ofASavedGoal_isCheckedAndNotAChange() {
        var goal = profileGoal(macroMode: .percent)
        goal.isMuscleFocused = true
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))
        XCTAssertTrue(sut.isMuscleFocused)
        XCTAssertEqual(splitTexts(of: sut), ["20", "50", "30"])
        XCTAssertFalse(sut.canSave)
    }

    func test_muscleFocus_afterAnEndedGoal_isTakenFromTheProfileAndUsedByThePrefill() {
        var goal = profileGoal(macroMode: .percent)
        goal.weightKg = 90
        goal.isMuscleFocused = true
        let history = DailyGoalHistory(entries: [goal, .ended(validFrom: "2026-11-05")])
        let sut = makeSUT(history: history)
        let checked = splitTexts(of: sut)
        XCTAssertTrue(sut.isMuscleFocused)

        sut.isMuscleFocused = false
        XCTAssertNotEqual(splitTexts(of: sut), checked)
        XCTAssertFalse(sut.canSave)
    }

    func test_muscleFocus_withAnActiveGoalWithoutAnEstimate_isStillAChange() {
        var goal = profileGoal(macroMode: .percent)
        goal.birthYear = nil
        let sut = makeSUT(history: DailyGoalHistory(entries: [goal]))

        sut.isMuscleFocused = true
        XCTAssertEqual(splitTexts(of: sut), ["20", "50", "30"])
        XCTAssertTrue(sut.canSave)
    }

    func test_save_storesTheMuscleFocus() async {
        let save = SaveDailyGoalRecorder()
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent, kcal: 2800)]), saveDailyGoal: save)
        sut.isMuscleFocused = true

        await sut.onSaveTapped()
        XCTAssertEqual(save.goals.last?.isMuscleFocused, true)
    }

    func test_activityChange_withAnActiveGoalAndMuscleFocus_leavesTheSplitAlone() {
        let sut = makeSUT(history: DailyGoalHistory(entries: [profileGoal(macroMode: .percent, kcal: 2800)]))
        sut.isMuscleFocused = true
        let split = splitTexts(of: sut)

        sut.activityLevel = .sedentary
        XCTAssertEqual(splitTexts(of: sut), split)
    }

    // MARK: - Helpers

    private func makeSedentarySUT() -> DailyGoalsViewModel {
        let sut = makeSUT { Date(timeIntervalSince1970: 1_780_000_000) }
        sut.activityLevel = .sedentary
        sut.birthYear = 1986
        sut.heightCm = 180
        sut.onWeightChanged(90)
        return sut
    }

    func test_onUnitSelected_switchesTheUnitAndReportsIt() async {
        let recorder = UnitRecorder()
        let sut = makeSUT(unit: .kg, unitRecorder: recorder)

        let save = await sut.onUnitSelected(.lb)

        XCTAssertEqual(sut.unit, .lb, "the switch moves at once, before the save finishes")
        await save.value

        XCTAssertEqual(recorder.weight, [.lb])
        XCTAssertEqual(sut.heightLabel(cm: 180), "180 cm")
    }

    func test_onUnitSelected_keepsTheOldUnitAndAlertsWhenTheSaveFails() async {
        let recorder = UnitRecorder()
        let sut = makeSUT(
            unit: .kg,
            saveBodyWeightUnit: SaveBodyWeightUnitUseCaseFake(shouldThrow: true),
            unitRecorder: recorder
        )

        await sut.onUnitSelected(.lb).value

        XCTAssertEqual(sut.unit, .kg)
        XCTAssertTrue(recorder.weight.isEmpty)
        XCTAssertNotNil(sut.alertItem)
    }

    func test_onUnitSelected_doesNothingForTheCurrentUnit() async {
        let recorder = UnitRecorder()
        let sut = makeSUT(unit: .lb, unitRecorder: recorder)

        await sut.onUnitSelected(.lb).value

        XCTAssertTrue(recorder.weight.isEmpty)
    }

    func test_onHeightUnitSelected_switchesTheHeightLabelWithoutTouchingTheWeightUnit() async {
        let recorder = UnitRecorder()
        let sut = makeSUT(unit: .kg, heightUnit: .cm, unitRecorder: recorder)

        let save = await sut.onHeightUnitSelected(.ft)

        XCTAssertEqual(sut.heightUnit, .ft, "the switch moves at once, before the save finishes")
        await save.value

        XCTAssertEqual(sut.unit, .kg)
        XCTAssertEqual(recorder.height, [.ft])
        XCTAssertEqual(sut.heightLabel(cm: 180), "5′ 11″")
    }

    func test_heightWheelOptions_inFeet_offerEachLabelOnce() {
        let sut = makeSUT(heightUnit: .ft)

        let labels = sut.heightWheelOptions.map { sut.heightLabel(cm: $0) }

        XCTAssertEqual(labels.count, Set(labels).count)
        XCTAssertEqual(labels.first, "3′ 11″")
        XCTAssertEqual(labels.last, "7′ 7″")
    }

    func test_heightWheelOptions_inCentimetres_offerEveryCentimetre() {
        let sut = makeSUT(heightUnit: .cm)

        XCTAssertEqual(sut.heightWheelOptions, Array(GoalLimits.heightRangeCm))
    }

    func test_heightWheelSelection_inFeet_landsOnTheOptionWithTheSameLabel() {
        let sut = makeSUT(heightUnit: .ft)

        for cm in GoalLimits.heightRangeCm {
            let selection = sut.heightWheelSelection(for: cm)
            XCTAssertTrue(sut.heightWheelOptions.contains(selection), "\(cm) cm has no wheel row")
            XCTAssertEqual(sut.heightLabel(cm: selection), sut.heightLabel(cm: cm))
        }
    }

    func test_onHeightUnitSelected_keepsTheOldUnitAndAlertsWhenTheSaveFails() async {
        let sut = makeSUT(saveHeightUnit: SaveHeightUnitUseCaseFake(shouldThrow: true))

        await sut.onHeightUnitSelected(.ft).value

        XCTAssertEqual(sut.heightUnit, .cm)
        XCTAssertNotNil(sut.alertItem)
    }

    private func makeSUTAwaitingTheLatestWeight(_ kilograms: Double) -> DailyGoalsViewModel {
        var goal = profileGoal(macroMode: .percent)
        goal.weightKg = nil
        let sut = makeSUT(
            history: DailyGoalHistory(entries: [goal]),
            fetchBodyWeights: FetchBodyWeightsUseCaseFake(stubbedWeights: [
                BodyWeightDomain(dayKey: "2026-11-01", kilograms: kilograms)
            ])
        )
        sut.onWeightTapped()
        return sut
    }

    private func splitTexts(of sut: DailyGoalsViewModel) -> [String] {
        [sut.proteinText, sut.carbsText, sut.fatText]
    }

    private func gramsHistory(kcal: Double) -> DailyGoalHistory {
        var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: kcal, macroMode: .grams)
        goal.proteinGrams = 100
        goal.carbsGrams = 200
        goal.fatGrams = 100
        return DailyGoalHistory(entries: [goal])
    }

    private func profileGoal(macroMode: GoalMacroMode, kcal: Double = 2000) -> DailyGoalDomain {
        var goal = DailyGoalDomain(validFrom: "2026-11-01", kcalGoal: kcal, macroMode: macroMode)
        goal.sex = .male
        goal.birthYear = 1990
        goal.heightCm = 180
        goal.weightKg = 80
        goal.activityLevel = .moderate
        if macroMode == .percent {
            goal.proteinPercent = 20
            goal.carbsPercent = 50
            goal.fatPercent = 30
        }
        return goal
    }

    private func makeSUT(
        history: DailyGoalHistory = .empty,
        unit: BodyWeightUnit = .kg,
        heightUnit: HeightUnit = .cm,
        fetchBodyWeights: any FetchBodyWeightsUseCaseProtocol = FetchBodyWeightsUseCaseFake(),
        saveBodyWeight: any SaveBodyWeightUseCaseProtocol = SaveBodyWeightUseCaseFake(),
        saveBodyWeightUnit: any SaveBodyWeightUnitUseCaseProtocol = SaveBodyWeightUnitUseCaseFake(),
        saveHeightUnit: any SaveHeightUnitUseCaseProtocol = SaveHeightUnitUseCaseFake(),
        saveDailyGoal: any SaveDailyGoalUseCaseProtocol = SaveDailyGoalUseCaseFake(),
        alwaysLogsWeight: Bool = false,
        highlightsMuscleFocus: Bool = false,
        now: @escaping () -> Date = Date.init,
        unitRecorder: UnitRecorder = UnitRecorder()
    ) -> DailyGoalsViewModel {
        DailyGoalsViewModel(
            history: history,
            unit: unit,
            heightUnit: heightUnit,
            fetchBodyWeights: fetchBodyWeights,
            saveDailyGoal: saveDailyGoal,
            saveBodyWeight: saveBodyWeight,
            saveBodyWeightUnit: saveBodyWeightUnit,
            saveHeightUnit: saveHeightUnit,
            alwaysLogsWeight: alwaysLogsWeight,
            highlightsMuscleFocus: highlightsMuscleFocus,
            now: now,
            onUnitChanged: { unitRecorder.weight.append($0) },
            onHeightUnitChanged: { unitRecorder.height.append($0) }
        ) { _ in }
    }
}

private final class UnitRecorder {

    // MARK: - Properties

    var weight: [BodyWeightUnit] = []
    var height: [HeightUnit] = []
}
