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
            List {
                ForEach(viewModel.rows) { row in
                    NavigationLink {
                        destination(for: row)
                    } label: {
                        label(for: row)
                    }
                    .swipeActions(edge: .trailing) {
                        if row.isHideable {
                            Button(role: .destructive) {
                                Task { await viewModel.onHideTapped(id: row.id) }
                            } label: {
                                Image(systemName: BaseImageName.trash.rawValue)
                            }
                            .accessibilityLabel(L10n.Notifications.userHide)
                        }
                    }
                }
            }
            .appSectionSpacing()
            .scrollContentBackground(.hidden)
            .background(Color(.systemGroupedBackground))
            .overlay {
                if viewModel.rows.isEmpty && !viewModel.state.isLoading {
                    VStack(spacing: 12) {
                        Image(systemName: BaseImageName.bell.rawValue)
                            .font(.system(size: Constants.ImageSize.extraLarge))
                        Text(L10n.Notifications.empty)
                            .font(.title3)
                    }
                    .foregroundStyle(Color(uiColor: UIColor { $0.userInterfaceStyle == .dark ? .systemGray4 : .systemGray3 }))
                    .offset(y: -100)
                    .accessibilityElement(children: .combine)
                }
            }
            .navigationTitle(L10n.Notifications.title)
            .navigationBarTitleDisplayMode(.inline)
            .loader(viewModel.state.isLoading)
            .toolbar {
                DismissToolbarItem()
            }
            .promptAlert(item: $viewModel.alertItem)
            .task { await viewModel.onAppear() }
            .refreshable { await viewModel.onRefresh() }
        }
    }

    // MARK: - Functions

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

#Preview {
    NotificationsView(
        viewModel: NotificationsViewModel(
            fetchPendingSubmissions: FetchPendingSubmissionsUseCaseFake(),
            fetchFoodItemReports: FetchFoodItemReportsUseCaseFake(),
            fetchPhotoSuggestions: FetchPhotoSuggestionsUseCaseFake(),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(),
            isMaintainer: true,
            fetchUserNotifications: FetchUserNotificationsUseCaseFake(),
            markUserNotificationSeen: MarkUserNotificationSeenUseCaseFake(),
            hideUserNotification: HideUserNotificationUseCaseFake(),
            withdrawUserNotification: WithdrawUserNotificationUseCaseFake(),
            notificationsStore: UserNotificationsStoreFake(),
            fetchVisibleAnnouncements: FetchVisibleAnnouncementsUseCaseFake(),
            announcementsStore: AnnouncementsStoreFake()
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
