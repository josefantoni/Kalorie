//
//  MigrateAnonymousDataUseCase.swift
//  Kalorie
//
//  Created by Josef Antoni on 07.08.2026.
//

import FirebaseAuth
import Foundation

protocol MigrateAnonymousDataUseCaseProtocol {
    func migrate(fromAnonymousUserId sourceUserId: String, credential: AuthCredential) async throws
    func resumeIfNeeded() async throws
}

struct MigrateAnonymousDataUseCase: MigrateAnonymousDataUseCaseProtocol {

    // MARK: - Properties

    private let dataProvider: any FirestoreDataProviderProtocol
    private let authProvider: any AuthProviderProtocol
    private let authCommandProvider: any AuthCommandProviderProtocol
    private let snapshotStore: any PendingMergeSnapshotStoreProtocol

    // MARK: - Init

    init(
        dataProvider: any FirestoreDataProviderProtocol,
        authProvider: any AuthProviderProtocol,
        authCommandProvider: any AuthCommandProviderProtocol,
        snapshotStore: any PendingMergeSnapshotStoreProtocol
    ) {
        self.dataProvider = dataProvider
        self.authProvider = authProvider
        self.authCommandProvider = authCommandProvider
        self.snapshotStore = snapshotStore
    }

    // MARK: - Functions

    func migrate(fromAnonymousUserId sourceUserId: String, credential: AuthCredential) async throws {
        async let foodConsumed: [FoodConsumedDTO] = dataProvider.loadAsync(from: Constants.Firestore.foodConsumed(userId: sourceUserId))
        async let favouriteFoods = loadFavourites(userId: sourceUserId)
        async let myCreatedMeals: [MyCreatedMealDTO] = dataProvider.loadAsync(from: Constants.Firestore.myCreatedMeals(userId: sourceUserId))
        async let foodItemPortions: [FoodItemPersonalPortionsDTO] = dataProvider.loadAsync(from: Constants.Firestore.foodItemPortions(userId: sourceUserId))
        async let bodyWeights: [BodyWeightDTO] = dataProvider.loadAsync(from: Constants.Firestore.bodyWeights(userId: sourceUserId))
        async let appSettings: AppSettingsDTO? = dataProvider.loadAsync(
            id: Constants.Firestore.appSettingsDocumentId,
            from: Constants.Firestore.settings(userId: sourceUserId)
        )
        async let dailyGoals: DailyGoalsDTO? = dataProvider.loadAsync(
            id: Constants.Firestore.goalsDocumentId,
            from: Constants.Firestore.settings(userId: sourceUserId)
        )
        let snapshot = PendingMergeSnapshot(
            sourceAnonymousUserId: sourceUserId,
            foodConsumed: try await foodConsumed,
            favouriteFoods: try await favouriteFoods,
            myCreatedMeals: try await myCreatedMeals,
            foodItemPortions: try await foodItemPortions,
            bodyWeights: try await bodyWeights,
            appSettings: try await appSettings,
            dailyGoals: try await dailyGoals
        )
        try snapshotStore.save(snapshot)

        try await authCommandProvider.signIn(with: credential)

        try await writeAndCleanup(snapshot)
    }

    func resumeIfNeeded() async throws {
        guard let snapshot = try snapshotStore.load() else { return }
        guard let currentUserId = authProvider.userId else { return }

        if currentUserId == snapshot.sourceAnonymousUserId {
            try snapshotStore.delete()
        } else {
            try await writeAndCleanup(snapshot)
        }
    }

    // MARK: - Private

    private func writeAndCleanup(_ snapshot: PendingMergeSnapshot) async throws {
        guard let userId = authProvider.userId else { throw AuthError.notAuthenticated }
        let items = snapshot.foodConsumed.map { (item: $0, id: $0.id) }
        try await dataProvider.batchSetAsync(items, in: Constants.Firestore.foodConsumed(userId: userId))
        try await writeFavourites(from: snapshot, userId: userId)
        let meals = snapshot.myCreatedMeals.map { (item: $0, id: $0.id) }
        try await dataProvider.batchSetAsync(meals, in: Constants.Firestore.myCreatedMeals(userId: userId))
        let portions = snapshot.foodItemPortions.map { (item: $0, id: $0.id) }
        try await dataProvider.batchSetAsync(portions, in: Constants.Firestore.foodItemPortions(userId: userId))
        try await writeBodyWeights(from: snapshot, userId: userId)
        try await writeAppSettings(from: snapshot, userId: userId)
        try await writeDailyGoals(from: snapshot, userId: userId)
        try await dataProvider.setAsync(
            MergedAnonymousAccountDTO(id: snapshot.sourceAnonymousUserId),
            id: snapshot.sourceAnonymousUserId,
            in: Constants.Firestore.mergedAnonymousAccounts(userId: userId)
        )
        try snapshotStore.delete()
    }

    private func loadFavourites(userId: String) async throws -> [FavouriteFoodDTO] {
        async let legacy: [FavouriteFoodDTO] = dataProvider.loadAsync(from: Constants.Firestore.favouriteFoods(userId: userId))
        async let document: FavouritesDocumentDTO? = dataProvider.loadAsync(
            id: Constants.Firestore.favouritesDocumentId,
            from: Constants.Firestore.stats(userId: userId)
        )
        let entries = try await document?.entries ?? [:]
        let legacyOnly = try await legacy.filter { entries[$0.id] == nil }
        return (Array(entries.values) + legacyOnly).filter { $0.favouritedAt != nil }
    }

    private func writeFavourites(from snapshot: PendingMergeSnapshot, userId: String) async throws {
        let favourites = snapshot.favouriteFoods.filter { $0.favouritedAt != nil }
        guard !favourites.isEmpty else { return }
        let collection = Constants.Firestore.stats(userId: userId)
        let documentId = Constants.Firestore.favouritesDocumentId
        let account: FavouritesDocumentDTO? = try await dataProvider.loadAsync(id: documentId, from: collection)
        let entries = favourites.map { favourite in
            let entry = FavouriteFoodDTO(
                item: favourite.asDomain(),
                favouritedAt: favourite.favouritedAt.map(Date.init(timeIntervalSince1970:)),
                recommendedOrder: account?.entries[favourite.id]?.recommendedOrder
            )
            return (item: entry, id: favourite.id)
        }
        try await dataProvider.setEntriesAsync(entries, documentId: documentId, in: collection)
    }

    private func writeBodyWeights(from snapshot: PendingMergeSnapshot, userId: String) async throws {
        guard !snapshot.bodyWeights.isEmpty else { return }
        let collection = Constants.Firestore.bodyWeights(userId: userId)
        let accountWeights: [BodyWeightDTO] = try await dataProvider.loadAsync(from: collection)
        let accountDays = Set(accountWeights.map(\.id))
        let missing = snapshot.bodyWeights
            .filter { !accountDays.contains($0.id) }
            .map { (item: $0, id: $0.id) }
        try await dataProvider.batchSetAsync(missing, in: collection)
    }

    private func writeAppSettings(from snapshot: PendingMergeSnapshot, userId: String) async throws {
        guard let anonymousSettings = snapshot.appSettings else { return }
        let collection = Constants.Firestore.settings(userId: userId)
        let accountSettings: AppSettingsDTO? = try await dataProvider.loadAsync(
            id: Constants.Firestore.appSettingsDocumentId,
            from: collection
        )
        guard accountSettings == nil else { return }
        try await dataProvider.setAsync(anonymousSettings, id: Constants.Firestore.appSettingsDocumentId, in: collection)
    }

    private func writeDailyGoals(from snapshot: PendingMergeSnapshot, userId: String) async throws {
        guard let anonymousGoals = snapshot.dailyGoals else { return }
        let collection = Constants.Firestore.settings(userId: userId)
        let accountGoals: DailyGoalsDTO? = try await dataProvider.loadAsync(
            id: Constants.Firestore.goalsDocumentId,
            from: collection
        )
        guard accountGoals == nil else { return }
        try await dataProvider.setAsync(anonymousGoals, id: Constants.Firestore.goalsDocumentId, in: collection)
    }
}

#if DEBUG
final class MigrateAnonymousDataUseCaseFake: MigrateAnonymousDataUseCaseProtocol {

    // MARK: - Properties

    var migrateError: Error?
    var resumeError: Error?
    private(set) var migrateCallCount = 0
    private(set) var lastSourceUserId: String?
    private(set) var lastCredential: AuthCredential?
    private(set) var resumeCallCount = 0

    // MARK: - Functions

    func migrate(fromAnonymousUserId sourceUserId: String, credential: AuthCredential) async throws {
        migrateCallCount += 1
        lastSourceUserId = sourceUserId
        lastCredential = credential
        if let migrateError { throw migrateError }
    }

    func resumeIfNeeded() async throws {
        resumeCallCount += 1
        if let resumeError { throw resumeError }
    }
}
#endif
