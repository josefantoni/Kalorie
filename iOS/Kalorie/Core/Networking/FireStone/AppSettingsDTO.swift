//
//  AppSettingsDTO.swift
//  Kalorie
//
//  Created by Josef Antoni on 27.10.2026.
//

import Foundation

struct AppSettingsDTO: Codable {

    // MARK: - Properties

    let showBodyWeight: Bool?
    let bodyWeightUnit: String?
    let showDailyGoal: Bool?
    let showGoalPercent: Bool?
    let showGoalBars: Bool?
    let onboardingState: String?

    // MARK: - Coding keys

    enum CodingKeys: String, CodingKey {
        case showBodyWeight = "show_body_weight"
        case bodyWeightUnit = "body_weight_unit"
        case showDailyGoal = "show_daily_goal"
        case showGoalPercent = "show_goal_percent"
        case showGoalBars = "show_goal_bars"
        case onboardingState = "onboarding_state"
    }

    // MARK: - Init

    init(settings: AppSettingsDomain) {
        showBodyWeight = settings.showBodyWeight
        bodyWeightUnit = settings.bodyWeightUnit.rawValue
        showDailyGoal = settings.showDailyGoal
        showGoalPercent = settings.showGoalPercent
        showGoalBars = settings.showGoalBars
        onboardingState = settings.onboardingState
    }

    init(onboardingState: String) {
        showBodyWeight = nil
        bodyWeightUnit = nil
        showDailyGoal = nil
        showGoalPercent = nil
        showGoalBars = nil
        self.onboardingState = onboardingState
    }

    // MARK: - Functions

    func asDomain() -> AppSettingsDomain {
        AppSettingsDomain(
            showBodyWeight: showBodyWeight ?? AppSettingsDomain.defaults.showBodyWeight,
            bodyWeightUnit: bodyWeightUnit.flatMap(BodyWeightUnit.init(rawValue:)) ?? AppSettingsDomain.defaults.bodyWeightUnit,
            showDailyGoal: showDailyGoal ?? AppSettingsDomain.defaults.showDailyGoal,
            showGoalPercent: showGoalPercent ?? AppSettingsDomain.defaults.showGoalPercent,
            showGoalBars: showGoalBars ?? AppSettingsDomain.defaults.showGoalBars,
            onboardingState: onboardingState
        )
    }
}
