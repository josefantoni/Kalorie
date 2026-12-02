//
//  RemoveFavouriteFoodUseCaseTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 12.08.2026.
//

import XCTest
@testable import Kalorie

final class RemoveFavouriteFoodUseCaseTests: XCTestCase {

    // MARK: - Tests

    func test_removeFavouriteFood_whenNotAuthenticated_throwsAuthError() async throws {
        let (sut, _) = makeSUT(userId: nil)
        do {
            try await sut(id: "12345")
            XCTFail("Expected notAuthenticated error")
        } catch AuthError.notAuthenticated {
            // pass
        }
    }

    func test_removeFavouriteFood_whenTheFoodIsNotRecommended_deletesItsEntry() async throws {
        let (sut, dataProvider) = makeSUT(userId: "user-123", entries: [makeEntry(favouritedAt: .now, recommendedOrder: nil)])
        try await sut(id: "12345")
        XCTAssertEqual(dataProvider.deletedEntryIds, ["12345"])
        XCTAssertEqual(dataProvider.writtenCollection, "users/user-123/stats")
        XCTAssertEqual(dataProvider.writtenDocumentId, "favourites")
        XCTAssertEqual(dataProvider.writtenEntries.count, 0)
    }

    func test_removeFavouriteFood_whenTheFoodIsRecommended_keepsItAsARecommendation() async throws {
        let (sut, dataProvider) = makeSUT(entries: [makeEntry(favouritedAt: .now, recommendedOrder: 2)])
        try await sut(id: "12345")
        XCTAssertEqual(dataProvider.deletedEntryIds, [])
        XCTAssertNil(dataProvider.writtenEntries.first?.favouritedAt)
        XCTAssertEqual(dataProvider.writtenEntries.first?.recommendedOrder, 2)
    }

    func test_removeFavouriteFood_whenTheEntryIsMissing_writesNothing() async throws {
        let (sut, dataProvider) = makeSUT(entries: [])
        try await sut(id: "12345")
        XCTAssertEqual(dataProvider.deletedEntryIds, [])
        XCTAssertEqual(dataProvider.writtenEntries.count, 0)
    }

    // MARK: - Helpers

    private func makeSUT(
        userId: String? = "test-user",
        entries: [FavouriteFoodDTO]? = nil
    ) -> (sut: RemoveFavouriteFoodUseCase, dataProvider: FavouritesDocumentDataProviderFake) {
        let dataProvider = FavouritesDocumentDataProviderFake(entries: entries)
        let authProvider = AuthProviderFake(userId: userId)
        let sut = RemoveFavouriteFoodUseCase(dataProvider: dataProvider, authProvider: authProvider)
        return (sut, dataProvider)
    }

    private func makeEntry(favouritedAt: Date?, recommendedOrder: Int?) -> FavouriteFoodDTO {
        FavouriteFoodDTO(
            item: FoodItemDomain(
                id: "12345",
                kind: .catalogue,
                czName: "Vejce",
                skName: "Vejce",
                engName: "Egg",
                weight: 100,
                date: .now,
                energyKJ: 648,
                caloriesPerHundredGrams: 155,
                fat: 10,
                fatSaturated: 3,
                fatUnsaturatedFattyAcids: 3,
                carbohydrate: 1,
                carbohydratePureSugar: 0,
                fiber: 0,
                protein: 13,
                salt: 0.3
            ),
            favouritedAt: favouritedAt,
            recommendedOrder: recommendedOrder
        )
    }
}
