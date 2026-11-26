//
//  AppVersionGate.swift
//  Kalorie
//
//  Created by Josef Antoni on 21.10.2026.
//

import Foundation

protocol VersionGateStatus: AnyObject {
    @MainActor
    func waitUntilAnswered() async -> Bool
}

@MainActor
final class AppVersionGate: ObservableObject, VersionGateStatus {

    // MARK: - Properties

    @Published private(set) var isUpdateRequired = false
    private(set) var hasAnswered = false

    private var answerWaiters: [CheckedContinuation<Void, Never>] = []
    private var runningCheckCount = 0

    private let fetchMinimumVersion: any FetchMinimumVersionUseCaseProtocol
    private let currentVersion: AppVersion?

    // MARK: - Init

    init(fetchMinimumVersion: any FetchMinimumVersionUseCaseProtocol, currentVersion: AppVersion?) {
        self.fetchMinimumVersion = fetchMinimumVersion
        self.currentVersion = currentVersion
    }

    convenience init(fetchMinimumVersion: any FetchMinimumVersionUseCaseProtocol) {
        let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String
        self.init(fetchMinimumVersion: fetchMinimumVersion, currentVersion: version.flatMap(AppVersion.init))
    }

    // MARK: - Functions

    func waitUntilAnswered() async -> Bool {
        if !hasAnswered {
            await withCheckedContinuation { answerWaiters.append($0) }
        }
        return isUpdateRequired
    }

    func check() async {
        guard let currentVersion else {
            markAnswered()
            return
        }
        runningCheckCount += 1
        var didRead = false
        do {
            let minimum = try await fetchMinimumVersion()
            isUpdateRequired = minimum.map { currentVersion < $0 } ?? false
            didRead = true
        } catch {
            Log.error(error, category: Constants.LogCategory.appVersion)
        }
        runningCheckCount -= 1
        // A failed check must not answer while another one can still require the update.
        if didRead || runningCheckCount == 0 {
            markAnswered()
        }
    }

    // MARK: - Private

    private func markAnswered() {
        hasAnswered = true
        let waiters = answerWaiters
        answerWaiters = []
        waiters.forEach { $0.resume() }
    }
}

#if DEBUG
final class VersionGateStatusFake: VersionGateStatus {

    // MARK: - Properties

    var stubbedIsUpdateRequired = false

    // MARK: - Functions

    func waitUntilAnswered() async -> Bool { stubbedIsUpdateRequired }
}
#endif
