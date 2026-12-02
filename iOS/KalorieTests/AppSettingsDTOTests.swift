//
//  AppSettingsDTOTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 26.11.2026.
//

import XCTest
@testable import Kalorie

final class AppSettingsDTOTests: XCTestCase {

    // MARK: - Tests

    func test_domainWithoutAnOnboardingState_doesNotEncodeTheField_soTheMergeKeepsTheStoredOne() throws {
        let json = try encodedJSON(of: makeSUT())

        XCTAssertNil(json["onboarding_state"])
        XCTAssertFalse(json.keys.contains("onboarding_state"))
    }

    func test_anUnknownOnboardingState_survivesTheRoundTripUnchanged_soSavingSettingsDoesNotRewriteIt() throws {
        let stored = try JSONDecoder().decode(AppSettingsDTO.self, from: Data(#"{"onboarding_state":"partial"}"#.utf8))

        let json = try encodedJSON(of: makeSUT(settings: stored.asDomain()))

        XCTAssertEqual(json["onboarding_state"] as? String, "partial")
    }

    func test_withoutAStoredHeightUnit_anExistingPoundsUserKeepsFeetAndInches() throws {
        let stored = try JSONDecoder().decode(AppSettingsDTO.self, from: Data(#"{"body_weight_unit":"lb"}"#.utf8))

        XCTAssertEqual(stored.asDomain().heightUnit, .ft)
    }

    func test_withoutAStoredHeightUnit_aKilogramsUserGetsCentimetres() throws {
        let stored = try JSONDecoder().decode(AppSettingsDTO.self, from: Data(#"{"body_weight_unit":"kg"}"#.utf8))

        XCTAssertEqual(stored.asDomain().heightUnit, .cm)
    }

    func test_aStoredHeightUnit_winsOverTheWeightUnit() throws {
        let stored = try JSONDecoder().decode(AppSettingsDTO.self, from: Data(#"{"body_weight_unit":"lb","height_unit":"cm"}"#.utf8))

        XCTAssertEqual(stored.asDomain().heightUnit, .cm)
    }

    // MARK: - Helpers

    private func makeSUT(settings: AppSettingsDomain = .defaults) -> AppSettingsDTO {
        AppSettingsDTO(settings: settings)
    }

    private func encodedJSON(of dto: AppSettingsDTO) throws -> [String: Any] {
        try XCTUnwrap(JSONSerialization.jsonObject(with: JSONEncoder().encode(dto)) as? [String: Any])
    }
}
