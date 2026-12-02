//
//  AnnouncementsStore.swift
//  Kalorie
//
//  Created by Josef Antoni on 01.12.2026.
//

import Foundation

protocol AnnouncementsStoreProtocol: AnyObject {
    var seenIds: Set<String> { get set }
    var hiddenIds: Set<String> { get set }
}

final class AnnouncementsStore: AnnouncementsStoreProtocol {

    // MARK: - Properties

    private let userDefaults: UserDefaults
    private let seenIdsKey = "announcementsSeenIds"
    private let hiddenIdsKey = "announcementsHiddenIds"

    var seenIds: Set<String> {
        get { Set(userDefaults.stringArray(forKey: seenIdsKey) ?? []) }
        set { userDefaults.set(Array(newValue), forKey: seenIdsKey) }
    }

    var hiddenIds: Set<String> {
        get { Set(userDefaults.stringArray(forKey: hiddenIdsKey) ?? []) }
        set { userDefaults.set(Array(newValue), forKey: hiddenIdsKey) }
    }

    // MARK: - Init

    init(userDefaults: UserDefaults = .standard) {
        self.userDefaults = userDefaults
    }
}

#if DEBUG
final class AnnouncementsStoreFake: AnnouncementsStoreProtocol {

    // MARK: - Properties

    var seenIds: Set<String>
    var hiddenIds: Set<String>

    // MARK: - Init

    init(seenIds: Set<String> = [], hiddenIds: Set<String> = []) {
        self.seenIds = seenIds
        self.hiddenIds = hiddenIds
    }
}
#endif
