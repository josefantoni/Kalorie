package antoni.kalorie.features.addfoodsheet

import androidx.lifecycle.SavedStateHandle
import antoni.kalorie.R
import antoni.kalorie.components.FoodItemFormField
import antoni.kalorie.core.foodphoto.PendingPhotoRequest
import antoni.kalorie.core.models.FoodFrequencyEntry
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemFormPhoto
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.models.FoodItemSubmissionDomain
import antoni.kalorie.core.models.FoodItemSubmissionError
import antoni.kalorie.core.models.FoodItemSubmissionStatus
import antoni.kalorie.core.models.FoodNutritionValues
import antoni.kalorie.core.models.MyCreatedMealDomain
import antoni.kalorie.core.models.MyCreatedMealIngredientDomain
import antoni.kalorie.core.models.displayName
import antoni.kalorie.core.nutritionlabelrecognition.NutritionLabelReading
import antoni.kalorie.core.usecases.DeleteMyCreatedMealUseCaseFake
import antoni.kalorie.core.usecases.DeleteMyCreatedMealUseCaseProtocol
import antoni.kalorie.core.usecases.DeleteMySubmissionUseCaseFake
import antoni.kalorie.core.usecases.DeleteMySubmissionUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFavouriteFoodsUseCaseFake
import antoni.kalorie.core.usecases.FetchFavouriteFoodsUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodByBarcodeExternallyUseCaseFake
import antoni.kalorie.core.usecases.FetchFoodByBarcodeExternallyUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodFrequencyUseCaseFake
import antoni.kalorie.core.usecases.FetchFoodFrequencyUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodItemByBarcodeUseCaseFake
import antoni.kalorie.core.usecases.FetchFoodItemByBarcodeUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMyCreatedMealsUseCaseFake
import antoni.kalorie.core.usecases.FetchMyCreatedMealsUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMySubmissionsUseCaseFake
import antoni.kalorie.core.usecases.FetchMySubmissionsUseCaseProtocol
import antoni.kalorie.core.usecases.FoodSearchMode
import antoni.kalorie.core.usecases.RefreshFavouriteFoodUseCaseFake
import antoni.kalorie.core.usecases.RefreshFavouriteFoodUseCaseProtocol
import antoni.kalorie.core.usecases.SearchFoodExternallyUseCaseFake
import antoni.kalorie.core.usecases.SearchFoodExternallyUseCaseProtocol
import antoni.kalorie.core.usecases.SearchFoodItemsUseCaseFake
import antoni.kalorie.core.usecases.SearchFoodItemsUseCaseProtocol
import antoni.kalorie.core.usecases.SubmitFoodItemUseCaseFake
import antoni.kalorie.core.usecases.SubmitFoodItemUseCaseProtocol
import antoni.kalorie.core.usecases.UpdateMySubmissionUseCaseFake
import antoni.kalorie.core.usecases.UpdateMySubmissionUseCaseProtocol
import antoni.kalorie.core.utils.CameraAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import java.time.Instant

private const val DAY = 24 * 60 * 60L

class AddFoodSheetViewModelTest {

    // MARK: - Setup

    @Before
    fun setUpMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDownMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun mode_startsInSearch() {
        assertEquals(AddFoodSheetMode.SEARCH, makeSUT().mode.value)
    }

    @Test
    fun onModeSelected_switchesModeAndClosesTheScanner() {
        val sut = makeSUT(isScannerVisible = true)

        sut.onModeSelected(AddFoodSheetMode.CREATE_MEAL)

        assertEquals(AddFoodSheetMode.CREATE_MEAL, sut.mode.value)
        assertFalse(sut.isScannerVisible.value)
    }

    @Test
    fun displayedResults_hoistsMatchingFavouritesAboveCreatedMealsAndCatalog() = runTest {
        val sut = makeSUT(
            fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "fav", czName = "Ovar"))),
            fetchMyCreatedMeals = FetchMyCreatedMealsUseCaseFake(stubbedMeals = listOf(makeMeal(id = "meal", name = "Ovesná kaše"))),
        )
        sut.onAppear()
        sut.localFoodItems.value = listOf(makeFoodItem(id = "cat", czName = "Ovoce"))
        sut.searchText.value = "ov"

        assertEquals(listOf("fav", "meal", "cat"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_ranksMoreOftenLoggedFoodsFirstAndKeepsUncountedInTheirOrder() = runTest {
        val sut = makeSUT(
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(
                stubbedEntries = mapOf("b" to makeFrequencyEntry(id = "b", count = 2), "c" to makeFrequencyEntry(id = "c", count = 5)),
            ),
        )
        sut.onAppear()
        sut.localFoodItems.value = listOf(
            makeFoodItem(id = "a", czName = "Ovoce A"),
            makeFoodItem(id = "b", czName = "Ovoce B"),
            makeFoodItem(id = "c", czName = "Ovoce C"),
            makeFoodItem(id = "d", czName = "Ovoce D"),
        )
        sut.searchText.value = "ovoce"

        assertEquals(listOf("c", "b", "a", "d"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_withEqualCounts_listsMoreRecentlyLoggedFirst() = runTest {
        val sut = makeSUT(
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(
                stubbedEntries = mapOf(
                    "a" to makeFrequencyEntry(id = "a", count = 3, lastLoggedAt = Instant.ofEpochSecond(100)),
                    "b" to makeFrequencyEntry(id = "b", count = 3, lastLoggedAt = Instant.ofEpochSecond(200)),
                ),
            ),
        )
        sut.onAppear()
        sut.localFoodItems.value = listOf(makeFoodItem(id = "a", czName = "Ovoce A"), makeFoodItem(id = "b", czName = "Ovoce B"))
        sut.searchText.value = "ovoce"

        assertEquals(listOf("b", "a"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_addsFrequentFoodTheCatalogueQueryCutOff() = runTest {
        val sut = makeSUT(
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(
                stubbedEntries = mapOf("cut" to makeFrequencyEntry(id = "cut", czName = "Polotučné mléko", count = 9)),
            ),
        )
        sut.onAppear()
        sut.localFoodItems.value = listOf(makeFoodItem(id = "other", czName = "Mléčný nápoj"))
        sut.searchText.value = "mlék"

        assertEquals(listOf("cut", "other"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_doesNotAddFrequentFoodThatDoesNotMatchTheQuery() = runTest {
        val sut = makeSUT(
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(
                stubbedEntries = mapOf("x" to makeFrequencyEntry(id = "x", czName = "Chléb", count = 9)),
            ),
        )
        sut.onAppear()
        sut.searchText.value = "mlék"

        assertTrue(sut.displayedResults.isEmpty())
    }

    @Test
    fun displayedResults_doesNotAddCreatedMealSnapshotButRanksTheLiveMealByItsCount() = runTest {
        val sut = makeSUT(
            fetchMyCreatedMeals = FetchMyCreatedMealsUseCaseFake(stubbedMeals = listOf(makeMeal(id = "meal", name = "Kaše ovesná"))),
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(
                stubbedEntries = mapOf(
                    "meal" to makeFrequencyEntry(id = "meal", czName = "Stará kaše", kind = FoodItemKind.CREATED_MEAL, count = 4),
                    "deleted" to makeFrequencyEntry(id = "deleted", czName = "Smazaná kaše", kind = FoodItemKind.CREATED_MEAL, count = 8),
                ),
            ),
        )
        sut.onAppear()
        sut.localFoodItems.value = listOf(makeFoodItem(id = "cat", czName = "Kaše"))
        sut.searchText.value = "kaše"

        assertEquals(listOf("meal", "cat"), sut.displayedResults.map { it.id })
        assertEquals("Kaše ovesná", sut.displayedResults.first().displayName)
    }

    @Test
    fun displayedResults_keepsFavouritesAboveMoreOftenLoggedFoodsAndSortsThemByCount() = runTest {
        val sut = makeSUT(
            fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(
                stubbedItems = listOf(makeFoodItem(id = "fav1", czName = "Ovar 1"), makeFoodItem(id = "fav2", czName = "Ovar 2")),
            ),
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(
                stubbedEntries = mapOf("fav2" to makeFrequencyEntry(id = "fav2", count = 1), "cat" to makeFrequencyEntry(id = "cat", count = 50)),
            ),
        )
        sut.onAppear()
        sut.localFoodItems.value = listOf(makeFoodItem(id = "cat", czName = "Ovar 3"))
        sut.searchText.value = "ovar"

        assertEquals(listOf("fav2", "fav1", "cat"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_listsAFoodStartingWithTheQueryAboveAFavouriteThatOnlyContainsIt() = runTest {
        val sut = makeSUT(
            fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "fav", czName = "Polotučné mléko"))),
        )
        sut.onAppear()
        sut.localFoodItems.value = listOf(makeFoodItem(id = "cat", czName = "Mléko kozí"))
        sut.searchText.value = "mléko"

        assertEquals(listOf("cat", "fav"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_doesNotAddAFrequentFoodMatchingOnlyTheLastTypedWord() = runTest {
        val sut = makeSUT(
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(
                stubbedEntries = mapOf("x" to makeFrequencyEntry(id = "x", czName = "Choco Mini Stars Milka", count = 9)),
            ),
        )
        sut.onAppear()
        sut.searchText.value = "kuřecí st"

        assertTrue(sut.displayedResults.isEmpty())
    }

    @Test
    fun displayedResults_amongNamesStartingWithTheQuery_keepsFavouritesFirstThenCounts() = runTest {
        val sut = makeSUT(
            fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(
                stubbedItems = listOf(makeFoodItem(id = "fav1", czName = "Ovar 1"), makeFoodItem(id = "fav2", czName = "Ovar 2")),
            ),
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(
                stubbedEntries = mapOf("fav2" to makeFrequencyEntry(id = "fav2", count = 1), "cat2" to makeFrequencyEntry(id = "cat2", count = 50)),
            ),
        )
        sut.onAppear()
        sut.localFoodItems.value = listOf(
            makeFoodItem(id = "contains", czName = "Pečený ovar"),
            makeFoodItem(id = "cat1", czName = "Ovar 3"),
            makeFoodItem(id = "cat2", czName = "Ovar 4"),
        )
        sut.searchText.value = "ovar"

        assertEquals(listOf("fav2", "fav1", "cat2", "cat1", "contains"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_whenFrequencyFetchFails_keepsTodaysOrder() = runTest {
        val sut = makeSUT(fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(shouldThrow = true))
        sut.onAppear()
        sut.localFoodItems.value = listOf(makeFoodItem(id = "a", czName = "Ovoce A"), makeFoodItem(id = "b", czName = "Ovoce B"))
        sut.searchText.value = "ovoce"

        assertEquals(listOf("a", "b"), sut.displayedResults.map { it.id })
    }

    @Test
    fun onSelectResult_whenFrequencyCandidate_refreshesStaleSnapshotBeforeSelecting() = runTest {
        val stale = makeFoodItem(id = "cut", czName = "Mléko")
        val fresh = makeFoodItem(id = "cut", czName = "Mléko opravené")
        val sut = makeSUT(
            refreshFavouriteFood = RefreshFavouriteFoodUseCaseFake(stubbedItem = fresh),
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(
                stubbedEntries = mapOf("cut" to FoodFrequencyEntry(count = 1, lastLoggedAt = Instant.now(), item = stale)),
            ),
        )
        sut.onAppear()

        sut.onSelectResult(stale)

        assertEquals(fresh, sut.selectedFoodItem.value)
    }

    @Test
    fun onSelectResult_whenExternalFrequencyCandidate_refreshesStaleSnapshotBeforeSelecting() = runTest {
        val stale = makeFoodItem(id = "ext", czName = "Mléko", kind = FoodItemKind.EXTERNAL)
        val fresh = makeFoodItem(id = "ext", czName = "Mléko z katalogu")
        val sut = makeSUT(
            refreshFavouriteFood = RefreshFavouriteFoodUseCaseFake(stubbedItem = fresh),
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(
                stubbedEntries = mapOf("ext" to FoodFrequencyEntry(count = 1, lastLoggedAt = Instant.now(), item = stale)),
            ),
        )
        sut.onAppear()

        sut.onSelectResult(stale)

        assertEquals(fresh, sut.selectedFoodItem.value)
    }

    @Test
    fun onSelectResult_whenFoodCameFromTheCatalogueQuery_selectsItAsIs() = runTest {
        val item = makeFoodItem(id = "cat", czName = "Mléko")
        val sut = makeSUT(
            refreshFavouriteFood = RefreshFavouriteFoodUseCaseFake(stubbedItem = makeFoodItem(id = "cat", czName = "Jiné")),
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(stubbedEntries = mapOf("cat" to makeFrequencyEntry(id = "cat", count = 1))),
        )
        sut.onAppear()
        sut.localFoodItems.value = listOf(item)

        sut.onSelectResult(item)

        assertEquals(item, sut.selectedFoodItem.value)
    }

    @Test
    fun displayedResults_createdMeal_hasCreatedMealKind() = runTest {
        val sut = makeSUT(fetchMyCreatedMeals = FetchMyCreatedMealsUseCaseFake(stubbedMeals = listOf(makeMeal(id = "meal", name = "Ovesná kaše"))))
        sut.onAppear()
        sut.searchText.value = "ov"

        assertEquals(FoodItemKind.CREATED_MEAL, sut.displayedResults.first { it.id == "meal" }.kind)
    }

    @Test
    fun displayedResults_includesMatchingOwnSubmission() = runTest {
        val sut = makeSUT(
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(makeSubmission(barcode = "sub-item", status = FoodItemSubmissionStatus.REJECTED))),
        )
        sut.onAppear()
        sut.searchText.value = "ov"

        assertTrue(sut.displayedResults.map { it.id }.contains("sub-item"))
    }

    @Test
    fun submissionStatus_forMatchingSubmission_returnsItsStatus() = runTest {
        val sut = makeSUT(
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(makeSubmission(barcode = "sub-item", status = FoodItemSubmissionStatus.REJECTED))),
        )
        sut.onAppear()

        assertEquals(FoodItemSubmissionStatus.REJECTED, sut.submissionStatus(makeFoodItem(id = "sub-item")))
        assertNull(sut.submissionStatus(makeFoodItem(id = "other-item")))
    }

    @Test
    fun onSelectRejectedSubmission_prefillsFormAndShowsRejectionReason() = runTest {
        val submission = makeSubmission(id = "sub-1", barcode = "87654321", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong calories")
        val sut = makeSUT(fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(submission)))
        sut.onAppear()

        sut.onSelectRejectedSubmission(makeFoodItem(id = "87654321", czName = "Ovar"))

        assertEquals(AddFoodSheetMode.NEW_ITEM, sut.mode.value)
        assertEquals("87654321", sut.formInput.value.scannedCode)
        assertEquals("Ovar", sut.formInput.value.name)
        assertEquals("Wrong calories", sut.rejectionReasonBeingEdited.value)
        assertTrue("the barcode must be locked while resubmitting, or approving it can orphan entries logged under the old barcode", sut.isEditingSubmission)
        assertTrue("editing a rejected submission must push the review screen directly, skipping the prompt", sut.isReviewPushed.value)
    }

    @Test
    fun onModeSelected_afterClosingRejectedSubmissionEdit_reopensAsFreshFormAndSubmitsNewItem() = runTest {
        val submission = makeSubmission(id = "sub-1", barcode = "sub-item", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong calories")
        val submitFoodItem = SubmitFoodItemUseCaseSpy()
        val updateMySubmission = UpdateMySubmissionUseCaseSpy()
        val sut = makeSUT(
            submitFoodItem = submitFoodItem,
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(submission)),
            updateMySubmission = updateMySubmission,
        )
        sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id = "sub-item", czName = "Ovar"))
        assertEquals(AddFoodSheetMode.NEW_ITEM, sut.mode.value)

        sut.onModeSelected(AddFoodSheetMode.SEARCH)
        assertEquals("closing the form must not leave it silently pointed at the old submission", AddFoodSheetMode.SEARCH, sut.mode.value)
        assertFalse("leaving the new item tab must close a review pushed for the old submission", sut.isReviewPushed.value)

        sut.onModeSelected(AddFoodSheetMode.NEW_ITEM)
        assertEquals(AddFoodSheetMode.NEW_ITEM, sut.mode.value)
        assertNull(sut.rejectionReasonBeingEdited.value)
        assertEquals("", sut.formInput.value.scannedCode)
        assertFalse("a freshly reopened form must allow a barcode again", sut.isEditingSubmission)
        assertFalse("reopening the tab must show the prompt again, not the old review screen", sut.isReviewPushed.value)

        sut.formInput.value = sut.formInput.value.copy(scannedCode = "99999999", nameLanguage = "cs", czName = "Nová položka", weightOfProduct = 100.0, caloriesPerHundredGrams = 50.0)
        sut.onCreateFoodItem()

        assertEquals("a freshly reopened form must submit a new submission", "99999999", submitFoodItem.receivedItem?.id)
        assertNull("it must not silently overwrite the previously edited submission", updateMySubmission.receivedId)
    }

    @Test
    fun onModeSelected_withAlreadyActiveMode_keepsHalfTypedForm() {
        val sut = makeSUT()
        sut.onModeSelected(AddFoodSheetMode.NEW_ITEM)
        sut.formInput.value = sut.formInput.value.copy(nameLanguage = "cs", czName = "Ovar")

        sut.onModeSelected(AddFoodSheetMode.NEW_ITEM)

        assertEquals("re-tapping the active segment must not wipe a half-typed form", "Ovar", sut.formInput.value.name)
    }

    @Test
    fun onSelectSubmission_forRejectedSubmission_opensThatExactSubmissionDespiteDuplicateBarcode() = runTest {
        val rejected = makeSubmission(id = "sub-old", barcode = "shared-barcode", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong calories")
        val pending = makeSubmission(id = "sub-new", barcode = "shared-barcode", status = FoodItemSubmissionStatus.PENDING)
        val sut = makeSUT(fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(pending, rejected)))
        sut.onAppear()

        sut.onSelectSubmission(rejected)

        assertEquals(AddFoodSheetMode.NEW_ITEM, sut.mode.value)
        assertEquals("Wrong calories", sut.rejectionReasonBeingEdited.value)
    }

    @Test
    fun onSelectSubmission_forPendingSubmission_navigatesToFoodItemDespiteDuplicateBarcode() = runTest {
        val rejected = makeSubmission(id = "sub-old", barcode = "shared-barcode", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong calories")
        val pending = makeSubmission(id = "sub-new", barcode = "shared-barcode", status = FoodItemSubmissionStatus.PENDING)
        val sut = makeSUT(fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(pending, rejected)))
        sut.onAppear()

        sut.onSelectSubmission(pending)

        assertTrue(sut.isPushedToQuantityView.value)
        assertEquals(AddFoodSheetMode.SEARCH, sut.mode.value)
    }

    @Test
    fun onCreateFoodItem_withNoEditingSubmission_submitsNewFoodItem() = runTest {
        val submitFoodItem = SubmitFoodItemUseCaseSpy()
        val sut = makeSUT(submitFoodItem = submitFoodItem)
        fillValidForm(sut, scannedCode = "12345678")

        sut.onCreateFoodItem()

        assertEquals("12345678", submitFoodItem.receivedItem?.id)
        assertTrue(sut.isSubmissionConfirmationVisible.value)
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onCreateFoodItem_whenPhotoIsMissing_highlightsThePhotoSlotAndStaysOpen() = runTest {
        val sut = makeSUT(submitFoodItem = SubmitFoodItemUseCaseFake(errorToThrow = FoodItemSubmissionError.PhotoMissing))
        fillValidForm(sut, scannedCode = "12345678")

        sut.onCreateFoodItem()

        assertEquals(R.string.foodPhoto_error_required, sut.alertItem.value?.titleRes)
        assertTrue(sut.recognizedFields.value.contains(FoodItemFormField.PHOTO))
        assertFalse(sut.isSubmissionConfirmationVisible.value)
    }

    @Test
    fun onCreateFoodItem_whenPhotoUploadFails_showsAlertAndStaysOpen() = runTest {
        val sut = makeSUT(submitFoodItem = SubmitFoodItemUseCaseFake(errorToThrow = FoodItemSubmissionError.PhotoUploadFailed))
        fillValidForm(sut, scannedCode = "12345678")

        sut.onCreateFoodItem()

        assertEquals(R.string.foodPhoto_error_uploadFailed, sut.alertItem.value?.titleRes)
        assertFalse(sut.isSubmissionConfirmationVisible.value)
    }

    @Test
    fun onCreateFoodItem_passesTheFormsPhotoToTheUseCase() = runTest {
        val submitFoodItem = SubmitFoodItemUseCaseSpy()
        val sut = makeSUT(submitFoodItem = submitFoodItem)
        fillValidForm(sut, scannedCode = "12345678")
        sut.formInput.value = sut.formInput.value.copy(photo = FoodItemFormPhoto.Local(byteArrayOf(1, 2, 3)))

        sut.onCreateFoodItem()

        assertArrayEquals(byteArrayOf(1, 2, 3), (submitFoodItem.receivedPhoto as FoodItemFormPhoto.Local).data)
    }

    @Test
    fun onCreateFoodItem_whenResubmitting_passesTheRejectedSubmissionsPhotoUrlSoItIsReplaced() = runTest {
        val rejected = makeSubmission(id = "sub-1", barcode = "87654321", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong photo")
        val withPhoto = rejected.copy(item = rejected.item.copy(photoUrl = "https://storage.fake/old.jpg"))
        val updateMySubmission = UpdateMySubmissionUseCaseSpy()
        val sut = makeSUT(
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(withPhoto)),
            updateMySubmission = updateMySubmission,
        )
        sut.onAppear()
        sut.onSelectRejectedSubmission(withPhoto.item)
        sut.formInput.value = sut.formInput.value.copy(
            weightOfProduct = 200.0,
            caloriesPerHundredGrams = 80.0,
            photo = FoodItemFormPhoto.Local(byteArrayOf(9)),
        )

        sut.onCreateFoodItem()

        assertEquals("https://storage.fake/old.jpg", updateMySubmission.receivedPreviousPhotoUrl)
    }

    @Test
    fun onCreateFoodItem_whenResubmittingRejectedSubmission_callsUpdateMySubmission() = runTest {
        val submission = makeSubmission(id = "sub-1", barcode = "87654321", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong calories")
        val updateMySubmission = UpdateMySubmissionUseCaseSpy()
        val sut = makeSUT(
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(submission)),
            updateMySubmission = updateMySubmission,
        )
        sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id = "87654321", czName = "Ovar"))
        sut.formInput.value = sut.formInput.value.copy(weightOfProduct = 200.0, caloriesPerHundredGrams = 80.0)

        sut.onCreateFoodItem()

        assertEquals("sub-1", updateMySubmission.receivedId)
        assertTrue(sut.isSubmissionConfirmationVisible.value)
        assertNull("resolving the resubmission must clear the rejection banner", sut.rejectionReasonBeingEdited.value)
    }

    @Test
    fun onCreateFoodItem_whenEditingSlovakSubmission_sendsTheSubmissionsNameLanguage() = runTest {
        val submission = makeSubmission(id = "sub-1", barcode = "87654321", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong calories", nameLanguage = "sk")
        val updateMySubmission = UpdateMySubmissionUseCaseSpy()
        val sut = makeSUT(
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(submission)),
            updateMySubmission = updateMySubmission,
        )
        sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id = "87654321", czName = "Ovar"))
        sut.formInput.value = sut.formInput.value.copy(weightOfProduct = 200.0, caloriesPerHundredGrams = 80.0)

        sut.onCreateFoodItem()

        assertEquals("an edit must keep the language the submission was written in, not take the device language", "sk", updateMySubmission.receivedNameLanguage)
    }

    @Test
    fun onCreateFoodItem_withNoEditingSubmission_sendsTheFormsNameLanguage() = runTest {
        val submitFoodItem = SubmitFoodItemUseCaseSpy()
        val sut = makeSUT(submitFoodItem = submitFoodItem)
        fillValidForm(sut, scannedCode = "12345678")
        sut.formInput.value = sut.formInput.value.copy(nameLanguage = "sk", czName = "", skName = "Tvaroh")

        sut.onCreateFoodItem()

        assertEquals("sk", submitFoodItem.receivedNameLanguage)
    }

    @Test
    fun onCreateFoodItem_whenBarcodeAlreadyExists_showsAlertAndKeepsFormOpen() = runTest {
        val sut = makeSUT(submitFoodItem = SubmitFoodItemUseCaseFake(errorToThrow = FoodItemSubmissionError.ItemAlreadyExists))
        fillValidForm(sut, scannedCode = "12345678")

        sut.onCreateFoodItem()

        assertEquals(R.string.addFood_error_itemAlreadyExists, sut.alertItem.value?.titleRes)
        assertFalse(sut.isSubmissionConfirmationVisible.value)
    }

    @Test
    fun onCreateFoodItem_withEmptyBarcode_showsConfirmationAndWritesNothingUntilConfirmed() = runTest {
        val submitFoodItem = SubmitFoodItemUseCaseSpy()
        val sut = makeSUT(submitFoodItem = submitFoodItem)
        fillValidForm(sut, scannedCode = "")

        sut.onCreateFoodItem()

        assertTrue("a food with no barcode must be confirmed explicitly before it is submitted", sut.isMissingBarcodeConfirmationVisible.value)
        assertNull("nothing may be written before the user confirms", submitFoodItem.receivedItem)
        assertFalse(sut.isSubmissionConfirmationVisible.value)
    }

    @Test
    fun onMissingBarcodeConfirmed_submitsTheBarcodelessItemAndHidesTheConfirmation() = runTest {
        val submitFoodItem = SubmitFoodItemUseCaseSpy()
        val sut = makeSUT(submitFoodItem = submitFoodItem)
        fillValidForm(sut, scannedCode = "")
        sut.onCreateFoodItem()

        sut.onMissingBarcodeConfirmed()

        assertFalse(sut.isMissingBarcodeConfirmationVisible.value)
        assertEquals("the writer, not the form, assigns the submission's identity when there is no barcode", "", submitFoodItem.receivedItem?.id)
        assertTrue(sut.isSubmissionConfirmationVisible.value)
    }

    @Test
    fun onAddManuallyTapped_resetsFormAndPushesReview() {
        val sut = makeSUT()

        sut.onAddManuallyTapped()

        assertTrue(sut.isReviewPushed.value)
        assertEquals("", sut.formInput.value.scannedCode)
        assertEquals("", sut.formInput.value.name)
    }

    @Test
    fun onBarcodeRescanned_copiesTheCodeIntoTheFormAndClosesTheScanner() {
        val sut = makeSUT()
        sut.isBarcodeRescanVisible.value = true
        sut.rescannedBarcode.value = "8594004428464"

        sut.onBarcodeRescanned()

        assertEquals("8594004428464", sut.formInput.value.scannedCode)
        assertEquals("", sut.rescannedBarcode.value)
        assertFalse(sut.isBarcodeRescanVisible.value)
    }

    @Test
    fun onSubmissionConfirmationDismissed_dismissesSheet() {
        val sut = makeSUT()
        sut.isSubmissionConfirmationVisible.value = true

        sut.onSubmissionConfirmationDismissed()

        assertFalse(sut.isSubmissionConfirmationVisible.value)
        assertTrue(sut.shouldDismiss.value)
    }

    @Test
    fun onDeleteSubmissionRequested_withoutConfirming_deletesNothing() = runTest {
        val deleteMySubmission = DeleteMySubmissionUseCaseSpy()
        val submission = makeSubmission(id = "sub-1", barcode = "sub-item", status = FoodItemSubmissionStatus.PENDING)
        val sut = makeSUT(
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(submission)),
            deleteMySubmission = deleteMySubmission,
        )
        sut.onAppear()

        sut.onDeleteSubmissionRequested(submission)

        assertTrue(sut.isSubmissionDeleteConfirmationVisible.value)
        assertNull(deleteMySubmission.receivedId)
        assertEquals(listOf("sub-1"), sut.mySubmissions.value.map { it.id })
    }

    @Test
    fun onDeleteSubmissionConfirmed_onSuccess_removesEntryAndClearsSubmissionStatus() = runTest {
        val deleteMySubmission = DeleteMySubmissionUseCaseSpy()
        val submission = makeSubmission(id = "sub-1", barcode = "sub-item", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong calories")
        val sut = makeSUT(
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(submission)),
            deleteMySubmission = deleteMySubmission,
        )
        sut.onAppear()
        sut.onDeleteSubmissionRequested(submission)

        sut.onDeleteSubmissionConfirmed()

        assertEquals("sub-1", deleteMySubmission.receivedId)
        assertTrue(sut.mySubmissions.value.isEmpty())
        assertNull(sut.submissionStatus(makeFoodItem(id = "sub-item")))
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onDeleteSubmissionConfirmed_onFailure_restoresEntryAndShowsAlert() = runTest {
        val deleteMySubmission = DeleteMySubmissionUseCaseSpy(errorToThrow = RuntimeException("unknown"))
        val submission = makeSubmission(id = "sub-1", barcode = "sub-item", status = FoodItemSubmissionStatus.PENDING)
        val sut = makeSUT(
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(submission)),
            deleteMySubmission = deleteMySubmission,
        )
        sut.onAppear()
        sut.onDeleteSubmissionRequested(submission)

        sut.onDeleteSubmissionConfirmed()

        assertEquals("sub-1", deleteMySubmission.receivedId)
        assertEquals("a failed withdrawal must restore the entry, not silently drop it", listOf("sub-1"), sut.mySubmissions.value.map { it.id })
        assertEquals(R.string.addFood_error_withdrawSubmissionFailed, sut.alertItem.value?.titleRes)
    }

    @Test
    fun isMyCreatedMeal_returnsTrueOnlyForCreatedMealKind() {
        val sut = makeSUT()

        assertTrue(sut.isMyCreatedMeal(makeFoodItem(kind = FoodItemKind.CREATED_MEAL)))
        assertFalse(sut.isMyCreatedMeal(makeFoodItem(kind = FoodItemKind.CATALOGUE)))
        assertFalse(sut.isMyCreatedMeal(makeFoodItem(kind = FoodItemKind.EXTERNAL)))
    }

    @Test
    fun onDeleteMealConfirmed_removesRowOptimistically() = runTest {
        val sut = makeSUT(
            fetchMyCreatedMeals = FetchMyCreatedMealsUseCaseFake(stubbedMeals = listOf(makeMeal(id = "1", name = "A"), makeMeal(id = "2", name = "B"))),
        )
        sut.onAppear()
        sut.onDeleteMealRequested(sut.myCreatedMeals.value[0])

        sut.onDeleteMealConfirmed()

        assertEquals(listOf("2"), sut.myCreatedMeals.value.map { it.id })
    }

    @Test
    fun onDeleteMealConfirmed_whenDeleteFails_restoresRowAndShowsAlert() = runTest {
        val sut = makeSUT(
            fetchMyCreatedMeals = FetchMyCreatedMealsUseCaseFake(stubbedMeals = listOf(makeMeal(id = "1", name = "A"), makeMeal(id = "2", name = "B"))),
            deleteMyCreatedMeal = DeleteMyCreatedMealUseCaseFake(shouldThrow = true),
        )
        sut.onAppear()
        sut.onDeleteMealRequested(sut.myCreatedMeals.value[0])

        sut.onDeleteMealConfirmed()

        assertEquals("a failed delete must restore the row at its original position", listOf("1", "2"), sut.myCreatedMeals.value.map { it.id })
        assertEquals(R.string.myCreatedMeal_error_deleteFailed, sut.alertItem.value?.titleRes)
    }

    @Test
    fun onDeleteMealConfirmed_withoutAPendingRequest_doesNothing() = runTest {
        val sut = makeSUT(fetchMyCreatedMeals = FetchMyCreatedMealsUseCaseFake(stubbedMeals = listOf(makeMeal(id = "1", name = "A"))))
        sut.onAppear()

        sut.onDeleteMealConfirmed()

        assertEquals(listOf("1"), sut.myCreatedMeals.value.map { it.id })
    }

    @Test
    fun onMyCreatedMealSaved_returnsToSearchWithTheNewMealImmediatelyLoggable() = runTest {
        val sut = makeSUT(
            fetchMyCreatedMeals = FetchMyCreatedMealsUseCaseFake(stubbedMeals = listOf(makeMeal(id = "new-meal", name = "Ovesná kaše"))),
        )
        sut.onModeSelected(AddFoodSheetMode.CREATE_MEAL)

        sut.onMyCreatedMealSaved()

        assertEquals(AddFoodSheetMode.SEARCH, sut.mode.value)
        assertEquals("a meal just composed must be loggable without reopening the sheet", listOf("new-meal"), sut.myCreatedMeals.value.map { it.id })
    }

    @Test
    fun onScannerButtonTapped_makesScannerVisible() {
        val sut = makeSUT()
        sut.onScannerButtonTapped()
        assertTrue(sut.isScannerVisible.value)
        assertEquals(AddFoodSheetMode.SEARCH, sut.mode.value)
    }

    @Test
    fun onScannerButtonTapped_whenScannerAlreadyVisible_keepsScannerVisible() {
        val sut = makeSUT(isScannerVisible = true)
        sut.onScannerButtonTapped()
        assertTrue(sut.isScannerVisible.value)
    }

    @Test
    fun onScenePhaseActive_whenScannerVisibleAndCameraStillAvailable_keepsScannerVisible() {
        val sut = makeSUT(isScannerVisible = true)
        sut.onScenePhaseActive(isCameraAvailable = true)
        assertTrue(sut.isScannerVisible.value)
    }

    @Test
    fun onScenePhaseActive_whenScannerVisibleAndCameraNoLongerAvailable_hidesScannerAndShowsAlert() {
        val sut = makeSUT(isScannerVisible = true)
        sut.onScenePhaseActive(isCameraAvailable = false)
        assertFalse(sut.isScannerVisible.value)
        assertEquals(R.string.addFood_camera_permissionAlert, sut.alertItem.value?.titleRes)
    }

    @Test
    fun onScenePhaseActive_whenScannerNotVisible_doesNothing() {
        val sut = makeSUT(isScannerVisible = false)
        sut.onScenePhaseActive(isCameraAvailable = false)
        assertFalse(sut.isScannerVisible.value)
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onNutritionLabelPromptTapped_opensCamera() {
        val sut = makeSUT()

        sut.onNutritionLabelPromptTapped()

        assertTrue(sut.isNutritionLabelCameraVisible.value)
        assertEquals(CameraAccess.AUTHORIZED, sut.cameraAccess.value)
    }

    @Test
    fun onNutritionLabelCameraAccessDenied_recordsDeniedAndKeepsCameraClosed() {
        val sut = makeSUT()

        sut.onNutritionLabelCameraAccessDenied()

        assertEquals(CameraAccess.DENIED, sut.cameraAccess.value)
        assertFalse(sut.isNutritionLabelCameraVisible.value)
    }

    @Test
    fun onNutritionLabelPromptTapped_afterEditingRejectedSubmission_startsAFreshUneditedItem() = runTest {
        val submission = makeSubmission(id = "sub-1", barcode = "sub-item", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong calories")
        val sut = makeSUT(fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(submission)))
        sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id = "sub-item", czName = "Ovar"))
        assertTrue(sut.isEditingSubmission)

        sut.onNutritionLabelPromptTapped()

        assertFalse(sut.isEditingSubmission)
        assertNull(sut.rejectionReasonBeingEdited.value)
        assertEquals("", sut.formInput.value.scannedCode)
    }

    @Test
    fun onNutritionLabelRecognized_onSuccess_closesCameraAndPushesOnlyAfterDismissed() = runTest {
        val reading = NutritionLabelReading(caloriesPerHundredGrams = 80.0, fat = 12.0, carbohydrate = 55.0, protein = 10.0)
        val sut = makeSUT()
        sut.isNutritionLabelCameraVisible.value = true

        sut.onNutritionLabelRecognized(reading, liveBarcode = null)

        assertFalse(sut.isNutritionLabelCameraVisible.value)
        assertFalse(sut.isReviewPushed.value)

        sut.onNutritionLabelCameraDismissed()

        assertTrue(sut.isReviewPushed.value)
    }

    @Test
    fun onNutritionLabelCameraDismissed_afterAnEmptyReading_doesNotPush() = runTest {
        val sut = makeSUT()
        sut.isNutritionLabelCameraVisible.value = true

        sut.onNutritionLabelRecognized(NutritionLabelReading(), liveBarcode = null)
        sut.onNutritionLabelCameraDismissed()

        assertFalse(sut.isReviewPushed.value)
    }

    @Test
    fun onNutritionLabelRecognized_nothingRecognized_keepsCameraOpenSetsHintAndLeavesFormUntouched() = runTest {
        val sut = makeSUT()
        sut.isNutritionLabelCameraVisible.value = true

        sut.onNutritionLabelRecognized(NutritionLabelReading(), liveBarcode = null)

        assertTrue(sut.isNutritionLabelCameraVisible.value)
        assertEquals(R.string.addFood_nutritionLabel_nothingRecognized, sut.nutritionLabelCameraHintRes.value)
        assertNull(sut.alertItem.value)
        assertEquals("", sut.formInput.value.name)
    }

    @Test
    fun onNutritionLabelRecognized_readingWithOnlyABarcode_isTreatedAsNothingRecognized() = runTest {
        val sut = makeSUT()
        sut.isNutritionLabelCameraVisible.value = true

        sut.onNutritionLabelRecognized(NutritionLabelReading(scannedCode = "12345678"), liveBarcode = null)

        assertTrue(sut.isNutritionLabelCameraVisible.value)
        assertEquals(R.string.addFood_nutritionLabel_nothingRecognized, sut.nutritionLabelCameraHintRes.value)
    }

    @Test
    fun onNutritionLabelRecognized_liveBarcodeFillsScannedCodeWhenReadingHadNone() = runTest {
        val reading = NutritionLabelReading(caloriesPerHundredGrams = 80.0, fat = 12.0, carbohydrate = 55.0, protein = 10.0)
        val sut = makeSUT()

        sut.onNutritionLabelRecognized(reading, liveBarcode = "8594004428464")

        assertEquals("8594004428464", sut.formInput.value.scannedCode)
    }

    @Test
    fun onNutritionLabelRecognized_liveBarcodeDoesNotOverwriteALockedBarcode() = runTest {
        val submission = makeSubmission(id = "sub-1", barcode = "87654321", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong calories")
        val reading = NutritionLabelReading(caloriesPerHundredGrams = 80.0, fat = 12.0, carbohydrate = 55.0, protein = 10.0)
        val sut = makeSUT(
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(submission)),
        )
        sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id = "87654321", czName = "Ovar"))

        sut.onNutritionLabelRecognized(reading, liveBarcode = "8594004428464")

        assertEquals("87654321", sut.formInput.value.scannedCode)
    }

    @Test
    fun onNutritionLabelRecognized_marksTheFilledFieldsAsRecognizedUntilTheyAreEdited() = runTest {
        val reading = NutritionLabelReading(caloriesPerHundredGrams = 80.0, fat = 12.0, carbohydrate = 55.0, protein = 10.0)
        val sut = makeSUT()

        sut.onNutritionLabelRecognized(reading, liveBarcode = null)

        assertTrue(FoodItemFormField.FAT in sut.recognizedFields.value)
        sut.onFormFieldEdited(FoodItemFormField.FAT)
        assertFalse(FoodItemFormField.FAT in sut.recognizedFields.value)
    }

    @Test
    fun onScenePhaseActive_whenCameraPermissionWasRevoked_closesTheNutritionLabelCameraAndRecordsDenied() {
        val sut = makeSUT()
        sut.onNutritionLabelPromptTapped()

        sut.onScenePhaseActive(isCameraAvailable = false)

        assertFalse(sut.isNutritionLabelCameraVisible.value)
        assertEquals(CameraAccess.DENIED, sut.cameraAccess.value)
    }

    @Test
    fun onBarcodeScanned_withEmptyBarcode_doesNothing() = runTest {
        val sut = makeSUT()
        sut.lastScannedBarcode.value = ""
        sut.onBarcodeScanned()
        assertNull(sut.alertItem.value)
        assertFalse(sut.isBarcodeSearchLoading.value)
    }

    @Test
    fun onBarcodeScanned_whenNotFound_showsNotFoundAlert() = runTest {
        val sut = makeSUT()
        sut.lastScannedBarcode.value = "8594004428464"
        sut.onBarcodeScanned()
        assertEquals(R.string.addFood_error_barcodeNotFound, sut.alertItem.value?.titleRes)
    }

    @Test
    fun onBarcodeScanned_whenNotFound_closesScanner() = runTest {
        val sut = makeSUT()
        sut.isScannerVisible.value = true
        sut.lastScannedBarcode.value = "8594004428464"
        sut.onBarcodeScanned()
        assertFalse("a scanner left open would rescan the same code in frame and repeat the lookup", sut.isScannerVisible.value)
    }

    @Test
    fun onBarcodeScanned_whenNotFound_stopsLoadingAndClearsTheScannedCode() = runTest {
        val sut = makeSUT()
        sut.lastScannedBarcode.value = "8594004428464"
        sut.onBarcodeScanned()
        assertFalse(sut.isBarcodeSearchLoading.value)
        assertEquals("the same code must be deliverable again", "", sut.lastScannedBarcode.value)
    }

    @Test
    fun onBarcodeScanned_whenLocalFound_navigatesToQuantityView() = runTest {
        val item = makeFoodItem(id = "8594004428464")
        val sut = makeSUT(fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(stubbedItem = item), isScannerVisible = true)
        sut.lastScannedBarcode.value = "8594004428464"
        sut.onBarcodeScanned()
        assertTrue(sut.isPushedToQuantityView.value)
        assertFalse(sut.isScannerVisible.value)
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onBarcodeScanned_whenExternalFound_navigatesToQuantityView() = runTest {
        val item = makeFoodItem(id = "8594004428464")
        val sut = makeSUT(fetchFoodByBarcodeExternally = FetchFoodByBarcodeExternallyUseCaseFake(stubbedItem = item), isScannerVisible = true)
        sut.lastScannedBarcode.value = "8594004428464"
        sut.onBarcodeScanned()
        assertTrue(sut.isPushedToQuantityView.value)
        assertFalse(sut.isScannerVisible.value)
    }

    @Test
    fun onBarcodeScanned_whenExternalFails_showsLoadFailedAlert() = runTest {
        val sut = makeSUT(fetchFoodByBarcodeExternally = FetchFoodByBarcodeExternallyUseCaseFake(shouldThrow = true))
        sut.lastScannedBarcode.value = "8594004428464"
        sut.onBarcodeScanned()
        assertEquals(R.string.addFood_error_loadFailed, sut.alertItem.value?.titleRes)
    }

    @Test
    fun onBarcodeScanned_whenExternalFails_closesScanner() = runTest {
        val sut = makeSUT(fetchFoodByBarcodeExternally = FetchFoodByBarcodeExternallyUseCaseFake(shouldThrow = true), isScannerVisible = true)
        sut.lastScannedBarcode.value = "8594004428464"
        sut.onBarcodeScanned()
        assertFalse("a scanner left open would rescan the same code in frame and repeat the failing lookup", sut.isScannerVisible.value)
    }

    @Test
    fun onSearchTextChanged_whenLocalSearchFails_localItemsAreEmptyAndNoErrorIsRaised() = runTest {
        val sut = makeSUT(searchFoodItems = SearchFoodItemsUseCaseFake(shouldThrow = true))
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertTrue(sut.localFoodItems.value.isEmpty())
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onSearchTextChanged_whenTheQueryChangesDuringTheDebounce_searchesOnlyTheLatestQuery() = runTest {
        val searchFoodItems = SearchFoodItemsUseCaseSpy()
        val sut = makeSUT(searchFoodItems = searchFoodItems)
        sut.searchText.value = "tv"
        val firstSearch = launch { sut.onSearchTextChanged() }
        yield()
        firstSearch.cancelAndJoin()
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertEquals(listOf("tvaroh"), searchFoodItems.queries)
    }

    @Test
    fun onSearchTextChanged_whenRunAgainForTheSameQuery_keepsExternalResults() = runTest {
        val sut = makeSUT(searchFoodExternally = SearchFoodExternallyUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "beer"))))
        sut.searchText.value = "Beer"
        sut.onSearchTextChanged()
        sut.externalFoodItems.value = listOf(makeFoodItem(id = "beer"), makeFoodItem(id = "marker"))

        sut.onSearchTextChanged()

        assertEquals("returning from the detail restarts the search, and a repeated lookup that fails would wipe results the user already has", listOf("beer", "marker"), sut.externalFoodItems.value.map { it.id })
    }

    @Test
    fun onSearchTextChanged_whenQueryChanges_searchesAgain() = runTest {
        val sut = makeSUT(searchFoodExternally = SearchFoodExternallyUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "beer"))))
        sut.searchText.value = "Beer"
        sut.onSearchTextChanged()
        sut.externalFoodItems.value = emptyList()
        sut.searchText.value = "Beers"

        sut.onSearchTextChanged()

        assertEquals(listOf("beer"), sut.externalFoodItems.value.map { it.id })
    }

    @Test
    fun hasNoSearchResults_whenBothSearchesFinishWithNothing_isTrue() = runTest {
        val sut = makeSUT()
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertTrue(sut.hasNoSearchResults)
    }

    @Test
    fun hasNoSearchResults_whenAQueryTooShortForTheExternalSearchMatchesNothing_isTrue() = runTest {
        val sut = makeSUT()
        sut.searchText.value = "xy"

        sut.onSearchTextChanged()

        assertTrue("a blank list under a short query gives no hint that more letters are needed", sut.hasNoSearchResults)
        assertTrue(sut.isSearchQueryTooShort)
    }

    @Test
    fun isSearchQueryTooShort_atTheExternalSearchMinimum_isFalse() = runTest {
        val sut = makeSUT()
        sut.searchText.value = "xyz"

        assertFalse(sut.isSearchQueryTooShort)
    }

    @Test
    fun hasSearchFailed_whenExternalSearchFails_isTrueAndHasNoSearchResultsStaysFalse() = runTest {
        val sut = makeSUT(searchFoodExternally = SearchFoodExternallyUseCaseFake(shouldThrow = true))
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertTrue("a failed lookup left the screen blank, as if the app had done nothing", sut.hasSearchFailed)
        assertFalse("claiming the food is not in the catalogue would be untrue when the lookup never completed", sut.hasNoSearchResults)
    }

    @Test
    fun hasSearchFailed_whenLocalSearchFails_isTrue() = runTest {
        val sut = makeSUT(searchFoodItems = SearchFoodItemsUseCaseFake(shouldThrow = true))
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertTrue(sut.hasSearchFailed)
    }

    @Test
    fun hasSearchFailed_whenTheQueryChangesAfterAFailure_isFalseUntilTheNewOneFails() = runTest {
        val sut = makeSUT(searchFoodExternally = SearchFoodExternallyUseCaseFake(shouldThrow = true))
        sut.searchText.value = "tvaroh"
        sut.onSearchTextChanged()

        sut.searchText.value = "tvarohy"

        assertFalse(sut.hasSearchFailed)
    }

    @Test
    fun hasSearchFailed_whenAnEarlierFailureIsFollowedByASuccessfulSearch_isFalse() = runTest {
        val sut = makeSUT()
        sut.failedSearchQuery.value = "tvaroh"
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertFalse(sut.hasSearchFailed)
    }

    @Test
    fun hasNoSearchResults_whenExternalSearchFindsSomething_isFalse() = runTest {
        val sut = makeSUT(searchFoodExternally = SearchFoodExternallyUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "beer"))))
        sut.searchText.value = "Beer"

        sut.onSearchTextChanged()

        assertFalse("an empty state above found rows would contradict the list", sut.hasNoSearchResults)
    }

    @Test
    fun hasNoSearchResults_whenQueryChangesAfterAFinishedSearch_isFalseUntilTheNewOneFinishes() = runTest {
        val sut = makeSUT()
        sut.searchText.value = "tvaroh"
        sut.onSearchTextChanged()

        sut.searchText.value = "tvarohy"

        assertFalse("the verdict belongs to the previous query and would flash for the one still being typed", sut.hasNoSearchResults)
    }

    @Test
    fun hasNoSearchResults_whenTextIsCleared_isFalse() = runTest {
        val sut = makeSUT()
        sut.searchText.value = "tvaroh"
        sut.onSearchTextChanged()
        sut.searchText.value = ""

        sut.onSearchTextChanged()

        assertFalse(sut.hasNoSearchResults)
    }

    @Test
    fun hasNoSearchResults_whenRunAgainForTheSameQuery_staysTrue() = runTest {
        val sut = makeSUT()
        sut.searchText.value = "tvaroh"
        sut.onSearchTextChanged()

        sut.onSearchTextChanged()

        assertTrue("returning from the detail restarts the search and must not drop the verdict", sut.hasNoSearchResults)
    }

    @Test
    fun onSearchTextChanged_whenLocalSearchFails_dropsResultsOfThePreviousQuery() = runTest {
        val sut = makeSUT(searchFoodItems = SearchFoodItemsUseCaseFake(shouldThrow = true))
        sut.localFoodItems.value = listOf(makeFoodItem(id = "stale-local"))
        sut.externalFoodItems.value = listOf(makeFoodItem(id = "stale-external"))
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertTrue("stale results would read as results for the query the user typed last", sut.localFoodItems.value.isEmpty())
        assertTrue(sut.externalFoodItems.value.isEmpty())
    }

    @Test
    fun onSearchTextChanged_withResults_publishesThemAsDisplayedResults() = runTest {
        val sut = makeSUT(searchFoodItems = SearchFoodItemsUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "abc"))))
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertEquals(listOf("abc"), sut.displayedResults.map { it.id })
    }

    @Test
    fun onSearchTextChanged_withEmptyText_clearsTheResults() = runTest {
        val sut = makeSUT(searchFoodItems = SearchFoodItemsUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "abc"))))
        sut.searchText.value = "tvaroh"
        sut.onSearchTextChanged()

        sut.searchText.value = ""
        sut.onSearchTextChanged()

        assertTrue(sut.localFoodItems.value.isEmpty())
    }

    @Test
    fun onSelectFoodItem_setsSelectedFoodItemAndNavigates() {
        val sut = makeSUT()

        sut.onSelectFoodItem(makeFoodItem(id = "abc"))

        assertEquals("abc", sut.selectedFoodItem.value?.id)
        assertTrue(sut.isPushedToQuantityView.value)
    }

    @Test
    fun onSelectFoodItem_whenCalledTwice_firstItemWins() {
        val sut = makeSUT()

        sut.onSelectFoodItem(makeFoodItem(id = "A"))
        sut.onSelectFoodItem(makeFoodItem(id = "B"))

        assertEquals("A", sut.selectedFoodItem.value?.id)
        assertTrue(sut.isPushedToQuantityView.value)
    }

    @Test
    fun onSearchTextChanged_whenAlreadyPushedToQuantityView_doesNotSearch() = runTest {
        val sut = makeSUT(searchFoodItems = SearchFoodItemsUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "abc"))))
        sut.onSelectFoodItem(makeFoodItem(id = "A"))
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertFalse(sut.localFoodItems.value.isNotEmpty())
    }

    @Test
    fun onSearchTextChanged_whenExternalSearchFails_externalItemsAreEmptyAndNoErrorIsRaised() = runTest {
        val sut = makeSUT(searchFoodExternally = SearchFoodExternallyUseCaseFake(shouldThrow = true))
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertTrue(sut.externalFoodItems.value.isEmpty())
        assertFalse(sut.isExternalSearchLoading.value)
    }

    @Test
    fun onSearchTextChanged_whenNothingLocalMatchesAndTextHasThreeCharacters_publishesExternalResults() = runTest {
        val sut = makeSUT(searchFoodExternally = SearchFoodExternallyUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "ext"))))
        sut.searchText.value = "tvo"

        sut.onSearchTextChanged()

        assertEquals(listOf("ext"), sut.externalFoodItems.value.map { it.id })
    }

    @Test
    fun onSearchTextChanged_whenTextIsShorterThanThreeCharacters_doesNotSearchExternally() = runTest {
        val sut = makeSUT(searchFoodExternally = SearchFoodExternallyUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "ext"))))
        sut.searchText.value = "tv"

        sut.onSearchTextChanged()

        assertTrue(sut.externalFoodItems.value.isEmpty())
    }

    @Test
    fun onSearchTextChanged_whenALocalResultMatches_doesNotSearchExternally() = runTest {
        val sut = makeSUT(
            searchFoodItems = SearchFoodItemsUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "local"))),
            searchFoodExternally = SearchFoodExternallyUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "ext"))),
        )
        sut.searchText.value = "tvaroh"

        sut.onSearchTextChanged()

        assertTrue("one local match is treated as sufficient, so the network fallback is skipped", sut.externalFoodItems.value.isEmpty())
    }

    @Test
    fun onSearchTextChanged_withEmptyText_clearsExternalResults() = runTest {
        val sut = makeSUT(searchFoodExternally = SearchFoodExternallyUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "ext"))))
        sut.searchText.value = "tvaroh"
        sut.onSearchTextChanged()
        sut.searchText.value = ""

        sut.onSearchTextChanged()

        assertTrue(sut.externalFoodItems.value.isEmpty())
    }

    @Test
    fun onSelectFavouriteFood_whenCatalogueCorrectedItem_selectsAndReplacesWithFreshItem() = runTest {
        val stale = makeFoodItem(id = "fav", czName = "Ovar")
        val corrected = makeFoodItem(id = "fav", czName = "Ovar opravený")
        val sut = makeSUT(
            fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(stale)),
            refreshFavouriteFood = RefreshFavouriteFoodUseCaseFake(stubbedItem = corrected),
        )
        sut.onAppear()

        sut.onSelectFavouriteFood(stale)

        assertEquals(corrected, sut.selectedFoodItem.value)
        assertEquals(listOf(corrected), sut.favouriteFoods.value)
        assertTrue(sut.isPushedToQuantityView.value)
    }

    @Test
    fun visibleRecommendedFoods_withFewerThanFiveFavourites_listsRecommendationsInOrderWithoutTheFavouritedOnes() = runTest {
        val egg = makeFoodItem(id = "egg", czName = "Vejce")
        val oats = makeFoodItem(id = "oats", czName = "Ovesné vločky")
        val banana = makeFoodItem(id = "banana", czName = "Banán")
        val sut = makeSUT(fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(oats), stubbedRecommended = listOf(egg, oats, banana)))

        sut.onAppear()

        assertEquals(listOf("egg", "banana"), sut.visibleRecommendedFoods.map { it.id })
    }

    @Test
    fun visibleRecommendedFoods_withFiveFavourites_isEmpty() = runTest {
        val favourites = (1..5).map { makeFoodItem(id = "fav$it", czName = "Jídlo $it") }
        val sut = makeSUT(
            fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = favourites, stubbedRecommended = listOf(makeFoodItem(id = "egg", czName = "Vejce"))),
        )

        sut.onAppear()

        assertEquals(emptyList<FoodItemDomain>(), sut.visibleRecommendedFoods)
    }

    @Test
    fun visibleRecommendedFoods_whenTheHeartIsRemovedFromARecommendation_bringsItBack() = runTest {
        val egg = makeFoodItem(id = "egg", czName = "Vejce")
        val sut = makeSUT(fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedRecommended = listOf(egg)))
        sut.onAppear()

        sut.onFavouriteChanged(id = "egg", isFavourite = true, item = egg)
        assertEquals(listOf(egg), sut.favouriteFoods.value)
        assertEquals(emptyList<FoodItemDomain>(), sut.visibleRecommendedFoods)

        sut.onFavouriteChanged(id = "egg", isFavourite = false, item = egg)
        assertEquals(emptyList<FoodItemDomain>(), sut.favouriteFoods.value)
        assertEquals(listOf(egg), sut.visibleRecommendedFoods)
    }

    @Test
    fun onSelectFavouriteFood_onARecommendation_replacesItWithTheFreshItem() = runTest {
        val stale = makeFoodItem(id = "egg", czName = "Vejce")
        val corrected = makeFoodItem(id = "egg", czName = "Vejce slepičí")
        val sut = makeSUT(
            fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedRecommended = listOf(stale)),
            refreshFavouriteFood = RefreshFavouriteFoodUseCaseFake(stubbedItem = corrected),
        )
        sut.onAppear()

        sut.onSelectFavouriteFood(stale)

        assertEquals(corrected, sut.selectedFoodItem.value)
        assertEquals(listOf(corrected), sut.visibleRecommendedFoods)
    }

    @Test
    fun onSelectFavouriteFood_whenRefreshFails_stillSelectsTheStoredSnapshot() = runTest {
        val stale = makeFoodItem(id = "fav", czName = "Ovar")
        val sut = makeSUT(refreshFavouriteFood = RefreshFavouriteFoodUseCaseFake(shouldThrow = true))

        sut.onSelectFavouriteFood(stale)

        assertEquals(stale, sut.selectedFoodItem.value)
        assertTrue(sut.isPushedToQuantityView.value)
    }

    @Test
    fun displayedResults_hoistsMatchingFavouritesAboveCatalog() = runTest {
        val sut = makeSUT(fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "fav", czName = "Ovar"))))
        sut.onAppear()
        sut.localFoodItems.value = listOf(makeFoodItem(id = "cat", czName = "Ovoce"))
        sut.searchText.value = "ov"

        assertEquals(listOf("fav", "cat"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_whenAFavouriteIsAlsoACatalogueMatch_listsItOnce() = runTest {
        val favourite = makeFoodItem(id = "fav", czName = "Ovar")
        val sut = makeSUT(fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(favourite)))
        sut.onAppear()
        sut.localFoodItems.value = listOf(makeFoodItem(id = "fav", czName = "Ovar"), makeFoodItem(id = "cat", czName = "Ovoce"))
        sut.searchText.value = "ov"

        assertEquals(listOf("fav", "cat"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_matchesFavouriteWithoutDiacritics() = runTest {
        val sut = makeSUT(fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "fav", czName = "Řepa"))))
        sut.onAppear()
        sut.searchText.value = "repa"

        assertEquals(listOf("fav"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_withSingleLetter_stillListsMatchingFavourite() = runTest {
        val sut = makeSUT(fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "fav", czName = "Ovar"))))
        sut.onAppear()
        sut.searchText.value = "o"

        assertEquals(listOf("fav"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_matchesFavouriteByNonFirstWord() = runTest {
        val sut = makeSUT(fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(makeFoodItem(id = "fav", czName = "Polotučné mléko"))))
        sut.onAppear()
        sut.searchText.value = "mlék"

        assertEquals(listOf("fav"), sut.displayedResults.map { it.id })
    }

    @Test
    fun displayedResults_createdMeal_isMatchedByCzNameOnly() = runTest {
        val sut = makeSUT(fetchMyCreatedMeals = FetchMyCreatedMealsUseCaseFake(stubbedMeals = listOf(makeMeal(id = "meal", name = "Ovesná kaše"))))
        sut.onAppear()

        sut.searchText.value = "ovesna"
        assertEquals(listOf("meal"), sut.displayedResults.map { it.id })
        sut.searchText.value = "kaše"
        assertEquals(listOf("meal"), sut.displayedResults.map { it.id })
        sut.searchText.value = "oats"
        assertTrue(sut.displayedResults.isEmpty())
    }

    @Test
    fun onFavouriteChanged_whenFavourited_putsTheItemFirstAndMarksItFavourite() = runTest {
        val existing = makeFoodItem(id = "old")
        val sut = makeSUT(fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(existing)))
        sut.onAppear()
        val added = makeFoodItem(id = "new")

        sut.onFavouriteChanged(id = "new", isFavourite = true, item = added)

        assertEquals(listOf("new", "old"), sut.favouriteFoods.value.map { it.id })
        assertTrue(sut.isFavourite(added))
    }

    @Test
    fun onFavouriteChanged_whenUnfavourited_removesTheItemAndItsMark() = runTest {
        val existing = makeFoodItem(id = "old")
        val sut = makeSUT(fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(stubbedItems = listOf(existing)))
        sut.onAppear()

        sut.onFavouriteChanged(id = "old", isFavourite = false, item = existing)

        assertTrue(sut.favouriteFoods.value.isEmpty())
        assertFalse(sut.isFavourite(existing))
    }

    @Test
    fun onFoodConsumedSaved_notifiesTheDashboardAndRequestsDismissal() {
        var onFoodSavedCalled = false
        val sut = AddFoodSheetViewModel(
            searchFoodItems = SearchFoodItemsUseCaseFake(),
            submitFoodItem = SubmitFoodItemUseCaseFake(),
            fetchMySubmissions = FetchMySubmissionsUseCaseFake(),
            updateMySubmission = UpdateMySubmissionUseCaseFake(),
            deleteMySubmission = DeleteMySubmissionUseCaseFake(),
            searchFoodExternally = SearchFoodExternallyUseCaseFake(),
            fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(),
            fetchFoodByBarcodeExternally = FetchFoodByBarcodeExternallyUseCaseFake(),
            fetchFavouriteFoods = FetchFavouriteFoodsUseCaseFake(),
            refreshFavouriteFood = RefreshFavouriteFoodUseCaseFake(),
            fetchFoodFrequency = FetchFoodFrequencyUseCaseFake(),
            fetchMyCreatedMeals = FetchMyCreatedMealsUseCaseFake(),
            deleteMyCreatedMeal = DeleteMyCreatedMealUseCaseFake(),
            contributionHintStore = HintVisibilityStoreFake(),
            draftStore = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = null),
            onFoodSaved = { onFoodSavedCalled = true },
        )

        sut.onFoodConsumedSaved()

        assertTrue(onFoodSavedCalled)
        assertTrue(sut.shouldDismiss.value)
    }

    @Test
    fun init_whenNeverHidden_showsContributionHint() {
        val sut = makeSUT(contributionHintStore = HintVisibilityStoreFake(hiddenAt = null))

        assertTrue("a user who never hid the card must be told they can add a food", sut.isContributionHintVisible.value)
    }

    @Test
    fun init_whenHiddenOnceLessThanThreeDaysAgo_hidesContributionHint() {
        val now = Instant.ofEpochSecond(1_800_000_000)
        val store = HintVisibilityStoreFake(hiddenAt = now.minusSeconds(3 * DAY - 60 * 60), hideCount = 1)
        val sut = makeSUT(contributionHintStore = store, now = now)

        assertFalse("a card hidden 2 days 23 h ago must stay hidden, or Hide would be pointless", sut.isContributionHintVisible.value)
    }

    @Test
    fun init_whenHiddenOnceThreeDaysAgo_showsContributionHint() {
        val now = Instant.ofEpochSecond(1_800_000_000)
        val store = HintVisibilityStoreFake(hiddenAt = now.minusSeconds(3 * DAY), hideCount = 1)
        val sut = makeSUT(contributionHintStore = store, now = now)

        assertTrue("the first reminder comes back after 3 days, and the boundary is inclusive", sut.isContributionHintVisible.value)
    }

    @Test
    fun init_whenHiddenTwiceFourDaysAgo_hidesContributionHint() {
        val now = Instant.ofEpochSecond(1_800_000_000)
        val store = HintVisibilityStoreFake(hiddenAt = now.minusSeconds(4 * DAY), hideCount = 2)
        val sut = makeSUT(contributionHintStore = store, now = now)

        assertFalse("each dismissal must push the next reminder further out: the second one waits 5 days", sut.isContributionHintVisible.value)
    }

    @Test
    fun init_whenHiddenTwiceFiveDaysAgo_showsContributionHint() {
        val now = Instant.ofEpochSecond(1_800_000_000)
        val store = HintVisibilityStoreFake(hiddenAt = now.minusSeconds(5 * DAY), hideCount = 2)
        val sut = makeSUT(contributionHintStore = store, now = now)

        assertTrue(sut.isContributionHintVisible.value)
    }

    @Test
    fun init_whenHiddenManyTimes_capsTheIntervalAtThirtyDays() {
        val now = Instant.ofEpochSecond(1_800_000_000)
        val almost = HintVisibilityStoreFake(hiddenAt = now.minusSeconds(29 * DAY), hideCount = 12)
        val enough = HintVisibilityStoreFake(hiddenAt = now.minusSeconds(30 * DAY), hideCount = 12)

        assertFalse(makeSUT(contributionHintStore = almost, now = now).isContributionHintVisible.value)
        assertTrue("a monthly reminder is the intended floor, so the wait never grows past 30 days", makeSUT(contributionHintStore = enough, now = now).isContributionHintVisible.value)
    }

    @Test
    fun init_whenHiddenBeforeTheCountWasStored_treatsItAsTheFirstHide() {
        val now = Instant.ofEpochSecond(1_800_000_000)
        val store = HintVisibilityStoreFake(hiddenAt = now.minusSeconds(3 * DAY), hideCount = 0)
        val sut = makeSUT(contributionHintStore = store, now = now)

        assertTrue("a timestamp without a count must not crash or wait longer than the first interval", sut.isContributionHintVisible.value)
    }

    @Test
    fun onContributionHintHidden_storesNowAndCountsTheHide() {
        val store = HintVisibilityStoreFake(hideCount = 2)
        val now = Instant.ofEpochSecond(1_800_000_000)
        val sut = makeSUT(contributionHintStore = store, now = now)

        sut.onContributionHintHidden()

        assertFalse(sut.isContributionHintVisible.value)
        assertEquals("the timestamp is what makes the card return", now, store.hiddenAt)
        assertEquals("the count is what stretches the wait to the next Fibonacci step", 3, store.hideCount)
    }

    @Test
    fun onContributionHintTapped_switchesToNewItemMode() {
        val sut = makeSUT()

        sut.onContributionHintTapped()

        assertEquals("tapping the card must do exactly what the New item segment does", AddFoodSheetMode.NEW_ITEM, sut.mode.value)
    }

    // MARK: - Helpers

    @Test
    fun restoredSheet_reopensTheModeAndTheFormTypedBeforeTheProcessEnded() = runTest {
        val draftStore = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = null)
        val before = makeSUT(draftStore = draftStore)
        before.onModeSelected(AddFoodSheetMode.NEW_ITEM)
        before.formInput.value = before.formInput.value.copy(scannedCode = "8594001", nameLanguage = "cs", czName = "Tvaroh")

        val after = makeSUT(draftStore = draftStore)

        assertEquals(AddFoodSheetMode.NEW_ITEM, after.mode.value)
        assertEquals("8594001", after.formInput.value.scannedCode)
        assertEquals("Tvaroh", after.formInput.value.name)
    }

    @Test
    fun restoredRejectedEdit_stillReplacesTheOldPhotoAfterRestart_becauseTheSubmissionListIsNotLoadedYet() = runTest {
        val draftStore = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = null)
        val rejected = makeSubmission(id = "sub-1", barcode = "87654321", status = FoodItemSubmissionStatus.REJECTED, rejectReason = "Wrong calories")
            .let { it.copy(item = it.item.withPhotoUrl("https://storage.fake/old.jpg")) }
        val before = makeSUT(draftStore = draftStore, fetchMySubmissions = FetchMySubmissionsUseCaseFake(stubbedSubmissions = listOf(rejected)))
        before.onAppear()
        before.onSelectRejectedSubmission(rejected.item)

        val updateMySubmission = UpdateMySubmissionUseCaseSpy()
        val after = makeSUT(draftStore = draftStore, updateMySubmission = updateMySubmission)
        after.onCreateFoodItem()

        assertEquals("sub-1", updateMySubmission.receivedId)
        assertEquals("https://storage.fake/old.jpg", updateMySubmission.receivedPreviousPhotoUrl)
    }

    @Test
    fun pendingPhotoRequest_isPartOfTheDraftSoARestoredFormCanAcceptItsOwnCameraResult() = runTest {
        val draftStore = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = null)
        val before = makeSUT(draftStore = draftStore)
        before.pendingPhotoRequest.value = PendingPhotoRequest.Camera("/cache/photos/a.jpg")

        val after = makeSUT(draftStore = draftStore)

        assertEquals(PendingPhotoRequest.Camera("/cache/photos/a.jpg"), after.pendingPhotoRequest.value)
    }

    @Test
    fun submissionId_isInTheDraftBeforeTheWriteStarts_soAKillDuringTheWriteKeepsIt() = runTest {
        val draftStore = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = null)
        val submitFoodItem = SubmitFoodItemUseCaseSpy()
        var savedId: String? = null
        submitFoodItem.onInvoke = { savedId = draftStore.load()?.pendingSubmission?.id }
        val sut = makeSUT(submitFoodItem = submitFoodItem, draftStore = draftStore)
        fillValidForm(sut, scannedCode = "8594001021010")

        sut.onCreateFoodItem()

        assertEquals(submitFoodItem.receivedIds.single(), savedId)
    }

    @Test
    fun retryOnARestoredForm_reusesTheSubmissionId_soItCannotBeSubmittedTwice() = runTest {
        val draftStore = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = null)
        val submitFoodItem = SubmitFoodItemUseCaseSpy().apply { errorToThrow = IllegalStateException("interrupted") }
        val before = makeSUT(submitFoodItem = submitFoodItem, draftStore = draftStore)
        fillValidForm(before, scannedCode = "8594001021010")
        before.onCreateFoodItem()
        testScheduler.advanceUntilIdle()
        submitFoodItem.errorToThrow = null

        makeSUT(submitFoodItem = submitFoodItem, draftStore = draftStore).onCreateFoodItem()

        assertEquals(2, submitFoodItem.receivedIds.size)
        assertEquals(submitFoodItem.receivedIds.first(), submitFoodItem.receivedIds.last())
    }

    @Test
    fun retryWithADifferentBarcode_usesANewSubmissionId_becauseTheRulesRefuseABarcodeChange() = runTest {
        val submitFoodItem = SubmitFoodItemUseCaseSpy().apply { errorToThrow = IllegalStateException("interrupted") }
        val sut = makeSUT(submitFoodItem = submitFoodItem)
        fillValidForm(sut, scannedCode = "8594001021010")
        sut.onCreateFoodItem()
        fillValidForm(sut, scannedCode = "8594001021027")

        sut.onCreateFoodItem()

        assertNotEquals(submitFoodItem.receivedIds.first(), submitFoodItem.receivedIds.last())
    }

    @Test
    fun successfulSubmit_dropsTheDraft_soAProcessDeathCannotBringTheSentFormBack() = runTest {
        val draftStore = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = null)
        val sut = makeSUT(draftStore = draftStore)
        fillValidForm(sut, scannedCode = "8594001021010")
        testScheduler.advanceUntilIdle()

        sut.onCreateFoodItem()
        testScheduler.advanceUntilIdle()

        assertTrue(sut.isSubmissionConfirmationVisible.value)
        assertNull(draftStore.load())
    }

    @Test
    fun successfulSubmit_keepsThePhotoFile_becauseADraftSavedBeforeItMayStillBeRestored() = runTest {
        val photos = Files.createTempDirectory("foodFormDraft").toFile()
        val draftStore = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = photos)
        val sut = makeSUT(draftStore = draftStore)
        fillValidForm(sut, scannedCode = "8594001021010")
        sut.formInput.value = sut.formInput.value.copy(photo = FoodItemFormPhoto.Local(byteArrayOf(1)))
        testScheduler.advanceUntilIdle()

        sut.onCreateFoodItem()
        testScheduler.advanceUntilIdle()

        assertEquals(1, photos.listFiles()?.size)
        photos.deleteRecursively()
    }

    @Test
    fun pickedPhoto_thatCannotBeWritten_alertsOnceAndKeepsTheForm_soAFullDiskCannotCrashTheApp() = runTest {
        val notADirectory = java.io.File.createTempFile("foodFormDraft", null)
        val draftStore = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = notADirectory)
        val sut = makeSUT(draftStore = draftStore)

        sut.formInput.value = sut.formInput.value.copy(photo = FoodItemFormPhoto.Local(byteArrayOf(1)))

        assertEquals(R.string.addFood_error_photoDraftSaveFailed, sut.alertItem.value?.titleRes)
        sut.alertItem.value = null

        sut.formInput.value = sut.formInput.value.copy(czName = "Tvaroh")

        assertNull("typing after the failure must not raise the alert again", sut.alertItem.value)
        assertEquals("Tvaroh", draftStore.load()?.form?.czName)
        notADirectory.delete()
    }

    private fun makeSUT(
        searchFoodItems: SearchFoodItemsUseCaseProtocol = SearchFoodItemsUseCaseFake(),
        submitFoodItem: SubmitFoodItemUseCaseProtocol = SubmitFoodItemUseCaseFake(),
        fetchMySubmissions: FetchMySubmissionsUseCaseProtocol = FetchMySubmissionsUseCaseFake(),
        updateMySubmission: UpdateMySubmissionUseCaseProtocol = UpdateMySubmissionUseCaseFake(),
        deleteMySubmission: DeleteMySubmissionUseCaseProtocol = DeleteMySubmissionUseCaseFake(),
        searchFoodExternally: SearchFoodExternallyUseCaseProtocol = SearchFoodExternallyUseCaseFake(),
        fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseProtocol = FetchFoodItemByBarcodeUseCaseFake(),
        fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseProtocol = FetchFoodByBarcodeExternallyUseCaseFake(),
        fetchFavouriteFoods: FetchFavouriteFoodsUseCaseProtocol = FetchFavouriteFoodsUseCaseFake(),
        refreshFavouriteFood: RefreshFavouriteFoodUseCaseProtocol = RefreshFavouriteFoodUseCaseFake(),
        fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseProtocol = FetchMyCreatedMealsUseCaseFake(),
        deleteMyCreatedMeal: DeleteMyCreatedMealUseCaseProtocol = DeleteMyCreatedMealUseCaseFake(),
        fetchFoodFrequency: FetchFoodFrequencyUseCaseProtocol = FetchFoodFrequencyUseCaseFake(),
        contributionHintStore: HintVisibilityStoreProtocol = HintVisibilityStoreFake(),
        draftStore: AddFoodDraftStore = SavedStateAddFoodDraftStore(SavedStateHandle(), photoDirectory = null),
        now: Instant = Instant.ofEpochSecond(1_800_000_000),
        isScannerVisible: Boolean = false,
    ): AddFoodSheetViewModel = AddFoodSheetViewModel(
        searchFoodItems = searchFoodItems,
        submitFoodItem = submitFoodItem,
        fetchMySubmissions = fetchMySubmissions,
        updateMySubmission = updateMySubmission,
        deleteMySubmission = deleteMySubmission,
        searchFoodExternally = searchFoodExternally,
        fetchFoodItemByBarcode = fetchFoodItemByBarcode,
        fetchFoodByBarcodeExternally = fetchFoodByBarcodeExternally,
        fetchFavouriteFoods = fetchFavouriteFoods,
        refreshFavouriteFood = refreshFavouriteFood,
        fetchFoodFrequency = fetchFoodFrequency,
        fetchMyCreatedMeals = fetchMyCreatedMeals,
        deleteMyCreatedMeal = deleteMyCreatedMeal,
        contributionHintStore = contributionHintStore,
        draftStore = draftStore,
        now = { now },
        isScannerVisible = isScannerVisible,
    )

    private fun fillValidForm(sut: AddFoodSheetViewModel, scannedCode: String) {
        sut.formInput.value = sut.formInput.value.copy(
            scannedCode = scannedCode,
            nameLanguage = "cs",
            czName = "Tvaroh",
            weightOfProduct = 200.0,
            caloriesPerHundredGrams = 80.0,
        )
    }

    private fun makeSubmission(
        id: String = "sub-1",
        barcode: String,
        status: FoodItemSubmissionStatus,
        rejectReason: String? = null,
        nameLanguage: String = "cs",
    ): FoodItemSubmissionDomain = FoodItemSubmissionDomain(
        id = id,
        barcode = barcode,
        submittedBy = "test-user",
        status = status,
        submittedAt = Instant.now(),
        rejectReason = rejectReason,
        nameLanguage = nameLanguage,
        item = makeFoodItem(id = barcode, czName = "Ovar"),
    )

    private class SearchFoodItemsUseCaseSpy : SearchFoodItemsUseCaseProtocol {
        val queries = mutableListOf<String>()

        override suspend fun invoke(query: String, languageCode: String?, mode: FoodSearchMode): List<FoodItemDomain> {
            queries += query
            return emptyList()
        }
    }

    private class SubmitFoodItemUseCaseSpy : SubmitFoodItemUseCaseProtocol {
        var receivedItem: FoodItemDomain? = null
        var receivedNameLanguage: String? = null
        var receivedPhoto: FoodItemFormPhoto? = null
        val receivedIds = mutableListOf<String>()
        var errorToThrow: Exception? = null
        var onInvoke: (String) -> Unit = {}

        override suspend fun invoke(item: FoodItemDomain, nameLanguage: String, photo: FoodItemFormPhoto, id: String): FoodItemSubmissionDomain {
            receivedIds.add(id)
            onInvoke(id)
            errorToThrow?.let { throw it }
            receivedItem = item
            receivedNameLanguage = nameLanguage
            receivedPhoto = photo
            return FoodItemSubmissionDomain(
                id = "new-id",
                barcode = item.id,
                submittedBy = "test-user",
                status = FoodItemSubmissionStatus.PENDING,
                submittedAt = Instant.now(),
                rejectReason = null,
                nameLanguage = nameLanguage,
                item = item,
            )
        }
    }

    private class UpdateMySubmissionUseCaseSpy : UpdateMySubmissionUseCaseProtocol {
        var receivedId: String? = null
        var receivedNameLanguage: String? = null
        var receivedPreviousPhotoUrl: String? = null

        override suspend fun invoke(id: String, item: FoodItemDomain, nameLanguage: String, photo: FoodItemFormPhoto, previousPhotoUrl: String?): FoodItemSubmissionDomain {
            receivedId = id
            receivedNameLanguage = nameLanguage
            receivedPreviousPhotoUrl = previousPhotoUrl
            return FoodItemSubmissionDomain(
                id = id,
                barcode = item.id,
                submittedBy = "test-user",
                status = FoodItemSubmissionStatus.PENDING,
                submittedAt = Instant.now(),
                rejectReason = null,
                nameLanguage = nameLanguage,
                item = item,
            )
        }
    }

    private class DeleteMySubmissionUseCaseSpy(private val errorToThrow: Exception? = null) : DeleteMySubmissionUseCaseProtocol {
        var receivedId: String? = null

        override suspend fun invoke(id: String, photoUrl: String?) {
            receivedId = id
            errorToThrow?.let { throw it }
        }
    }

    private fun makeMeal(id: String, name: String): MyCreatedMealDomain = MyCreatedMealDomain(
        id = id,
        name = name,
        ingredients = listOf(
            MyCreatedMealIngredientDomain(
                foodItemId = "12345",
                czName = "Ovesné vločky",
                skName = "Ovesné vločky",
                engName = "Oats",
                grams = 50.0,
                nutrition = FoodNutritionValues(
                    energyKJ = 648.0,
                    caloriesPerHundredGrams = 155.0,
                    fat = 10.0,
                    fatSaturated = 3.0,
                    fatUnsaturatedFattyAcids = 3.0,
                    carbohydrate = 1.0,
                    carbohydratePureSugar = 0.0,
                    fiber = 0.0,
                    protein = 13.0,
                    salt = 0.3,
                ),
            ),
        ),
        createdAt = Instant.now(),
        updatedAt = Instant.now(),
    )

    private fun makeFrequencyEntry(
        id: String,
        czName: String = "Ovoce",
        kind: FoodItemKind = FoodItemKind.CATALOGUE,
        count: Int = 1,
        lastLoggedAt: Instant = Instant.ofEpochSecond(0),
    ): FoodFrequencyEntry = FoodFrequencyEntry(count = count, lastLoggedAt = lastLoggedAt, item = makeFoodItem(id = id, czName = czName, kind = kind))

    private fun makeFoodItem(
        id: String = "12345",
        czName: String = "Ovesné vločky",
        kind: FoodItemKind = FoodItemKind.CATALOGUE,
    ): FoodItemDomain = FoodItemDomain(
        id = id,
        kind = kind,
        czName = czName,
        skName = czName,
        engName = czName,
        weight = 80.0,
        date = Instant.now(),
        energyKJ = 1500.0,
        caloriesPerHundredGrams = 370.0,
        fat = 7.0,
        fatSaturated = 1.0,
        fatUnsaturatedFattyAcids = 6.0,
        carbohydrate = 65.0,
        carbohydratePureSugar = 1.0,
        fiber = 10.0,
        protein = 13.0,
        salt = 0.0,
    )
}
