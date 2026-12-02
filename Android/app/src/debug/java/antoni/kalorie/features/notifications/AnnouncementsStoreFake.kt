package antoni.kalorie.features.notifications

class AnnouncementsStoreFake(
    override var seenIds: Set<String> = emptySet(),
    override var hiddenIds: Set<String> = emptySet(),
) : AnnouncementsStoreProtocol
