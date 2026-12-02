package antoni.kalorie.features.notifications

import antoni.kalorie.core.auth.AuthProviderProtocol

interface FetchVisibleAnnouncementsUseCaseProtocol {
    operator fun invoke(): List<Announcement>
}

class FetchVisibleAnnouncementsUseCase(
    private val store: AnnouncementsStoreProtocol,
    private val authProvider: AuthProviderProtocol,
    private val announcements: () -> List<Announcement> = { Announcements.all },
) : FetchVisibleAnnouncementsUseCaseProtocol {

    // MARK: - Functions

    override fun invoke(): List<Announcement> {
        val hiddenIds = store.hiddenIds
        val creationDate = authProvider.creationDate
        return announcements().filter { announcement ->
            if (announcement.id in hiddenIds) return@filter false
            creationDate == null || announcement.publishedAt.isAfter(creationDate)
        }
    }
}
