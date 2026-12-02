package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthError
import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.networking.FavouriteFoodDTO
import antoni.kalorie.core.networking.FavouritesDocumentDTO
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import antoni.kalorie.core.networking.loadAsync
import antoni.kalorie.core.networking.setEntriesAsync
import antoni.kalorie.core.utils.Constants
import java.time.Instant

interface AddFavouriteFoodUseCaseProtocol {
    suspend operator fun invoke(item: FoodItemDomain)
}

class AddFavouriteFoodUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) : AddFavouriteFoodUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(item: FoodItemDomain) {
        val userId = authProvider.userId ?: throw AuthError.NotAuthenticated
        val collection = Constants.Firestore.stats(userId)
        val document: FavouritesDocumentDTO? = dataProvider.loadAsync(id = Constants.Firestore.FAVOURITES_DOCUMENT_ID, from = collection)
        val dto = FavouriteFoodDTO(
            item = item,
            favouritedAt = Instant.now(),
            recommendedOrder = document?.decodedEntries()?.get(item.id)?.recommendedOrder,
        )
        dataProvider.setEntriesAsync(listOf(dto to item.id), documentId = Constants.Firestore.FAVOURITES_DOCUMENT_ID, inCollection = collection)
    }
}
