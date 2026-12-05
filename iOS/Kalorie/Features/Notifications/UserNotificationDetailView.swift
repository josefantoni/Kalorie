//
//  UserNotificationDetailView.swift
//  Kalorie
//
//  Created by Josef Antoni on 14.11.2026.
//

import SwiftUI

struct UserNotificationDetailView: View {

    // MARK: - Properties

    @Environment(\.dismiss) private var dismiss
    @State private var isWithdrawConfirmationVisible = false
    @State private var isWithdrawErrorVisible = false
    @State private var isWithdrawing = false

    let title: String
    let notification: UserNotificationDomain
    let onShown: () async -> Void
    let onWithdraw: () async -> NotificationsViewModel.WithdrawResult

    // MARK: - Body

    var body: some View {
        List {
            Section {
                if let photoURL = notification.photoURL {
                    Color.clear
                        .aspectRatio(1, contentMode: .fit)
                        .overlay { FoodPhotoContent(photo: .remote(photoURL), contentMode: .fill) }
                        .clipShape(.rect(cornerRadius: 12))
                        .listRowInsets(EdgeInsets())
                }
                HStack {
                    Text(L10n.Notifications.userStatusTitle)
                        .foregroundStyle(.secondary)
                    Spacer()
                    Text(notification.statusLabel)
                        .fontWeight(.medium)
                        .foregroundStyle(statusColor)
                }
                .minimumRowHeight()
                if notification.status == .pending {
                    Text(notification.kind.message)
                        .minimumRowHeight()
                }
                Text(L10n.Notifications.userSentAt(notification.createdAt.formatted(date: .abbreviated, time: .shortened)))
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .minimumRowHeight()
            }
            if let reason = notification.reason {
                Section(header: Text(L10n.Notifications.userReasonTitle)) {
                    Text(reason)
                        .minimumRowHeight()
                }
            }
            if notification.status != .pending, let response = notification.response {
                Section(header: Text(L10n.Notifications.userResponseTitle)) {
                    Text(response)
                        .minimumRowHeight()
                    if let resolvedAt = notification.resolvedAt {
                        Text(L10n.Notifications.userResolvedAt(resolvedAt.formatted(date: .abbreviated, time: .shortened)))
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                            .minimumRowHeight()
                    }
                }
            }
        }
        .appSectionSpacing()
        .bottomPinnedButtons(isVisible: notification.status == .pending) {
            PrimaryButton(L10n.Notifications.userWithdrawButton, style: .destructive) {
                isWithdrawConfirmationVisible = true
            }
            .disabled(isWithdrawing)
        }
        .scrollContentBackground(.hidden)
        .background(Color(.systemGroupedBackground))
        .navigationTitle(title)
        .navigationBarTitleDisplayMode(.inline)
        .task { await onShown() }
        .promptAlert(isPresented: $isWithdrawConfirmationVisible) {
            PromptAlert(
                iconName: .question,
                title: L10n.Notifications.userWithdrawConfirmTitle,
                primary: PromptAlert.Action(title: L10n.Notifications.userWithdrawButton, isDestructive: true) {
                    Task { await withdraw() }
                },
                cancel: PromptAlert.Cancel()
            )
        }
        .promptAlert(isPresented: $isWithdrawErrorVisible) {
            PromptAlert.error(AlertItem(title: L10n.Common.errorUnknown)) {}
        }
    }

    // MARK: - Functions

    private var statusColor: Color {
        switch notification.status {
        case .pending: .primary
        case .accepted: .success
        case .rejected: .error
        }
    }

    private func withdraw() async {
        isWithdrawing = true
        defer { isWithdrawing = false }
        switch await onWithdraw() {
        case .withdrawn, .alreadyResolved:
            dismiss()
        case .failed:
            isWithdrawErrorVisible = true
        }
    }
}

private extension View {
    func minimumRowHeight() -> some View {
        padding(.vertical, 12)
            .frame(maxWidth: .infinity, minHeight: Constants.Layout.notificationRowMinHeight, alignment: .leading)
            .listRowInsets(EdgeInsets(top: 0, leading: 16, bottom: 0, trailing: 16))
    }
}

#if DEBUG
// MARK: - Preview

#Preview("Report") {
    NavigationStack {
        UserNotificationDetailView(
            title: "Rohlík",
            notification: UserNotificationDomain(
                kind: .report,
                id: "ticket-1",
                itemId: "8593807012345",
                createdAt: .now,
                reason: "Na obalu je 12 g bílkovin, v aplikaci 8 g."
            ),
            onShown: {},
            onWithdraw: { .withdrawn }
        )
    }
}

#Preview("Photo suggestion") {
    NavigationStack {
        UserNotificationDetailView(
            title: "Rohlík",
            notification: UserNotificationDomain(
                kind: .photoSuggestion,
                id: "ticket-2",
                itemId: "8593807012345",
                createdAt: .now,
                photoURL: URL(fileURLWithPath: "/tmp/none.jpg")
            ),
            onShown: {},
            onWithdraw: { .withdrawn }
        )
    }
}

#Preview("Resolved report") {
    NavigationStack {
        UserNotificationDetailView(
            title: "Rohlík",
            notification: UserNotificationDomain(
                kind: .report,
                id: "ticket-3",
                itemId: "8593807012345",
                createdAt: .now.addingTimeInterval(-86_400),
                status: .accepted,
                response: "Díky za nahlášení! Údaje u potraviny jsem opravil.",
                resolvedAt: .now,
                reason: "Na obalu je 12 g bílkovin, v aplikaci 8 g."
            ),
            onShown: {},
            onWithdraw: { .withdrawn }
        )
    }
}
#endif
