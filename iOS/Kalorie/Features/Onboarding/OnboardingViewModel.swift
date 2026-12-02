//
//  OnboardingViewModel.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import Foundation
import MacroKit

enum OnboardingScreen: Hashable {
    case welcome
    case bodyData
    case goal
}

struct OnboardingContext: Equatable {

    // MARK: - Properties

    let history: DailyGoalHistory
    let appSettings: AppSettingsDomain
}

final class OnboardingViewModel: ObservableObject {

    // MARK: - Properties

    @Published var screens: [OnboardingScreen] = []
    @Published private(set) var isSkipPromptVisible = false
    @Published private(set) var isSaving = false
    @Published var alertItem: AlertItem?

    private(set) lazy var goalsViewModel = makeGoalsViewModel({ [weak self] unit in
        self?.appSettings.bodyWeightUnit = unit
    }, { [weak self] unit in
        self?.appSettings.heightUnit = unit
    }, { [weak self] history in
        Task { await self?.onGoalSaved(history) }
    })

    private var isGoalSaved = false
    private var appSettings: AppSettingsDomain
    private let saveOnboardingState: any SaveOnboardingStateUseCaseProtocol
    private let makeGoalsViewModel: MakeGoalsViewModel
    private let onGoalsChanged: (DailyGoalHistory) -> Void
    private let onFinished: (AppSettingsDomain) -> Void

    // MARK: - Types

    typealias MakeGoalsViewModel = (
        _ onUnitChanged: @escaping (BodyWeightUnit) -> Void,
        _ onHeightUnitChanged: @escaping (HeightUnit) -> Void,
        _ onChanged: @escaping (DailyGoalHistory) -> Void
    ) -> DailyGoalsViewModel

    // MARK: - Init

    init(
        context: OnboardingContext,
        makeGoalsViewModel: @escaping MakeGoalsViewModel,
        saveOnboardingState: any SaveOnboardingStateUseCaseProtocol,
        onGoalsChanged: @escaping (DailyGoalHistory) -> Void,
        onFinished: @escaping (AppSettingsDomain) -> Void
    ) {
        appSettings = context.appSettings
        self.makeGoalsViewModel = makeGoalsViewModel
        self.saveOnboardingState = saveOnboardingState
        self.onGoalsChanged = onGoalsChanged
        self.onFinished = onFinished
    }

    // MARK: - Functions

    func onWelcomeContinueTapped() {
        guard !isSaving else { return }
        screens = [.bodyData]
    }

    func onBodyDataContinueTapped() {
        guard screens.last == .bodyData else { return }
        screens.append(.goal)
    }

    @MainActor
    func onGoalSaved(_ savedHistory: DailyGoalHistory) async {
        isGoalSaved = true
        onGoalsChanged(savedHistory)
        await finish(anyStepSkipped: false)
    }

    func onGoalSkipTapped() {
        guard !isSaving, !goalsViewModel.isSaving else { return }
        isSkipPromptVisible = true
    }

    func onSkipDismissed() {
        isSkipPromptVisible = false
    }

    @MainActor
    func onSkipConfirmed() async {
        isSkipPromptVisible = false
        await finish(anyStepSkipped: true)
    }

    // MARK: - Private

    @MainActor
    private func finish(anyStepSkipped: Bool) async {
        guard !isSaving else { return }
        isSaving = true
        defer { isSaving = false }
        let state = OnboardingKt.onboardingOutcome(anyStepSkipped: anyStepSkipped && !isGoalSaved).wireValue
        do {
            try await saveOnboardingState(state)
            var settings = appSettings
            settings.onboardingState = state
            onFinished(settings)
        } catch {
            Log.error(error, category: Constants.LogCategory.onboarding)
            alertItem = AlertItem(title: L10n.Settings.errorSaveFailed)
        }
    }
}
