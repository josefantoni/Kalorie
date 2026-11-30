package antoni.kalorie.features.foodquantity

import antoni.kalorie.R
import antoni.kalorie.components.FoodPhotoPillState
import antoni.kalorie.components.FoodPortionDraft
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.models.FoodItemReportError
import antoni.kalorie.core.models.FoodNutritionValues
import antoni.kalorie.core.models.FoodPortionDomain
import antoni.kalorie.core.models.MealTypeDomain
import antoni.kalorie.core.models.MyCreatedMealDomain
import antoni.kalorie.core.models.MyCreatedMealIngredientDomain
import antoni.kalorie.core.networking.makeReport
import antoni.kalorie.core.usecases.AddFavouriteFoodUseCaseFake
import antoni.kalorie.core.usecases.AddFavouriteFoodUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodByBarcodeExternallyUseCaseFake
import antoni.kalorie.core.usecases.FetchFoodByBarcodeExternallyUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodItemByBarcodeUseCaseFake
import antoni.kalorie.core.usecases.FetchFoodItemByBarcodeUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodItemPersonalPortionsUseCaseFake
import antoni.kalorie.core.usecases.FetchFoodItemPersonalPortionsUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMealTypesUseCaseFake
import antoni.kalorie.core.usecases.FetchMealTypesUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMyFoodItemReportUseCaseFake
import antoni.kalorie.core.usecases.FetchMyFoodItemReportUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMyPhotoSuggestionUseCaseFake
import antoni.kalorie.core.usecases.FetchMyPhotoSuggestionUseCaseProtocol
import antoni.kalorie.core.usecases.RecordFoodFrequencyUseCaseFake
import antoni.kalorie.core.usecases.RecordFoodFrequencyUseCaseProtocol
import antoni.kalorie.core.usecases.RemoveFavouriteFoodUseCaseFake
import antoni.kalorie.core.usecases.RemoveFavouriteFoodUseCaseProtocol
import antoni.kalorie.core.usecases.SaveFoodConsumedUseCaseFake
import antoni.kalorie.core.usecases.SaveFoodConsumedUseCaseProtocol
import antoni.kalorie.core.usecases.SaveFoodItemPersonalPortionsUseCaseFake
import antoni.kalorie.core.usecases.SaveFoodItemPersonalPortionsUseCaseProtocol
import antoni.kalorie.core.usecases.SubmitFoodItemReportUseCaseFake
import antoni.kalorie.core.usecases.SubmitFoodItemReportUseCaseProtocol
import antoni.kalorie.core.usecases.SubmitPhotoSuggestionUseCaseFake
import antoni.kalorie.core.usecases.SubmitPhotoSuggestionUseCaseProtocol
import antoni.kalorie.core.usecases.UpdateMyCreatedMealUseCaseFake
import antoni.kalorie.core.usecases.UpdateMyCreatedMealUseCaseProtocol
import antoni.kalorie.core.utils.isLoading
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class FoodQuantityViewModelTest {

    @Test
    fun isAlcoholicDrink_withAbvAboveExemptionThreshold_isTrue() {
        val sut = makeSUT(item = makeFoodItem(alcoholByVolume = 4.4))

        assertTrue(sut.isAlcoholicDrink)
    }

    @Test
    fun isAlcoholicDrink_withNullAbv_isFalse() {
        val sut = makeSUT(item = makeFoodItem(alcoholByVolume = null))

        assertFalse(sut.isAlcoholicDrink)
    }

    @Test
    fun isAlcoholicDrink_withNonAlcoholicBeerAbv_isFalse() {
        val sut = makeSUT(item = makeFoodItem(alcoholByVolume = 0.5))

        assertFalse(sut.isAlcoholicDrink)
    }

    @Test
    fun grams_withOneHundredGramUnit_is100() {
        val sut = makeSUT()
        sut.unit.value = FoodQuantityUnit.HundredGrams
        sut.quantity.value = 1.0

        assertEquals(100.0, sut.grams, 0.0)
    }

    @Test
    fun grams_withTwoHundredGrams_is200() {
        val sut = makeSUT()
        sut.unit.value = FoodQuantityUnit.HundredGrams
        sut.quantity.value = 2.0

        assertEquals(200.0, sut.grams, 0.0)
    }

    @Test
    fun grams_withGramsUnit_equalsQuantity() {
        val sut = makeSUT()
        sut.unit.value = FoodQuantityUnit.Grams
        sut.quantity.value = 150.0

        assertEquals(150.0, sut.grams, 0.0)
    }

    @Test
    fun scaledCalories_calculatesFromGrams() {
        val sut = makeSUT(item = makeFoodItem(caloriesPerHundredGrams = 200.0))
        sut.unit.value = FoodQuantityUnit.Grams
        sut.quantity.value = 250.0

        assertEquals(500, sut.scaledCalories)
    }

    @Test
    fun scaledCalories_withOneHundredGramOf200kcalItem_is200() {
        val sut = makeSUT(item = makeFoodItem(caloriesPerHundredGrams = 200.0))
        sut.unit.value = FoodQuantityUnit.HundredGrams
        sut.quantity.value = 1.0

        assertEquals(200, sut.scaledCalories)
    }

    @Test
    fun savesRoundedCalories_whenScalingProducesFraction() {
        val sut = makeSUT(item = makeFoodItem(caloriesPerHundredGrams = 133.0))
        sut.unit.value = FoodQuantityUnit.Grams
        sut.quantity.value = 150.0

        assertEquals(200, sut.scaledCalories)
    }

    @Test
    fun scaledCalories_whenCaloriesPerHundredGramsIsFractional_roundsOnce() {
        val sut = makeSUT(item = makeFoodItem(caloriesPerHundredGrams = 133.6))
        sut.unit.value = FoodQuantityUnit.Grams
        sut.quantity.value = 150.0

        assertEquals(200, sut.scaledCalories)
    }

    @Test
    fun scaledFiber_whenItemsFiberIsUnknown_staysNil() {
        val sut = makeSUT(item = makeFoodItem(fiber = null))

        assertNull(sut.scaledFiber)
    }

    @Test
    fun init_withoutQuantityOrUnit_defaultsToOneHundredGram() {
        val sut = makeSUT()

        assertEquals(1.0, sut.quantity.value, 0.0)
        assertEquals(FoodQuantityUnit.HundredGrams, sut.unit.value)
    }

    @Test
    fun init_withExplicitQuantityAndUnit_usesThemInsteadOfTheDefault() {
        val sut = makeSUT(quantity = 100.0, unit = FoodQuantityUnit.Grams)

        assertEquals(100.0, sut.quantity.value, 0.0)
        assertEquals(FoodQuantityUnit.Grams, sut.unit.value)
    }

    @Test
    fun onUnitSelected_toGrams_convertsQuantity() {
        val sut = makeSUT()
        sut.unit.value = FoodQuantityUnit.HundredGrams
        sut.quantity.value = 2.0

        sut.onUnitSelected(FoodQuantityUnit.Grams)

        assertEquals(200.0, sut.quantity.value, 0.0)
    }

    @Test
    fun onUnitSelected_toHundredGrams_convertsQuantity() {
        val sut = makeSUT()
        sut.unit.value = FoodQuantityUnit.Grams
        sut.quantity.value = 200.0

        sut.onUnitSelected(FoodQuantityUnit.HundredGrams)

        assertEquals(2.0, sut.quantity.value, 0.0)
    }

    @Test
    fun onUnitSelected_toHundredGrams_keepsFraction() {
        val sut = makeSUT()
        sut.unit.value = FoodQuantityUnit.Grams
        sut.quantity.value = 150.0

        sut.onUnitSelected(FoodQuantityUnit.HundredGrams)

        assertEquals(1.5, sut.quantity.value, 0.0)
    }

    @Test
    fun onUnitSelected_toHundredGrams_belowFiftyGrams_doesNotFloorToOne() {
        val sut = makeSUT()
        sut.unit.value = FoodQuantityUnit.Grams
        sut.quantity.value = 30.0

        sut.onUnitSelected(FoodQuantityUnit.HundredGrams)

        assertEquals(0.3, sut.quantity.value, 1e-9)
    }

    @Test
    fun onUnitSelected_toHundredGramsAndBack_roundTripsExactly() {
        val sut = makeSUT()
        sut.unit.value = FoodQuantityUnit.Grams
        sut.quantity.value = 150.0

        sut.onUnitSelected(FoodQuantityUnit.HundredGrams)
        sut.onUnitSelected(FoodQuantityUnit.Grams)

        assertEquals(150.0, sut.quantity.value, 0.0)
    }

    @Test
    fun onUnitSelected_setsUnit() {
        val sut = makeSUT()
        val portion = FoodPortionDomain(name = "1 balení", grams = 250.0)

        sut.onUnitSelected(FoodQuantityUnit.Portion(portion))

        assertEquals(FoodQuantityUnit.Portion(portion), sut.unit.value)
    }

    @Test
    fun onUnitSelected_toPortion_resetsQuantityToOne() {
        val sut = makeSUT()
        sut.quantity.value = 100.0

        sut.onUnitSelected(FoodQuantityUnit.Portion(FoodPortionDomain(name = "1 balení", grams = 33.0)))

        assertEquals(1.0, sut.quantity.value, 0.0)
    }

    @Test
    fun onUnitSelected_toPortion_afterAGramQuantity_countsExactlyOnePortionInGrams() {
        val sut = makeSUT()
        sut.quantity.value = 100.0

        sut.onUnitSelected(FoodQuantityUnit.Portion(FoodPortionDomain(name = "1 balení", grams = 33.0)))

        assertEquals("picking a portion must log one portion, not the typed amount of them", 33.0, sut.grams, 0.0)
    }

    @Test
    fun onUnitSelected_fromPortionBackToGrams_keepsTheGramsOfThePortion() {
        val sut = makeSUT()
        sut.onUnitSelected(FoodQuantityUnit.Portion(FoodPortionDomain(name = "1 balení", grams = 33.0)))

        sut.onUnitSelected(FoodQuantityUnit.Grams)

        assertEquals(33.0, sut.quantity.value, 0.0)
    }

    @Test
    fun onConfirm_withZeroQuantity_showsInvalidQuantityAlert() = runTest {
        val sut = makeSUT()
        sut.quantity.value = 0.0

        sut.onConfirm()

        assertEquals(R.string.foodQuantity_error_invalidQuantity, sut.alertItem.value?.titleRes)
    }

    @Test
    fun onConfirm_whenSaveSucceeds_callsOnSaved() = runTest {
        var onSavedCalled = false
        val sut = makeSUT(onSaved = { onSavedCalled = true })

        sut.onConfirm()

        assertTrue(onSavedCalled)
    }

    @Test
    fun onConfirm_whenSaveSucceeds_setsLoadedState() = runTest {
        val sut = makeSUT()

        sut.onConfirm()

        assertFalse(sut.state.value.isLoading)
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onConfirm_whenSaveFails_showsAlert() = runTest {
        val sut = makeSUT(saveFoodConsumed = SaveFoodConsumedUseCaseFake(shouldThrow = true))

        sut.onConfirm()

        assertNotNull(sut.alertItem.value)
    }

    @Test
    fun onConfirm_afterSaving_recordsTheLoggedFoodInTheFrequencyCounts() = runTest {
        val spy = RecordFoodFrequencyUseCaseSpy()
        val item = makeFoodItem()
        val sut = makeSUT(item = item, recordFoodFrequency = spy)

        sut.onConfirm()

        assertEquals(listOf(item), spy.recordedItems)
    }

    @Test
    fun onConfirm_whenSavingFails_doesNotRecordFrequency() = runTest {
        val spy = RecordFoodFrequencyUseCaseSpy()
        val sut = makeSUT(saveFoodConsumed = SaveFoodConsumedUseCaseFake(shouldThrow = true), recordFoodFrequency = spy)

        sut.onConfirm()

        assertTrue(spy.recordedItems.isEmpty())
    }

    @Test
    fun onConfirm_doesNotWaitForTheFrequencyWriteBeforeClosing() = runTest {
        var onSavedCalled = false
        val sut = makeSUT(
            recordFoodFrequency = RecordFoodFrequencyUseCaseNeverFinishing(),
            applicationScope = backgroundScope,
            onSaved = { onSavedCalled = true },
        )

        sut.onConfirm()

        assertTrue("the log is already saved, a slow statistics write must not keep the screen open", onSavedCalled)
    }

    @Test
    fun onConfirm_whenRecordingFrequencyFails_stillCompletesWithoutAlert() = runTest {
        var onSavedCalled = false
        val sut = makeSUT(recordFoodFrequency = RecordFoodFrequencyUseCaseFake(shouldThrow = true), onSaved = { onSavedCalled = true })

        sut.onConfirm()

        assertTrue("a failed frequency write must never block a successfully saved log", onSavedCalled)
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onConfirm_whenSaveFails_doesNotCallOnSaved() = runTest {
        var onSavedCalled = false
        val sut = makeSUT(saveFoodConsumed = SaveFoodConsumedUseCaseFake(shouldThrow = true), onSaved = { onSavedCalled = true })

        sut.onConfirm()

        assertFalse(onSavedCalled)
    }

    @Test
    fun onConfirm_usesFreshlyFetchedMealTypesInsteadOfStaleSnapshot() = runTest {
        val loggedAt = makeDate(hour = 12)
        val staleMealTypes = listOf(makeMealType(id = "breakfast", hour = 6, endHour = 10))
        val freshMealTypes = listOf(makeMealType(id = "lunch", hour = 11, endHour = 14))
        val spy = SaveFoodConsumedUseCaseSpy()
        val sut = makeSUT(
            saveFoodConsumed = spy,
            fetchMealTypes = FetchMealTypesUseCaseFake(stubbedTypes = freshMealTypes),
            selectedDate = loggedAt,
            mealTypes = staleMealTypes,
        )

        sut.onConfirm()

        assertEquals(
            "onConfirm must resolve the meal-type pin against meal types fetched at save time, not the list captured when the sheet was opened",
            "lunch",
            spy.capturedMealTypeId,
        )
    }

    @Test
    fun onConfirm_whenMealTypesRefetchFails_fallsBackToOriginalSnapshot() = runTest {
        val loggedAt = makeDate(hour = 8)
        val originalMealTypes = listOf(makeMealType(id = "breakfast", hour = 6, endHour = 10))
        val spy = SaveFoodConsumedUseCaseSpy()
        val sut = makeSUT(
            saveFoodConsumed = spy,
            fetchMealTypes = FetchMealTypesUseCaseFake(shouldThrow = true),
            selectedDate = loggedAt,
            mealTypes = originalMealTypes,
        )

        sut.onConfirm()

        assertEquals(
            "a failed refetch must fall back to the snapshot captured when the sheet was opened, not discard it",
            "breakfast",
            spy.capturedMealTypeId,
        )
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onConfirm_whenUserPickedAMealType_usesThatInsteadOfTheTimeBasedDefault() = runTest {
        val loggedAt = makeDate(hour = 12)
        val mealTypes = listOf(
            makeMealType(id = "lunch", hour = 11, endHour = 14),
            makeMealType(id = "dinner", hour = 18, endHour = 21),
        )
        val spy = SaveFoodConsumedUseCaseSpy()
        val sut = makeSUT(
            saveFoodConsumed = spy,
            fetchMealTypes = FetchMealTypesUseCaseFake(stubbedTypes = mealTypes),
            selectedDate = loggedAt,
            mealTypes = mealTypes,
        )
        sut.onMealTypeSelected("dinner")

        sut.onConfirm()

        assertEquals("an explicit pick overrides the time-of-day default, mirroring the edit screen's picker", "dinner", spy.capturedMealTypeId)
    }

    @Test
    fun onConfirm_whenPickedMealTypeNoLongerExistsAfterRefetch_showsAlertAndDoesNotSave() = runTest {
        val mealTypes = listOf(makeMealType(id = "lunch", hour = 11, endHour = 14))
        val spy = SaveFoodConsumedUseCaseSpy()
        val sut = makeSUT(
            saveFoodConsumed = spy,
            fetchMealTypes = FetchMealTypesUseCaseFake(stubbedTypes = emptyList()),
            mealTypes = mealTypes,
        )
        sut.onMealTypeSelected("lunch")

        sut.onConfirm()

        assertFalse("a pin to a meal type deleted since the sheet opened must not be silently written", spy.wasCalled)
        assertEquals(R.string.common_error_unknown, sut.alertItem.value?.titleRes)
    }

    @Test
    fun init_preselectsTheMealTypeResolvedFromTimeOfDay() {
        val sut = makeSUT(selectedDate = makeDate(hour = 12), mealTypes = listOf(makeMealType(id = "lunch", hour = 11, endHour = 14)))

        assertEquals("lunch", sut.selectedMealTypeId.value)
    }

    @Test
    fun init_whenNoWindowMatches_preselectsNoMealType() {
        val sut = makeSUT(selectedDate = makeDate(hour = 3), mealTypes = listOf(makeMealType(id = "breakfast", hour = 6, endHour = 10)))

        assertNull(sut.selectedMealTypeId.value)
    }

    @Test
    fun photoPill_beforeTheCatalogueFetchCompletes_isHiddenNotEmpty() {
        val sut = makeSUT(item = makeFoodItem(kind = FoodItemKind.CATALOGUE))

        assertEquals("an empty pill flashing before the fetch would invite a photo for an item that may already have one", FoodPhotoPillState.Hidden, sut.photoPillState.value)
    }

    @Test
    fun photoPill_whenTheSnapshotHasNoPhotoButTheCatalogueItemDoes_endsInPhotoNotEmpty() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.CATALOGUE),
            fetchMyPhotoSuggestion = FetchMyPhotoSuggestionUseCaseFake(hasSuggestion = false),
            fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(stubbedItem = makeFoodItem(photoUrl = "https://example.com/catalogue.jpg")),
        )

        sut.onAppear()

        assertEquals(FoodPhotoPillState.Photo("https://example.com/catalogue.jpg"), sut.photoPillState.value)
    }

    @Test
    fun photoPill_whenTheCatalogueItemHasNoPhoto_isEmpty() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.CATALOGUE),
            fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(stubbedItem = makeFoodItem()),
        )

        sut.onAppear()

        assertEquals(FoodPhotoPillState.Empty, sut.photoPillState.value)
    }

    @Test
    fun photoPill_whenIAlreadySuggestedAPhoto_isAwaitingApproval() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.CATALOGUE),
            fetchMyPhotoSuggestion = FetchMyPhotoSuggestionUseCaseFake(hasSuggestion = true),
            fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(stubbedItem = makeFoodItem()),
        )

        sut.onAppear()

        assertEquals(FoodPhotoPillState.AwaitingApproval, sut.photoPillState.value)
    }

    @Test
    fun photoPill_whenTheSuggestionReadFails_isHidden() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.CATALOGUE),
            fetchMyPhotoSuggestion = FetchMyPhotoSuggestionUseCaseFake(errorToThrow = RuntimeException("offline")),
            fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(stubbedItem = makeFoodItem()),
        )

        sut.onAppear()

        assertEquals(FoodPhotoPillState.Hidden, sut.photoPillState.value)
    }

    @Test
    fun photoPill_forAnExternalItemWithoutPhoto_neverOffersASuggestion() = runTest {
        val sut = makeSUT(item = makeFoodItem(kind = FoodItemKind.EXTERNAL))

        sut.onAppear()

        assertEquals(FoodPhotoPillState.Hidden, sut.photoPillState.value)
    }

    @Test
    fun onPhotoSent_onSuccess_movesToAwaitingApproval() = runTest {
        val sut = makeSUT(item = makeFoodItem(kind = FoodItemKind.CATALOGUE))

        sut.onPhotoSent(byteArrayOf(1))

        assertEquals(FoodPhotoPillState.AwaitingApproval, sut.photoPillState.value)
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onPhotoSent_whenCancelledWhileSending_stillCompletesAndMovesToAwaitingApproval() = runTest {
        val submit = SlowSubmitPhotoSuggestionUseCase()
        val sut = makeSUT(item = makeFoodItem(kind = FoodItemKind.CATALOGUE), submitPhotoSuggestion = submit)

        val job = launch { sut.onPhotoSent(byteArrayOf(1)) }
        yield()
        job.cancel()
        advanceUntilIdle()

        assertTrue("leaving the screen must not silently drop a photo the user believes was sent", submit.completed)
        assertEquals(FoodPhotoPillState.AwaitingApproval, sut.photoPillState.value)
    }

    @Test
    fun onPhotoSent_onFailure_staysWhereItWasAndAlerts() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.CATALOGUE),
            submitPhotoSuggestion = SubmitPhotoSuggestionUseCaseFake(errorToThrow = RuntimeException("timed out")),
            fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(stubbedItem = makeFoodItem()),
        )
        sut.onAppear()

        sut.onPhotoSent(byteArrayOf(1))

        assertEquals(FoodPhotoPillState.Empty, sut.photoPillState.value)
        assertNotNull(sut.alertItem.value)
    }

    @Test
    fun onAppear_whenTheItemAlreadyHasAPhoto_keepsItWithoutFetching() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(photoUrl = "https://example.com/own.jpg"),
            fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(stubbedItem = makeFoodItem(photoUrl = "https://example.com/other.jpg")),
        )

        assertEquals("a search result already carries its photo, so it must show before any request", FoodPhotoPillState.Photo("https://example.com/own.jpg"), sut.photoPillState.value)
        sut.onAppear()

        assertEquals(FoodPhotoPillState.Photo("https://example.com/own.jpg"), sut.photoPillState.value)
    }

    @Test
    fun onAppear_whenACatalogueSnapshotHasNoPhoto_loadsItFromTheCatalogue() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.CATALOGUE),
            fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(stubbedItem = makeFoodItem(photoUrl = "https://example.com/catalogue.jpg")),
        )

        sut.onAppear()

        assertEquals("favourites and frequent foods are snapshots that never stored a photo", FoodPhotoPillState.Photo("https://example.com/catalogue.jpg"), sut.photoPillState.value)
    }

    @Test
    fun onAppear_calledAgain_doesNotLookUpThePhotoTwice() = runTest {
        val lookup = CountingFetchFoodItemByBarcode(item = makeFoodItem(photoUrl = "https://example.com/catalogue.jpg"))
        val sut = makeSUT(item = makeFoodItem(kind = FoodItemKind.CATALOGUE), fetchFoodItemByBarcode = lookup)

        sut.onAppear()
        sut.onAppear()

        assertEquals("the screen reappears after every pushed child, which must not cost a read each time", 1, lookup.callCount)
        assertEquals(FoodPhotoPillState.Photo("https://example.com/catalogue.jpg"), sut.photoPillState.value)
    }

    @Test
    fun onAppear_afterAFailedLookup_triesAgain() = runTest {
        val lookup = CountingFetchFoodItemByBarcode(item = null, error = RuntimeException("timed out"))
        val sut = makeSUT(item = makeFoodItem(kind = FoodItemKind.CATALOGUE), fetchFoodItemByBarcode = lookup)

        sut.onAppear()
        sut.onAppear()

        assertEquals(2, lookup.callCount)
    }

    @Test
    fun onAppear_whenAnExternalSnapshotHasNoPhoto_loadsItFromOpenFoodFacts() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.EXTERNAL),
            fetchFoodByBarcodeExternally = FetchFoodByBarcodeExternallyUseCaseFake(
                stubbedItem = makeFoodItem(kind = FoodItemKind.EXTERNAL, photoUrl = "https://images.openfoodfacts.org/front.jpg"),
            ),
        )

        sut.onAppear()

        assertEquals(FoodPhotoPillState.Photo("https://images.openfoodfacts.org/front.jpg"), sut.photoPillState.value)
    }

    @Test
    fun onAppear_whenTheLookupFails_showsNoPhotoInsteadOfAnError() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.EXTERNAL),
            fetchFoodByBarcodeExternally = FetchFoodByBarcodeExternallyUseCaseFake(shouldThrow = true),
        )

        sut.onAppear()

        assertEquals(FoodPhotoPillState.Hidden, sut.photoPillState.value)
        assertNull("a missing photo must be invisible, never an alert", sut.alertItem.value)
    }

    @Test
    fun onAppear_forACreatedMeal_neverLooksUpAPhoto() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.CREATED_MEAL),
            fetchFoodItemByBarcode = FetchFoodItemByBarcodeUseCaseFake(stubbedItem = makeFoodItem(photoUrl = "https://example.com/x.jpg")),
        )

        sut.onAppear()

        assertEquals(FoodPhotoPillState.Hidden, sut.photoPillState.value)
    }

    @Test
    fun onAppear_whenSelectedDateIsEarlierToday_refreshesItToNowAndUpdatesTheMealTypeDefault() = runTest {
        val staleTime = ZonedDateTime.now().truncatedTo(ChronoUnit.DAYS).toInstant()
        val spy = SaveFoodConsumedUseCaseSpy()
        val sut = makeSUT(saveFoodConsumed = spy, selectedDate = staleTime)

        sut.onAppear()
        sut.onConfirm()

        val capturedDate = spy.capturedDate
        assertTrue(
            "the quantity screen must stamp a same-day entry with the time it was actually opened, not a snapshot taken hours earlier by the Dashboard — otherwise it keeps landing in whatever meal window was current back then",
            capturedDate != null && Duration.between(capturedDate, Instant.now()).abs().seconds < 5,
        )
    }

    @Test
    fun onAppear_whenUserAlreadyPickedAMealType_doesNotOverrideItWhileRefreshingTheDate() = runTest {
        val staleTime = ZonedDateTime.now().truncatedTo(ChronoUnit.DAYS).toInstant()
        val sut = makeSUT(selectedDate = staleTime, mealTypes = listOf(makeMealType(id = "dinner", hour = 18, endHour = 21)))
        sut.onMealTypeSelected("dinner")

        sut.onAppear()

        assertEquals("refreshing the stale date on appear must not clobber an explicit user pick", "dinner", sut.selectedMealTypeId.value)
    }

    @Test
    fun unitOptions_ordersCataloguePortionBeforeGramsBeforeHundredGrams() {
        val slice = FoodPortionDomain(name = "1 plátek", grams = 30.0)
        val sut = makeSUT(item = makeFoodItem(portions = listOf(slice)))

        assertEquals(
            listOf(FoodQuantityUnit.Portion(slice), FoodQuantityUnit.Grams, FoodQuantityUnit.HundredGrams),
            sut.unitOptions,
        )
    }

    @Test
    fun defaultUnit_withCataloguePortions_returnsFirstPortion() {
        val firstPortion = FoodPortionDomain(name = "1 balení", grams = 80.0)
        val secondPortion = FoodPortionDomain(name = "1 plátek", grams = 30.0)
        val item = makeFoodItem(portions = listOf(firstPortion, secondPortion))

        assertEquals(
            "a catalogue-defined portion is the fastest way to log a packaged food, so it must be pre-selected",
            FoodQuantityUnit.Portion(firstPortion),
            FoodQuantityViewModel.defaultUnit(item),
        )
    }

    @Test
    fun defaultUnit_withoutCataloguePortions_returnsGrams() {
        val item = makeFoodItem(portions = emptyList())

        assertEquals(FoodQuantityUnit.Grams, FoodQuantityViewModel.defaultUnit(item))
    }

    @Test
    fun onAppear_withCatalogueItem_fetchesPersonalPortions() = runTest {
        val stubbedPortion = FoodPortionDomain(name = "1 balení", grams = 33.0)
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.CATALOGUE),
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(stubbedPortion)),
        )

        sut.onAppear()

        assertEquals(listOf(stubbedPortion), sut.personalPortions.value)
    }

    @Test
    fun onAppear_withPersonalPortions_movesDefaultToFirstPersonalPortion() = runTest {
        val cataloguePortion = FoodPortionDomain(name = "1 balení", grams = 250.0)
        val personalPortion = FoodPortionDomain(name = "1 hrnek", grams = 40.0)
        val item = makeFoodItem(portions = listOf(cataloguePortion))
        val sut = makeSUT(
            item = item,
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(personalPortion)),
            unit = FoodQuantityViewModel.defaultUnit(item),
        )

        sut.onAppear()

        assertEquals(
            "ADR 0030: the first option in the list is always the preselected unit, so once personal portions resolve the default follows them",
            FoodQuantityUnit.Portion(personalPortion),
            sut.unit.value,
        )
        assertEquals("the step-2 reselection must not be treated as a unit change and rescale the quantity", 1.0, sut.quantity.value, 0.0)
    }

    @Test
    fun onAppear_withPersonalPortionsAndNoCataloguePortion_resetsQuantityFromTheGramsFallbackDefault() = runTest {
        val personalPortion = FoodPortionDomain(name = "1 hrnek", grams = 40.0)
        val sut = makeSUT(
            item = makeFoodItem(portions = emptyList()),
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(personalPortion)),
            quantity = 100.0,
            unit = FoodQuantityUnit.Grams,
        )

        sut.onAppear()

        assertEquals(
            "a portion resolving into the plain-grams default (quantity 100, ADR 0030) must reset to 1, or the screen would open at 100 × 1 hrnek instead of 1 × 1 hrnek",
            1.0,
            sut.quantity.value,
            0.0,
        )
    }

    @Test
    fun onAppear_withoutPersonalPortions_keepsSynchronousDefault() = runTest {
        val cataloguePortion = FoodPortionDomain(name = "1 balení", grams = 250.0)
        val sut = makeSUT(item = makeFoodItem(portions = listOf(cataloguePortion)), unit = FoodQuantityUnit.Portion(cataloguePortion))

        sut.onAppear()

        assertEquals(FoodQuantityUnit.Portion(cataloguePortion), sut.unit.value)
    }

    @Test
    fun onAppear_withExternalItem_doesNotSurfacePersonalPortions() = runTest {
        val stubbedPortion = FoodPortionDomain(name = "1 balení", grams = 33.0)
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.EXTERNAL),
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(stubbedPortion)),
        )

        sut.onAppear()

        assertTrue(
            "OpenFoodFacts items have no reliable package size to key a personal portion off (design 0008)",
            sut.personalPortions.value.isEmpty(),
        )
        assertFalse(sut.isPersonalPortionsAvailable)
    }

    @Test
    fun onAppear_whenFetchFails_keepsTheSynchronousDefaultAndRaisesNoAlert() = runTest {
        val sut = makeSUT(fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(shouldThrow = true))

        sut.onAppear()

        assertTrue(sut.personalPortions.value.isEmpty())
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onUnitSelected_thenOnAppearResolvesPersonalPortions_doesNotOverrideUserChoice() = runTest {
        val cataloguePortion = FoodPortionDomain(name = "1 balení", grams = 250.0)
        val personalPortion = FoodPortionDomain(name = "1 hrnek", grams = 40.0)
        val sut = makeSUT(
            item = makeFoodItem(portions = listOf(cataloguePortion)),
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(personalPortion)),
        )
        sut.onUnitSelected(FoodQuantityUnit.Grams)

        sut.onAppear()

        assertEquals(
            "a personal portion resolving after the user already picked a unit must not override that choice",
            FoodQuantityUnit.Grams,
            sut.unit.value,
        )
    }

    @Test
    fun onAppear_afterTheQuantityWasTyped_keepsTheTypedGrams() = runTest {
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(
                stubbedPortions = listOf(FoodPortionDomain(name = "1 hrnek", grams = 40.0)),
            ),
            quantity = 100.0,
            unit = FoodQuantityUnit.Grams,
        )
        sut.onQuantityEdited(250.0)

        sut.onAppear()

        assertEquals("a late default portion must not replace the typed amount", 250.0, sut.grams, 0.0)
    }

    @Test
    fun onAppear_resolvingAfterAPortionWasSaved_doesNotDropIt() = runTest {
        val stored = FoodPortionDomain(name = "kus", grams = 40.0)
        val gate = CompletableDeferred<Unit>()
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsSequence(
                {
                    gate.await()
                    listOf(stored)
                },
                { listOf(stored) },
            ),
        )
        val appear = launch { sut.onAppear() }
        runCurrent()
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))
        sut.onSavePersonalPortions()

        gate.complete(Unit)
        appear.join()

        assertEquals(listOf(stored, FoodPortionDomain(name = "balení", grams = 250.0)), sut.personalPortions.value)
    }

    @Test
    fun onAppear_runningAgainAfterTheQuantityChanged_keepsIt() = runTest {
        val personalPortion = FoodPortionDomain(name = "krajíc", grams = 40.0)
        val sut = makeSUT(fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(personalPortion)))
        sut.onAppear()
        sut.quantity.value = 2.5

        sut.onAppear()

        assertEquals("running onAppear again must not replace what the user typed", 100.0, sut.grams, 0.0)
    }

    @Test
    fun onAppear_runningAgainAfterTheSelectedPortionWasDeleted_staysOnGrams() = runTest {
        val deleted = FoodPortionDomain(name = "krajíc", grams = 40.0)
        val remaining = FoodPortionDomain(name = "bochník", grams = 500.0)
        val sut = makeSUT(fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(deleted, remaining)))
        sut.onAppear()
        sut.onDeletePersonalPortion(deleted)

        sut.onAppear()

        assertEquals("the default portion is chosen only once, another one must not be selected behind the user's back", FoodQuantityUnit.Grams, sut.unit.value)
        assertEquals(40.0, sut.grams, 0.0)
    }

    @Test
    fun onConfirm_whenPersonalPortionsArriveWhileConfirming_keepsTheShownAmount() = runTest {
        val portions = CompletableDeferred<Unit>()
        val mealTypes = CompletableDeferred<Unit>()
        val sut = makeSUT(
            saveFoodConsumed = SaveFoodConsumedUseCaseFake(shouldThrow = true),
            fetchMealTypes = GatedFetchMealTypes(mealTypes),
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsSequence(
                {
                    portions.await()
                    listOf(FoodPortionDomain(name = "krajíc", grams = 40.0))
                },
            ),
        )
        val appear = launch { sut.onAppear() }
        runCurrent()
        val confirm = launch { sut.onConfirm() }
        runCurrent()
        portions.complete(Unit)
        appear.join()
        mealTypes.complete(Unit)
        confirm.join()

        assertEquals("after a failed save the next Add must log what the user confirmed", 100.0, sut.grams, 0.0)
        assertEquals(listOf("krajíc"), sut.personalPortions.value.map { it.name })
    }

    @Test
    fun onConfirm_whenTheQuantityChangesWhileConfirming_savesTheConfirmedAmount() = runTest {
        val save = SaveFoodConsumedUseCaseSpy()
        val mealTypes = CompletableDeferred<Unit>()
        val sut = makeSUT(saveFoodConsumed = save, fetchMealTypes = GatedFetchMealTypes(mealTypes), quantity = 100.0, unit = FoodQuantityUnit.Grams)
        val confirm = launch { sut.onConfirm() }
        runCurrent()
        sut.onQuantityEdited(40.0)
        mealTypes.complete(Unit)
        confirm.join()

        assertEquals(100.0, save.capturedGrams)
    }

    @Test
    fun onSavePersonalPortions_keepsADraftAddedWhileSaving() = runTest {
        val gate = CompletableDeferred<Unit>()
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsSequence(
                {
                    gate.await()
                    emptyList()
                },
            ),
        )
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))
        val save = launch { sut.onSavePersonalPortions() }
        runCurrent()
        assertTrue(sut.isSavingPortions.value)
        sut.portionDrafts.value = sut.portionDrafts.value + FoodPortionDraft(name = "kus", gramsText = "40")
        gate.complete(Unit)
        save.join()

        assertEquals("a row that was not saved must not be thrown away", listOf("kus"), sut.portionDrafts.value.map { it.name })
        assertFalse(sut.isSavingPortions.value)
    }

    @Test
    fun onSavePersonalPortions_whileSaving_ignoresASecondSave() = runTest {
        val spy = SaveFoodItemPersonalPortionsSpy()
        val gate = CompletableDeferred<Unit>()
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsSequence(
                {
                    gate.await()
                    emptyList()
                },
                { emptyList() },
            ),
            saveFoodItemPersonalPortions = spy,
        )
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))
        val first = launch { sut.onSavePersonalPortions() }
        runCurrent()
        val second = launch { sut.onSavePersonalPortions() }
        runCurrent()
        gate.complete(Unit)
        first.join()
        second.join()

        assertEquals(listOf(listOf(FoodPortionDomain(name = "balení", grams = 250.0))), spy.savedPortions)
    }

    @Test
    fun onSavePersonalPortions_whenTheCallerIsCancelledWhileLoading_stillSaves() = runTest {
        val spy = SaveFoodItemPersonalPortionsSpy()
        val gate = CompletableDeferred<Unit>()
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsSequence(
                {
                    gate.await()
                    emptyList()
                },
            ),
            saveFoodItemPersonalPortions = spy,
        )
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))
        val caller = launch { sut.onSavePersonalPortions() }
        runCurrent()
        caller.cancelAndJoin()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(
            "leaving the portions screen must not drop a save the user already asked for",
            listOf(listOf(FoodPortionDomain(name = "balení", grams = 250.0))),
            spy.savedPortions,
        )
        assertFalse(sut.isSavingPortions.value)
    }

    @Test
    fun onSavePersonalPortions_afterAFailedSave_canBeRetried() = runTest {
        val sut = makeSUT(saveFoodItemPersonalPortions = SaveFoodItemPersonalPortionsUseCaseFake(shouldThrow = true))
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))

        sut.onSavePersonalPortions()

        assertFalse(sut.isSavingPortions.value)
        assertEquals(listOf("balení"), sut.portionDrafts.value.map { it.name })
    }

    @Test
    fun onAppear_runningAgain_resolvingAfterAPortionWasSaved_doesNotDropIt() = runTest {
        val stored = FoodPortionDomain(name = "kus", grams = 40.0)
        val gate = CompletableDeferred<Unit>()
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsSequence(
                { listOf(stored) },
                {
                    gate.await()
                    listOf(stored)
                },
            ),
        )
        sut.onAppear()
        val appear = launch { sut.onAppear() }
        runCurrent()
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))
        sut.onSavePersonalPortions()

        gate.complete(Unit)
        appear.join()

        assertEquals(
            "the next save writes the whole list, so a stale read would delete the portion from storage",
            listOf(stored, FoodPortionDomain(name = "balení", grams = 250.0)),
            sut.personalPortions.value,
        )
    }

    @Test
    fun onAppear_resolvingWhileAPortionIsBeingWritten_keepsTheShownList() = runTest {
        val stored = FoodPortionDomain(name = "kus", grams = 40.0)
        val save = GatedSaveFoodItemPersonalPortions()
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsSequence({ listOf(stored) }, { listOf(stored) }),
            saveFoodItemPersonalPortions = save,
        )
        sut.onAppear()
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))
        val saving = launch { sut.onSavePersonalPortions() }
        runCurrent()
        sut.onAppear()
        save.gate.complete(Unit)
        saving.join()

        assertEquals(listOf(stored, FoodPortionDomain(name = "balení", grams = 250.0)), sut.personalPortions.value)
    }

    @Test
    fun onDeletePersonalPortion_whileSaving_isIgnored() = runTest {
        val stored = FoodPortionDomain(name = "kus", grams = 40.0)
        val save = GatedSaveFoodItemPersonalPortions()
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(stored)),
            saveFoodItemPersonalPortions = save,
        )
        sut.onAppear()
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))
        val saving = launch { sut.onSavePersonalPortions() }
        runCurrent()
        val deleting = launch { sut.onDeletePersonalPortion(stored) }
        runCurrent()
        save.gate.complete(Unit)
        saving.join()
        deleting.join()

        val expected = listOf(stored, FoodPortionDomain(name = "balení", grams = 250.0))
        assertEquals("two writes of the whole list at once can roll back to a list storage no longer holds", listOf(expected), save.savedPortions)
        assertEquals(expected, sut.personalPortions.value)
    }

    @Test
    fun onDeletePersonalPortion_whenTheCallerIsCancelled_stillUpdatesTheMeal() = runTest {
        val kept = FoodPortionDomain(name = "talíř", grams = 300.0)
        val deleted = FoodPortionDomain(name = "miska", grams = 150.0)
        val gate = CompletableDeferred<Unit>()
        var updatedMeal: MyCreatedMealDomain? = null
        val sut = makeSUT(
            meal = makeMeal(portions = listOf(kept, deleted)),
            updateMyCreatedMeal = GatedUpdateMyCreatedMeal(gate),
            onMealUpdated = { updatedMeal = it },
        )
        val caller = launch { sut.onDeletePersonalPortion(deleted) }
        runCurrent()
        caller.cancelAndJoin()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals("the list behind this screen must not bring the portion back", listOf(kept), updatedMeal?.portions)
    }

    @Test
    fun onPortionsManagerOpened_whileSaving_keepsTheRowsForARetry() = runTest {
        val save = GatedSaveFoodItemPersonalPortions(shouldThrow = true)
        val sut = makeSUT(saveFoodItemPersonalPortions = save)
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))
        val saving = launch { sut.onSavePersonalPortions() }
        runCurrent()
        sut.onPortionsManagerOpened()
        save.gate.complete(Unit)
        saving.join()

        assertEquals(listOf("balení"), sut.portionDrafts.value.map { it.name })
    }

    @Test
    fun onPortionsManagerOpened_seedsOneBlankDraftRegardlessOfCurrentGrams() {
        val sut = makeSUT(quantity = 1000.0, unit = FoodQuantityUnit.Grams)

        sut.onPortionsManagerOpened()

        assertEquals(listOf(""), sut.portionDrafts.value.map { it.name })
        assertEquals(
            "a portion is a reusable shortcut; the quantity being weighed right now (e.g. a whole loaf) is not its size",
            listOf(""),
            sut.portionDrafts.value.map { it.gramsText },
        )
    }

    @Test
    fun arePortionDraftsComplete_isFalseUntilEveryDraftHasNameAndGrams() {
        val sut = makeSUT()
        assertFalse("the always-present empty row must keep the add button disabled", sut.arePortionDraftsComplete)

        sut.portionDrafts.value = listOf(sut.portionDrafts.value[0].copy(name = "1 balení"))
        assertFalse(sut.arePortionDraftsComplete)
        sut.portionDrafts.value = listOf(sut.portionDrafts.value[0].copy(gramsText = "33"))
        assertTrue(sut.arePortionDraftsComplete)
        sut.onAddPortionDraftTapped()

        assertFalse("a freshly added empty row must disable the add button again", sut.arePortionDraftsComplete)
    }

    @Test
    fun canSavePortionDrafts_isTrueWhenAtLeastOneDraftIsCompleteEvenIfAnotherIsEmpty() {
        val sut = makeSUT()
        assertFalse(sut.canSavePortionDrafts)
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "1 balení", gramsText = "33"))
        sut.onAddPortionDraftTapped()

        assertTrue(
            "the row added with the plus button is still empty, but the completed row above it is unsaved and must be savable",
            sut.canSavePortionDrafts,
        )
    }

    @Test
    fun onSavePersonalPortions_skipsEmptyDrafts() = runTest {
        val sut = makeSUT()
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "1 balení", gramsText = "33"), FoodPortionDraft.blank)

        sut.onSavePersonalPortions()

        assertEquals(listOf(FoodPortionDomain(name = "1 balení", grams = 33.0)), sut.personalPortions.value)
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onDeletePortionDraft_whenDeletingTheLastDraft_leavesOneEmptyDraft() {
        val sut = makeSUT()
        sut.portionDrafts.value = listOf(sut.portionDrafts.value[0].copy(name = "1 balení"))

        sut.onDeletePortionDraft(sut.portionDrafts.value[0])

        assertEquals("the screen must always show at least one row", listOf(""), sut.portionDrafts.value.map { it.name })
    }

    @Test
    fun onSavePersonalPortions_whenSaveSucceeds_appendsAllDraftsAndResetsToOneEmptyDraft() = runTest {
        val sut = makeSUT()
        sut.portionDrafts.value = listOf(
            FoodPortionDraft(name = "1 balení", gramsText = "33"),
            FoodPortionDraft(name = "1 lžíce", gramsText = "15"),
        )

        sut.onSavePersonalPortions()

        assertEquals(
            listOf(FoodPortionDomain(name = "1 balení", grams = 33.0), FoodPortionDomain(name = "1 lžíce", grams = 15.0)),
            sut.personalPortions.value,
        )
        assertNull(sut.alertItem.value)
        assertEquals(listOf(""), sut.portionDrafts.value.map { it.name })
        assertEquals(listOf(""), sut.portionDrafts.value.map { it.gramsText })
    }

    @Test
    fun onSavePersonalPortions_whenCancelledWhileTheCheckmarkShows_hidesTheCheckmark() = runTest {
        val sut = makeSUT()
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "1 balení", gramsText = "33"))

        val save = launch { sut.onSavePersonalPortions() }
        yield()
        assertTrue(sut.showPortionCheckmark.value)
        save.cancelAndJoin()

        assertFalse(sut.showPortionCheckmark.value)
    }

    @Test
    fun onSavePersonalPortions_whenSaveFails_restoresPreAddSnapshotEvenWithADuplicateNameAndGrams() = runTest {
        val existing = FoodPortionDomain(name = "1 lžíce", grams = 15.0)
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(existing)),
            saveFoodItemPersonalPortions = SaveFoodItemPersonalPortionsUseCaseFake(shouldThrow = true),
        )
        sut.onAppear()
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = existing.name, gramsText = "15"))

        sut.onSavePersonalPortions()

        assertEquals(
            "a failed save must restore the pre-add snapshot, not filter by (name, grams) equality — a value-based filter also drops an already-saved portion that happens to share the new one's name and grams",
            listOf(existing),
            sut.personalPortions.value,
        )
        assertEquals(R.string.myPortions_error_saveFailed, sut.alertItem.value?.titleRes)
    }

    @Test
    fun onSavePersonalPortions_whenTheEarlierLoadFailed_keepsTheStoredPortions() = runTest {
        val stored = FoodPortionDomain(name = "kus", grams = 40.0)
        val save = SaveFoodItemPersonalPortionsSpy()
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsSequence(
                { throw RuntimeException("unknown") },
                { listOf(stored) },
            ),
            saveFoodItemPersonalPortions = save,
        )
        sut.onAppear()
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))

        sut.onSavePersonalPortions()

        assertEquals(
            "saving overwrites the whole list, so the stored portions must be part of it",
            listOf(listOf(stored, FoodPortionDomain(name = "balení", grams = 250.0))),
            save.savedPortions,
        )
    }

    @Test
    fun onSavePersonalPortions_whenPortionsCannotBeLoaded_savesNothing() = runTest {
        val save = SaveFoodItemPersonalPortionsSpy()
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(shouldThrow = true),
            saveFoodItemPersonalPortions = save,
        )
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "balení", gramsText = "250"))

        sut.onSavePersonalPortions()

        assertTrue(save.savedPortions.isEmpty())
        assertEquals(R.string.myPortions_error_saveFailed, sut.alertItem.value?.titleRes)
        assertEquals("the typed portion must stay for another try", listOf("balení"), sut.portionDrafts.value.map { it.name })
    }

    @Test
    fun onSavePersonalPortions_whenGramsFieldIsBlank_showsAlertAndDoesNotSave() = runTest {
        val sut = makeSUT()
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "1 balení", gramsText = ""))

        sut.onSavePersonalPortions()

        assertTrue("an unparseable grams field must not silently save a zero-gram portion", sut.personalPortions.value.isEmpty())
        assertEquals(R.string.foodPortion_error_invalidGrams, sut.alertItem.value?.titleRes)
    }

    @Test
    fun onSavePersonalPortions_acceptsACommaAsTheDecimalSeparator() = runTest {
        val sut = makeSUT()
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "1 lžíce", gramsText = "7,5"))

        sut.onSavePersonalPortions()

        assertEquals(listOf(FoodPortionDomain(name = "1 lžíce", grams = 7.5)), sut.personalPortions.value)
    }

    @Test
    fun onDeletePersonalPortion_whenSaveSucceeds_removesPortion() = runTest {
        val portion = FoodPortionDomain(name = "1 balení", grams = 33.0)
        val sut = makeSUT(fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(portion)))
        sut.onAppear()

        sut.onDeletePersonalPortion(portion)

        assertTrue(sut.personalPortions.value.isEmpty())
    }

    @Test
    fun onDeletePersonalPortion_whenSaveFails_restoresPortionAndShowsAlert() = runTest {
        val portion = FoodPortionDomain(name = "1 balení", grams = 33.0)
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(portion)),
            saveFoodItemPersonalPortions = SaveFoodItemPersonalPortionsUseCaseFake(shouldThrow = true),
        )
        sut.onAppear()

        sut.onDeletePersonalPortion(portion)

        assertEquals(listOf(portion), sut.personalPortions.value)
        assertEquals(R.string.myPortions_error_deleteFailed, sut.alertItem.value?.titleRes)
    }

    @Test
    fun onDeletePersonalPortion_whenPortionIsSelectedUnit_switchesToGramsKeepingAmount() = runTest {
        val portion = FoodPortionDomain(name = "1 hrnek", grams = 40.0)
        val sut = makeSUT(fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(portion)))
        sut.onAppear()
        sut.quantity.value = 2.0

        sut.onDeletePersonalPortion(portion)

        assertEquals("a deleted portion is no longer a picker option, so it cannot stay selected", FoodQuantityUnit.Grams, sut.unit.value)
        assertEquals("removing a shortcut must not change the amount the user is about to log", 80.0, sut.grams, 0.0)
    }

    @Test
    fun onDeletePersonalPortion_whenSaveFails_restoresSelectedUnit() = runTest {
        val portion = FoodPortionDomain(name = "1 hrnek", grams = 40.0)
        val sut = makeSUT(
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(portion)),
            saveFoodItemPersonalPortions = SaveFoodItemPersonalPortionsUseCaseFake(shouldThrow = true),
        )
        sut.onAppear()

        sut.onDeletePersonalPortion(portion)

        assertEquals(FoodQuantityUnit.Portion(portion), sut.unit.value)
        assertEquals(1.0, sut.quantity.value, 0.0)
    }

    @Test
    fun unitOptions_ordersPersonalPortionsBeforeCataloguePortionsAndGenericUnits() = runTest {
        val cataloguePortion = FoodPortionDomain(name = "1 balení", grams = 250.0)
        val personalPortion = FoodPortionDomain(name = "1 hrnek", grams = 40.0)
        val sut = makeSUT(
            item = makeFoodItem(portions = listOf(cataloguePortion)),
            fetchFoodItemPersonalPortions = FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions = listOf(personalPortion)),
        )

        sut.onAppear()

        assertEquals(
            "ADR 0030: the user's own shortcuts lead the list, ahead of the item's canonical portions",
            listOf(
                FoodQuantityUnit.Portion(personalPortion),
                FoodQuantityUnit.Portion(cataloguePortion),
                FoodQuantityUnit.Grams,
                FoodQuantityUnit.HundredGrams,
            ),
            sut.unitOptions,
        )
    }

    @Test
    fun onFavouriteToggled_whenNotFavourite_marksItAndReportsTheNewValueToTheSheet() = runTest {
        var reported: Pair<String, Boolean>? = null
        val sut = makeSUT(onFavouriteChanged = { id, isFavourite -> reported = id to isFavourite })

        sut.onFavouriteToggled()

        assertTrue(sut.isFavourite.value)
        assertEquals("test" to true, reported)
    }

    @Test
    fun onFavouriteToggled_whenFavourite_removesItAndReportsTheNewValueToTheSheet() = runTest {
        var reported: Pair<String, Boolean>? = null
        val sut = makeSUT(isFavourite = true, onFavouriteChanged = { id, isFavourite -> reported = id to isFavourite })

        sut.onFavouriteToggled()

        assertFalse(sut.isFavourite.value)
        assertEquals("test" to false, reported)
    }

    @Test
    fun onFavouriteToggled_whenWriteFails_revertsShowsAlertAndDoesNotReport() = runTest {
        var wasReported = false
        val sut = makeSUT(addFavouriteFood = AddFavouriteFoodUseCaseFake(shouldThrow = true), onFavouriteChanged = { _, _ -> wasReported = true })

        sut.onFavouriteToggled()

        assertFalse(sut.isFavourite.value)
        assertNotNull(sut.alertItem.value)
        assertFalse(wasReported)
        assertFalse(sut.isTogglingFavourite.value)
    }

    @Test
    fun canReportIncorrectData_onlyTrueForCatalogueKind() {
        assertTrue(makeSUT(item = makeFoodItem(kind = FoodItemKind.CATALOGUE)).canReportIncorrectData)
        assertFalse(
            "an OpenFoodFacts item is not ours to correct",
            makeSUT(item = makeFoodItem(kind = FoodItemKind.EXTERNAL)).canReportIncorrectData,
        )
    }

    @Test
    fun onAppear_whenAlreadyReported_setsHasReportedCurrentItem() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.CATALOGUE),
            fetchMyFoodItemReport = FetchMyFoodItemReportUseCaseFake(
                stubbedReport = makeReport(barcode = "test"),
            ),
        )

        sut.onAppear()

        assertTrue(sut.hasReportedCurrentItem.value)
    }

    @Test
    fun onReportSubmitted_whenSucceeds_marksAsReported() = runTest {
        val sut = makeSUT(item = makeFoodItem(kind = FoodItemKind.CATALOGUE))
        sut.reportReasonText.value = "wrong calories"

        sut.onReportSubmitted()

        assertTrue(sut.hasReportedCurrentItem.value)
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onReportSubmitted_whenReasonTooLong_showsAlertAndDoesNotMarkAsReported() = runTest {
        val sut = makeSUT(
            item = makeFoodItem(kind = FoodItemKind.CATALOGUE),
            submitFoodItemReport = SubmitFoodItemReportUseCaseFake(errorToThrow = FoodItemReportError.ReasonTooLong),
        )
        sut.reportReasonText.value = "a".repeat(501)

        sut.onReportSubmitted()

        assertFalse(sut.hasReportedCurrentItem.value)
        assertEquals(R.string.foodItemReport_error_reasonTooLong, sut.alertItem.value?.titleRes)
    }

    @Test
    fun onReportIncorrectDataTapped_whenAlreadyReported_doesNotShowAlert() {
        val sut = makeSUT(item = makeFoodItem(kind = FoodItemKind.CATALOGUE))
        sut.hasReportedCurrentItem.value = true

        sut.onReportIncorrectDataTapped()

        assertFalse("an already-reported item must not offer a second report", sut.isReportReasonAlertVisible.value)
    }

    @Test
    fun unitOptions_forMeal_listsEachPortionOnce() {
        val portion = FoodPortionDomain(name = "1 miska", grams = 250.0)
        val meal = makeMeal(portions = listOf(portion))
        val sut = makeSUT(item = meal.asFoodItem(), meal = meal)

        assertEquals(
            "the meal's portions live on the meal itself, so item.portions must not be listed a second time",
            listOf(FoodQuantityUnit.Portion(portion), FoodQuantityUnit.Grams, FoodQuantityUnit.HundredGrams),
            sut.unitOptions,
        )
    }

    @Test
    fun onSavePersonalPortions_forMeal_writesPortionsToMealAndNotifiesParent() = runTest {
        val existing = FoodPortionDomain(name = "1 miska", grams = 250.0)
        val meal = makeMeal(portions = listOf(existing))
        var notifiedMeal: MyCreatedMealDomain? = null
        val sut = makeSUT(item = meal.asFoodItem(), meal = meal, onMealUpdated = { notifiedMeal = it })
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "1 lžíce", gramsText = "15"))

        sut.onSavePersonalPortions()

        val expected = listOf(existing, FoodPortionDomain(name = "1 lžíce", grams = 15.0))
        assertEquals(expected, sut.personalPortions.value)
        assertEquals("the parent list must see the new portion, or reopening the meal would lose it", expected, notifiedMeal?.portions)
    }

    @Test
    fun onSavePersonalPortions_forMeal_whenSaveFails_restoresPortionsAndDoesNotNotifyParent() = runTest {
        val existing = FoodPortionDomain(name = "1 miska", grams = 250.0)
        val meal = makeMeal(portions = listOf(existing))
        var wasNotified = false
        val sut = makeSUT(
            item = meal.asFoodItem(),
            meal = meal,
            updateMyCreatedMeal = UpdateMyCreatedMealUseCaseFake(shouldThrow = true),
            onMealUpdated = { wasNotified = true },
        )
        sut.portionDrafts.value = listOf(FoodPortionDraft(name = "1 lžíce", gramsText = "15"))

        sut.onSavePersonalPortions()

        assertEquals(listOf(existing), sut.personalPortions.value)
        assertFalse(wasNotified)
        assertEquals(R.string.myPortions_error_saveFailed, sut.alertItem.value?.titleRes)
    }

    @Test
    fun onDeletePersonalPortion_forMeal_removesPortionFromMealAndNotifiesParent() = runTest {
        val portion = FoodPortionDomain(name = "1 miska", grams = 250.0)
        val meal = makeMeal(portions = listOf(portion))
        var notifiedMeal: MyCreatedMealDomain? = null
        val sut = makeSUT(item = meal.asFoodItem(), meal = meal, onMealUpdated = { notifiedMeal = it })

        sut.onDeletePersonalPortion(portion)

        assertTrue(sut.personalPortions.value.isEmpty())
        assertEquals(emptyList<FoodPortionDomain>(), notifiedMeal?.portions)
    }

    // MARK: - Helpers

    private fun makeMeal(portions: List<FoodPortionDomain>): MyCreatedMealDomain = MyCreatedMealDomain(
        id = "meal",
        name = "Guláš",
        ingredients = listOf(
            MyCreatedMealIngredientDomain(
                foodItemId = "beef",
                czName = "Hovězí",
                skName = "Hovězí",
                engName = "Beef",
                grams = 200.0,
                nutrition = FoodNutritionValues(
                    energyKJ = 1000.0,
                    caloriesPerHundredGrams = 240.0,
                    fat = 15.0,
                    fatSaturated = 6.0,
                    fatUnsaturatedFattyAcids = 9.0,
                    carbohydrate = 0.0,
                    carbohydratePureSugar = 0.0,
                    fiber = 0.0,
                    protein = 26.0,
                    salt = 0.1,
                ),
            ),
        ),
        createdAt = Instant.now(),
        updatedAt = Instant.now(),
        portions = portions,
    )

    private fun makeSUT(
        item: FoodItemDomain = makeFoodItem(),
        saveFoodConsumed: SaveFoodConsumedUseCaseProtocol = SaveFoodConsumedUseCaseFake(),
        recordFoodFrequency: RecordFoodFrequencyUseCaseProtocol = RecordFoodFrequencyUseCaseFake(),
        applicationScope: CoroutineScope = CoroutineScope(Dispatchers.Unconfined),
        fetchMealTypes: FetchMealTypesUseCaseProtocol = FetchMealTypesUseCaseFake(),
        selectedDate: Instant = Instant.now(),
        mealTypes: List<MealTypeDomain> = emptyList(),
        isFavourite: Boolean = false,
        addFavouriteFood: AddFavouriteFoodUseCaseProtocol = AddFavouriteFoodUseCaseFake(),
        removeFavouriteFood: RemoveFavouriteFoodUseCaseProtocol = RemoveFavouriteFoodUseCaseFake(),
        fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseProtocol = FetchFoodItemPersonalPortionsUseCaseFake(),
        saveFoodItemPersonalPortions: SaveFoodItemPersonalPortionsUseCaseProtocol = SaveFoodItemPersonalPortionsUseCaseFake(),
        fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseProtocol = FetchFoodItemByBarcodeUseCaseFake(),
        fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseProtocol = FetchFoodByBarcodeExternallyUseCaseFake(),
        fetchMyFoodItemReport: FetchMyFoodItemReportUseCaseProtocol = FetchMyFoodItemReportUseCaseFake(),
        submitFoodItemReport: SubmitFoodItemReportUseCaseProtocol = SubmitFoodItemReportUseCaseFake(),
        fetchMyPhotoSuggestion: FetchMyPhotoSuggestionUseCaseProtocol = FetchMyPhotoSuggestionUseCaseFake(),
        submitPhotoSuggestion: SubmitPhotoSuggestionUseCaseProtocol = SubmitPhotoSuggestionUseCaseFake(),
        meal: MyCreatedMealDomain? = null,
        updateMyCreatedMeal: UpdateMyCreatedMealUseCaseProtocol = UpdateMyCreatedMealUseCaseFake(),
        onSaved: () -> Unit = {},
        onMealUpdated: (MyCreatedMealDomain) -> Unit = {},
        onFavouriteChanged: (String, Boolean) -> Unit = { _, _ -> },
        quantity: Double = 1.0,
        unit: FoodQuantityUnit = FoodQuantityUnit.HundredGrams,
    ): FoodQuantityViewModel = FoodQuantityViewModel(
        item = item,
        saveFoodConsumed = saveFoodConsumed,
        recordFoodFrequency = recordFoodFrequency,
        applicationScope = applicationScope,
        fetchMealTypes = fetchMealTypes,
        selectedDate = selectedDate,
        mealTypes = mealTypes,
        isFavourite = isFavourite,
        addFavouriteFood = addFavouriteFood,
        removeFavouriteFood = removeFavouriteFood,
        fetchFoodItemPersonalPortions = fetchFoodItemPersonalPortions,
        saveFoodItemPersonalPortions = saveFoodItemPersonalPortions,
        fetchFoodItemByBarcode = fetchFoodItemByBarcode,
        fetchFoodByBarcodeExternally = fetchFoodByBarcodeExternally,
        fetchMyFoodItemReport = fetchMyFoodItemReport,
        submitFoodItemReport = submitFoodItemReport,
        fetchMyPhotoSuggestion = fetchMyPhotoSuggestion,
        submitPhotoSuggestion = submitPhotoSuggestion,
        meal = meal,
        updateMyCreatedMeal = updateMyCreatedMeal,
        onSaved = onSaved,
        onMealUpdated = onMealUpdated,
        onFavouriteChanged = onFavouriteChanged,
        quantity = quantity,
        unit = unit,
    )

    private fun makeDate(hour: Int): Instant = ZonedDateTime.now().withHour(hour).withMinute(0).withSecond(0).withNano(0).toInstant()

    private fun makeMealType(id: String, hour: Int, endHour: Int): MealTypeDomain = MealTypeDomain(id = id, name = "Meal $id", startMinutes = hour * 60, endMinutes = endHour * 60)

    private fun makeFoodItem(
        kind: FoodItemKind = FoodItemKind.CATALOGUE,
        caloriesPerHundredGrams: Double = 100.0,
        fiber: Double? = 0.0,
        portions: List<FoodPortionDomain> = emptyList(),
        alcoholByVolume: Double? = null,
        photoUrl: String? = null,
    ): FoodItemDomain = FoodItemDomain(
        id = "test",
        kind = kind,
        czName = "Tvaroh",
        skName = "Tvaroh",
        engName = "Cottage cheese",
        weight = 100.0,
        date = Instant.now(),
        energyKJ = 400.0,
        caloriesPerHundredGrams = caloriesPerHundredGrams,
        fat = 2.0,
        fatSaturated = 1.0,
        fatUnsaturatedFattyAcids = 1.0,
        carbohydrate = 4.0,
        carbohydratePureSugar = 3.0,
        fiber = fiber,
        protein = 13.0,
        salt = 0.1,
        portions = portions,
        alcoholByVolume = alcoholByVolume,
        photoUrl = photoUrl,
    )
}

private class SaveFoodConsumedUseCaseSpy : SaveFoodConsumedUseCaseProtocol {

    // MARK: - Properties

    var wasCalled = false
        private set
    var capturedMealTypeId: String? = null
        private set
    var capturedDate: Instant? = null
        private set
    var capturedGrams: Double? = null
        private set

    // MARK: - Functions

    override suspend fun invoke(item: FoodItemDomain, grams: Double, date: Instant, mealTypeId: String?) {
        wasCalled = true
        capturedGrams = grams
        capturedMealTypeId = mealTypeId
        capturedDate = date
    }
}

private class RecordFoodFrequencyUseCaseSpy : RecordFoodFrequencyUseCaseProtocol {

    // MARK: - Properties

    var recordedItems: List<FoodItemDomain> = emptyList()
        private set

    // MARK: - Functions

    override suspend fun invoke(item: FoodItemDomain, date: Instant) {
        recordedItems = recordedItems + item
    }
}

private class RecordFoodFrequencyUseCaseNeverFinishing : RecordFoodFrequencyUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(item: FoodItemDomain, date: Instant) {
        awaitCancellation()
    }
}

private class CountingFetchFoodItemByBarcode(
    private val item: FoodItemDomain?,
    private val error: Exception? = null,
) : FetchFoodItemByBarcodeUseCaseProtocol {
    var callCount = 0

    override suspend fun invoke(barcode: String): FoodItemDomain? {
        callCount++
        error?.let { throw it }
        return item
    }
}

private class SlowSubmitPhotoSuggestionUseCase : SubmitPhotoSuggestionUseCaseProtocol {
    var completed = false

    override suspend fun invoke(itemId: String, photo: ByteArray) {
        delay(1_000)
        completed = true
    }
}

private class FetchFoodItemPersonalPortionsSequence(
    vararg results: suspend () -> List<FoodPortionDomain>,
) : FetchFoodItemPersonalPortionsUseCaseProtocol {

    // MARK: - Properties

    private val remaining = results.toMutableList()

    // MARK: - Functions

    override suspend fun invoke(barcode: String): List<FoodPortionDomain> = remaining.removeAt(0).invoke()
}

private class SaveFoodItemPersonalPortionsSpy : SaveFoodItemPersonalPortionsUseCaseProtocol {

    // MARK: - Properties

    val savedPortions = mutableListOf<List<FoodPortionDomain>>()

    // MARK: - Functions

    override suspend fun invoke(barcode: String, portions: List<FoodPortionDomain>) {
        savedPortions.add(portions)
    }
}

private class GatedFetchMealTypes(private val gate: CompletableDeferred<Unit>) : FetchMealTypesUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(): List<MealTypeDomain> {
        gate.await()
        return emptyList()
    }
}

private class GatedSaveFoodItemPersonalPortions(private val shouldThrow: Boolean = false) : SaveFoodItemPersonalPortionsUseCaseProtocol {

    // MARK: - Properties

    val gate = CompletableDeferred<Unit>()
    val savedPortions = mutableListOf<List<FoodPortionDomain>>()

    // MARK: - Functions

    override suspend fun invoke(barcode: String, portions: List<FoodPortionDomain>) {
        savedPortions.add(portions)
        gate.await()
        if (shouldThrow) throw RuntimeException("unknown")
    }
}

private class GatedUpdateMyCreatedMeal(private val gate: CompletableDeferred<Unit>) : UpdateMyCreatedMealUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(meal: MyCreatedMealDomain) {
        gate.await()
    }
}
