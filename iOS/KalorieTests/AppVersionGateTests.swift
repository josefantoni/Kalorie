//
//  AppVersionGateTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 21.10.2026.
//

import XCTest
@testable import Kalorie

@MainActor
final class AppVersionGateTests: XCTestCase {

    // MARK: - Tests

    func test_check_whenCurrentIsBelowMinimum_requiresUpdate() async {
        let sut = makeSUT(current: "1.0", minimum: "1.0.1")
        await sut.check()
        XCTAssertTrue(sut.isUpdateRequired)
    }

    func test_check_whenCurrentEqualsMinimum_doesNotRequireUpdate() async {
        let sut = makeSUT(current: "1.0.1", minimum: "1.0.1")
        await sut.check()
        XCTAssertFalse(sut.isUpdateRequired)
    }

    func test_check_whenNoMinimumIsSet_doesNotRequireUpdate() async {
        let sut = makeSUT(current: "1.0", minimum: nil)
        await sut.check()
        XCTAssertFalse(sut.isUpdateRequired)
    }

    func test_check_whenCurrentVersionDoesNotParse_doesNotRequireUpdate() async {
        let sut = makeSUT(current: nil, minimum: "9.0")
        await sut.check()
        XCTAssertFalse(sut.isUpdateRequired)
    }

    func test_check_whenReadFails_doesNotRequireUpdate() async {
        let sut = makeSUT(current: "1.0", minimum: "9.0", shouldThrow: true)
        await sut.check()
        XCTAssertFalse(sut.isUpdateRequired)
    }

    func test_check_whenReadFailsAfterBlocking_keepsBlocking() async {
        let fetch = ToggleableFetchMinimumVersionUseCase(minimum: AppVersion("2.0"))
        let sut = AppVersionGate(fetchMinimumVersion: fetch, currentVersion: AppVersion("1.0"))
        await sut.check()
        fetch.shouldThrow = true
        await sut.check()
        XCTAssertTrue(sut.isUpdateRequired)
    }

    func test_check_whenMinimumIsLoweredAfterBlocking_unblocks() async {
        let fetch = ToggleableFetchMinimumVersionUseCase(minimum: AppVersion("2.0"))
        let sut = AppVersionGate(fetchMinimumVersion: fetch, currentVersion: AppVersion("1.0"))
        await sut.check()
        fetch.minimum = nil
        await sut.check()
        XCTAssertFalse(sut.isUpdateRequired)
    }

    func test_hasAnswered_isFalseBeforeTheFirstCheck() {
        let sut = makeSUT(current: "1.0", minimum: nil)
        XCTAssertFalse(sut.hasAnswered)
    }

    func test_hasAnswered_afterASuccessfulCheck_reportsWhetherAnUpdateIsRequired() async {
        let sut = makeSUT(current: "1.0", minimum: "9.0")
        await sut.check()
        XCTAssertTrue(sut.hasAnswered)
        let isUpdateRequired = await sut.waitUntilAnswered()
        XCTAssertTrue(isUpdateRequired)
    }

    func test_hasAnswered_afterAFailedRead_soTheLaunchNeverWaitsForeverOnTheGate() async {
        let sut = makeSUT(current: "1.0", minimum: "9.0", shouldThrow: true)
        await sut.check()
        XCTAssertTrue(sut.hasAnswered)
    }

    func test_hasAnswered_whenCurrentVersionDoesNotParse() async {
        let sut = makeSUT(current: nil, minimum: "9.0")
        await sut.check()
        XCTAssertTrue(sut.hasAnswered)
    }

    func test_waitUntilAnswered_calledBeforeTheCheck_returnsTheFirstAnswer() async {
        let sut = makeSUT(current: "1.0", minimum: "9.0")
        let waiting = Task { await sut.waitUntilAnswered() }
        await Task.yield()

        await sut.check()

        let isUpdateRequired = await waiting.value
        XCTAssertTrue(isUpdateRequired)
    }

    func test_waitUntilAnswered_whenAnOverlappingCheckFailsFirst_waitsForTheOneThatCanStillBlock() async {
        let fetch = SuspendedFetchMinimumVersionUseCase()
        let sut = AppVersionGate(fetchMinimumVersion: fetch, currentVersion: AppVersion("1.0"))
        let waiting = Task { await sut.waitUntilAnswered() }
        let failing = Task { await sut.check() }
        await fetch.waitForCalls(1)
        let succeeding = Task { await sut.check() }
        await fetch.waitForCalls(2)

        fetch.finish(call: 0, with: .failure(URLError(.unknown)))
        await failing.value
        XCTAssertFalse(sut.hasAnswered, "an answer now would let an outdated client write the onboarding state")

        fetch.finish(call: 1, with: .success(AppVersion("9.0")))
        await succeeding.value

        let isUpdateRequired = await waiting.value
        XCTAssertTrue(isUpdateRequired)
    }

    func test_hasAnswered_whenEveryOverlappingCheckFails_soTheLaunchNeverHangs() async {
        let fetch = SuspendedFetchMinimumVersionUseCase()
        let sut = AppVersionGate(fetchMinimumVersion: fetch, currentVersion: AppVersion("1.0"))
        let first = Task { await sut.check() }
        await fetch.waitForCalls(1)
        let second = Task { await sut.check() }
        await fetch.waitForCalls(2)

        fetch.finish(call: 1, with: .failure(URLError(.unknown)))
        await second.value
        fetch.finish(call: 0, with: .failure(URLError(.unknown)))
        await first.value

        XCTAssertTrue(sut.hasAnswered)
    }

    func test_hasAnswered_asSoonAsOneCheckSucceeds_evenWhileAnotherIsStillRunning() async {
        let fetch = SuspendedFetchMinimumVersionUseCase()
        let sut = AppVersionGate(fetchMinimumVersion: fetch, currentVersion: AppVersion("1.0"))
        let hanging = Task { await sut.check() }
        await fetch.waitForCalls(1)
        let succeeding = Task { await sut.check() }
        await fetch.waitForCalls(2)

        fetch.finish(call: 1, with: .success(nil))
        await succeeding.value

        XCTAssertTrue(sut.hasAnswered)
        fetch.finish(call: 0, with: .success(nil))
        await hanging.value
    }

    // MARK: - Helpers

    private func makeSUT(current: String?, minimum: String?, shouldThrow: Bool = false) -> AppVersionGate {
        AppVersionGate(
            fetchMinimumVersion: FetchMinimumVersionUseCaseFake(
                stubbedMinimum: minimum.flatMap(AppVersion.init),
                shouldThrow: shouldThrow
            ),
            currentVersion: current.flatMap(AppVersion.init)
        )
    }
}

private final class ToggleableFetchMinimumVersionUseCase: FetchMinimumVersionUseCaseProtocol {

    // MARK: - Properties

    var minimum: AppVersion?
    var shouldThrow = false

    // MARK: - Init

    init(minimum: AppVersion?) {
        self.minimum = minimum
    }

    // MARK: - Functions

    func callAsFunction() async throws -> AppVersion? {
        if shouldThrow { throw URLError(.unknown) }
        return minimum
    }
}

@MainActor
private final class SuspendedFetchMinimumVersionUseCase: FetchMinimumVersionUseCaseProtocol {

    // MARK: - Properties

    private var continuations: [CheckedContinuation<AppVersion?, any Error>] = []

    // MARK: - Functions

    func callAsFunction() async throws -> AppVersion? {
        try await withCheckedThrowingContinuation { continuations.append($0) }
    }

    func waitForCalls(_ count: Int) async {
        while continuations.count < count {
            await Task.yield()
        }
    }

    func finish(call index: Int, with result: Result<AppVersion?, any Error>) {
        continuations[index].resume(with: result)
    }
}
