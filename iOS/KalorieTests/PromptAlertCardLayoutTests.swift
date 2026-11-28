//
//  PromptAlertCardLayoutTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 29.11.2026.
//

import XCTest
@testable import Kalorie

final class PromptAlertCardLayoutTests: XCTestCase {

    // MARK: - Properties

    private let fullHeight: CGFloat = 780
    private let cardHeight: CGFloat = 330
    private let topMargin: CGFloat = 16
    private let bottomMargin: CGFloat = 2
    private let coveredHeight = 350

    // MARK: - Functions

    func test_cardTop_whenKeyboardIsHidden_centresTheCard() {
        XCTAssertEqual(cardTop(availableHeight: fullHeight), (fullHeight - cardHeight) / 2)
    }

    func test_cardTop_whenKeyboardIsOpen_putsTheCardAtTheBottomMargin() {
        let availableHeight = fullHeight - CGFloat(coveredHeight)

        XCTAssertEqual(cardTop(availableHeight: availableHeight) + cardHeight, availableHeight - bottomMargin)
    }

    func test_cardTop_whileKeyboardMoves_neverJumps() {
        let positions = (0...coveredHeight).map { cardTop(availableHeight: fullHeight - CGFloat($0)) }

        XCTAssertTrue(zip(positions, positions.dropFirst()).allSatisfy { abs($1 - $0) <= 1 })
    }

    func test_cardTop_whenCardDoesNotFit_keepsTheTopMargin() {
        XCTAssertEqual(cardTop(availableHeight: cardHeight - 40), topMargin)
    }

    func test_cardTop_beforeFullHeightIsMeasured_centresInTheAvailableHeight() {
        let top = PromptAlertCardLayout.cardTop(
            fullHeight: 0,
            availableHeight: fullHeight,
            cardHeight: cardHeight,
            topMargin: topMargin,
            bottomMargin: bottomMargin
        )

        XCTAssertEqual(top, (fullHeight - cardHeight) / 2)
    }

    private func cardTop(availableHeight: CGFloat) -> CGFloat {
        PromptAlertCardLayout.cardTop(
            fullHeight: fullHeight,
            availableHeight: availableHeight,
            cardHeight: cardHeight,
            topMargin: topMargin,
            bottomMargin: bottomMargin
        )
    }
}
