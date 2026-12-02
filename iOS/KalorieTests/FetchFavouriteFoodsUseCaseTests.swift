//
//  FetchFavouriteFoodsUseCaseTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 12.08.2026.
//

import XCTest
@testable import Kalorie

final class FetchFavouriteFoodsUseCaseTests: XCTestCase {

    // MARK: - Tests

    func test_fetchFavouriteFoods_whenNotAuthenticated_throwsAuthError() async throws {
        let (sut, _) = makeSUT(userId: nil)
        do {
            _ = try await sut()
            XCTFail("Expected notAuthenticated error")
        } catch AuthError.notAuthenticated {
            // pass
        }
    }

    func test_fetchFavouriteFoods_readsTheUsersFavouritesDocument() async throws {
        let (sut, dataProvider) = makeSUT(userId: "user-123")
        _ = try await sut()
        XCTAssertEqual(dataProvider.loadedCollection, "users/user-123/stats")
        XCTAssertEqual(dataProvider.loadedId, "favourites")
    }

    func test_fetchFavouriteFoods_whenDocumentMissing_returnsNothing() async throws {
        let (sut, _) = makeSUT()
        let result = try await sut()
        XCTAssertEqual(result, FavouriteFoodsDomain(favourites: [], recommended: []))
    }

    func test_fetchFavouriteFoods_ordersFavouritesByFavouritedAtDescending() async throws {
        let (sut, dataProvider) = makeSUT()
        dataProvider.stubbedDocument = try makeDocument([
            makeDTO(id: "old", czName: "Tvaroh", favouritedAt: Date(timeIntervalSince1970: 100)),
            makeDTO(id: "new", czName: "Jogurt", favouritedAt: Date(timeIntervalSince1970: 200))
        ])
        let result = try await sut()
        XCTAssertEqual(result.favourites.map(\.id), ["new", "old"])
        XCTAssertEqual(result.favourites.map(\.czName), ["Jogurt", "Tvaroh"])
    }

    func test_fetchFavouriteFoods_ordersRecommendationsByTheirOrderAndKeepsFavouritedOnesAmongThem() async throws {
        let (sut, dataProvider) = makeSUT()
        dataProvider.stubbedDocument = try makeDocument([
            makeDTO(id: "oats", czName: "Ovesné vločky", recommendedOrder: 2),
            makeDTO(id: "egg", czName: "Vejce", favouritedAt: Date(timeIntervalSince1970: 100), recommendedOrder: 0),
            makeDTO(id: "chicken", czName: "Kuřecí prsa", recommendedOrder: 1)
        ])
        let result = try await sut()
        // A favourited recommendation is a favourite, and stays in the recommended list so that
        // removing the heart brings it back among the recommendations.
        XCTAssertEqual(result.favourites.map(\.id), ["egg"])
        XCTAssertEqual(result.recommended.map(\.id), ["egg", "chicken", "oats"])
    }

    func test_fetchFavouriteFoods_whenFatSaturatedAndFiberMissingFromStoredDocument_stayNilInsteadOfZero() async throws {
        let (sut, dataProvider) = makeSUT()
        var json = try encoded(makeDTO(id: "12345", czName: "Tvaroh", favouritedAt: .now))
        json.removeValue(forKey: "fat_saturated")
        json.removeValue(forKey: "fiber")
        dataProvider.stubbedDocument = try decodeDocument(["12345": json])

        let result = try await sut()

        // A document written before these fields existed must not round-trip through the
        // favourite as a false "this food has none" 0.
        XCTAssertNil(result.favourites.first?.fatSaturated)
        XCTAssertNil(result.favourites.first?.fiber)
    }

    func test_fetchFavouriteFoods_roundTripsMillilitreMeasure() async throws {
        let (sut, dataProvider) = makeSUT()
        dataProvider.stubbedDocument = try makeDocument([makeDTO(id: "12345", czName: "Mléko", favouritedAt: .now, measure: .millilitres)])
        let result = try await sut()
        XCTAssertEqual(result.favourites.first?.measure, .millilitres)
    }

    func test_fetchFavouriteFoods_skipsAnUndecodableEntryAndKeepsTheRest() async throws {
        let (sut, dataProvider) = makeSUT()
        dataProvider.stubbedDocument = try decodeDocument([
            "broken": ["id": "broken"],
            "12345": try encoded(makeDTO(id: "12345", czName: "Tvaroh", favouritedAt: .now))
        ])
        let result = try await sut()
        XCTAssertEqual(result.favourites.map(\.id), ["12345"])
    }

    // MARK: - Helpers

    private func makeSUT(userId: String? = "test-user") -> (sut: FetchFavouriteFoodsUseCase, dataProvider: FetchFavouriteFoodsDataProviderFake) {
        let dataProvider = FetchFavouriteFoodsDataProviderFake()
        let authProvider = AuthProviderFake(userId: userId)
        let sut = FetchFavouriteFoodsUseCase(dataProvider: dataProvider, authProvider: authProvider)
        return (sut, dataProvider)
    }

    private func makeDTO(
        id: String,
        czName: String,
        favouritedAt: Date? = nil,
        recommendedOrder: Int? = nil,
        measure: FoodMeasure = .grams
    ) -> FavouriteFoodDTO {
        FavouriteFoodDTO(
            item: FoodItemDomain(
                id: id,
                kind: .catalogue,
                czName: czName,
                skName: czName,
                engName: "",
                weight: 100,
                date: .now,
                energyKJ: 0,
                caloriesPerHundredGrams: 100,
                fat: 0,
                fatSaturated: 0,
                fatUnsaturatedFattyAcids: 0,
                carbohydrate: 0,
                carbohydratePureSugar: 0,
                fiber: 0,
                protein: 0,
                salt: 0,
                measure: measure
            ),
            favouritedAt: favouritedAt,
            recommendedOrder: recommendedOrder
        )
    }

    private func encoded(_ dto: FavouriteFoodDTO) throws -> [String: Any] {
        try JSONSerialization.jsonObject(with: JSONEncoder().encode(dto)) as? [String: Any] ?? [:]
    }

    private func makeDocument(_ dtos: [FavouriteFoodDTO]) throws -> FavouritesDocumentDTO {
        var entries: [String: Any] = [:]
        for dto in dtos { entries[dto.id] = try encoded(dto) }
        return try decodeDocument(entries)
    }

    private func decodeDocument(_ entries: [String: Any]) throws -> FavouritesDocumentDTO {
        let data = try JSONSerialization.data(withJSONObject: ["entries": entries])
        return try JSONDecoder().decode(FavouritesDocumentDTO.self, from: data)
    }
}

private final class FetchFavouriteFoodsDataProviderFake: FirestoreDataProviderProtocol {

    // MARK: - Properties

    var stubbedDocument: FavouritesDocumentDTO?
    var loadedCollection: String?
    var loadedId: String?

    // MARK: - Functions

    func loadAsync<T: Decodable>(from collection: String) async throws -> [T] { [] }
    func loadFromServerAsync<T: Decodable>(from collection: String) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThanOrEqualTo lowerBound: Double, isLessThan upperBound: Double) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, hasPrefix prefix: String, limit: Int) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, arrayContains value: String, limit: Int) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, isEqualTo value: String) async throws -> T? { nil }
    func loadAsync<T: Decodable>(from collection: String, where field: String, isEqualTo value: String, orderBy orderField: String, descending: Bool) async throws -> [T] { [] }

    func loadAsync<T: Decodable>(id: String, from collection: String) async throws -> T? {
        loadedCollection = collection
        loadedId = id
        return stubbedDocument as? T
    }

    func loadFromServerAsync<T: Decodable>(id: String, from collection: String) async throws -> T? { nil }
    func loadAsync<T: Decodable>(from collection: String, orderBy field: String, descending: Bool, limit: Int) async throws -> [T] { [] }
    func saveAsync<T: Encodable>(_ item: T, to collection: String) async throws {}
    func setAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws {}
    func batchSetAsync<T: Encodable>(_ items: [(item: T, id: String)], in collection: String) async throws {}
    func deleteAsync(id: String, from collection: String) async throws {}
}
