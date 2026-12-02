//
//  OnboardingConfigurator.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import Foundation

struct OnboardingConfigurator {

    // MARK: - Properties

    private let dataProvider: any FirestoreDataProviderProtocol
    private let authProvider: any AuthProviderProtocol

    // MARK: - Init

    init(dataProvider: any FirestoreDataProviderProtocol, authProvider: any AuthProviderProtocol) {
        self.dataProvider = dataProvider
        self.authProvider = authProvider
    }

    // MARK: - Functions

    func createView(
        context: OnboardingContext,
        onGoalsChanged: @escaping (DailyGoalHistory) -> Void,
        onFinished: @escaping (AppSettingsDomain) -> Void
    ) -> OnboardingView {
        let dailyGoalsConfigurator = DailyGoalsConfigurator(dataProvider: dataProvider, authProvider: authProvider)
        return OnboardingView(
            viewModel: OnboardingViewModel(
                context: context,
                makeGoalsViewModel: { onUnitChanged, onHeightUnitChanged, onChanged in
                    dailyGoalsConfigurator.createViewModel(
                        history: context.history,
                        unit: context.appSettings.bodyWeightUnit,
                        heightUnit: context.appSettings.heightUnit,
                        alwaysLogsWeight: true,
                        onUnitChanged: onUnitChanged,
                        onHeightUnitChanged: onHeightUnitChanged,
                        onChanged: onChanged
                    )
                },
                saveOnboardingState: SaveOnboardingStateUseCase(dataProvider: dataProvider, authProvider: authProvider),
                onGoalsChanged: onGoalsChanged,
                onFinished: onFinished
            )
        )
    }
}
