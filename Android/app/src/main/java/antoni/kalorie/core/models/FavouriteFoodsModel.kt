package antoni.kalorie.core.models

data class FavouriteFoodsDomain(
    val favourites: List<FoodItemDomain>,
    val recommended: List<FoodItemDomain>,
)
