//
//  RefreshFavouriteFoodUseCaseTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 19.09.2026.
//

import XCTest
@testable import Kalorie

final class RefreshFavouriteFoodUseCaseTests: XCTestCase {

    // MARK: - Tests

    func test_refresh_whenCatalogueItemWasCorrected_returnsCorrectedItemAndRewritesSnapshot() async throws {
        let stored = makeItem(calories: 155)
        let corrected = makeItem(calories: 140)
        let (sut, dataProvider) = makeSUT(catalogue: FoodItemDTO(item: corrected), favourite: FavouriteFoodDTO(item: stored, favouritedAt: Date(timeIntervalSince1970: 1_000)))
        let result = try await sut(stored)
        XCTAssertEqual(result, corrected)
        XCTAssertEqual(dataProvider.writtenCollection, "users/test-user/stats")
        XCTAssertEqual(dataProvider.writtenEntries.first?.caloriesPerHundredGrams, 140)
    }

    func test_refresh_keepsOriginalFavouritedAtSoTheOrderingDoesNotJump() async throws {
        let stored = makeItem(calories: 155)
        let (sut, dataProvider) = makeSUT(catalogue: FoodItemDTO(item: makeItem(calories: 140)), favourite: FavouriteFoodDTO(item: stored, favouritedAt: Date(timeIntervalSince1970: 1_000)))
        _ = try await sut(stored)
        XCTAssertEqual(dataProvider.writtenEntries.first?.favouritedAt, 1_000)
    }

    func test_refresh_whenTheFoodIsRecommended_keepsItsRecommendedOrderAndStaysUnfavourited() async throws {
        let stored = makeItem(calories: 155)
        let (sut, dataProvider) = makeSUT(
            catalogue: FoodItemDTO(item: makeItem(calories: 140)),
            favourite: FavouriteFoodDTO(item: stored, favouritedAt: nil, recommendedOrder: 4)
        )
        _ = try await sut(stored)
        XCTAssertEqual(dataProvider.writtenEntries.first?.recommendedOrder, 4)
        XCTAssertNil(dataProvider.writtenEntries.first?.favouritedAt)
        XCTAssertEqual(dataProvider.writtenEntries.first?.caloriesPerHundredGrams, 140)
    }

    func test_refresh_whenNothingChanged_doesNotWrite() async throws {
        let stored = makeItem(calories: 155)
        let (sut, dataProvider) = makeSUT(catalogue: FoodItemDTO(item: stored), favourite: FavouriteFoodDTO(item: stored, favouritedAt: .now))
        let result = try await sut(stored)
        XCTAssertEqual(result, stored)
        XCTAssertEqual(dataProvider.writtenEntries.count, 0)
    }

    func test_refresh_whenExternalItemNowExistsInCatalogue_returnsCatalogueItemAndRewritesFavouriteKeepingFavouritedAt() async throws {
        let external = makeItem(kind: .external)
        let portions = [FoodPortionDomain(name: "1 kus", grams: 55)]
        let (sut, dataProvider) = makeSUT(
            catalogue: FoodItemDTO(item: makeItem(calories: 140, portions: portions)),
            favourite: FavouriteFoodDTO(item: external, favouritedAt: Date(timeIntervalSince1970: 1_000))
        )
        let result = try await sut(external)
        XCTAssertEqual(result.kind, .catalogue)
        XCTAssertEqual(result.portions, portions)
        XCTAssertEqual(dataProvider.writtenCollection, "users/test-user/stats")
        XCTAssertEqual(dataProvider.writtenEntries.first?.foodItemKind, .catalogue)
        XCTAssertEqual(dataProvider.writtenEntries.first?.favouritedAt, 1_000)
    }

    func test_refresh_whenExternalItemIsNotInCatalogue_returnsInputWithoutWriting() async throws {
        let external = makeItem(kind: .external)
        let (sut, dataProvider) = makeSUT(catalogue: nil, favourite: FavouriteFoodDTO(item: external, favouritedAt: .now))
        let result = try await sut(external)
        XCTAssertEqual(result, external)
        XCTAssertEqual(dataProvider.writtenEntries.count, 0)
    }

    func test_refresh_whenItemIsCreatedMeal_doesNotReadOrWrite() async throws {
        let meal = makeItem(kind: .createdMeal)
        let (sut, dataProvider) = makeSUT(catalogue: FoodItemDTO(item: makeItem(calories: 1)), favourite: nil)
        let result = try await sut(meal)
        XCTAssertEqual(result, meal)
        XCTAssertEqual(dataProvider.loadedCollections, [])
        XCTAssertEqual(dataProvider.writtenEntries.count, 0)
    }

    func test_refresh_whenCatalogueItemNoLongerExists_returnsStoredSnapshot() async throws {
        let stored = makeItem()
        let (sut, dataProvider) = makeSUT(catalogue: nil, favourite: FavouriteFoodDTO(item: stored, favouritedAt: .now))
        let result = try await sut(stored)
        XCTAssertEqual(result, stored)
        XCTAssertEqual(dataProvider.writtenEntries.count, 0)
    }

    func test_refresh_whenFavouriteWasRemovedMeanwhile_returnsFreshItemWithoutRecreatingIt() async throws {
        let corrected = makeItem(calories: 140)
        let (sut, dataProvider) = makeSUT(catalogue: FoodItemDTO(item: corrected), favourite: nil)
        let result = try await sut(makeItem(calories: 155))
        XCTAssertEqual(result, corrected)
        XCTAssertEqual(dataProvider.writtenEntries.count, 0)
    }

    func test_refresh_whenNotAuthenticated_throwsAuthError() async throws {
        let (sut, _) = makeSUT(catalogue: nil, favourite: nil, userId: nil)
        do {
            _ = try await sut(makeItem())
            XCTFail("Expected notAuthenticated error")
        } catch AuthError.notAuthenticated {
            // pass
        }
    }

    // MARK: - Helpers

    private func makeSUT(
        catalogue: FoodItemDTO?,
        favourite: FavouriteFoodDTO?,
        userId: String? = "test-user"
    ) -> (sut: RefreshFavouriteFoodUseCase, dataProvider: FavouritesDocumentDataProviderFake) {
        let dataProvider = FavouritesDocumentDataProviderFake(entries: favourite.map { [$0] } ?? [], catalogue: catalogue)
        let sut = RefreshFavouriteFoodUseCase(dataProvider: dataProvider, authProvider: AuthProviderFake(userId: userId))
        return (sut, dataProvider)
    }

    private func makeItem(kind: FoodItemKind = .catalogue, calories: Double = 155, portions: [FoodPortionDomain] = []) -> FoodItemDomain {
        FoodItemDomain(
            id: "12345",
            kind: kind,
            czName: "Vejce",
            skName: "Vejce",
            engName: "Egg",
            weight: 100,
            date: Date(timeIntervalSince1970: 500),
            energyKJ: 648,
            caloriesPerHundredGrams: calories,
            fat: 10,
            fatSaturated: 3,
            fatUnsaturatedFattyAcids: 3,
            carbohydrate: 1,
            carbohydratePureSugar: 0,
            fiber: 0,
            protein: 13,
            salt: 0.3,
            portions: portions
        )
    }
}
