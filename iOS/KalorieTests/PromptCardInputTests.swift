//
//  PromptCardInputTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 28.11.2026.
//

import SwiftUI
import XCTest
@testable import Kalorie

final class PromptCardInputTests: XCTestCase {

    // MARK: - Functions

    func test_isSubmittable_isFalseForBlankText() {
        XCTAssertFalse(makeSUT(text: " \n ").isSubmittable)
    }

    func test_isSubmittable_allowsTextAtTheLimitWithSurroundingWhitespace() {
        XCTAssertTrue(makeSUT(text: "  abc\n", maxLength: 3).isSubmittable)
    }

    func test_isSubmittable_countsTheLimitInUtf16Units() {
        let sut = makeSUT(text: "ab😀", maxLength: 3)

        XCTAssertEqual(sut.length, 4)
        XCTAssertTrue(sut.isOverLimit)
        XCTAssertFalse(sut.isSubmittable)
    }

    func test_isSubmittable_hasNoLimitWithoutMaxLength() {
        XCTAssertTrue(makeSUT(text: String(repeating: "a", count: 10_000)).isSubmittable)
    }

    private func makeSUT(text: String, maxLength: Int? = nil) -> PromptCard.Input {
        PromptCard.Input(placeholder: "", text: .constant(text), maxLength: maxLength)
    }
}
