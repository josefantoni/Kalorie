package antoni.kalorie.features.notifications

class FetchVisibleAnnouncementsUseCaseFake(
    private val stubbedAnnouncements: List<Announcement> = emptyList(),
) : FetchVisibleAnnouncementsUseCaseProtocol {

    // MARK: - Functions

    override fun invoke(): List<Announcement> = stubbedAnnouncements
}
