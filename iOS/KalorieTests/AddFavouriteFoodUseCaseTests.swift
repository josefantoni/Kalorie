//
//  AddFavouriteFoodUseCaseTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 12.08.2026.
//

import XCTest
@testable import Kalorie

final class AddFavouriteFoodUseCaseTests: XCTestCase {

    // MARK: - Tests

    func test_addFavouriteFood_whenNotAuthenticated_throwsAuthError() async throws {
        let (sut, _) = makeSUT(userId: nil)
        do {
            try await sut(makeItem())
            XCTFail("Expected notAuthenticated error")
        } catch AuthError.notAuthenticated {
            // pass
        }
    }

    func test_addFavouriteFood_writesTheEntryIntoTheUsersFavouritesDocument() async throws {
        let (sut, dataProvider) = makeSUT(userId: "user-123")
        try await sut(makeItem(id: "12345"))
        XCTAssertEqual(dataProvider.writtenCollection, "users/user-123/stats")
        XCTAssertEqual(dataProvider.writtenDocumentId, "favourites")
        XCTAssertEqual(dataProvider.writtenEntries.map(\.id), ["12345"])
        XCTAssertNotNil(dataProvider.writtenEntries.first?.favouritedAt)
    }

    func test_addFavouriteFood_storesTheItemsKindAsFoodItemKind() async throws {
        let (sut, dataProvider) = makeSUT()
        try await sut(makeItem(kind: .external))
        XCTAssertEqual(dataProvider.writtenEntries.first?.foodItemKind, .external)
    }

    func test_addFavouriteFood_storesTheItemsMeasure() async throws {
        let (sut, dataProvider) = makeSUT()
        try await sut(makeItem(measure: .millilitres))
        XCTAssertEqual(dataProvider.writtenEntries.first?.measureUnit, "millilitres")
    }

    func test_addFavouriteFood_whenTheFoodIsRecommended_keepsItsRecommendedOrder() async throws {
        let recommendation = FavouriteFoodDTO(item: makeItem(), favouritedAt: nil, recommendedOrder: 3)
        let (sut, dataProvider) = makeSUT(entries: [recommendation])
        try await sut(makeItem())
        // Without the order, removing the heart later would not bring the food back among the
        // recommendations.
        XCTAssertEqual(dataProvider.writtenEntries.first?.recommendedOrder, 3)
        XCTAssertNotNil(dataProvider.writtenEntries.first?.favouritedAt)
    }

    func test_addFavouriteFood_whenTheFoodIsNotRecommended_writesNoRecommendedOrder() async throws {
        let (sut, dataProvider) = makeSUT(entries: [])
        try await sut(makeItem())
        XCTAssertNil(dataProvider.writtenEntries.first?.recommendedOrder)
    }

    // MARK: - Helpers

    private func makeSUT(
        userId: String? = "test-user",
        entries: [FavouriteFoodDTO]? = nil
    ) -> (sut: AddFavouriteFoodUseCase, dataProvider: FavouritesDocumentDataProviderFake) {
        let dataProvider = FavouritesDocumentDataProviderFake(entries: entries)
        let authProvider = AuthProviderFake(userId: userId)
        let sut = AddFavouriteFoodUseCase(dataProvider: dataProvider, authProvider: authProvider)
        return (sut, dataProvider)
    }

    private func makeItem(id: String = "12345", kind: FoodItemKind = .catalogue, measure: FoodMeasure = .grams) -> FoodItemDomain {
        FoodItemDomain(
            id: id,
            kind: kind,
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
            salt: 0.3,
            measure: measure
        )
    }
}
