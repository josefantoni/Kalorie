package antoni.kalorie.core.usecases

import antoni.kalorie.core.models.FavouriteFoodsDomain
import antoni.kalorie.core.models.FoodItemDomain

data class FetchFavouriteFoodsUseCaseFake(
    val stubbedItems: List<FoodItemDomain> = emptyList(),
    val stubbedRecommended: List<FoodItemDomain> = emptyList(),
    val shouldThrow: Boolean = false,
) : FetchFavouriteFoodsUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(): FavouriteFoodsDomain {
        if (shouldThrow) throw RuntimeException("unknown")
        return FavouriteFoodsDomain(favourites = stubbedItems, recommended = stubbedRecommended)
    }
}
