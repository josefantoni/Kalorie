//
//  FetchVisibleAnnouncementsUseCase.swift
//  Kalorie
//
//  Created by Josef Antoni on 01.12.2026.
//

import Foundation

protocol FetchVisibleAnnouncementsUseCaseProtocol {
    func callAsFunction() -> [Announcement]
}

struct FetchVisibleAnnouncementsUseCase: FetchVisibleAnnouncementsUseCaseProtocol {

    // MARK: - Properties

    private let store: any AnnouncementsStoreProtocol
    private let authProvider: any AuthProviderProtocol
    private let announcements: () -> [Announcement]

    // MARK: - Init

    init(
        store: any AnnouncementsStoreProtocol,
        authProvider: any AuthProviderProtocol,
        announcements: @escaping () -> [Announcement] = { Announcements.all }
    ) {
        self.store = store
        self.authProvider = authProvider
        self.announcements = announcements
    }

    // MARK: - Functions

    func callAsFunction() -> [Announcement] {
        let hiddenIds = store.hiddenIds
        let creationDate = authProvider.creationDate
        return announcements().filter { announcement in
            guard !hiddenIds.contains(announcement.id) else { return false }
            guard let creationDate else { return true }
            return announcement.publishedAt > creationDate
        }
    }
}

#if DEBUG
struct FetchVisibleAnnouncementsUseCaseFake: FetchVisibleAnnouncementsUseCaseProtocol {

    // MARK: - Properties

    var stubbedAnnouncements: [Announcement] = []

    // MARK: - Functions

    func callAsFunction() -> [Announcement] { stubbedAnnouncements }
}
#endif
