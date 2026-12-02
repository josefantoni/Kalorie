//
//  RemoveFavouriteFoodUseCase.swift
//  Kalorie
//
//  Created by Josef Antoni on 12.08.2026.
//

import Foundation

protocol RemoveFavouriteFoodUseCaseProtocol {
    func callAsFunction(id: String) async throws
}

struct RemoveFavouriteFoodUseCase: RemoveFavouriteFoodUseCaseProtocol {

    // MARK: - Properties

    private let dataProvider: any FirestoreDataProviderProtocol
    private let authProvider: any AuthProviderProtocol

    // MARK: - Init

    init(dataProvider: any FirestoreDataProviderProtocol, authProvider: any AuthProviderProtocol) {
        self.dataProvider = dataProvider
        self.authProvider = authProvider
    }

    // MARK: - Functions

    func callAsFunction(id: String) async throws {
        guard let userId = authProvider.userId else { throw AuthError.notAuthenticated }
        let collection = Constants.Firestore.stats(userId: userId)
        let documentId = Constants.Firestore.favouritesDocumentId
        let document: FavouritesDocumentDTO? = try await dataProvider.loadAsync(id: documentId, from: collection)
        guard let existing = document?.entries[id] else { return }
        guard let recommendedOrder = existing.recommendedOrder else {
            try await dataProvider.deleteEntriesAsync(ids: [id], documentId: documentId, in: collection)
            return
        }
        let recommendation = FavouriteFoodDTO(item: existing.asDomain(), favouritedAt: nil, recommendedOrder: recommendedOrder)
        try await dataProvider.setEntriesAsync([(item: recommendation, id: id)], documentId: documentId, in: collection)
    }
}

#if DEBUG
struct RemoveFavouriteFoodUseCaseFake: RemoveFavouriteFoodUseCaseProtocol {

    // MARK: - Properties

    var shouldThrow = false

    // MARK: - Functions

    func callAsFunction(id: String) async throws {
        if shouldThrow { throw URLError(.unknown) }
    }
}
#endif
