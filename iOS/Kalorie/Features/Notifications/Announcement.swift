//
//  Announcement.swift
//  Kalorie
//
//  Created by Josef Antoni on 01.12.2026.
//

import Foundation

struct Announcement: Identifiable, Equatable {

    // MARK: - Types

    enum Action: Equatable {
        case openGoals(title: String)
    }

    // MARK: - Properties

    let id: String
    let publishedAt: Date
    let title: String
    let body: String
    var action: Action?

    var rowId: String { "announcement/\(id)" }
}

enum Announcements {

    // MARK: - Properties

    static var all: [Announcement] {
        [
            Announcement(
                id: "goals_2026_12",
                publishedAt: Date(timeIntervalSince1970: 1_796_342_400),
                title: L10n.Notifications.announcementGoals202612Title,
                body: L10n.Notifications.announcementGoals202612Body,
                action: .openGoals(title: L10n.Notifications.announcementGoals202612Action)
            )
        ]
    }
}
