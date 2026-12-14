package antoni.kalorie.features.moderation

import antoni.kalorie.R
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemFormPhoto
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.models.FoodItemSubmissionDomain
import antoni.kalorie.core.models.FoodItemSubmissionStatus
import antoni.kalorie.core.nutritionlabelrecognition.NutritionLabelReading
import antoni.kalorie.core.usecases.ApproveSubmissionError
import antoni.kalorie.core.usecases.ApproveSubmissionUseCaseFake
import antoni.kalorie.core.usecases.ApproveSubmissionUseCaseProtocol
import antoni.kalorie.core.usecases.CreateFoodItemError
import antoni.kalorie.core.usecases.FoodSearchMode
import antoni.kalorie.core.usecases.RejectSubmissionError
import antoni.kalorie.core.usecases.RejectSubmissionUseCaseFake
import antoni.kalorie.core.usecases.RejectSubmissionUseCaseProtocol
import antoni.kalorie.core.usecases.SearchFoodItemsUseCaseFake
import antoni.kalorie.core.usecases.SearchFoodItemsUseCaseProtocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ModerationReviewViewModelTest {

    @Test
    fun onApproveTapped_preservesTheOriginalSubmissionsDate() = runTest {
        val originalDate = Instant.ofEpochSecond(1_700_000_000)
        val approveSubmission = ApproveSubmissionUseCaseSpy()
        val sut = makeSUT(submission = makeSubmission(date = originalDate), approveSubmission = approveSubmission)

        sut.formInput.value = sut.formInput.value.copy(czName = "Opravený název")
        sut.onApproveTapped()

        assertEquals(originalDate, approveSubmission.receivedItem?.date)
        assertTrue(sut.shouldDismiss.value)
    }

    @Test
    fun onApproveTapped_preservesTheOriginalEnglishName() = runTest {
        val approveSubmission = ApproveSubmissionUseCaseSpy()
        val sut = makeSUT(submission = makeSubmission(engName = "Cottage cheese"), approveSubmission = approveSubmission)

        sut.formInput.value = sut.formInput.value.copy(czName = "Opravený název")
        sut.onApproveTapped()

        assertEquals("Cottage cheese", approveSubmission.receivedItem?.engName)
    }

    @Test
    fun onApproveTapped_withoutBarcode_keepsTheSubmissionsUUIDAsTheItemId() = runTest {
        val submission = makeSubmission(barcode = null)
        val approveSubmission = ApproveSubmissionUseCaseSpy()
        val sut = makeSUT(submission = submission, approveSubmission = approveSubmission)

        sut.onApproveTapped()

        assertEquals(submission.item.id, approveSubmission.receivedItem?.id)
    }

    @Test
    fun onApproveTapped_whileAnApprovalIsInFlight_isIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        val approveSubmission = ApproveSubmissionUseCaseSpy(gate = gate)
        val sut = makeSUT(approveSubmission = approveSubmission)

        val firstTap = launch { sut.onApproveTapped() }
        yield()
        sut.onApproveTapped()
        gate.complete(Unit)
        firstTap.join()

        assertEquals(1, approveSubmission.callCount)
    }

    @Test
    fun onRejectConfirmed_whileARejectionIsInFlight_isIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        val rejectSubmission = RejectSubmissionUseCaseSpy(gate = gate)
        val sut = makeSUT(rejectSubmission = rejectSubmission)
        sut.rejectReason.value = "Wrong calories"

        val firstTap = launch { sut.onRejectConfirmed() }
        yield()
        sut.onRejectConfirmed()
        gate.complete(Unit)
        firstTap.join()

        assertEquals(1, rejectSubmission.callCount)
    }

    @Test
    fun onApproveTapped_whenValidationFails_showsFieldSpecificMessageAndDoesNotDismiss() = runTest {
        val approveSubmission = ApproveSubmissionUseCaseSpy(errorToThrow = CreateFoodItemError.InvalidCalories)
        val sut = makeSUT(approveSubmission = approveSubmission)

        sut.onApproveTapped()

        assertEquals(R.string.addFood_error_invalidCalories, sut.alertItem.value?.titleRes)
        assertFalse(sut.shouldDismiss.value)
    }

    @Test
    fun onApproveTapped_whenBarcodeCollides_showsAlreadyExistsMessage() = runTest {
        val approveSubmission = ApproveSubmissionUseCaseSpy(errorToThrow = CreateFoodItemError.ItemAlreadyExists)
        val sut = makeSUT(approveSubmission = approveSubmission)

        sut.onApproveTapped()

        assertEquals(R.string.moderation_error_alreadyExists, sut.alertItem.value?.titleRes)
        assertFalse(sut.shouldDismiss.value)
    }

    @Test
    fun onApproveTapped_passesTheFormsPhotoSoAMaintainerReplacementIsPublished() = runTest {
        val approveSubmission = ApproveSubmissionUseCaseSpy()
        val sut = makeSUT(approveSubmission = approveSubmission)

        sut.formInput.value = sut.formInput.value.copy(photo = FoodItemFormPhoto.Local(byteArrayOf(1, 2)))
        sut.onApproveTapped()

        assertArrayEquals(byteArrayOf(1, 2), (approveSubmission.receivedPhoto as FoodItemFormPhoto.Local).data)
    }

    @Test
    fun onApproveTapped_whenThePhotoIsMissing_asksForOneAndStaysOpen() = runTest {
        val approveSubmission = ApproveSubmissionUseCaseSpy(errorToThrow = ApproveSubmissionError.PhotoMissing)
        val sut = makeSUT(approveSubmission = approveSubmission)

        sut.onApproveTapped()

        assertEquals(R.string.foodPhoto_error_required, sut.alertItem.value?.titleRes)
        assertFalse("a missing photo is fixed on this screen, so it must not close", sut.shouldDismiss.value)
    }

    @Test
    fun onApproveTapped_whenSubmissionAlreadyResolved_showsMessageAndDismisses() = runTest {
        val approveSubmission = ApproveSubmissionUseCaseSpy(errorToThrow = ApproveSubmissionError.AlreadyResolved)
        val sut = makeSUT(approveSubmission = approveSubmission)

        sut.onApproveTapped()

        assertEquals(R.string.moderation_error_alreadyResolved, sut.alertItem.value?.titleRes)
        assertTrue(sut.shouldDismiss.value)
    }

    @Test
    fun onApproveTapped_whenSubmissionChangedSinceReview_showsMessageAndDismisses() = runTest {
        val approveSubmission = ApproveSubmissionUseCaseSpy(errorToThrow = ApproveSubmissionError.ChangedSinceReview)
        val sut = makeSUT(approveSubmission = approveSubmission)

        sut.onApproveTapped()

        assertEquals(R.string.moderation_error_changedSinceReview, sut.alertItem.value?.titleRes)
        assertTrue(sut.shouldDismiss.value)
    }

    @Test
    fun onRejectConfirmed_whenSubmissionChangedSinceReview_showsMessageAndDismisses() = runTest {
        val rejectSubmission = RejectSubmissionUseCaseFake(errorToThrow = RejectSubmissionError.ChangedSinceReview)
        val sut = makeSUT(rejectSubmission = rejectSubmission)
        sut.rejectReason.value = "Wrong calories"

        sut.onRejectConfirmed()

        assertEquals(R.string.moderation_error_changedSinceReview, sut.alertItem.value?.titleRes)
        assertTrue(sut.shouldDismiss.value)
    }

    @Test
    fun onNutritionLabelRecognized_onSuccess_closesCameraAndMergesWithoutTouchingFilledFields() = runTest {
        val sut = makeSUT()
        sut.isNutritionLabelCameraVisible.value = true
        val originalFat = sut.formInput.value.fat

        sut.onNutritionLabelRecognized(NutritionLabelReading(fat = 999.0, fiber = 1.0), liveBarcode = null)

        assertFalse(sut.isNutritionLabelCameraVisible.value)
        assertEquals(originalFat, sut.formInput.value.fat, 0.0)
        assertEquals(1.0, sut.formInput.value.fiber ?: 0.0, 0.0)
    }

    @Test
    fun onNutritionLabelCameraTapped_opensTheCamera() {
        val sut = makeSUT()

        sut.onNutritionLabelCameraTapped()

        assertTrue(sut.isNutritionLabelCameraVisible.value)
    }

    @Test
    fun onAppear_withBarcode_doesNotSearchForSimilarItems() = runTest {
        val searchFoodItems = SearchFoodItemsUseCaseSpy()
        val sut = makeSUT(submission = makeSubmission(barcode = "12345678"), searchFoodItems = searchFoodItems)

        sut.onAppear()

        assertNull(searchFoodItems.receivedQuery)
        assertFalse(sut.showsSimilarCatalogueItemsSection)
    }

    @Test
    fun onAppear_withoutBarcode_searchesByNameAndPublishesResults() = runTest {
        val match = makeItem(id = "existing", czName = "Tvaroh")
        val searchFoodItems = SearchFoodItemsUseCaseSpy(stubbedItems = listOf(match))
        val sut = makeSUT(submission = makeSubmission(barcode = null), searchFoodItems = searchFoodItems)

        sut.onAppear()

        assertEquals("Tvaroh", searchFoodItems.receivedQuery)
        assertEquals(listOf("existing"), sut.similarCatalogueItems.value.map { it.id })
        assertTrue(sut.showsSimilarCatalogueItemsSection)
        assertTrue(sut.isSimilarCatalogueItemsSectionAvailable.value)
    }

    @Test
    fun onAppear_looksUpSimilarNamesNotATypedQuery() = runTest {
        val searchFoodItems = SearchFoodItemsUseCaseSpy()
        val sut = makeSUT(submission = makeSubmission(barcode = null), searchFoodItems = searchFoodItems)

        sut.onAppear()

        assertEquals("a typed search requires every word of the submitted name, which would hide the duplicates the maintainer is looking for", FoodSearchMode.SIMILAR_NAME, searchFoodItems.receivedMode)
    }

    @Test
    fun onAppear_searchesInTheSubmissionsLanguageNotTheMaintainersDeviceLanguage() = runTest {
        val searchFoodItems = SearchFoodItemsUseCaseSpy()
        val sut = makeSUT(submission = makeSubmission(barcode = null, nameLanguage = "sk"), searchFoodItems = searchFoodItems)

        sut.onAppear()

        assertEquals("a Slovak submission must be compared with the Slovak catalogue names, or a duplicate on a Czech maintainer's device goes unseen", "sk", searchFoodItems.receivedLanguageCode)
    }

    @Test
    fun onAppear_searchesByTheNameInTheSubmissionsOwnLanguage() = runTest {
        val searchFoodItems = SearchFoodItemsUseCaseSpy()
        val submission = makeSubmission(barcode = null, czName = "", skName = "Zemiaky", engName = "", nameLanguage = "sk")
        val sut = makeSUT(submission = submission, searchFoodItems = searchFoodItems)

        sut.onAppear()

        assertEquals("a Slovak submission has no Czech name; searching it would query an empty string and let a duplicate through", "Zemiaky", searchFoodItems.receivedQuery)
    }

    @Test
    fun onAppear_whenSearchFails_marksSectionUnavailableButDoesNotBlockApproval() = runTest {
        val searchFoodItems = SearchFoodItemsUseCaseSpy(shouldThrow = true)
        val approveSubmission = ApproveSubmissionUseCaseSpy()
        val sut = makeSUT(submission = makeSubmission(barcode = null), approveSubmission = approveSubmission, searchFoodItems = searchFoodItems)

        sut.onAppear()
        assertFalse(sut.isSimilarCatalogueItemsSectionAvailable.value)

        sut.onApproveTapped()
        assertNotNull(approveSubmission.receivedItem)
    }

    // MARK: - Helpers

    private fun makeSUT(
        submission: FoodItemSubmissionDomain = makeSubmission(),
        approveSubmission: ApproveSubmissionUseCaseProtocol = ApproveSubmissionUseCaseFake(),
        rejectSubmission: RejectSubmissionUseCaseProtocol = RejectSubmissionUseCaseFake(),
        searchFoodItems: SearchFoodItemsUseCaseProtocol = SearchFoodItemsUseCaseFake(),
    ): ModerationReviewViewModel = ModerationReviewViewModel(
        submission = submission,
        approveSubmission = approveSubmission,
        rejectSubmission = rejectSubmission,
        searchFoodItems = searchFoodItems,
        onResolved = {},
    )

    private fun makeSubmission(id: String = "sub-1", barcode: String? = "12345678", date: Instant = Instant.now(), czName: String = "Tvaroh", skName: String = "Tvaroh", engName: String = "Cottage cheese", nameLanguage: String = "cs"): FoodItemSubmissionDomain = FoodItemSubmissionDomain(
        id = id,
        barcode = barcode,
        submittedBy = "some-user",
        status = FoodItemSubmissionStatus.PENDING,
        submittedAt = Instant.now(),
        rejectReason = null,
        nameLanguage = nameLanguage,
        item = makeItem(id = barcode ?: "9A5E1B2C-8D3F-4A6E-9C1D-7B2A4E5F6C8D", date = date).copy(czName = czName, skName = skName, engName = engName),
    )

    private fun makeItem(id: String = "12345678", czName: String = "Tvaroh", date: Instant = Instant.now()): FoodItemDomain = FoodItemDomain(
        id = id,
        kind = FoodItemKind.CATALOGUE,
        czName = czName,
        skName = czName,
        engName = "Cottage cheese",
        weight = 200.0,
        date = date,
        energyKJ = 335.0,
        caloriesPerHundredGrams = 80.0,
        fat = 0.5,
        fatSaturated = 0.3,
        fatUnsaturatedFattyAcids = 0.2,
        carbohydrate = 4.0,
        carbohydratePureSugar = 3.0,
        fiber = 0.0,
        protein = 13.0,
        salt = 0.1,
    )
}

private class ApproveSubmissionUseCaseSpy(
    private val errorToThrow: Exception? = null,
    private val gate: CompletableDeferred<Unit>? = null,
) : ApproveSubmissionUseCaseProtocol {

    // MARK: - Properties

    var receivedItem: FoodItemDomain? = null
    var receivedPhoto: FoodItemFormPhoto? = null
    var callCount = 0

    // MARK: - Functions

    override suspend fun invoke(submission: FoodItemSubmissionDomain, item: FoodItemDomain, photo: FoodItemFormPhoto) {
        callCount++
        receivedItem = item
        receivedPhoto = photo
        gate?.await()
        errorToThrow?.let { throw it }
    }
}

private class RejectSubmissionUseCaseSpy(
    private val gate: CompletableDeferred<Unit>,
) : RejectSubmissionUseCaseProtocol {

    // MARK: - Properties

    var callCount = 0

    // MARK: - Functions

    override suspend fun invoke(submission: FoodItemSubmissionDomain, reason: String) {
        callCount++
        gate.await()
    }
}

private class SearchFoodItemsUseCaseSpy(
    private val stubbedItems: List<FoodItemDomain> = emptyList(),
    private val shouldThrow: Boolean = false,
) : SearchFoodItemsUseCaseProtocol {

    // MARK: - Properties

    var receivedQuery: String? = null
    var receivedLanguageCode: String? = null
    var receivedMode: FoodSearchMode? = null

    // MARK: - Functions

    override suspend fun invoke(query: String, languageCode: String?, mode: FoodSearchMode): List<FoodItemDomain> {
        receivedQuery = query
        receivedLanguageCode = languageCode
        receivedMode = mode
        if (shouldThrow) throw RuntimeException("search failed")
        return stubbedItems
    }
}
