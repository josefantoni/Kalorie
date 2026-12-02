//
//  MigrateAnonymousDataUseCaseTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 07.08.2026.
//

import XCTest
import FirebaseAuth
@testable import Kalorie

final class MigrateAnonymousDataUseCaseTests: XCTestCase {

    func test_migrate_carriesFavouriteFoodsThroughWithSameLifecycleAsFoodConsumed() async throws {
        let (sut, dataProvider, _, _) = makeSUT()
        dataProvider.stubbedSourceFavourites = [makeFavourite(id: "fav1")]

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(dataProvider.savedFavouriteEntries.map(\.id), ["fav1"], "an anonymous user's favourites must survive sign-in exactly like their logged food")
        XCTAssertEqual(dataProvider.savedFavouritesCollection, "users/target-1/stats")
    }

    func test_migrate_carriesFavouritesFromALegacyCollectionToo() async throws {
        let (sut, dataProvider, _, _) = makeSUT()
        dataProvider.stubbedLegacyFavouriteFoods = [makeFavourite(id: "legacy")]

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(dataProvider.savedFavouriteEntries.map(\.id), ["legacy"])
    }

    func test_migrate_leavesTheAnonymousRecommendationsBehind_becauseTheAccountHasItsOwn() async throws {
        let (sut, dataProvider, _, _) = makeSUT()
        dataProvider.stubbedSourceFavourites = [makeFavourite(id: "egg", favouritedAt: nil, recommendedOrder: 0)]

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(dataProvider.savedFavouriteEntries.count, 0)
    }

    func test_migrate_aFavouriteTheAccountRecommends_keepsTheAccountsRecommendedOrder() async throws {
        let (sut, dataProvider, _, _) = makeSUT()
        dataProvider.stubbedSourceFavourites = [makeFavourite(id: "egg")]
        dataProvider.stubbedTargetFavourites = [makeFavourite(id: "egg", favouritedAt: nil, recommendedOrder: 3)]

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(dataProvider.savedFavouriteEntries.first?.recommendedOrder, 3)
        XCTAssertNotNil(dataProvider.savedFavouriteEntries.first?.favouritedAt)
    }

    func test_migrate_carriesMyCreatedMealsThroughWithSameLifecycleAsFoodConsumed() async throws {
        let (sut, dataProvider, _, _) = makeSUT()
        dataProvider.stubbedMyCreatedMeals = [makeMeal(id: "meal1")]

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(dataProvider.batchSavedMyCreatedMealIds, ["meal1"], "an anonymous user's created meals must survive sign-in exactly like their logged food")
    }

    func test_migrate_carriesFoodItemPortionsThroughWithSameLifecycleAsFoodConsumed() async throws {
        let (sut, dataProvider, _, _) = makeSUT()
        dataProvider.stubbedFoodItemPortions = [makePortions(id: "12345678")]

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(dataProvider.batchSavedFoodItemPortionIds, ["12345678"], "an anonymous user's personal portions must survive sign-in exactly like their logged food")
    }

    func test_migrate_signsInWithCredentialAfterSavingSnapshot() async throws {
        let (sut, dataProvider, authCommandProvider, snapshotStore) = makeSUT()
        dataProvider.stubbedFoodConsumed = [makeFood(id: "f1")]

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(authCommandProvider.signInCallCount, 1)
        XCTAssertNil(snapshotStore.stubbedSnapshot, "snapshot musí být po dokončení smazán")
    }

    func test_migrate_withEmptySource_writesNoItemsAndCleansUp() async throws {
        let (sut, dataProvider, _, snapshotStore) = makeSUT()
        dataProvider.stubbedFoodConsumed = []

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(dataProvider.batchSavedItemCount, 0)
        XCTAssertEqual(snapshotStore.deleteCallCount, 1)
    }

    func test_migrate_runTwice_isIdempotent() async throws {
        let (sut, dataProvider, _, _) = makeSUT()
        dataProvider.stubbedFoodConsumed = [makeFood(id: "f1"), makeFood(id: "f2")]

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())
        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(dataProvider.batchSavedItemCount, 2, "opakovaný setAsync se stejným id přepíše, nevytvoří duplicitu")
    }

    func test_migrate_marksTheSourceAnonymousAccountOnTheTargetUser_becauseOnlyTheTargetCanWriteAfterSignIn() async throws {
        let (sut, dataProvider, _, _) = makeSUT(currentUserId: "target-1")

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(dataProvider.setSavedIds.map(\.collection), [Constants.Firestore.mergedAnonymousAccounts(userId: "target-1")])
        XCTAssertEqual(dataProvider.setSavedIds.map(\.id), ["anon-1"])
    }

    func test_resumeIfNeeded_whenAlreadyOnTargetUid_marksTheSourceAnonymousAccount() async throws {
        let (sut, dataProvider, _, snapshotStore) = makeSUT(currentUserId: "target-1")
        snapshotStore.stubbedSnapshot = PendingMergeSnapshot(sourceAnonymousUserId: "anon-1", foodConsumed: [], favouriteFoods: [], myCreatedMeals: [])

        try await sut.resumeIfNeeded()

        XCTAssertEqual(dataProvider.setSavedIds.map(\.id), ["anon-1"])
    }

    func test_resumeIfNeeded_whenStillOnSourceUid_marksNothing_becauseTheMergeNeverHappened() async throws {
        let (sut, dataProvider, _, snapshotStore) = makeSUT(currentUserId: "anon-1")
        snapshotStore.stubbedSnapshot = PendingMergeSnapshot(sourceAnonymousUserId: "anon-1", foodConsumed: [], favouriteFoods: [], myCreatedMeals: [])

        try await sut.resumeIfNeeded()

        XCTAssertTrue(dataProvider.setSavedIds.isEmpty)
    }

    func test_resumeIfNeeded_withNoSnapshot_doesNothing() async throws {
        let (sut, dataProvider, authCommandProvider, _) = makeSUT()

        try await sut.resumeIfNeeded()

        XCTAssertEqual(dataProvider.batchSavedItemCount, 0)
        XCTAssertEqual(authCommandProvider.signInCallCount, 0)
    }

    func test_resumeIfNeeded_whenStillOnSourceUid_discardsSnapshotWithoutWriting() async throws {
        let (sut, dataProvider, _, snapshotStore) = makeSUT(currentUserId: "anon-1")
        snapshotStore.stubbedSnapshot = PendingMergeSnapshot(sourceAnonymousUserId: "anon-1", foodConsumed: [makeFood(id: "f1")], favouriteFoods: [], myCreatedMeals: [])

        try await sut.resumeIfNeeded()

        XCTAssertEqual(dataProvider.batchSavedItemCount, 0)
        XCTAssertEqual(snapshotStore.deleteCallCount, 1)
    }

    func test_resumeIfNeeded_whenAlreadyOnTargetUid_finishesWriteAndCleansUp() async throws {
        let (sut, dataProvider, _, snapshotStore) = makeSUT(currentUserId: "target-1")
        snapshotStore.stubbedSnapshot = PendingMergeSnapshot(sourceAnonymousUserId: "anon-1", foodConsumed: [makeFood(id: "f1")], favouriteFoods: [], myCreatedMeals: [])

        try await sut.resumeIfNeeded()

        XCTAssertEqual(dataProvider.batchSavedItemCount, 1)
        XCTAssertEqual(snapshotStore.deleteCallCount, 1)
    }

    func test_migrate_bodyWeights_accountWinsEveryDayBothHave_andAnonymousOnlyDaysAreAdded() async throws {
        let (sut, dataProvider, _, _) = makeSUT()
        dataProvider.stubbedSourceBodyWeights = [makeWeight("2026-10-01", 80), makeWeight("2026-10-02", 81)]
        dataProvider.stubbedTargetBodyWeights = [makeWeight("2026-10-02", 70)]

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertEqual(dataProvider.batchSavedBodyWeightIds, ["2026-10-01"], "a blind write would overwrite the account's own weight for 2026-10-02")
    }

    func test_migrate_bodyWeights_resumeAfterPartialFailure_equalsFullRun() async throws {
        let (sut, dataProvider, _, snapshotStore) = makeSUT()
        snapshotStore.stubbedSnapshot = PendingMergeSnapshot(
            sourceAnonymousUserId: "anon-1",
            foodConsumed: [],
            favouriteFoods: [],
            myCreatedMeals: [],
            bodyWeights: [makeWeight("2026-10-01", 80), makeWeight("2026-10-02", 81)]
        )
        dataProvider.stubbedTargetBodyWeights = [makeWeight("2026-10-01", 80)]

        try await sut.resumeIfNeeded()

        XCTAssertEqual(dataProvider.batchSavedBodyWeightIds, ["2026-10-02"])
    }

    func test_migrate_settings_writtenOnlyWhenAccountHasNone() async throws {
        let (sut, dataProvider, _, _) = makeSUT()
        dataProvider.stubbedSourceSettings = AppSettingsDTO(settings: AppSettingsDomain(showBodyWeight: false, bodyWeightUnit: .lb))

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertTrue(dataProvider.setSavedIds.contains { $0.collection == "users/target-1/settings" && $0.id == "app" })
    }

    func test_migrate_settings_accountSettingsAreNeverOverwritten() async throws {
        let (sut, dataProvider, _, _) = makeSUT()
        dataProvider.stubbedSourceSettings = AppSettingsDTO(settings: AppSettingsDomain(showBodyWeight: false, bodyWeightUnit: .lb))
        dataProvider.stubbedTargetSettings = AppSettingsDTO(settings: .defaults)

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertFalse(dataProvider.setSavedIds.contains { $0.collection == "users/target-1/settings" })
    }

    func test_migrate_withoutBodyWeights_readsNothingFromTheAccount() async throws {
        let (sut, dataProvider, _, _) = makeSUT()

        try await sut.migrate(fromAnonymousUserId: "anon-1", credential: makeCredential())

        XCTAssertFalse(dataProvider.loadedCollections.contains("users/target-1/bodyWeights"))
    }

    // MARK: - Helpers

    private func makeWeight(_ key: String, _ kilograms: Double) -> BodyWeightDTO {
        BodyWeightDTO(weight: BodyWeightDomain(dayKey: key, kilograms: kilograms))
    }

    private func makeSUT(
        currentUserId: String? = "target-1"
    ) -> (
        sut: MigrateAnonymousDataUseCase,
        dataProvider: MigrateAnonymousDataProviderFake,
        authCommandProvider: AuthCommandProviderFake,
        snapshotStore: PendingMergeSnapshotStoreFake
    ) {
        let dataProvider = MigrateAnonymousDataProviderFake()
        let authCommandProvider = AuthCommandProviderFake()
        let snapshotStore = PendingMergeSnapshotStoreFake()
        let sut = MigrateAnonymousDataUseCase(
            dataProvider: dataProvider,
            authProvider: AuthProviderFake(userId: currentUserId),
            authCommandProvider: authCommandProvider,
            snapshotStore: snapshotStore
        )
        return (sut, dataProvider, authCommandProvider, snapshotStore)
    }

    private func makeCredential() -> AuthCredential {
        EmailAuthProvider.credential(withEmail: "test@example.com", password: "password")
    }

    private func makeFood(id: String) -> FoodConsumedDTO {
        FoodConsumedDTO(
            id: id,
            foodItemId: id,
            foodItemKind: .catalogue,
            czName: "Test",
            skName: "Test",
            engName: "Test",
            weight: 100,
            date: Date().timeIntervalSince1970,
            calories: 100,
            caloriesPerHundredGrams: nil,
            energyKJ: nil,
            protein: 1,
            carbohydrate: 1,
            carbohydrateSugar: 1,
            fat: 1,
            fatSaturated: nil,
            fatUnsaturated: 1,
            fiber: 1,
            salt: 1,
            mealTypeId: nil,
            measureUnit: nil,
            alcoholByVolume: nil
        )
    }

    private func makeFavourite(id: String, favouritedAt: Date? = .now, recommendedOrder: Int? = nil) -> FavouriteFoodDTO {
        FavouriteFoodDTO(
            item: FoodItemDomain(
                id: id,
                kind: .catalogue,
                czName: "Test",
                skName: "Test",
                engName: "Test",
                weight: 100,
                date: .now,
                energyKJ: 400,
                caloriesPerHundredGrams: 100,
                fat: 1,
                fatSaturated: 1,
                fatUnsaturatedFattyAcids: 1,
                carbohydrate: 1,
                carbohydratePureSugar: 1,
                fiber: 1,
                protein: 1,
                salt: 1
            ),
            favouritedAt: favouritedAt,
            recommendedOrder: recommendedOrder
        )
    }

    private func makeMeal(id: String) -> MyCreatedMealDTO {
        MyCreatedMealDTO(
            meal: MyCreatedMealDomain(
                id: id,
                name: "Test",
                ingredients: [
                    MyCreatedMealIngredientDomain(
                        foodItemId: "12345",
                        czName: "Test",
                        skName: "Test",
                        engName: "Test",
                        grams: 50,
                        nutrition: FoodNutritionValues(
                            energyKJ: 400,
                            caloriesPerHundredGrams: 100,
                            fat: 1,
                            fatSaturated: 1,
                            fatUnsaturatedFattyAcids: 1,
                            carbohydrate: 1,
                            carbohydratePureSugar: 1,
                            fiber: 1,
                            protein: 1,
                            salt: 1
                        )
                    )
                ],
                createdAt: .now,
                updatedAt: .now
            )
        )
    }

    private func makePortions(id: String) -> FoodItemPersonalPortionsDTO {
        FoodItemPersonalPortionsDTO(id: id, portions: [FoodPortionDTO(portion: FoodPortionDomain(name: "1 balení", grams: 33))])
    }
}

private final class MigrateAnonymousDataProviderFake: FirestoreDataProviderProtocol {

    // MARK: - Properties

    var stubbedFoodConsumed: [FoodConsumedDTO] = []
    var stubbedLegacyFavouriteFoods: [FavouriteFoodDTO] = []
    var stubbedSourceFavourites: [FavouriteFoodDTO]?
    var stubbedTargetFavourites: [FavouriteFoodDTO]?
    var stubbedMyCreatedMeals: [MyCreatedMealDTO] = []
    var stubbedFoodItemPortions: [FoodItemPersonalPortionsDTO] = []
    private(set) var batchSavedItemCount = 0
    private(set) var savedFavouriteEntries: [FavouriteFoodDTO] = []
    private(set) var savedFavouritesCollection: String?
    private(set) var batchSavedMyCreatedMealIds: [String] = []
    private(set) var batchSavedFoodItemPortionIds: [String] = []
    private(set) var setSavedIds: [(collection: String, id: String)] = []
    var stubbedSourceBodyWeights: [BodyWeightDTO] = []
    var stubbedTargetBodyWeights: [BodyWeightDTO] = []
    var stubbedSourceSettings: AppSettingsDTO?
    var stubbedTargetSettings: AppSettingsDTO?
    private(set) var batchSavedBodyWeightIds: [String] = []
    private let lock = NSLock()
    private var recordedLoadedCollections: [String] = []

    var loadedCollections: [String] {
        lock.withLock { recordedLoadedCollections }
    }

    // MARK: - Functions

    func loadAsync<T: Decodable>(from collection: String) async throws -> [T] {
        lock.withLock { recordedLoadedCollections.append(collection) }
        if collection.contains("bodyWeights") {
            let weights = collection.contains("anon-1") ? stubbedSourceBodyWeights : stubbedTargetBodyWeights
            return weights.compactMap { $0 as? T }
        }
        if collection.contains("favouriteFoods") {
            return stubbedLegacyFavouriteFoods.compactMap { $0 as? T }
        }
        if collection.contains("myCreatedMeals") {
            return stubbedMyCreatedMeals.compactMap { $0 as? T }
        }
        if collection.contains("foodItemPortions") {
            return stubbedFoodItemPortions.compactMap { $0 as? T }
        }
        return stubbedFoodConsumed.compactMap { $0 as? T }
    }

    func loadFromServerAsync<T: Decodable>(from collection: String) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThanOrEqualTo lowerBound: Double, isLessThan upperBound: Double) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, hasPrefix prefix: String, limit: Int) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, arrayContains value: String, limit: Int) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, isEqualTo value: String) async throws -> T? { nil }
    func loadAsync<T: Decodable>(from collection: String, where field: String, isEqualTo value: String, orderBy orderField: String, descending: Bool) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(id: String, from collection: String) async throws -> T? {
        if id == Constants.Firestore.favouritesDocumentId {
            let entries = collection.contains("anon-1") ? stubbedSourceFavourites : stubbedTargetFavourites
            return try entries.map(FavouritesDocumentDataProviderFake.document) as? T
        }
        guard collection.contains("settings") else { return nil }
        return (collection.contains("anon-1") ? stubbedSourceSettings : stubbedTargetSettings) as? T
    }
    func loadFromServerAsync<T: Decodable>(id: String, from collection: String) async throws -> T? { nil }
    func loadAsync<T: Decodable>(from collection: String, orderBy field: String, descending: Bool, limit: Int) async throws -> [T] { [] }
    func saveAsync<T: Encodable>(_ item: T, to collection: String) async throws {}
    func setAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws {
        setSavedIds.append((collection, id))
    }

    func batchSetAsync<T: Encodable>(_ items: [(item: T, id: String)], in collection: String) async throws {
        if collection.contains("bodyWeights") {
            batchSavedBodyWeightIds = items.map(\.id)
        } else if collection.contains("myCreatedMeals") {
            batchSavedMyCreatedMealIds = items.map(\.id)
        } else if collection.contains("foodItemPortions") {
            batchSavedFoodItemPortionIds = items.map(\.id)
        } else {
            batchSavedItemCount = items.count
        }
    }

    func setEntriesAsync<T: Encodable>(_ items: [(item: T, id: String)], documentId: String, in collection: String) async throws {
        savedFavouritesCollection = collection
        savedFavouriteEntries += items.compactMap { $0.item as? FavouriteFoodDTO }
    }

    func deleteAsync(id: String, from collection: String) async throws {}
}
