//
//  BottomPinnedButtonsLayoutTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 29.11.2026.
//

import XCTest
@testable import Kalorie

final class BottomPinnedButtonsLayoutTests: XCTestCase {
    func test_isCovered_softwareKeyboard_returnsTrue() {
        let sut = makeSUT()

        XCTAssertTrue(sut.isCovered(by: CGRect(x: 0, y: 800, width: 820, height: 380)))
    }

    func test_isCovered_hardwareKeyboardShortcutsBar_returnsFalse() {
        let sut = makeSUT()

        XCTAssertFalse(sut.isCovered(by: CGRect(x: 0, y: 1111, width: 820, height: 69)))
    }

    func test_isCovered_keyboardBelowTheScreen_returnsFalse() {
        let sut = makeSUT()

        XCTAssertFalse(sut.isCovered(by: CGRect(x: 0, y: 1180, width: 820, height: 380)))
    }

    func test_isCovered_floatingKeyboard_returnsFalse() {
        let sut = makeSUT()

        XCTAssertFalse(sut.isCovered(by: CGRect(x: 400, y: 600, width: 320, height: 260)))
    }

    private func makeSUT() -> BottomPinnedButtonsLayout {
        BottomPinnedButtonsLayout(screenHeight: 1180, buttonsHeight: 56)
    }
}
