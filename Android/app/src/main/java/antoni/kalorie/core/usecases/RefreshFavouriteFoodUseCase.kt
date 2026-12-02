package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthError
import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.networking.FavouriteFoodDTO
import antoni.kalorie.core.networking.FavouritesDocumentDTO
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import antoni.kalorie.core.networking.FoodItemDTO
import antoni.kalorie.core.networking.loadAsync
import antoni.kalorie.core.networking.setEntriesAsync
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.instantFromEpochSeconds

interface RefreshFavouriteFoodUseCaseProtocol {
    suspend operator fun invoke(item: FoodItemDomain): FoodItemDomain
}

class RefreshFavouriteFoodUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) : RefreshFavouriteFoodUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(item: FoodItemDomain): FoodItemDomain {
        if (item.kind == FoodItemKind.CREATED_MEAL) return item
        val userId = authProvider.userId ?: throw AuthError.NotAuthenticated
        val catalogueDTO: FoodItemDTO? = dataProvider.loadAsync(id = item.id, from = Constants.Firestore.FOOD_ITEMS)
        val fresh = catalogueDTO?.asDomain()
        if (fresh == null || fresh == item) return item
        val collection = Constants.Firestore.stats(userId)
        val documentId = Constants.Firestore.FAVOURITES_DOCUMENT_ID
        val document: FavouritesDocumentDTO? = dataProvider.loadAsync(id = documentId, from = collection)
        val existing = document?.decodedEntries()?.get(item.id) ?: return fresh
        val dto = FavouriteFoodDTO(
            item = fresh,
            favouritedAt = existing.favouritedAt?.let(::instantFromEpochSeconds),
            recommendedOrder = existing.recommendedOrder,
        )
        dataProvider.setEntriesAsync(listOf(dto to item.id), documentId = documentId, inCollection = collection)
        return fresh
    }
}
