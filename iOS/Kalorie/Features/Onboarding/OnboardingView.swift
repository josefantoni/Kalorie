//
//  OnboardingView.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import SwiftUI

struct OnboardingView: View {

    // MARK: - Properties

    @StateObject private var viewModel: OnboardingViewModel

    // MARK: - Init

    init(viewModel: @autoclosure @escaping () -> OnboardingViewModel) {
        self._viewModel = StateObject(wrappedValue: viewModel())
    }

    // MARK: - Body

    var body: some View {
        NavigationStack(path: $viewModel.screens) {
            view(for: .welcome)
                .navigationDestination(for: OnboardingScreen.self, destination: view)
        }
        .promptAlert(viewModel.isSkipPromptVisible ? skipPrompt : nil)
        .loader(viewModel.isSaving)
        .promptAlert(item: $viewModel.alertItem)
    }

    // MARK: - Functions

    @ViewBuilder
    private func view(for screen: OnboardingScreen) -> some View {
        switch screen {
        case .welcome:
            OnboardingWelcomeView(onContinue: viewModel.onWelcomeContinueTapped)
        case .bodyData:
            DailyGoalsView(
                presentation: .onboardingBodyData(
                    onContinue: viewModel.onBodyDataContinueTapped,
                    onSkip: viewModel.onGoalSkipTapped
                ),
                viewModel: viewModel.goalsViewModel
            )
        case .goal:
            DailyGoalsView(
                presentation: .onboardingGoal(onSkip: viewModel.onGoalSkipTapped),
                viewModel: viewModel.goalsViewModel
            )
        }
    }

    private var skipPrompt: PromptAlert {
        PromptAlert(
            iconName: .dailyGoal,
            title: L10n.Onboarding.goalAlertTitle,
            message: L10n.Onboarding.goalAlertMessage,
            primary: PromptAlert.Action(title: L10n.Onboarding.buttonConfirmSkip) {
                Task { await viewModel.onSkipConfirmed() }
            },
            cancel: PromptAlert.Cancel(handler: viewModel.onSkipDismissed),
            isPrimaryDelayed: true
        )
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    OnboardingView(
        viewModel: OnboardingViewModel(
            context: OnboardingContext(history: .empty, appSettings: .defaults),
            makeGoalsViewModel: { _, _, onChanged in
                DailyGoalsViewModel(
                    history: .empty,
                    unit: .kg,
                    heightUnit: .cm,
                    fetchBodyWeights: FetchBodyWeightsUseCaseFake(),
                    saveDailyGoal: SaveDailyGoalUseCaseFake(),
                    saveBodyWeight: SaveBodyWeightUseCaseFake(),
                    saveBodyWeightUnit: SaveBodyWeightUnitUseCaseFake(),
                    saveHeightUnit: SaveHeightUnitUseCaseFake(),
                    onChanged: onChanged
                )
            },
            saveOnboardingState: SaveOnboardingStateUseCaseFake(),
            onGoalsChanged: { _ in }
        ) { _ in }
    )
}
#endif
