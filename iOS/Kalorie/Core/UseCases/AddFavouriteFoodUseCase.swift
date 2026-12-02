//
//  AddFavouriteFoodUseCase.swift
//  Kalorie
//
//  Created by Josef Antoni on 12.08.2026.
//

import Foundation

protocol AddFavouriteFoodUseCaseProtocol {
    func callAsFunction(_ item: FoodItemDomain) async throws
}

struct AddFavouriteFoodUseCase: AddFavouriteFoodUseCaseProtocol {

    // MARK: - Properties

    private let dataProvider: any FirestoreDataProviderProtocol
    private let authProvider: any AuthProviderProtocol

    // MARK: - Init

    init(dataProvider: any FirestoreDataProviderProtocol, authProvider: any AuthProviderProtocol) {
        self.dataProvider = dataProvider
        self.authProvider = authProvider
    }

    // MARK: - Functions

    func callAsFunction(_ item: FoodItemDomain) async throws {
        guard let userId = authProvider.userId else { throw AuthError.notAuthenticated }
        let collection = Constants.Firestore.stats(userId: userId)
        let document: FavouritesDocumentDTO? = try await dataProvider.loadAsync(
            id: Constants.Firestore.favouritesDocumentId,
            from: collection
        )
        let dto = FavouriteFoodDTO(
            item: item,
            favouritedAt: .now,
            recommendedOrder: document?.entries[item.id]?.recommendedOrder
        )
        try await dataProvider.setEntriesAsync([(item: dto, id: item.id)], documentId: Constants.Firestore.favouritesDocumentId, in: collection)
    }
}

#if DEBUG
struct AddFavouriteFoodUseCaseFake: AddFavouriteFoodUseCaseProtocol {

    // MARK: - Properties

    var shouldThrow = false

    // MARK: - Functions

    func callAsFunction(_ item: FoodItemDomain) async throws {
        if shouldThrow { throw URLError(.unknown) }
    }
}
#endif
