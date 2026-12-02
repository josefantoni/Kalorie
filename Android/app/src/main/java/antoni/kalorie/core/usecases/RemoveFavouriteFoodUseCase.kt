package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthError
import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.networking.FavouriteFoodDTO
import antoni.kalorie.core.networking.FavouritesDocumentDTO
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import antoni.kalorie.core.networking.loadAsync
import antoni.kalorie.core.networking.setEntriesAsync
import antoni.kalorie.core.utils.Constants

interface RemoveFavouriteFoodUseCaseProtocol {
    suspend operator fun invoke(id: String)
}

class RemoveFavouriteFoodUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) : RemoveFavouriteFoodUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(id: String) {
        val userId = authProvider.userId ?: throw AuthError.NotAuthenticated
        val collection = Constants.Firestore.stats(userId)
        val documentId = Constants.Firestore.FAVOURITES_DOCUMENT_ID
        val document: FavouritesDocumentDTO? = dataProvider.loadAsync(id = documentId, from = collection)
        val existing = document?.decodedEntries()?.get(id) ?: return
        val recommendedOrder = existing.recommendedOrder
        if (recommendedOrder == null) {
            dataProvider.deleteEntriesAsync(ids = listOf(id), documentId = documentId, inCollection = collection)
            return
        }
        val recommendation = FavouriteFoodDTO(item = existing.asDomain(), favouritedAt = null, recommendedOrder = recommendedOrder)
        dataProvider.setEntriesAsync(listOf(recommendation to id), documentId = documentId, inCollection = collection)
    }
}
