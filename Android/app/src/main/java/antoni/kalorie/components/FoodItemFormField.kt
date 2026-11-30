package antoni.kalorie.components

import kotlinx.serialization.Serializable

@Serializable
enum class FoodItemFormField {
    NAME,
    MEASURE,
    ENERGY_KJ,
    CALORIES,
    PROTEIN,
    CARBOHYDRATE,
    CARBOHYDRATE_SUGAR,
    FIBER,
    FAT,
    FAT_SATURATED,
    FAT_UNSATURATED,
    SALT,
    ALCOHOL_BY_VOLUME,
    PHOTO,
}
