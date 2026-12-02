//
//  FavouritesDocumentDataProviderFake.swift
//  KalorieTests
//
//  Created by Josef Antoni on 02.12.2026.
//

import Foundation
@testable import Kalorie

final class FavouritesDocumentDataProviderFake: FirestoreDataProviderProtocol {

    // MARK: - Properties

    var catalogue: FoodItemDTO?
    private(set) var entries: [String: FavouriteFoodDTO]?
    private(set) var loadedCollections: [String] = []
    private(set) var writtenCollection: String?
    private(set) var writtenDocumentId: String?
    private(set) var writtenEntries: [FavouriteFoodDTO] = []
    private(set) var deletedEntryIds: [String] = []

    // MARK: - Init

    init(entries: [FavouriteFoodDTO]? = nil, catalogue: FoodItemDTO? = nil) {
        self.entries = entries.map { Dictionary(uniqueKeysWithValues: $0.map { ($0.id, $0) }) }
        self.catalogue = catalogue
    }

    // MARK: - Functions

    static func document(_ entries: [FavouriteFoodDTO]) throws -> FavouritesDocumentDTO {
        var json: [String: Any] = [:]
        for entry in entries {
            json[entry.id] = try JSONSerialization.jsonObject(with: JSONEncoder().encode(entry))
        }
        let data = try JSONSerialization.data(withJSONObject: ["entries": json])
        return try JSONDecoder().decode(FavouritesDocumentDTO.self, from: data)
    }

    func loadAsync<T: Decodable>(id: String, from collection: String) async throws -> T? {
        loadedCollections.append(collection)
        if collection == Constants.Firestore.foodItems { return catalogue as? T }
        guard id == Constants.Firestore.favouritesDocumentId, let entries else { return nil }
        return try Self.document(Array(entries.values)) as? T
    }

    func setEntriesAsync<T: Encodable>(_ items: [(item: T, id: String)], documentId: String, in collection: String) async throws {
        writtenCollection = collection
        writtenDocumentId = documentId
        for (item, id) in items {
            guard let entry = item as? FavouriteFoodDTO else { continue }
            writtenEntries.append(entry)
            entries = (entries ?? [:]).merging([id: entry]) { _, new in new }
        }
    }

    func deleteEntriesAsync(ids: [String], documentId: String, in collection: String) async throws {
        writtenCollection = collection
        writtenDocumentId = documentId
        deletedEntryIds += ids
        for id in ids { entries?.removeValue(forKey: id) }
    }

    func loadAsync<T: Decodable>(from collection: String) async throws -> [T] { [] }
    func loadFromServerAsync<T: Decodable>(from collection: String) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThanOrEqualTo lowerBound: Double, isLessThan upperBound: Double) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, hasPrefix prefix: String, limit: Int) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, arrayContains value: String, limit: Int) async throws -> [T] { [] }
    func loadAsync<T: Decodable>(from collection: String, where field: String, isEqualTo value: String) async throws -> T? { nil }
    func loadAsync<T: Decodable>(from collection: String, where field: String, isEqualTo value: String, orderBy orderField: String, descending: Bool) async throws -> [T] { [] }
    func loadFromServerAsync<T: Decodable>(id: String, from collection: String) async throws -> T? { nil }
    func loadAsync<T: Decodable>(from collection: String, orderBy field: String, descending: Bool, limit: Int) async throws -> [T] { [] }
    func saveAsync<T: Encodable>(_ item: T, to collection: String) async throws {}
    func setAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws {}
    func batchSetAsync<T: Encodable>(_ items: [(item: T, id: String)], in collection: String) async throws {}
    func deleteAsync(id: String, from collection: String) async throws {}
}
