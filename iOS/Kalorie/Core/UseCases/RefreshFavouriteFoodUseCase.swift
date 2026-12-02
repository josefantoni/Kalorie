//
//  RefreshFavouriteFoodUseCase.swift
//  Kalorie
//
//  Created by Josef Antoni on 19.09.2026.
//

import Foundation

protocol RefreshFavouriteFoodUseCaseProtocol {
    func callAsFunction(_ item: FoodItemDomain) async throws -> FoodItemDomain
}

struct RefreshFavouriteFoodUseCase: RefreshFavouriteFoodUseCaseProtocol {

    // MARK: - Properties

    private let dataProvider: any FirestoreDataProviderProtocol
    private let authProvider: any AuthProviderProtocol

    // MARK: - Init

    init(dataProvider: any FirestoreDataProviderProtocol, authProvider: any AuthProviderProtocol) {
        self.dataProvider = dataProvider
        self.authProvider = authProvider
    }

    // MARK: - Functions

    func callAsFunction(_ item: FoodItemDomain) async throws -> FoodItemDomain {
        guard item.kind != .createdMeal else { return item }
        guard let userId = authProvider.userId else { throw AuthError.notAuthenticated }
        let catalogueDTO: FoodItemDTO? = try await dataProvider.loadAsync(id: item.id, from: Constants.Firestore.foodItems)
        guard let fresh = catalogueDTO?.asDomain(), fresh != item else { return item }
        let collection = Constants.Firestore.stats(userId: userId)
        let documentId = Constants.Firestore.favouritesDocumentId
        let document: FavouritesDocumentDTO? = try await dataProvider.loadAsync(id: documentId, from: collection)
        guard let existing = document?.entries[item.id] else { return fresh }
        let dto = FavouriteFoodDTO(
            item: fresh,
            favouritedAt: existing.favouritedAt.map(Date.init(timeIntervalSince1970:)),
            recommendedOrder: existing.recommendedOrder
        )
        try await dataProvider.setEntriesAsync([(item: dto, id: item.id)], documentId: documentId, in: collection)
        return fresh
    }
}

#if DEBUG
struct RefreshFavouriteFoodUseCaseFake: RefreshFavouriteFoodUseCaseProtocol {

    // MARK: - Properties

    var stubbedItem: FoodItemDomain?
    var shouldThrow = false

    // MARK: - Functions

    func callAsFunction(_ item: FoodItemDomain) async throws -> FoodItemDomain {
        if shouldThrow { throw URLError(.unknown) }
        return stubbedItem ?? item
    }
}
#endif
