package antoni.kalorie.features.addfoodsheet

import antoni.kalorie.components.FoodItemFormField
import antoni.kalorie.components.FoodPortionDraft
import antoni.kalorie.core.foodphoto.PendingPhotoRequest
import antoni.kalorie.core.models.FoodItemFormPhoto
import antoni.kalorie.core.models.FoodMeasure
import kotlinx.serialization.Serializable

@Serializable
data class AddFoodDraft(
    val mode: AddFoodSheetMode,
    val isReviewPushed: Boolean,
    val recognizedFields: Set<FoodItemFormField>,
    val rejectionReasonBeingEdited: String?,
    val editingSubmissionId: String?,
    val previousPhotoUrl: String?,
    val form: FoodFormDraft,
    val photo: DraftPhoto,
    val pendingPhotoRequest: PendingPhotoRequest?,
    val pendingSubmission: PendingSubmission? = null,
)

@Serializable
data class PendingSubmission(val id: String, val barcode: String, val nameLanguage: String)

@Serializable
data class FoodFormDraft(
    val scannedCode: String,
    val nameLanguage: String,
    val czName: String,
    val skName: String,
    val engName: String,
    val weightOfProduct: Double,
    val energyKJ: Double,
    val caloriesPerHundredGrams: Double,
    val fat: Double,
    val fatSaturated: Double?,
    val fatUnsaturatedFattyAcids: Double,
    val carbohydrate: Double,
    val carbohydratePureSugar: Double,
    val fiber: Double?,
    val protein: Double,
    val salt: Double,
    val portions: List<PortionDraft>,
    val measure: FoodMeasure,
    val alcoholByVolume: Double?,
) {

    // MARK: - Functions

    fun toInput(photo: FoodItemFormPhoto): FoodItemFormInput = FoodItemFormInput(
        scannedCode = scannedCode,
        nameLanguage = nameLanguage,
        czName = czName,
        skName = skName,
        engName = engName,
        weightOfProduct = weightOfProduct,
        energyKJ = energyKJ,
        caloriesPerHundredGrams = caloriesPerHundredGrams,
        fat = fat,
        fatSaturated = fatSaturated,
        fatUnsaturatedFattyAcids = fatUnsaturatedFattyAcids,
        carbohydrate = carbohydrate,
        carbohydratePureSugar = carbohydratePureSugar,
        fiber = fiber,
        protein = protein,
        salt = salt,
        portions = portions.map { FoodPortionDraft(name = it.name, gramsText = it.gramsText) },
        measure = measure,
        alcoholByVolume = alcoholByVolume,
        photo = photo,
    )

    companion object {
        fun from(input: FoodItemFormInput): FoodFormDraft = FoodFormDraft(
            scannedCode = input.scannedCode,
            nameLanguage = input.nameLanguage,
            czName = input.czName,
            skName = input.skName,
            engName = input.engName,
            weightOfProduct = input.weightOfProduct,
            energyKJ = input.energyKJ,
            caloriesPerHundredGrams = input.caloriesPerHundredGrams,
            fat = input.fat,
            fatSaturated = input.fatSaturated,
            fatUnsaturatedFattyAcids = input.fatUnsaturatedFattyAcids,
            carbohydrate = input.carbohydrate,
            carbohydratePureSugar = input.carbohydratePureSugar,
            fiber = input.fiber,
            protein = input.protein,
            salt = input.salt,
            portions = input.portions.map { PortionDraft(name = it.name, gramsText = it.gramsText) },
            measure = input.measure,
            alcoholByVolume = input.alcoholByVolume,
        )
    }
}

@Serializable
data class PortionDraft(val name: String, val gramsText: String)

@Serializable
sealed interface DraftPhoto {

    @Serializable
    data object None : DraftPhoto

    @Serializable
    data class Remote(val url: String) : DraftPhoto

    @Serializable
    data class Local(val path: String) : DraftPhoto
}
