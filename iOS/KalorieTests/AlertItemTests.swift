//
//  AlertItemTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 28.11.2026.
//

import XCTest
@testable import Kalorie

final class AlertItemTests: XCTestCase {

    // MARK: - Functions

    func test_unknownError_alwaysTellsTheUserToContactUs() {
        XCTAssertEqual(AlertItem(title: L10n.Common.errorUnknown).message, L10n.Common.errorUnknownMessage)
    }

    func test_otherError_hasNoMessageOfItsOwn() {
        XCTAssertNil(AlertItem(title: L10n.Common.errorOffline).message)
    }
}
