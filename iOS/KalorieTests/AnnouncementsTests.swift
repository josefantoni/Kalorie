//
//  AnnouncementsTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 01.12.2026.
//

import XCTest
@testable import Kalorie

final class FetchVisibleAnnouncementsUseCaseTests: XCTestCase {

    func test_announcementPublishedBeforeTheAccountWasCreated_isNotVisible() {
        let sut = makeSUT(accountCreationDate: date(10), announcements: [makeAnnouncement(publishedAt: date(1))])

        XCTAssertTrue(sut().isEmpty, "a new account must not get news about features it never lacked")
    }

    func test_announcementPublishedAfterTheAccountWasCreated_isVisible() {
        let sut = makeSUT(accountCreationDate: date(1), announcements: [makeAnnouncement(publishedAt: date(10))])

        XCTAssertEqual(sut().map(\.id), ["a"])
    }

    func test_hiddenAnnouncement_isNotVisible() {
        let store = AnnouncementsStoreFake(hiddenIds: ["a"])
        let sut = makeSUT(accountCreationDate: date(1), announcements: [makeAnnouncement(publishedAt: date(10))], store: store)

        XCTAssertTrue(sut().isEmpty)
    }

    func test_seenAnnouncement_staysVisible() {
        let store = AnnouncementsStoreFake(seenIds: ["a"])
        let sut = makeSUT(accountCreationDate: date(1), announcements: [makeAnnouncement(publishedAt: date(10))], store: store)

        XCTAssertEqual(sut().map(\.id), ["a"])
    }

    func test_unknownAccountCreationDate_keepsTheAnnouncementVisible() {
        let sut = makeSUT(accountCreationDate: nil, announcements: [makeAnnouncement(publishedAt: date(10))])

        XCTAssertEqual(sut().map(\.id), ["a"])
    }

    func test_idKnownOnlyToTheStore_isIgnored() {
        let store = AnnouncementsStoreFake(seenIds: ["gone"], hiddenIds: ["gone"])
        let sut = makeSUT(accountCreationDate: date(1), announcements: [makeAnnouncement(publishedAt: date(10))], store: store)

        XCTAssertEqual(sut().map(\.id), ["a"])
    }

    // MARK: - Helpers

    private func makeSUT(
        accountCreationDate: Date?,
        announcements: [Announcement],
        store: AnnouncementsStoreFake = AnnouncementsStoreFake()
    ) -> FetchVisibleAnnouncementsUseCase {
        FetchVisibleAnnouncementsUseCase(
            store: store,
            authProvider: AuthProviderFake(creationDate: accountCreationDate)
        ) { announcements }
    }
}

final class NotificationBellViewModelAnnouncementsTests: XCTestCase {

    func test_dot_isOnForAnUnreadAnnouncementWhileTheTicketGateIsNotDue() async {
        let store = UserNotificationsStoreFake(mayHaveUnread: false, lastCheckedAt: .now)
        let (sut, _) = makeSUT(userStore: store, announcements: [makeAnnouncement()])

        await sut.onAppear()

        XCTAssertTrue(sut.hasPendingNotifications)
    }

    func test_dot_isOnForAnUnreadAnnouncementWhileTheTicketFetchThrows() async {
        let (sut, _) = makeSUT(userFetchFails: true, announcements: [makeAnnouncement()])

        await sut.onAppear()

        XCTAssertTrue(sut.hasPendingNotifications)
    }

    func test_dot_isOffOnceTheAnnouncementIsSeenAndNoTicketIsUnread() async {
        let (sut, _) = makeSUT(
            userStore: UserNotificationsStoreFake(lastCheckedAt: .now),
            announcements: [makeAnnouncement()],
            announcementsStore: AnnouncementsStoreFake(seenIds: ["a"])
        )

        await sut.onAppear()

        XCTAssertFalse(sut.hasPendingNotifications)
    }

    func test_dot_isOffForAHiddenAnnouncement() async {
        let (sut, _) = makeSUT(
            userStore: UserNotificationsStoreFake(lastCheckedAt: .now),
            announcements: [makeAnnouncement()],
            announcementsStore: AnnouncementsStoreFake(hiddenIds: ["a"])
        )

        await sut.onAppear()

        XCTAssertFalse(sut.hasPendingNotifications)
    }

    func test_dot_isOnForAnUnreadTicketEvenWhenTheAnnouncementIsSeen() async {
        let (sut, _) = makeSUT(
            unread: [makeNotification(createdAt: .now)],
            announcements: [makeAnnouncement()],
            announcementsStore: AnnouncementsStoreFake(seenIds: ["a"])
        )

        await sut.onAppear()

        XCTAssertTrue(sut.hasPendingNotifications)
    }

    func test_onAppear_withAnUnreadAnnouncement_doesNotTouchMayHaveUnread() async {
        let store = UserNotificationsStoreFake(mayHaveUnread: false, lastCheckedAt: .now)
        let (sut, _) = makeSUT(userStore: store, announcements: [makeAnnouncement()])

        await sut.onAppear()

        XCTAssertFalse(store.mayHaveUnread, "an announcement must not open the ticket gate")
    }

    func test_dot_forTheMaintainer_ignoresAnnouncements() async {
        let (sut, _) = makeSUT(isMaintainer: true, announcements: [makeAnnouncement()])

        await sut.onAppear()

        XCTAssertFalse(sut.hasPendingNotifications)
    }

    // MARK: - Helpers

    private func makeSUT(
        isMaintainer: Bool = false,
        unread: [UserNotificationDomain] = [],
        userFetchFails: Bool = false,
        userStore: UserNotificationsStoreFake = UserNotificationsStoreFake(),
        announcements: [Announcement] = [],
        announcementsStore: AnnouncementsStoreFake = AnnouncementsStoreFake()
    ) -> (sut: NotificationBellViewModel, store: UserNotificationsStoreFake) {
        let sut = NotificationBellViewModel(
            fetchMaintainerClaim: FetchMaintainerClaimUseCaseFake(stubbedIsMaintainer: isMaintainer),
            fetchHasPendingNotifications: FetchHasPendingNotificationsUseCaseFake(hasPending: false),
            fetchUserNotifications: FetchUserNotificationsUseCaseFake(stubbedNotifications: unread, shouldThrow: userFetchFails),
            notificationsStore: userStore,
            fetchVisibleAnnouncements: FetchVisibleAnnouncementsUseCase(
                store: announcementsStore,
                authProvider: AuthProviderFake(creationDate: nil)
            ) { announcements },
            announcementsStore: announcementsStore
        )
        addTeardownBlock { [weak sut] in
            XCTAssertNil(sut, "Potential memory leak")
        }
        return (sut, userStore)
    }
}

final class NotificationsViewModelAnnouncementsTests: XCTestCase {

    func test_onAppear_listsAnnouncementsNewestFirstAmongTickets() async {
        let ticket = makeNotification(id: "t1", itemId: "111", createdAt: date(5))
        let (sut, _, _) = makeSUT(
            notifications: [ticket],
            announcements: [makeAnnouncement(id: "old", publishedAt: date(1)), makeAnnouncement(id: "new", publishedAt: date(9))]
        )

        await sut.onAppear()

        XCTAssertEqual(sut.rows.map(\.id), ["announcement/new", "foodItemReports/t1", "announcement/old"])
    }

    func test_onAppear_whenTheTicketFetchFails_stillListsAnnouncementsAndAlerts() async {
        let (sut, _, _) = makeSUT(shouldThrow: true, announcements: [makeAnnouncement()])

        await sut.onAppear()

        XCTAssertEqual(sut.rows.map(\.id), ["announcement/a"])
        XCTAssertNotNil(sut.alertItem)
    }

    func test_onDetailShown_marksTheAnnouncementSeenInTheStore() async {
        let (sut, _, announcementsStore) = makeSUT(announcements: [makeAnnouncement()])
        await sut.onAppear()
        XCTAssertTrue(sut.rows[0].isUnread)

        await sut.onDetailShown(id: "announcement/a")

        XCTAssertEqual(announcementsStore.seenIds, ["a"])
        XCTAssertFalse(sut.rows[0].isUnread)
    }

    func test_onDetailShown_forAnAnnouncement_doesNotTouchMayHaveUnread() async {
        let store = UserNotificationsStoreFake(mayHaveUnread: true)
        let (sut, _, _) = makeSUT(announcements: [makeAnnouncement()], userStore: store)
        await sut.onAppear()
        store.mayHaveUnread = true

        await sut.onDetailShown(id: "announcement/a")

        XCTAssertTrue(store.mayHaveUnread, "seeing an announcement must not bypass the ticket gate")
    }

    func test_onHideTapped_removesTheAnnouncementForGood() async {
        let (sut, _, announcementsStore) = makeSUT(announcements: [makeAnnouncement()])
        await sut.onAppear()

        await sut.onHideTapped(id: "announcement/a")
        XCTAssertTrue(sut.rows.isEmpty)
        XCTAssertEqual(announcementsStore.hiddenIds, ["a"])

        let reloaded = makeSUT(announcements: [makeAnnouncement()], announcementsStore: announcementsStore)
        await reloaded.sut.onAppear()
        XCTAssertTrue(reloaded.sut.rows.isEmpty, "a hidden announcement must not return after a reload")
    }

    func test_onHideTapped_forTheLastUnreadTicket_clearsMayHaveUnreadWhileAnAnnouncementIsUnread() async {
        let store = UserNotificationsStoreFake()
        let (sut, _, _) = makeSUT(
            notifications: [makeNotification(id: "t1", itemId: "111", createdAt: .now)],
            announcements: [makeAnnouncement()],
            userStore: store
        )
        await sut.onAppear()
        XCTAssertTrue(store.mayHaveUnread)

        await sut.onHideTapped(id: "foodItemReports/t1")

        XCTAssertFalse(store.mayHaveUnread, "an unread announcement must not keep the ticket gate open")
    }

    func test_onDetailShown_forTheLastUnreadTicket_clearsMayHaveUnreadWhileAnAnnouncementIsUnread() async {
        let store = UserNotificationsStoreFake()
        let (sut, _, _) = makeSUT(
            notifications: [makeNotification(id: "t1", itemId: "111", createdAt: .now)],
            announcements: [makeAnnouncement()],
            userStore: store
        )
        await sut.onAppear()

        await sut.onDetailShown(id: "foodItemReports/t1")

        XCTAssertFalse(store.mayHaveUnread)
    }

    func test_onWithdrawConfirmed_forTheLastUnreadTicket_clearsMayHaveUnreadWhileAnAnnouncementIsUnread() async {
        let store = UserNotificationsStoreFake()
        let (sut, _, _) = makeSUT(
            notifications: [makeNotification(id: "t1", itemId: "111", createdAt: .now)],
            announcements: [makeAnnouncement()],
            userStore: store
        )
        await sut.onAppear()

        _ = await sut.onWithdrawConfirmed(id: "foodItemReports/t1")

        XCTAssertFalse(store.mayHaveUnread)
    }

    // MARK: - Helpers

    private func makeSUT(
        notifications: [UserNotificationDomain] = [],
        shouldThrow: Bool = false,
        announcements: [Announcement] = [],
        announcementsStore: AnnouncementsStoreFake = AnnouncementsStoreFake(),
        userStore: UserNotificationsStoreFake = UserNotificationsStoreFake()
    ) -> (sut: NotificationsViewModel, userStore: UserNotificationsStoreFake, announcementsStore: AnnouncementsStoreFake) {
        let sut = NotificationsViewModel(
            fetchPendingSubmissions: FetchPendingSubmissionsUseCaseFake(),
            fetchFoodItemReports: FetchFoodItemReportsUseCaseFake(),
            fetchPhotoSuggestions: FetchPhotoSuggestionsUseCaseFake(),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(),
            isMaintainer: false,
            fetchUserNotifications: FetchUserNotificationsUseCaseFake(stubbedNotifications: notifications, shouldThrow: shouldThrow),
            markUserNotificationSeen: MarkUserNotificationSeenUseCaseFake(),
            hideUserNotification: HideUserNotificationUseCaseFake(),
            withdrawUserNotification: WithdrawUserNotificationUseCaseFake(),
            notificationsStore: userStore,
            fetchVisibleAnnouncements: FetchVisibleAnnouncementsUseCase(
                store: announcementsStore,
                authProvider: AuthProviderFake(creationDate: nil)
            ) { announcements },
            announcementsStore: announcementsStore
        )
        addTeardownBlock { [weak sut] in
            XCTAssertNil(sut, "Potential memory leak")
        }
        return (sut, userStore, announcementsStore)
    }
}

private func date(_ day: Int) -> Date {
    Date(timeIntervalSince1970: 1_700_000_000 + Double(day) * 86_400)
}

private func makeAnnouncement(id: String = "a", publishedAt: Date = .distantFuture) -> Announcement {
    Announcement(id: id, publishedAt: publishedAt, title: "Title \(id)", body: "Body \(id)")
}
