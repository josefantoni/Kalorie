//
//  DelayedActionPromptViewModel.swift
//  Kalorie
//
//  Created by Josef Antoni on 26.11.2026.
//

import Foundation

final class DelayedActionPromptViewModel {

    // MARK: - Constants

    static let buttonDelay = Duration.seconds(3)

    // MARK: - Properties

    private(set) var areButtonsEnabled = false

    private let sleep: (Duration) async throws -> Void

    // MARK: - Init

    init(sleep: @escaping (Duration) async throws -> Void = { try await Task.sleep(for: $0) }) {
        self.sleep = sleep
    }

    // MARK: - Functions

    @MainActor
    func onAppear() async {
        do {
            try await sleep(Self.buttonDelay)
        } catch {
            return
        }
        areButtonsEnabled = true
    }
}
