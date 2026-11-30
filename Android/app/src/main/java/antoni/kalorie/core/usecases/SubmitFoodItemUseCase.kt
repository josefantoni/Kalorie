package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemFormPhoto
import antoni.kalorie.core.models.FoodItemSubmissionDomain
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import java.util.UUID

interface SubmitFoodItemUseCaseProtocol {
    suspend operator fun invoke(
        item: FoodItemDomain,
        nameLanguage: String,
        photo: FoodItemFormPhoto,
        id: String = UUID.randomUUID().toString().uppercase(),
    ): FoodItemSubmissionDomain
}

class SubmitFoodItemUseCase(
    dataProvider: FirestoreDataProviderProtocol,
    authProvider: AuthProviderProtocol,
    uploadFoodPhoto: UploadFoodPhotoUseCaseProtocol,
    deleteFoodPhoto: DeleteFoodPhotoUseCaseProtocol,
) : SubmitFoodItemUseCaseProtocol {

    // MARK: - Properties

    private val writer = FoodItemSubmissionWriter(dataProvider, authProvider, uploadFoodPhoto, deleteFoodPhoto)

    // MARK: - Functions

    override suspend fun invoke(item: FoodItemDomain, nameLanguage: String, photo: FoodItemFormPhoto, id: String): FoodItemSubmissionDomain = writer.write(
        id = id,
        item = item,
        nameLanguage = nameLanguage,
        photo = photo,
        previousPhotoUrl = null,
    )
}
