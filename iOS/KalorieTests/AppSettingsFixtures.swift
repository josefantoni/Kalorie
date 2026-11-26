//
//  AppSettingsFixtures.swift
//  KalorieTests
//
//  Created by Josef Antoni on 26.11.2026.
//

@testable import Kalorie

extension AppSettingsDomain {

    // MARK: - Properties

    static let onboardingResolved = AppSettingsDomain(showBodyWeight: true, bodyWeightUnit: .kg, onboardingState: "completed")
}
