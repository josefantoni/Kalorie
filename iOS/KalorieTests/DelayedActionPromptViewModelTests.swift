//
//  DelayedActionPromptViewModelTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 26.11.2026.
//

import XCTest
@testable import Kalorie

final class DelayedActionPromptViewModelTests: XCTestCase {

    // MARK: - Tests

    @MainActor
    func test_buttonsStayDisabledForTheWholeThreeSeconds_thenEnable() async {
        var requested: [Duration] = []
        var enabledDuringTheWait: [Bool] = []
        var sut: DelayedActionPromptViewModel?
        sut = makeSUT { duration in
            requested.append(duration)
            enabledDuringTheWait.append(sut?.areButtonsEnabled ?? true)
        }

        await sut?.onAppear()

        XCTAssertEqual(requested, [.seconds(3)])
        XCTAssertEqual(enabledDuringTheWait, [false])
        XCTAssertEqual(sut?.areButtonsEnabled, true)
        sut = nil
    }

    @MainActor
    func test_whenTheAlertGoesAwayDuringTheDelay_theButtonsNeverEnable() async {
        let sut = makeSUT { _ in throw CancellationError() }

        await sut.onAppear()

        XCTAssertFalse(sut.areButtonsEnabled)
    }

    // MARK: - Helpers

    private func makeSUT(sleep: @escaping (Duration) async throws -> Void) -> DelayedActionPromptViewModel {
        let sut = DelayedActionPromptViewModel(sleep: sleep)
        addTeardownBlock { [weak sut] in
            XCTAssertNil(sut, "DelayedActionPromptViewModel leaked — potential retain cycle")
        }
        return sut
    }
}
