//
//  FetchFavouriteFoodsUseCase.swift
//  Kalorie
//
//  Created by Josef Antoni on 12.08.2026.
//

import Foundation

protocol FetchFavouriteFoodsUseCaseProtocol {
    func callAsFunction() async throws -> FavouriteFoodsDomain
}

struct FetchFavouriteFoodsUseCase: FetchFavouriteFoodsUseCaseProtocol {

    // MARK: - Properties

    private let dataProvider: any FirestoreDataProviderProtocol
    private let authProvider: any AuthProviderProtocol

    // MARK: - Init

    init(dataProvider: any FirestoreDataProviderProtocol, authProvider: any AuthProviderProtocol) {
        self.dataProvider = dataProvider
        self.authProvider = authProvider
    }

    // MARK: - Functions

    func callAsFunction() async throws -> FavouriteFoodsDomain {
        guard let userId = authProvider.userId else { throw AuthError.notAuthenticated }
        let document: FavouritesDocumentDTO? = try await dataProvider.loadAsync(
            id: Constants.Firestore.favouritesDocumentId,
            from: Constants.Firestore.stats(userId: userId)
        )
        let entries = document?.entries.values.map { $0 } ?? []
        let favourites = entries
            .compactMap { entry in entry.favouritedAt.map { (favouritedAt: $0, entry: entry) } }
            .sorted { $0.favouritedAt != $1.favouritedAt ? $0.favouritedAt > $1.favouritedAt : $0.entry.id < $1.entry.id }
            .map { $0.entry.asDomain() }
        let recommended = entries
            .compactMap { entry in entry.recommendedOrder.map { (order: $0, entry: entry) } }
            .sorted { $0.order < $1.order }
            .map { $0.entry.asDomain() }
        return FavouriteFoodsDomain(favourites: favourites, recommended: recommended)
    }
}

#if DEBUG
struct FetchFavouriteFoodsUseCaseFake: FetchFavouriteFoodsUseCaseProtocol {

    // MARK: - Properties

    var stubbedItems: [FoodItemDomain] = []
    var stubbedRecommended: [FoodItemDomain] = []
    var shouldThrow = false

    // MARK: - Functions

    func callAsFunction() async throws -> FavouriteFoodsDomain {
        if shouldThrow { throw URLError(.unknown) }
        return FavouriteFoodsDomain(favourites: stubbedItems, recommended: stubbedRecommended)
    }
}
#endif
