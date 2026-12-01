package antoni.kalorie.core.auth

import com.google.firebase.auth.AuthCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.resume

interface AuthCommandProviderProtocol {
    suspend fun link(credential: AuthCredential)
    suspend fun signIn(credential: AuthCredential)
    suspend fun reauthenticate(credential: AuthCredential)
    fun signOut()
    suspend fun updateDisplayName(name: String)
    suspend fun deleteCurrentUser()
    suspend fun revokeAppleToken(accessToken: String)
}

class AuthCommandProvider(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
) : AuthCommandProviderProtocol {

    // MARK: - Functions

    override suspend fun link(credential: AuthCredential) {
        val user = auth.currentUser ?: throw AuthError.NotAuthenticated
        user.linkWithCredential(credential).await()
    }

    override suspend fun signIn(credential: AuthCredential) {
        auth.signInWithCredential(credential).await()
        awaitTokenListeners()
    }

    override suspend fun reauthenticate(credential: AuthCredential) {
        val user = auth.currentUser ?: throw AuthError.NotAuthenticated
        user.reauthenticate(credential).await()
    }

    override fun signOut() {
        auth.signOut()
    }

    override suspend fun updateDisplayName(name: String) {
        val user = auth.currentUser ?: throw AuthError.NotAuthenticated
        user.updateProfile(userProfileChangeRequest { displayName = name }).await()
    }

    override suspend fun deleteCurrentUser() {
        val user = auth.currentUser ?: throw AuthError.NotAuthenticated
        user.delete().await()
    }

    override suspend fun revokeAppleToken(accessToken: String) {
        auth.revokeAccessToken(accessToken).await()
    }

    // MARK: - Private

    // The sign-in task can resume before Firebase tells Firestore about the new user. A write started in that gap is
    // queued under the previous user, never sent and never completed. Public listeners run after the SDK-internal ones.
    private suspend fun awaitTokenListeners() = suspendCancellableCoroutine { continuation ->
        val listener = object : FirebaseAuth.IdTokenListener {
            override fun onIdTokenChanged(firebaseAuth: FirebaseAuth) {
                firebaseAuth.removeIdTokenListener(this)
                if (continuation.isActive) continuation.resume(Unit)
            }
        }
        continuation.invokeOnCancellation { auth.removeIdTokenListener(listener) }
        auth.addIdTokenListener(listener)
    }
}
