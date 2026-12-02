//
//  FirestoreDataProvider.swift
//  Kalorie
//
//  Created by Josef Antoni on 29.06.2026.
//

import Foundation
import FirebaseFirestore
import OSLog

enum FirestoreDataProviderError: Error, Equatable {
    case unreachable
    case unsupported
    case notFound
}

protocol FirestoreDataProviderProtocol {
    func loadAsync<T: Decodable>(from collection: String) async throws -> [T]
    func loadFromServerAsync<T: Decodable>(from collection: String) async throws -> [T]
    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThanOrEqualTo lowerBound: Double, isLessThan upperBound: Double) async throws -> [T]
    func loadAsync<T: Decodable>(from collection: String, where field: String, hasPrefix prefix: String, limit: Int) async throws -> [T]
    func loadAsync<T: Decodable>(from collection: String, where field: String, arrayContains value: String, limit: Int) async throws -> [T]
    func loadAsync<T: Decodable>(from collection: String, where field: String, isEqualTo value: String) async throws -> T?
    func loadAsync<T: Decodable>(from collection: String, where field: String, isEqualTo value: String, orderBy orderField: String, descending: Bool) async throws -> [T]
    func loadAsync<T: Decodable>(id: String, from collection: String) async throws -> T?
    func loadAsync<T: Decodable>(from collection: String, whereDocumentIdIn ids: [String]) async throws -> [T]
    func loadFromServerAsync<T: Decodable>(id: String, from collection: String) async throws -> T?
    func loadAsync<T: Decodable>(from collection: String, orderBy field: String, descending: Bool, limit: Int) async throws -> [T]
    func loadAsync<T: Decodable>(from collection: String, where field: String, isLessThanOrEqualTo value: String, orderByDescending limit: Int) async throws -> [T]
    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThan value: String, orderByAscending limit: Int) async throws -> [T]
    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThanOrEqualTo lowerBound: String, isLessThanOrEqualTo upperBound: String) async throws -> [T]
    func saveAsync<T: Encodable>(_ item: T, to collection: String) async throws
    func setAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws
    func mergeAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws
    func updateAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws
    func batchSetAsync<T: Encodable>(_ items: [(item: T, id: String)], in collection: String) async throws
    func deleteAsync(id: String, from collection: String) async throws
    func batchDeleteAsync(ids: [String], from collection: String) async throws
    func loadDocumentIdsAsync(from collection: String) async throws -> [String]
    func loadDocumentIdsAsync(from collection: String, where field: String, isEqualTo value: String) async throws -> [String]
    func incrementEntryAsync<T: Encodable>(_ item: T, entryId: String, lastLoggedAt: TimeInterval, documentId: String, in collection: String) async throws
    func deleteEntriesAsync(ids: [String], documentId: String, in collection: String) async throws
    func setEntriesAsync<T: Encodable>(_ items: [(item: T, id: String)], documentId: String, in collection: String) async throws
    func countAsync(from collection: String) async throws -> Int
    func countAsync(from collection: String, where field: String, isEqualTo value: String) async throws -> Int
    func newDocumentId(in collection: String) throws -> String
    func loadAsync<T: Decodable>(from collection: String, whereEqualTo filters: [(String, String)], limit: Int) async throws -> [T]
    func loadAsync<T: Decodable>(from collection: String, whereEqualTo filters: [(String, String)], isHidden: Bool, orderBy orderField: String, descending: Bool) async throws -> [T]
    func anonymiseAsync(id: String, ownerField: String, in collection: String) async throws
}

extension FirestoreDataProviderProtocol {
    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThanOrEqualTo lowerBound: String, isLessThanOrEqualTo upperBound: String) async throws -> [T] {
        throw FirestoreDataProviderError.unsupported
    }
}

// A naive per-id fallback, so every existing FirestoreDataProviderProtocol conformer (test fakes
// included) keeps compiling without implementing this: only the real FirestoreDataProvider below
// overrides it with a genuinely batched query.
extension FirestoreDataProviderProtocol {
    func loadAsync<T: Decodable>(from collection: String, whereDocumentIdIn ids: [String]) async throws -> [T] {
        try await withThrowingTaskGroup(of: T?.self) { group in
            for id in ids {
                group.addTask { try await self.loadAsync(id: id, from: collection) }
            }
            var results: [T] = []
            for try await item in group {
                if let item { results.append(item) }
            }
            return results
        }
    }

    func loadAsync<T: Decodable>(from collection: String, where field: String, isLessThanOrEqualTo value: String, orderByDescending limit: Int) async throws -> [T] {
        throw FirestoreDataProviderError.unsupported
    }

    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThan value: String, orderByAscending limit: Int) async throws -> [T] {
        throw FirestoreDataProviderError.unsupported
    }

    func mergeAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws {
        throw FirestoreDataProviderError.unsupported
    }

    func updateAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws {
        throw FirestoreDataProviderError.unsupported
    }

    func batchDeleteAsync(ids: [String], from collection: String) async throws {
        throw FirestoreDataProviderError.unsupported
    }

    func loadDocumentIdsAsync(from collection: String) async throws -> [String] {
        throw FirestoreDataProviderError.unsupported
    }

    func loadDocumentIdsAsync(from collection: String, where field: String, isEqualTo value: String) async throws -> [String] {
        throw FirestoreDataProviderError.unsupported
    }

    func incrementEntryAsync<T: Encodable>(_ item: T, entryId: String, lastLoggedAt: TimeInterval, documentId: String, in collection: String) async throws {
        throw FirestoreDataProviderError.unsupported
    }

    func deleteEntriesAsync(ids: [String], documentId: String, in collection: String) async throws {
        throw FirestoreDataProviderError.unsupported
    }

    func setEntriesAsync<T: Encodable>(_ items: [(item: T, id: String)], documentId: String, in collection: String) async throws {
        throw FirestoreDataProviderError.unsupported
    }

    func countAsync(from collection: String) async throws -> Int {
        throw FirestoreDataProviderError.unsupported
    }

    func countAsync(from collection: String, where field: String, isEqualTo value: String) async throws -> Int {
        throw FirestoreDataProviderError.unsupported
    }

    func newDocumentId(in collection: String) throws -> String {
        throw FirestoreDataProviderError.unsupported
    }

    func loadAsync<T: Decodable>(from collection: String, whereEqualTo filters: [(String, String)], limit: Int) async throws -> [T] {
        throw FirestoreDataProviderError.unsupported
    }

    func loadAsync<T: Decodable>(from collection: String, whereEqualTo filters: [(String, String)], isHidden: Bool, orderBy orderField: String, descending: Bool) async throws -> [T] {
        throw FirestoreDataProviderError.unsupported
    }

    func anonymiseAsync(id: String, ownerField: String, in collection: String) async throws {
        throw FirestoreDataProviderError.unsupported
    }
}

struct FirestoreDataProvider: FirestoreDataProviderProtocol {

    // MARK: - Functions

    func loadAsync<T: Decodable>(from collection: String) async throws -> [T] {
        log("🚀 GET \(collection)")
        do {
            let snapshot = try await Firestore.firestore().collection(collection).getDocuments()
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadFromServerAsync<T: Decodable>(from collection: String) async throws -> [T] {
        log("🚀 GET \(collection) (server)")
        do {
            let snapshot = try await Firestore.firestore().collection(collection).getDocuments(source: .server)
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) (server) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection) (server)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThanOrEqualTo lowerBound: Double, isLessThan upperBound: Double) async throws -> [T] {
        log("🚀 GET \(collection) WHERE \(field) in [\(lowerBound), \(upperBound))")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .whereField(field, isGreaterThanOrEqualTo: lowerBound)
                .whereField(field, isLessThan: upperBound)
                .getDocuments()
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, where field: String, hasPrefix prefix: String, limit: Int) async throws -> [T] {
        log("🚀 GET \(collection) WHERE \(field) HASPREFIX '\(prefix)'")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .whereField(field, isGreaterThanOrEqualTo: prefix)
                .whereField(field, isLessThan: prefix + "\u{f8ff}")
                .limit(to: limit)
                .getDocuments()
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, where field: String, arrayContains value: String, limit: Int) async throws -> [T] {
        log("🚀 GET \(collection) WHERE \(field) ARRAYCONTAINS '\(value)'")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .whereField(field, arrayContains: value)
                .limit(to: limit)
                .getDocuments()
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, where field: String, isEqualTo value: String) async throws -> T? {
        log("🚀 GET \(collection) WHERE \(field) == '\(value)'")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .whereField(field, isEqualTo: value)
                .limit(to: 1)
                .getDocuments()
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: T? = try snapshot.documents.first.flatMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) WHERE \(field) == '\(value)' → \(result == nil ? "nil" : "found")")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, where field: String, isEqualTo value: String, orderBy orderField: String, descending: Bool) async throws -> [T] {
        log("🚀 GET \(collection) WHERE \(field) == '\(value)' ORDER BY \(orderField) \(descending ? "DESC" : "ASC")")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .whereField(field, isEqualTo: value)
                .order(by: orderField, descending: descending)
                .getDocuments()
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(id: String, from collection: String) async throws -> T? {
        log("🚀 GET \(collection)/\(id)")
        do {
            let snapshot = try await Firestore.firestore().collection(collection).document(id).getDocument()
            guard snapshot.exists else {
                log("✅ GET \(collection)/\(id) → nil")
                return nil
            }
            let result = try snapshot.data(as: T.self)
            log("✅ GET \(collection)/\(id) → found")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, whereDocumentIdIn ids: [String]) async throws -> [T] {
        guard !ids.isEmpty else { return [] }
        log("🚀 GET \(collection) WHERE documentID IN \(ids)")
        do {
            var result: [T] = []
            for chunkStart in stride(from: 0, to: ids.count, by: Constants.Firestore.inQueryLimit) {
                let chunk = Array(ids[chunkStart..<min(chunkStart + Constants.Firestore.inQueryLimit, ids.count)])
                let snapshot = try await Firestore.firestore()
                    .collection(collection)
                    .whereField(FieldPath.documentID(), in: chunk)
                    .getDocuments()
                snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
                result += try snapshot.documents.compactMap { try $0.data(as: T.self) }
            }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadFromServerAsync<T: Decodable>(id: String, from collection: String) async throws -> T? {
        log("🚀 GET \(collection)/\(id) (server)")
        do {
            let snapshot = try await Firestore.firestore().collection(collection).document(id).getDocument(source: .server)
            guard snapshot.exists else {
                log("✅ GET \(collection)/\(id) (server) → nil")
                return nil
            }
            let result = try snapshot.data(as: T.self)
            log("✅ GET \(collection)/\(id) (server) → found")
            return result
        } catch {
            logFailure("❌ GET \(collection)/\(id) (server)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, orderBy field: String, descending: Bool, limit: Int) async throws -> [T] {
        log("🚀 GET \(collection) ORDER BY \(field) \(descending ? "DESC" : "ASC") LIMIT \(limit)")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .order(by: field, descending: descending)
                .limit(to: limit)
                .getDocuments()
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, where field: String, isLessThanOrEqualTo value: String, orderByDescending limit: Int) async throws -> [T] {
        log("🚀 GET \(collection) WHERE \(field) <= \(value) ORDER BY \(field) DESC LIMIT \(limit)")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .whereField(field, isLessThanOrEqualTo: value)
                .order(by: field, descending: true)
                .limit(to: limit)
                .getDocuments()
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThanOrEqualTo lowerBound: String, isLessThanOrEqualTo upperBound: String) async throws -> [T] {
        log("🚀 GET \(collection) WHERE \(field) >= \(lowerBound) AND \(field) <= \(upperBound) ORDER BY \(field) DESC")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .whereField(field, isGreaterThanOrEqualTo: lowerBound)
                .whereField(field, isLessThanOrEqualTo: upperBound)
                .order(by: field, descending: true)
                .getDocuments()
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, where field: String, isGreaterThan value: String, orderByAscending limit: Int) async throws -> [T] {
        log("🚀 GET \(collection) WHERE \(field) > \(value) ORDER BY \(field) ASC LIMIT \(limit)")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .whereField(field, isGreaterThan: value)
                .order(by: field, descending: false)
                .limit(to: limit)
                .getDocuments()
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func newDocumentId(in collection: String) throws -> String {
        Firestore.firestore().collection(collection).document().documentID
    }

    func loadAsync<T: Decodable>(from collection: String, whereEqualTo filters: [(String, String)], limit: Int) async throws -> [T] {
        let description = filters.map { "\($0.0) == '\($0.1)'" }.joined(separator: " AND ")
        log("🚀 GET \(collection) WHERE \(description) LIMIT \(limit)")
        do {
            var query: Query = Firestore.firestore().collection(collection)
            for (field, value) in filters {
                query = query.whereField(field, isEqualTo: value)
            }
            let snapshot = try await query.limit(to: limit).getDocuments(source: .server)
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadAsync<T: Decodable>(from collection: String, whereEqualTo filters: [(String, String)], isHidden: Bool, orderBy orderField: String, descending: Bool) async throws -> [T] {
        let description = filters.map { "\($0.0) == '\($0.1)'" }.joined(separator: " AND ")
        log("🚀 GET \(collection) WHERE \(description) AND hidden == \(isHidden) ORDER BY \(orderField) \(descending ? "DESC" : "ASC")")
        do {
            var query: Query = Firestore.firestore().collection(collection)
            for (field, value) in filters {
                query = query.whereField(field, isEqualTo: value)
            }
            let snapshot = try await query
                .whereField(Constants.Firestore.Field.hidden, isEqualTo: isHidden)
                .order(by: orderField, descending: descending)
                .getDocuments(source: .server)
            snapshot.documents.forEach { log("  [\($0.documentID)] \($0.data())") }
            let result: [T] = try snapshot.documents.compactMap { try $0.data(as: T.self) }
            log("✅ GET \(collection) → \(result.count) items")
            return result
        } catch {
            logFailure("❌ GET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func anonymiseAsync(id: String, ownerField: String, in collection: String) async throws {
        do {
            log("🚀 ANONYMISE \(id) → \(collection)")
            try await Firestore.firestore().collection(collection).document(id).updateData([
                ownerField: FieldValue.delete(),
                Constants.Firestore.Field.authorDeleted: true
            ])
            log("✅ ANONYMISE \(id) → \(collection)")
        } catch {
            logFailure("❌ ANONYMISE \(id) → \(collection)", error: error)
            throw mapError(error)
        }
    }

    func mergeAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws {
        do {
            let data = try Firestore.Encoder().encode(item)
            log("🚀 MERGE \(id) → \(collection) body: \(data)")
            try await Firestore.firestore().collection(collection).document(id).setData(data, merge: true)
            log("✅ MERGE \(id) → \(collection)")
        } catch {
            logFailure("❌ MERGE \(id) → \(collection)", error: error)
            throw mapError(error)
        }
    }

    func updateAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws {
        do {
            let data = try Firestore.Encoder().encode(item)
            log("🚀 UPDATE \(id) → \(collection) body: \(data)")
            try await Firestore.firestore().collection(collection).document(id).updateData(data)
            log("✅ UPDATE \(id) → \(collection)")
        } catch {
            logFailure("❌ UPDATE \(id) → \(collection)", error: error)
            if error.matches(domain: FirestoreErrorDomain, code: FirestoreErrorCode.notFound.rawValue) {
                throw FirestoreDataProviderError.notFound
            }
            throw mapError(error)
        }
    }

    func saveAsync<T: Encodable>(_ item: T, to collection: String) async throws {
        do {
            let data = try Firestore.Encoder().encode(item)
            log("🚀 POST \(collection) body: \(data)")
            try await Firestore.firestore().collection(collection).addDocument(data: data)
            log("✅ POST \(collection)")
        } catch {
            logFailure("❌ POST \(collection)", error: error)
            throw mapError(error)
        }
    }

    func setAsync<T: Encodable>(_ item: T, id: String, in collection: String) async throws {
        do {
            let data = try Firestore.Encoder().encode(item)
            log("🚀 SET \(id) → \(collection) body: \(data)")
            try await Firestore.firestore().collection(collection).document(id).setData(data)
            log("✅ SET \(id) → \(collection)")
        } catch {
            logFailure("❌ SET \(id) → \(collection)", error: error)
            throw mapError(error)
        }
    }

    func batchSetAsync<T: Encodable>(_ items: [(item: T, id: String)], in collection: String) async throws {
        do {
            let db = Firestore.firestore()
            for chunkStart in stride(from: 0, to: items.count, by: Constants.Firestore.batchWriteLimit) {
                let chunk = items[chunkStart..<min(chunkStart + Constants.Firestore.batchWriteLimit, items.count)]
                let batch = db.batch()
                for (item, id) in chunk {
                    let data = try Firestore.Encoder().encode(item)
                    log("🚀 BATCH SET \(id) → \(collection) body: \(data)")
                    batch.setData(data, forDocument: db.collection(collection).document(id))
                }
                try await batch.commit()
                log("✅ BATCH SET \(chunk.count) items → \(collection)")
            }
        } catch {
            logFailure("❌ BATCH SET \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadDocumentIdsAsync(from collection: String) async throws -> [String] {
        log("🚀 GET IDS \(collection)")
        do {
            let snapshot = try await Firestore.firestore().collection(collection).getDocuments()
            let ids = snapshot.documents.map(\.documentID)
            log("✅ GET IDS \(collection) → \(ids.count) ids")
            return ids
        } catch {
            logFailure("❌ GET IDS \(collection)", error: error)
            throw mapError(error)
        }
    }

    func loadDocumentIdsAsync(from collection: String, where field: String, isEqualTo value: String) async throws -> [String] {
        log("🚀 GET IDS \(collection) WHERE \(field) == '\(value)'")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .whereField(field, isEqualTo: value)
                .getDocuments()
            let ids = snapshot.documents.map(\.documentID)
            log("✅ GET IDS \(collection) WHERE \(field) == '\(value)' → \(ids.count) ids")
            return ids
        } catch {
            logFailure("❌ GET IDS \(collection)", error: error)
            throw mapError(error)
        }
    }

    func countAsync(from collection: String) async throws -> Int {
        log("🚀 COUNT \(collection)")
        do {
            let snapshot = try await Firestore.firestore().collection(collection).count.getAggregation(source: .server)
            log("✅ COUNT \(collection) → \(snapshot.count)")
            return snapshot.count.intValue
        } catch {
            logFailure("❌ COUNT \(collection)", error: error)
            throw mapError(error)
        }
    }

    func countAsync(from collection: String, where field: String, isEqualTo value: String) async throws -> Int {
        log("🚀 COUNT \(collection) WHERE \(field) == '\(value)'")
        do {
            let snapshot = try await Firestore.firestore()
                .collection(collection)
                .whereField(field, isEqualTo: value)
                .count
                .getAggregation(source: .server)
            log("✅ COUNT \(collection) WHERE \(field) == '\(value)' → \(snapshot.count)")
            return snapshot.count.intValue
        } catch {
            logFailure("❌ COUNT \(collection)", error: error)
            throw mapError(error)
        }
    }

    func batchDeleteAsync(ids: [String], from collection: String) async throws {
        do {
            let db = Firestore.firestore()
            for chunkStart in stride(from: 0, to: ids.count, by: Constants.Firestore.batchWriteLimit) {
                let chunk = ids[chunkStart..<min(chunkStart + Constants.Firestore.batchWriteLimit, ids.count)]
                let batch = db.batch()
                for id in chunk {
                    log("🚀 BATCH DELETE \(id) from \(collection)")
                    batch.deleteDocument(db.collection(collection).document(id))
                }
                try await batch.commit()
                log("✅ BATCH DELETE \(chunk.count) items from \(collection)")
            }
        } catch {
            logFailure("❌ BATCH DELETE \(collection)", error: error)
            throw mapError(error)
        }
    }

    func deleteAsync(id: String, from collection: String) async throws {
        log("🚀 DELETE \(id) from \(collection)")
        do {
            try await Firestore.firestore().collection(collection).document(id).delete()
            log("✅ DELETE \(id) from \(collection)")
        } catch {
            logFailure("❌ DELETE \(id) from \(collection)", error: error)
            throw mapError(error)
        }
    }

    func incrementEntryAsync<T: Encodable>(_ item: T, entryId: String, lastLoggedAt: TimeInterval, documentId: String, in collection: String) async throws {
        do {
            let itemData = try Firestore.Encoder().encode(item)
            log("🚀 INCREMENT entries.\(entryId) in \(collection)/\(documentId) item: \(itemData)")
            let document = Firestore.firestore().collection(collection).document(documentId)
            do {
                try await document.updateData([
                    FieldPath([Constants.Firestore.FoodFrequency.entries, entryId, Constants.Firestore.FoodFrequency.item]): itemData,
                    FieldPath([Constants.Firestore.FoodFrequency.entries, entryId, Constants.Firestore.FoodFrequency.lastLoggedAt]): lastLoggedAt,
                    FieldPath([Constants.Firestore.FoodFrequency.entries, entryId, Constants.Firestore.FoodFrequency.count]): FieldValue.increment(Int64(1))
                ])
            } catch {
                guard error.matches(domain: FirestoreErrorDomain, code: FirestoreErrorCode.notFound.rawValue) else { throw error }
                try await document.setData(
                    [
                        Constants.Firestore.FoodFrequency.entries: [
                            entryId: [
                                Constants.Firestore.FoodFrequency.item: itemData,
                                Constants.Firestore.FoodFrequency.lastLoggedAt: lastLoggedAt,
                                Constants.Firestore.FoodFrequency.count: 1
                            ]
                        ]
                    ],
                    merge: true
                )
            }
            log("✅ INCREMENT entries.\(entryId) in \(collection)/\(documentId)")
        } catch {
            logFailure("❌ INCREMENT entries.\(entryId) in \(collection)/\(documentId)", error: error)
            throw mapError(error)
        }
    }

    func deleteEntriesAsync(ids: [String], documentId: String, in collection: String) async throws {
        guard !ids.isEmpty else { return }
        do {
            log("🚀 DELETE \(ids.count) entries from \(collection)/\(documentId)")
            var fields: [AnyHashable: Any] = [:]
            for id in ids {
                fields[FieldPath([Constants.Firestore.FoodFrequency.entries, id])] = FieldValue.delete()
            }
            try await Firestore.firestore().collection(collection).document(documentId).updateData(fields)
            log("✅ DELETE \(ids.count) entries from \(collection)/\(documentId)")
        } catch {
            logFailure("❌ DELETE entries from \(collection)/\(documentId)", error: error)
            throw mapError(error)
        }
    }

    func setEntriesAsync<T: Encodable>(_ items: [(item: T, id: String)], documentId: String, in collection: String) async throws {
        guard !items.isEmpty else { return }
        do {
            log("🚀 SET \(items.count) entries in \(collection)/\(documentId)")
            var entries: [String: Any] = [:]
            var paths: [FieldPath] = []
            for (item, id) in items {
                entries[id] = try Firestore.Encoder().encode(item)
                paths.append(FieldPath([Constants.Firestore.FoodFrequency.entries, id]))
            }
            try await Firestore.firestore().collection(collection).document(documentId).setData(
                [Constants.Firestore.FoodFrequency.entries: entries],
                mergeFields: paths
            )
            log("✅ SET \(items.count) entries in \(collection)/\(documentId)")
        } catch {
            logFailure("❌ SET entries in \(collection)/\(documentId)", error: error)
            throw mapError(error)
        }
    }
}

private let logger = Log.logger(Constants.LogCategory.firestore)

private func log(_ message: String) {
    #if DEBUG
    print(message)
    #endif
}

private func logFailure(_ message: String, error: Error) {
    logger.error("\(message): \(String(describing: error), privacy: .public)")
}

private func mapError(_ error: Error) -> Error {
    guard error.matches(domain: FirestoreErrorDomain, code: FirestoreErrorCode.unavailable.rawValue) else { return error }
    return FirestoreDataProviderError.unreachable
}
