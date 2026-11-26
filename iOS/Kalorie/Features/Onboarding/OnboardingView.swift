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
        .delayedActionPrompt(viewModel.isSkipPromptVisible ? skipPrompt : nil)
        .loader(viewModel.isSaving)
        .alert(item: $viewModel.alertItem) { item in
            Alert(title: Text(item.title), message: item.message.map(Text.init), dismissButton: .default(Text(L10n.Common.ok)))
        }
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

    private var skipPrompt: DelayedActionPrompt {
        DelayedActionPrompt(
            iconName: .dailyGoal,
            title: L10n.Onboarding.goalAlertTitle,
            message: L10n.Onboarding.goalAlertMessage,
            action: DelayedActionPrompt.Action(title: L10n.Common.ok) {
                Task { await viewModel.onSkipConfirmed() }
            },
            onDismiss: viewModel.onSkipDismissed
        )
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    OnboardingView(
        viewModel: OnboardingViewModel(
            context: OnboardingContext(history: .empty, appSettings: .defaults),
            makeGoalsViewModel: { onChanged in
                DailyGoalsViewModel(
                    history: .empty,
                    unit: .kg,
                    fetchBodyWeights: FetchBodyWeightsUseCaseFake(),
                    saveDailyGoal: SaveDailyGoalUseCaseFake(),
                    saveBodyWeight: SaveBodyWeightUseCaseFake(),
                    onChanged: onChanged
                )
            },
            saveOnboardingState: SaveOnboardingStateUseCaseFake(),
            onGoalsChanged: { _ in }
        ) { _ in }
    )
}
#endif
