//
//  AnnouncementDetailView.swift
//  Kalorie
//
//  Created by Josef Antoni on 01.12.2026.
//

import SwiftUI

struct AnnouncementDetailView: View {

    // MARK: - Properties

    let announcement: Announcement
    let onShown: () async -> Void
    let onActionTapped: (Announcement.Action) -> Void

    // MARK: - Body

    var body: some View {
        List {
            Section {
                Text(announcement.body)
                Text(announcement.publishedAt.formatted(date: .abbreviated, time: .omitted))
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .appSectionSpacing()
        .bottomPinnedButtons(isVisible: announcement.action != nil) {
            if let action = announcement.action {
                PrimaryButton(title(of: action), style: .primary) {
                    onActionTapped(action)
                }
            }
        }
        .scrollContentBackground(.hidden)
        .background(Color(.systemGroupedBackground))
        .navigationTitle(announcement.title)
        .navigationBarTitleDisplayMode(.inline)
        .task { await onShown() }
    }

    // MARK: - Functions

    private func title(of action: Announcement.Action) -> String {
        switch action {
        case .openGoals(let title), .openPrivacyPolicy(let title): title
        }
    }
}

#if DEBUG
// MARK: - Preview

#Preview("Goals") {
    NavigationStack {
        AnnouncementDetailView(announcement: Announcements.all[0], onShown: {}) { _ in }
    }
}

#Preview("Statistics") {
    NavigationStack {
        AnnouncementDetailView(announcement: Announcements.all[1], onShown: {}) { _ in }
    }
}
#endif
