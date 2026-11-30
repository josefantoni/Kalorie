package antoni.kalorie.core.usecases

import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemFormPhoto
import antoni.kalorie.core.models.FoodItemSubmissionDomain
import antoni.kalorie.core.models.FoodItemSubmissionStatus
import java.time.Instant

data class SubmitFoodItemUseCaseFake(
    val errorToThrow: Exception? = null,
) : SubmitFoodItemUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(item: FoodItemDomain, nameLanguage: String, photo: FoodItemFormPhoto, id: String): FoodItemSubmissionDomain {
        errorToThrow?.let { throw it }
        return FoodItemSubmissionDomain(
            id = id,
            barcode = item.id,
            submittedBy = "test-user-id",
            status = FoodItemSubmissionStatus.PENDING,
            submittedAt = Instant.now(),
            rejectReason = null,
            nameLanguage = nameLanguage,
            item = item,
        )
    }
}
