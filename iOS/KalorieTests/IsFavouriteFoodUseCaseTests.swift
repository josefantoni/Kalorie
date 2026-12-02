//
//  IsFavouriteFoodUseCaseTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 12.08.2026.
//

import XCTest
@testable import Kalorie

final class IsFavouriteFoodUseCaseTests: XCTestCase {

    // MARK: - Tests

    func test_isFavouriteFood_whenNotAuthenticated_throwsAuthError() async throws {
        let (sut, _) = makeSUT(userId: nil)
        do {
            _ = try await sut(id: "12345")
            XCTFail("Expected notAuthenticated error")
        } catch AuthError.notAuthenticated {
            // pass
        }
    }

    func test_isFavouriteFood_whenTheEntryIsFavourited_returnsTrue() async throws {
        let (sut, _) = makeSUT(entries: [makeEntry(favouritedAt: .now, recommendedOrder: nil)])
        let result = try await sut(id: "12345")
        XCTAssertTrue(result)
    }

    func test_isFavouriteFood_whenTheEntryIsOnlyARecommendation_returnsFalse() async throws {
        let (sut, _) = makeSUT(entries: [makeEntry(favouritedAt: nil, recommendedOrder: 0)])
        let result = try await sut(id: "12345")
        XCTAssertFalse(result)
    }

    func test_isFavouriteFood_whenDocumentMissing_returnsFalse() async throws {
        let (sut, _) = makeSUT()
        let result = try await sut(id: "12345")
        XCTAssertFalse(result)
    }

    // MARK: - Helpers

    private func makeSUT(
        userId: String? = "test-user",
        entries: [FavouriteFoodDTO]? = nil
    ) -> (sut: IsFavouriteFoodUseCase, dataProvider: FavouritesDocumentDataProviderFake) {
        let dataProvider = FavouritesDocumentDataProviderFake(entries: entries)
        let authProvider = AuthProviderFake(userId: userId)
        let sut = IsFavouriteFoodUseCase(dataProvider: dataProvider, authProvider: authProvider)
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
