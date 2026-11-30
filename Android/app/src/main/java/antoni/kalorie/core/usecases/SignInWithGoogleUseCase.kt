package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.GoogleSignInProviderProtocol
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

interface SignInWithGoogleUseCaseProtocol {
    suspend operator fun invoke()
}

class SignInWithGoogleUseCase(
    private val googleSignInProvider: GoogleSignInProviderProtocol,
    private val linkOrMergeCredential: LinkOrMergeCredentialUseCaseProtocol,
    private val fillEmptyProfile: FillEmptyProfileUseCaseProtocol,
) : SignInWithGoogleUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke() {
        val result = googleSignInProvider.signIn()
        linkOrMergeCredential(result.credential)
        // The account switch disposes the screen that launched the sign in, which cancels this coroutine.
        withContext(NonCancellable) {
            fillEmptyProfile(displayName = result.displayName, email = result.email)
        }
    }
}
