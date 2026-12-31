//
//  NotificationsView.swift
//  Kalorie
//
//  Created by Josef Antoni on 07.11.2026.
//

import SwiftUI

struct NotificationsView: View {

    // MARK: - Properties

    @StateObject var viewModel: NotificationsViewModel
    @State private var openSwipeRowId: String?
    @Environment(\.openURL) private var openURL
    private let makeSubmissionView: (FoodItemSubmissionDomain, @escaping () -> Void) -> ModerationReviewView
    private let makeReportView: (FoodItemReportDomain, @escaping () -> Void) -> ModerationCatalogueEditorView
    private let makePhotoSuggestionView: (PhotoSuggestionDomain, @escaping () -> Void) -> ModerationPhotoSuggestionView
    private let onOpenGoals: () -> Void

    // MARK: - Init

    init(
        viewModel: NotificationsViewModel,
        makeSubmissionView: @escaping (FoodItemSubmissionDomain, @escaping () -> Void) -> ModerationReviewView,
        makeReportView: @escaping (FoodItemReportDomain, @escaping () -> Void) -> ModerationCatalogueEditorView,
        makePhotoSuggestionView: @escaping (PhotoSuggestionDomain, @escaping () -> Void) -> ModerationPhotoSuggestionView,
        onOpenGoals: @escaping () -> Void
    ) {
        self._viewModel = StateObject(wrappedValue: viewModel)
        self.makeSubmissionView = makeSubmissionView
        self.makeReportView = makeReportView
        self.makePhotoSuggestionView = makePhotoSuggestionView
        self.onOpenGoals = onOpenGoals
    }

    // MARK: - Body

    var body: some View {
        NavigationStack {
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(viewModel.rows) { row in
                        self.row(row)
                        if row.id != viewModel.rows.last?.id {
                            Divider()
                        }
                    }
                }
                .background(Color(.secondarySystemGroupedBackground), in: .rect(cornerRadius: Constants.Layout.cardCornerRadius))
                .clipShape(RoundedRectangle(cornerRadius: Constants.Layout.cardCornerRadius))
                .padding([.horizontal, .bottom])
                .padding(.top, Constants.Layout.topContentSpacing)
            }
            .background(Color(.systemGroupedBackground))
            .simultaneousGesture(TapGesture().onEnded { openSwipeRowId = nil })
            .onScrollPhaseChange { _, newPhase in
                if newPhase == .interacting { openSwipeRowId = nil }
            }
            .overlay {
                if viewModel.rows.isEmpty && !viewModel.state.isLoading {
                    EmptyStateView(imageName: .bell, title: L10n.Notifications.empty)
                }
            }
            .navigationTitle(L10n.Notifications.title)
            .navigationBarTitleDisplayMode(.inline)
            .loader(viewModel.state.isLoading)
            .toolbar {
                DismissToolbarItem()
            }
            .promptAlert(isPresented: $viewModel.isHideConfirmationVisible) {
                PromptAlert(
                    iconName: .trash,
                    title: L10n.Notifications.userHideConfirmTitle,
                    primary: PromptAlert.Action(title: L10n.Common.buttonYes, isDestructive: true) {
                        Task { await viewModel.onHideConfirmed() }
                    },
                    secondary: PromptAlert.Action(title: L10n.Common.buttonNo)
                )
            }
            .promptAlert(item: $viewModel.alertItem)
            .task { await viewModel.onAppear() }
            .refreshable { await viewModel.onRefresh() }
        }
    }

    // MARK: - Functions

    @ViewBuilder
    private func row(_ row: NotificationsViewModel.Row) -> some View {
        if row.isHideable {
            RevealingSwipeToDeleteRow(id: row.id, openRowId: $openSwipeRowId) {
                viewModel.onHideRequested(id: row.id)
            } content: {
                link(for: row)
            }
        } else {
            link(for: row)
                .background(Color(.secondarySystemGroupedBackground))
        }
    }

    private func link(for row: NotificationsViewModel.Row) -> some View {
        NavigationLink {
            destination(for: row)
        } label: {
            HStack(spacing: 12) {
                label(for: row)
                Spacer()
                Image(systemName: BaseImageName.chevronRight.rawValue)
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(.tertiary)
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 15)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .allowsHitTesting(openSwipeRowId == nil)
    }

    @ViewBuilder
    private func destination(for row: NotificationsViewModel.Row) -> some View {
        switch row.kind {
        case .submission(let submission):
            makeSubmissionView(submission) { viewModel.onRowResolved(id: row.id) }
        case .report(let report):
            makeReportView(report) { viewModel.onRowResolved(id: row.id) }
        case .photoSuggestion(let suggestion):
            makePhotoSuggestionView(suggestion) { viewModel.onRowResolved(id: row.id) }
        case .announcement(let announcement, _):
            AnnouncementDetailView(
                announcement: announcement,
                onShown: { await viewModel.onDetailShown(id: row.id) },
                onActionTapped: { action in
                    switch action {
                    case .openGoals: onOpenGoals()
                    case .openPrivacyPolicy:
                        if let privacyPolicyURL = Constants.Support.privacyPolicyURL {
                            openURL(privacyPolicyURL)
                        }
                    }
                }
            )
        case .userNotification(let notification):
            UserNotificationDetailView(
                title: row.title,
                notification: notification,
                onShown: { await viewModel.onDetailShown(id: row.id) },
                onWithdraw: { await viewModel.onWithdrawConfirmed(id: row.id) }
            )
        }
    }

    private func label(for row: NotificationsViewModel.Row) -> some View {
        HStack(spacing: 12) {
            Image(systemName: iconName(for: row.kind))
                .font(.title2)
                .foregroundStyle(.secondary)
                .frame(width: 24)
                .overlay(alignment: .topTrailing) {
                    if row.isUnread {
                        Circle()
                            .fill(Color.error)
                            .frame(width: 9, height: 9)
                            .offset(x: 3, y: -2)
                            .accessibilityLabel(L10n.Notifications.userUnreadAccessibility)
                    }
                }
            VStack(alignment: .leading) {
                Text(row.title)
                Text(subtitle(for: row))
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
        }
    }

    private func iconName(for kind: NotificationsViewModel.Row.Kind) -> String {
        switch kind {
        case .submission: BaseImageName.plusCircle.rawValue
        case .report: BaseImageName.pencil.rawValue
        case .photoSuggestion: BaseImageName.cameraFill.rawValue
        case .userNotification(let notification): notification.kind.iconName
        case .announcement: BaseImageName.sparkles.rawValue
        }
    }

    private func subtitle(for row: NotificationsViewModel.Row) -> String {
        switch row.kind {
        case .announcement: row.date.formatted(date: .abbreviated, time: .omitted)
        case .submission, .report, .photoSuggestion, .userNotification: kindLabel(for: row.kind)
        }
    }

    private func kindLabel(for kind: NotificationsViewModel.Row.Kind) -> String {
        switch kind {
        case .submission: L10n.Notifications.kindSubmission
        case .report: L10n.Notifications.kindReport
        case .photoSuggestion: L10n.Notifications.kindPhoto
        case .userNotification(let notification): notification.statusLabel
        case .announcement: ""
        }
    }
}

#if DEBUG
// MARK: - Preview

#Preview("Maintainer") {
    makeNotificationsPreview(isMaintainer: true)
}

#Preview("Announcements") {
    makeNotificationsPreview(isMaintainer: false)
}

private func makeNotificationsPreview(isMaintainer: Bool) -> NotificationsView {
    NotificationsView(
        viewModel: NotificationsViewModel(
            fetchPendingSubmissions: FetchPendingSubmissionsUseCaseFake(),
            fetchFoodItemReports: FetchFoodItemReportsUseCaseFake(),
            fetchPhotoSuggestions: FetchPhotoSuggestionsUseCaseFake(),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(),
            isMaintainer: isMaintainer,
            fetchUserNotifications: FetchUserNotificationsUseCaseFake(),
            markUserNotificationSeen: MarkUserNotificationSeenUseCaseFake(),
            hideUserNotification: HideUserNotificationUseCaseFake(),
            withdrawUserNotification: WithdrawUserNotificationUseCaseFake(),
            notificationsStore: UserNotificationsStoreFake(),
            fetchVisibleAnnouncements: FetchVisibleAnnouncementsUseCaseFake(stubbedAnnouncements: Announcements.all),
            announcementsStore: AnnouncementsStoreFake(seenIds: ["goals_2026_12"])
        ),
        makeSubmissionView: { submission, onResolved in
            ModerationReviewView(
                viewModel: ModerationReviewViewModel(
                    submission: submission,
                    approveSubmission: ApproveSubmissionUseCaseFake(),
                    rejectSubmission: RejectSubmissionUseCaseFake(),
                    searchFoodItems: SearchFoodItemsUseCaseFake(),
                    modelExtractor: NutritionLabelModelExtractorFake(),
                    cameraAuthorizationProvider: CameraAuthorizationProviderFake(),
                    onResolved: onResolved
                )
            )
        },
        makeReportView: { _, _ in
            ModerationCatalogueEditorView(
                viewModel: ModerationCatalogueEditorViewModel(
                    fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(),
                    updateFoodItem: UpdateFoodItemUseCaseFake(),
                    resolveFoodItemReport: ResolveFoodItemReportUseCaseFake(),
                    modelExtractor: NutritionLabelModelExtractorFake(),
                    cameraAuthorizationProvider: CameraAuthorizationProviderFake()
                )
            )
        },
        makePhotoSuggestionView: { suggestion, _ in
            ModerationPhotoSuggestionView(
                viewModel: ModerationPhotoSuggestionViewModel(
                    suggestion: suggestion,
                    fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(),
                    approvePhotoSuggestion: ApprovePhotoSuggestionUseCaseFake(),
                    rejectPhotoSuggestion: RejectPhotoSuggestionUseCaseFake()
                ) {}
            )
        },
        onOpenGoals: {}
    )
}
#endif
