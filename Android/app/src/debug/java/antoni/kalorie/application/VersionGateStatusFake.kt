package antoni.kalorie.application

class VersionGateStatusFake(
    private val stubbedIsUpdateRequired: Boolean = false,
) : VersionGateStatus {

    // MARK: - Functions

    override suspend fun waitUntilAnswered(): Boolean = stubbedIsUpdateRequired
}
