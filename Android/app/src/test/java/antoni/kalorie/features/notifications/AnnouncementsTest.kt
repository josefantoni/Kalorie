package antoni.kalorie.features.notifications

import antoni.kalorie.core.auth.AuthProviderFake
import antoni.kalorie.core.models.UserNotificationDomain
import antoni.kalorie.core.networking.makeNotification
import antoni.kalorie.core.usecases.FetchFoodItemByBarcodeUseCaseFake
import antoni.kalorie.core.usecases.FetchFoodItemReportsUseCaseFake
import antoni.kalorie.core.usecases.FetchHasPendingNotificationsUseCaseFake
import antoni.kalorie.core.usecases.FetchMaintainerClaimUseCaseFake
import antoni.kalorie.core.usecases.FetchPendingSubmissionsUseCaseFake
import antoni.kalorie.core.usecases.FetchPhotoSuggestionsUseCaseFake
import antoni.kalorie.core.usecases.FetchUserNotificationsUseCaseFake
import antoni.kalorie.core.usecases.HideUserNotificationUseCaseFake
import antoni.kalorie.core.usecases.MarkUserNotificationSeenUseCaseFake
import antoni.kalorie.core.usecases.WithdrawUserNotificationUseCaseFake
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

private fun day(number: Long): Instant = Instant.ofEpochSecond(1_700_000_000 + number * 86_400)

private fun makeAnnouncement(id: String = "a", publishedAt: Instant = Instant.MAX) = Announcement(
    id = id,
    publishedAt = publishedAt,
    titleRes = 0,
    bodyRes = 0,
)

class FetchVisibleAnnouncementsUseCaseTest {

    @Test
    fun announcementPublishedBeforeTheAccountWasCreated_isNotVisible() {
        val sut = makeSUT(accountCreationDate = day(10), announcements = listOf(makeAnnouncement(publishedAt = day(1))))

        assertTrue("a new account must not get news about features it never lacked", sut().isEmpty())
    }

    @Test
    fun announcementPublishedAfterTheAccountWasCreated_isVisible() {
        val sut = makeSUT(accountCreationDate = day(1), announcements = listOf(makeAnnouncement(publishedAt = day(10))))

        assertEquals(listOf("a"), sut().map { it.id })
    }

    @Test
    fun hiddenAnnouncement_isNotVisible() {
        val store = AnnouncementsStoreFake(hiddenIds = setOf("a"))
        val sut = makeSUT(accountCreationDate = day(1), announcements = listOf(makeAnnouncement(publishedAt = day(10))), store = store)

        assertTrue(sut().isEmpty())
    }

    @Test
    fun seenAnnouncement_staysVisible() {
        val store = AnnouncementsStoreFake(seenIds = setOf("a"))
        val sut = makeSUT(accountCreationDate = day(1), announcements = listOf(makeAnnouncement(publishedAt = day(10))), store = store)

        assertEquals(listOf("a"), sut().map { it.id })
    }

    @Test
    fun unknownAccountCreationDate_keepsTheAnnouncementVisible() {
        val sut = makeSUT(accountCreationDate = null, announcements = listOf(makeAnnouncement(publishedAt = day(10))))

        assertEquals(listOf("a"), sut().map { it.id })
    }

    @Test
    fun idKnownOnlyToTheStore_isIgnored() {
        val store = AnnouncementsStoreFake(seenIds = setOf("gone"), hiddenIds = setOf("gone"))
        val sut = makeSUT(accountCreationDate = day(1), announcements = listOf(makeAnnouncement(publishedAt = day(10))), store = store)

        assertEquals(listOf("a"), sut().map { it.id })
    }

    private fun makeSUT(
        accountCreationDate: Instant?,
        announcements: List<Announcement>,
        store: AnnouncementsStoreFake = AnnouncementsStoreFake(),
    ) = FetchVisibleAnnouncementsUseCase(store, AuthProviderFake(creationDate = accountCreationDate)) { announcements }
}

class NotificationBellViewModelAnnouncementsTest {

    @Test
    fun dot_isOnForAnUnreadAnnouncementWhileTheTicketGateIsNotDue() = runTest {
        val store = UserNotificationsStoreFake(mayHaveUnread = false, lastCheckedAt = Instant.now())
        val sut = makeSUT(userStore = store, announcements = listOf(makeAnnouncement()))

        sut.onAppear()

        assertTrue(sut.hasPendingNotifications.value)
    }

    @Test
    fun dot_isOnForAnUnreadAnnouncementWhileTheTicketFetchThrows() = runTest {
        val sut = makeSUT(userFetchFails = true, announcements = listOf(makeAnnouncement()))

        sut.onAppear()

        assertTrue(sut.hasPendingNotifications.value)
    }

    @Test
    fun dot_isOffOnceTheAnnouncementIsSeenAndNoTicketIsUnread() = runTest {
        val sut = makeSUT(
            userStore = UserNotificationsStoreFake(lastCheckedAt = Instant.now()),
            announcements = listOf(makeAnnouncement()),
            announcementsStore = AnnouncementsStoreFake(seenIds = setOf("a")),
        )

        sut.onAppear()

        assertFalse(sut.hasPendingNotifications.value)
    }

    @Test
    fun dot_isOffForAHiddenAnnouncement() = runTest {
        val sut = makeSUT(
            userStore = UserNotificationsStoreFake(lastCheckedAt = Instant.now()),
            announcements = listOf(makeAnnouncement()),
            announcementsStore = AnnouncementsStoreFake(hiddenIds = setOf("a")),
        )

        sut.onAppear()

        assertFalse(sut.hasPendingNotifications.value)
    }

    @Test
    fun dot_isOnForAnUnreadTicketEvenWhenTheAnnouncementIsSeen() = runTest {
        val sut = makeSUT(
            unread = listOf(makeNotification(createdAt = Instant.now())),
            announcements = listOf(makeAnnouncement()),
            announcementsStore = AnnouncementsStoreFake(seenIds = setOf("a")),
        )

        sut.onAppear()

        assertTrue(sut.hasPendingNotifications.value)
    }

    @Test
    fun onAppear_withAnUnreadAnnouncement_doesNotTouchMayHaveUnread() = runTest {
        val store = UserNotificationsStoreFake(mayHaveUnread = false, lastCheckedAt = Instant.now())
        val sut = makeSUT(userStore = store, announcements = listOf(makeAnnouncement()))

        sut.onAppear()

        assertFalse("an announcement must not open the ticket gate", store.mayHaveUnread)
    }

    @Test
    fun dot_forTheMaintainer_ignoresAnnouncements() = runTest {
        val sut = makeSUT(isMaintainer = true, announcements = listOf(makeAnnouncement()))

        sut.onAppear()

        assertFalse(sut.hasPendingNotifications.value)
    }

    private fun makeSUT(
        isMaintainer: Boolean = false,
        unread: List<UserNotificationDomain> = emptyList(),
        userFetchFails: Boolean = false,
        userStore: UserNotificationsStoreFake = UserNotificationsStoreFake(),
        announcements: List<Announcement> = emptyList(),
        announcementsStore: AnnouncementsStoreFake = AnnouncementsStoreFake(),
    ) = NotificationBellViewModel(
        fetchMaintainerClaim = FetchMaintainerClaimUseCaseFake(stubbedIsMaintainer = isMaintainer),
        fetchHasPendingNotifications = FetchHasPendingNotificationsUseCaseFake(hasPending = false),
        fetchUserNotifications = FetchUserNotificationsUseCaseFake(stubbedNotifications = unread, shouldThrow = userFetchFails),
        notificationsStore = userStore,
        fetchVisibleAnnouncements = FetchVisibleAnnouncementsUseCase(announcementsStore, AuthProviderFake(creationDate = null)) { announcements },
        announcementsStore = announcementsStore,
    )
}

class NotificationsViewModelAnnouncementsTest {

    @Test
    fun onAppear_listsAnnouncementsNewestFirstAmongTickets() = runTest {
        val ticket = makeNotification(id = "t1", itemId = "111", createdAt = day(5))
        val setup = makeSUT(
            notifications = listOf(ticket),
            announcements = listOf(makeAnnouncement(id = "old", publishedAt = day(1)), makeAnnouncement(id = "new", publishedAt = day(9))),
        )

        setup.sut.onAppear()

        assertEquals(listOf("announcement/new", "foodItemReports/t1", "announcement/old"), setup.sut.rows.value.map { it.id })
    }

    @Test
    fun onAppear_whenTheTicketFetchFails_stillListsAnnouncementsAndAlerts() = runTest {
        val setup = makeSUT(shouldThrow = true, announcements = listOf(makeAnnouncement()))

        setup.sut.onAppear()

        assertEquals(listOf("announcement/a"), setup.sut.rows.value.map { it.id })
        assertNotNull(setup.sut.alertItem.value)
    }

    @Test
    fun onDetailShown_marksTheAnnouncementSeenInTheStore() = runTest {
        val setup = makeSUT(announcements = listOf(makeAnnouncement()))
        setup.sut.onAppear()
        assertTrue(setup.sut.rows.value[0].isUnread)

        setup.sut.onDetailShown("announcement/a")

        assertEquals(setOf("a"), setup.announcementsStore.seenIds)
        assertFalse(setup.sut.rows.value[0].isUnread)
    }

    @Test
    fun onDetailShown_forAnAnnouncement_doesNotTouchMayHaveUnread() = runTest {
        val store = UserNotificationsStoreFake(mayHaveUnread = true)
        val setup = makeSUT(announcements = listOf(makeAnnouncement()), userStore = store)
        setup.sut.onAppear()
        store.mayHaveUnread = true

        setup.sut.onDetailShown("announcement/a")

        assertTrue("seeing an announcement must not bypass the ticket gate", store.mayHaveUnread)
    }

    @Test
    fun onHideTapped_removesTheAnnouncementForGood() = runTest {
        val setup = makeSUT(announcements = listOf(makeAnnouncement()))
        setup.sut.onAppear()

        setup.sut.onHideTapped("announcement/a")
        assertTrue(setup.sut.rows.value.isEmpty())
        assertEquals(setOf("a"), setup.announcementsStore.hiddenIds)

        val reloaded = makeSUT(announcements = listOf(makeAnnouncement()), announcementsStore = setup.announcementsStore)
        reloaded.sut.onAppear()
        assertTrue("a hidden announcement must not return after a reload", reloaded.sut.rows.value.isEmpty())
    }

    @Test
    fun onHideTapped_forTheLastUnreadTicket_clearsMayHaveUnreadWhileAnAnnouncementIsUnread() = runTest {
        val store = UserNotificationsStoreFake()
        val setup = makeSUT(
            notifications = listOf(makeNotification(id = "t1", itemId = "111", createdAt = Instant.now())),
            announcements = listOf(makeAnnouncement()),
            userStore = store,
        )
        setup.sut.onAppear()
        assertTrue(store.mayHaveUnread)

        setup.sut.onHideTapped("foodItemReports/t1")

        assertFalse("an unread announcement must not keep the ticket gate open", store.mayHaveUnread)
    }

    @Test
    fun onDetailShown_forTheLastUnreadTicket_clearsMayHaveUnreadWhileAnAnnouncementIsUnread() = runTest {
        val store = UserNotificationsStoreFake()
        val setup = makeSUT(
            notifications = listOf(makeNotification(id = "t1", itemId = "111", createdAt = Instant.now())),
            announcements = listOf(makeAnnouncement()),
            userStore = store,
        )
        setup.sut.onAppear()

        setup.sut.onDetailShown("foodItemReports/t1")

        assertFalse(store.mayHaveUnread)
    }

    @Test
    fun onWithdrawConfirmed_forTheLastUnreadTicket_clearsMayHaveUnreadWhileAnAnnouncementIsUnread() = runTest {
        val store = UserNotificationsStoreFake()
        val setup = makeSUT(
            notifications = listOf(makeNotification(id = "t1", itemId = "111", createdAt = Instant.now())),
            announcements = listOf(makeAnnouncement()),
            userStore = store,
        )
        setup.sut.onAppear()

        setup.sut.onWithdrawConfirmed("foodItemReports/t1")

        assertFalse(store.mayHaveUnread)
    }

    private class Setup(val sut: NotificationsViewModel, val announcementsStore: AnnouncementsStoreFake)

    private fun makeSUT(
        notifications: List<UserNotificationDomain> = emptyList(),
        shouldThrow: Boolean = false,
        announcements: List<Announcement> = emptyList(),
        announcementsStore: AnnouncementsStoreFake = AnnouncementsStoreFake(),
        userStore: UserNotificationsStoreFake = UserNotificationsStoreFake(),
    ): Setup {
        val sut = NotificationsViewModel(
            fetchPendingSubmissions = FetchPendingSubmissionsUseCaseFake(),
            fetchFoodItemReports = FetchFoodItemReportsUseCaseFake(),
            fetchPhotoSuggestions = FetchPhotoSuggestionsUseCaseFake(),
            fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(),
            isMaintainer = false,
            fetchUserNotifications = FetchUserNotificationsUseCaseFake(stubbedNotifications = notifications, shouldThrow = shouldThrow),
            markUserNotificationSeen = MarkUserNotificationSeenUseCaseFake(),
            hideUserNotification = HideUserNotificationUseCaseFake(),
            withdrawUserNotification = WithdrawUserNotificationUseCaseFake(),
            notificationsStore = userStore,
            fetchVisibleAnnouncements = FetchVisibleAnnouncementsUseCase(announcementsStore, AuthProviderFake(creationDate = null)) { announcements },
            announcementsStore = announcementsStore,
        )
        return Setup(sut, announcementsStore)
    }
}
