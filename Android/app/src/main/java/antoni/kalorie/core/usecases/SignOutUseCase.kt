package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthCommandProviderProtocol
import antoni.kalorie.core.auth.GoogleSessionProviderProtocol
import antoni.kalorie.core.auth.PendingMergeSnapshotStoreProtocol
import antoni.kalorie.features.onboarding.OnboardingSuppressionStoreProtocol

interface SignOutUseCaseProtocol {
    suspend operator fun invoke()
}

class SignOutUseCase(
    private val authCommandProvider: AuthCommandProviderProtocol,
    private val snapshotStore: PendingMergeSnapshotStoreProtocol,
    private val googleSessionProvider: GoogleSessionProviderProtocol,
    private val onboardingSuppressionStore: OnboardingSuppressionStoreProtocol,
) : SignOutUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke() {
        snapshotStore.delete()
        onboardingSuppressionStore.isSuppressedForAnonymousUser = true
        authCommandProvider.signOut()
        googleSessionProvider.clearSession()
    }
}
