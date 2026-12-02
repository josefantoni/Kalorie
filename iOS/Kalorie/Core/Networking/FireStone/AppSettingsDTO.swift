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
    let heightUnit: String?
    let showDailyGoal: Bool?
    let showGoalPercent: Bool?
    let showGoalBars: Bool?
    let onboardingState: String?

    // MARK: - Coding keys

    enum CodingKeys: String, CodingKey {
        case showBodyWeight = "show_body_weight"
        case bodyWeightUnit = "body_weight_unit"
        case heightUnit = "height_unit"
        case showDailyGoal = "show_daily_goal"
        case showGoalPercent = "show_goal_percent"
        case showGoalBars = "show_goal_bars"
        case onboardingState = "onboarding_state"
    }

    // MARK: - Init

    init(settings: AppSettingsDomain) {
        showBodyWeight = settings.showBodyWeight
        bodyWeightUnit = settings.bodyWeightUnit.rawValue
        heightUnit = settings.heightUnit.rawValue
        showDailyGoal = settings.showDailyGoal
        showGoalPercent = settings.showGoalPercent
        showGoalBars = settings.showGoalBars
        onboardingState = settings.onboardingState
    }

    init(bodyWeightUnit: BodyWeightUnit, heightUnit: HeightUnit) {
        showBodyWeight = nil
        self.bodyWeightUnit = bodyWeightUnit.rawValue
        self.heightUnit = heightUnit.rawValue
        showDailyGoal = nil
        showGoalPercent = nil
        showGoalBars = nil
        onboardingState = nil
    }

    init(heightUnit: HeightUnit) {
        showBodyWeight = nil
        bodyWeightUnit = nil
        self.heightUnit = heightUnit.rawValue
        showDailyGoal = nil
        showGoalPercent = nil
        showGoalBars = nil
        onboardingState = nil
    }

    init(onboardingState: String) {
        showBodyWeight = nil
        bodyWeightUnit = nil
        heightUnit = nil
        showDailyGoal = nil
        showGoalPercent = nil
        showGoalBars = nil
        self.onboardingState = onboardingState
    }

    // MARK: - Functions

    func asDomain() -> AppSettingsDomain {
        let weightUnit = bodyWeightUnit.flatMap(BodyWeightUnit.init(rawValue:)) ?? AppSettingsDomain.defaults.bodyWeightUnit
        return AppSettingsDomain(
            showBodyWeight: showBodyWeight ?? AppSettingsDomain.defaults.showBodyWeight,
            bodyWeightUnit: weightUnit,
            heightUnit: heightUnit.flatMap(HeightUnit.init(rawValue:)) ?? (weightUnit == .lb ? .ft : .cm),
            showDailyGoal: showDailyGoal ?? AppSettingsDomain.defaults.showDailyGoal,
            showGoalPercent: showGoalPercent ?? AppSettingsDomain.defaults.showGoalPercent,
            showGoalBars: showGoalBars ?? AppSettingsDomain.defaults.showGoalBars,
            onboardingState: onboardingState
        )
    }
}
