package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthError
import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.models.FavouriteFoodsDomain
import antoni.kalorie.core.networking.FavouriteFoodDTO
import antoni.kalorie.core.networking.FavouritesDocumentDTO
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import antoni.kalorie.core.networking.loadAsync
import antoni.kalorie.core.utils.Constants

interface FetchFavouriteFoodsUseCaseProtocol {
    suspend operator fun invoke(): FavouriteFoodsDomain
}

class FetchFavouriteFoodsUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) : FetchFavouriteFoodsUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(): FavouriteFoodsDomain {
        val userId = authProvider.userId ?: throw AuthError.NotAuthenticated
        val document: FavouritesDocumentDTO? = dataProvider.loadAsync(
            id = Constants.Firestore.FAVOURITES_DOCUMENT_ID,
            from = Constants.Firestore.stats(userId),
        )
        val entries = document?.decodedEntries()?.values.orEmpty()
        val favourites = entries
            .mapNotNull { entry -> entry.favouritedAt?.let { it to entry } }
            .sortedWith(compareByDescending<Pair<Double, FavouriteFoodDTO>> { it.first }.thenBy { it.second.id })
            .map { it.second.asDomain() }
        val recommended = entries
            .mapNotNull { entry -> entry.recommendedOrder?.let { it to entry } }
            .sortedBy { it.first }
            .map { it.second.asDomain() }
        return FavouriteFoodsDomain(favourites = favourites, recommended = recommended)
    }
}
