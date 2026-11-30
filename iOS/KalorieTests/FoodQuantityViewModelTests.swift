//
//  FoodQuantityViewModelTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 27.07.2026.
//

import XCTest
@testable import Kalorie

final class FoodQuantityViewModelTests: XCTestCase {

    func test_isAlcoholicDrink_withAbvAboveExemptionThreshold_isTrue() {
        let sut = makeSUT(item: makeFoodItem(alcoholByVolume: 4.4))
        XCTAssertTrue(sut.isAlcoholicDrink)
    }

    func test_isAlcoholicDrink_withNilAbv_isFalse() {
        let sut = makeSUT(item: makeFoodItem(alcoholByVolume: nil))
        XCTAssertFalse(sut.isAlcoholicDrink)
    }

    func test_isAlcoholicDrink_withNonAlcoholicBeerAbv_isFalse() {
        let sut = makeSUT(item: makeFoodItem(alcoholByVolume: 0.5))
        XCTAssertFalse(sut.isAlcoholicDrink)
    }

    func test_grams_withOneHundredGramUnit_is100() {
        let sut = makeSUT()
        sut.unit = .hundredGrams
        sut.quantity = 1
        XCTAssertEqual(sut.grams, 100)
    }

    func test_grams_withTwoHundredGrams_is200() {
        let sut = makeSUT()
        sut.unit = .hundredGrams
        sut.quantity = 2
        XCTAssertEqual(sut.grams, 200)
    }

    func test_grams_withGramsUnit_equalsQuantity() {
        let sut = makeSUT()
        sut.unit = .grams
        sut.quantity = 150
        XCTAssertEqual(sut.grams, 150)
    }

    func test_scaledCalories_calculatesFromGrams() {
        let sut = makeSUT(item: makeFoodItem(caloriesPerHundredGrams: 200))
        sut.unit = .grams
        sut.quantity = 250
        XCTAssertEqual(sut.scaledCalories, 500)
    }

    func test_scaledCalories_withOneHundredGramOf200kcalItem_is200() {
        let sut = makeSUT(item: makeFoodItem(caloriesPerHundredGrams: 200))
        sut.unit = .hundredGrams
        sut.quantity = 1
        XCTAssertEqual(sut.scaledCalories, 200)
    }

    func test_savesRoundedCalories_whenScalingProducesFraction() {
        let sut = makeSUT(item: makeFoodItem(caloriesPerHundredGrams: 133))
        sut.unit = .grams
        sut.quantity = 150
        XCTAssertEqual(sut.scaledCalories, 200)
    }

    func test_scaledCalories_whenCaloriesPerHundredGramsIsFractional_roundsOnce() {
        let sut = makeSUT(item: makeFoodItem(caloriesPerHundredGrams: 133.6))
        sut.unit = .grams
        sut.quantity = 150
        XCTAssertEqual(sut.scaledCalories, 200)
    }

    func test_scaledFiber_whenItemsFiberIsUnknown_staysNil() {
        let sut = makeSUT(item: makeFoodItem(fiber: nil))
        XCTAssertNil(sut.scaledFiber)
    }

    func test_init_withoutQuantityOrUnit_defaultsToOneHundredGram() {
        let sut = makeSUT()
        XCTAssertEqual(sut.quantity, 1)
        XCTAssertEqual(sut.unit, .hundredGrams)
    }

    func test_init_withExplicitQuantityAndUnit_usesThemInsteadOfTheDefault() {
        let sut = makeSUT(quantity: 340, unit: .grams)
        XCTAssertEqual(sut.quantity, 340)
        XCTAssertEqual(sut.unit, .grams)
    }

    func test_onUnitSelected_toGrams_convertsQuantity() {
        let sut = makeSUT()
        sut.unit = .hundredGrams
        sut.quantity = 1
        sut.onUnitSelected(.grams)
        XCTAssertEqual(sut.quantity, 100)
    }

    func test_onUnitSelected_toHundredGrams_convertsQuantity() {
        let sut = makeSUT()
        sut.unit = .grams
        sut.quantity = 200
        sut.onUnitSelected(.hundredGrams)
        XCTAssertEqual(sut.quantity, 2)
    }

    func test_onUnitSelected_toHundredGrams_keepsFraction() {
        let sut = makeSUT()
        sut.unit = .grams
        sut.quantity = 150
        sut.onUnitSelected(.hundredGrams)
        XCTAssertEqual(sut.quantity, 1.5)
    }

    func test_onUnitSelected_toHundredGrams_belowFiftyGrams_doesNotFloorToOne() {
        let sut = makeSUT()
        sut.unit = .grams
        sut.quantity = 20
        sut.onUnitSelected(.hundredGrams)
        XCTAssertEqual(sut.quantity, 0.2)
    }

    func test_onUnitSelected_toHundredGramsAndBack_roundTripsExactly() {
        let sut = makeSUT()
        sut.unit = .grams
        sut.quantity = 150
        sut.onUnitSelected(.hundredGrams)
        sut.onUnitSelected(.grams)
        XCTAssertEqual(sut.quantity, 150)
    }

    func test_onUnitSelected_setsUnit() {
        let sut = makeSUT()
        let portion = FoodPortionDomain(name: "1 balení", grams: 250)
        sut.onUnitSelected(.portion(portion))
        XCTAssertEqual(sut.unit, .portion(portion))
    }

    func test_onUnitSelected_toPortion_resetsQuantityToOne() {
        let sut = makeSUT()
        sut.quantity = 100
        sut.onUnitSelected(.portion(FoodPortionDomain(name: "1 balení", grams: 33)))
        XCTAssertEqual(sut.quantity, 1)
    }

    @MainActor
    func test_onUnitSelected_toPortion_afterAGramQuantity_countsExactlyOnePortionInGrams() {
        let sut = makeSUT()
        sut.quantity = 100
        sut.onUnitSelected(.portion(FoodPortionDomain(name: "1 balení", grams: 33)))
        XCTAssertEqual(sut.grams, 33, "picking a portion must log one portion, not the typed amount of them")
    }

    @MainActor
    func test_onUnitSelected_fromPortionBackToGrams_keepsTheGramsOfThePortion() {
        let sut = makeSUT()
        sut.onUnitSelected(.portion(FoodPortionDomain(name: "1 balení", grams: 33)))
        sut.onUnitSelected(.grams)
        XCTAssertEqual(sut.quantity, 33)
    }

    @MainActor
    func test_onUnitSelected_thenOnAppearResolvesPersonalPortions_doesNotOverrideUserChoice() async {
        let cataloguePortion = FoodPortionDomain(name: "1 balení", grams: 250)
        let personalPortion = FoodPortionDomain(name: "1 hrnek", grams: 40)
        let sut = makeSUT(
            item: makeFoodItem(portions: [cataloguePortion]),
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [personalPortion])
        )
        sut.onUnitSelected(.grams)
        await sut.onAppear()
        XCTAssertEqual(
            sut.unit,
            .grams,
            "a personal portion resolving after the user already picked a unit must not override that choice"
        )
    }

    @MainActor
    func test_onConfirm_withZeroQuantity_showsInvalidQuantityAlert() async {
        let sut = makeSUT()
        sut.quantity = 0
        await sut.onConfirm()
        XCTAssertEqual(sut.alertItem?.title, L10n.FoodQuantity.errorInvalidQuantity)
    }

    @MainActor
    func test_onConfirm_whenSaveSucceeds_callsOnSaved() async {
        var onSavedCalled = false
        let sut = makeSUT { onSavedCalled = true }
        await sut.onConfirm()
        XCTAssertTrue(onSavedCalled)
    }

    @MainActor
    func test_onConfirm_whenSaveSucceeds_setsLoadedState() async {
        let sut = makeSUT()
        await sut.onConfirm()
        XCTAssertFalse(sut.state.isLoading)
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onConfirm_whenSaveFails_showsAlert() async {
        let sut = makeSUT(saveFoodConsumed: SaveFoodConsumedUseCaseFake(shouldThrow: true))
        await sut.onConfirm()
        XCTAssertNotNil(sut.alertItem)
    }

    @MainActor
    func test_onConfirm_whenSaveFails_doesNotCallOnSaved() async {
        var onSavedCalled = false
        let sut = makeSUT(saveFoodConsumed: SaveFoodConsumedUseCaseFake(shouldThrow: true)) {
            onSavedCalled = true
        }
        await sut.onConfirm()
        XCTAssertFalse(onSavedCalled)
    }

    @MainActor
    func test_onConfirm_afterSaving_recordsTheLoggedFoodInTheFrequencyCounts() async {
        let recorded = expectation(description: "frequency recorded")
        let spy = RecordFoodFrequencyUseCaseSpy { recorded.fulfill() }
        let item = makeFoodItem()
        let sut = makeSUT(item: item, recordFoodFrequency: spy)
        await sut.onConfirm()
        await fulfillment(of: [recorded], timeout: 1)
        XCTAssertEqual(spy.recordedItems, [item])
    }

    @MainActor
    func test_onConfirm_whenSavingFails_doesNotRecordFrequency() async {
        let recorded = expectation(description: "frequency recorded")
        recorded.isInverted = true
        let spy = RecordFoodFrequencyUseCaseSpy { recorded.fulfill() }
        let sut = makeSUT(saveFoodConsumed: SaveFoodConsumedUseCaseFake(shouldThrow: true), recordFoodFrequency: spy)
        await sut.onConfirm()
        await fulfillment(of: [recorded], timeout: 0.1)
        XCTAssertTrue(spy.recordedItems.isEmpty)
    }

    @MainActor
    func test_onConfirm_doesNotWaitForTheFrequencyWriteBeforeClosing() async {
        var onSavedCalled = false
        let sut = makeSUT(recordFoodFrequency: RecordFoodFrequencyUseCaseNeverFinishing()) {
            onSavedCalled = true
        }
        await sut.onConfirm()
        XCTAssertTrue(onSavedCalled, "the log is already saved, a slow statistics write must not keep the screen open")
    }

    @MainActor
    func test_onConfirm_whenRecordingFrequencyFails_stillCompletesWithoutAlert() async {
        var onSavedCalled = false
        let sut = makeSUT(recordFoodFrequency: RecordFoodFrequencyUseCaseFake(shouldThrow: true)) {
            onSavedCalled = true
        }
        await sut.onConfirm()
        XCTAssertTrue(onSavedCalled, "a failed frequency write must never block a successfully saved log")
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onConfirm_usesFreshlyFetchedMealTypesInsteadOfStaleSnapshot() async {
        let cal = Calendar.current
        let loggedAt = cal.date(bySettingHour: 12, minute: 0, second: 0, of: .now) ?? .now
        let staleMealTypes = [makeMealType(id: "breakfast", hour: 6, endHour: 10)]
        let freshMealTypes = [makeMealType(id: "lunch", hour: 11, endHour: 14)]
        let spy = SaveFoodConsumedUseCaseSpy()
        let sut = makeSUT(
            saveFoodConsumed: spy,
            fetchMealTypes: FetchMealTypesUseCaseFake(stubbedTypes: freshMealTypes),
            selectedDate: loggedAt,
            mealTypes: staleMealTypes
        )
        await sut.onConfirm()
        XCTAssertEqual(
            spy.capturedMealTypeId,
            "lunch",
            "onConfirm must resolve the meal-type pin against meal types fetched at save time, not the array captured when the sheet was opened"
        )
    }

    @MainActor
    func test_onConfirm_whenMealTypesRefetchFails_fallsBackToOriginalSnapshot() async {
        let cal = Calendar.current
        let loggedAt = cal.date(bySettingHour: 8, minute: 0, second: 0, of: .now) ?? .now
        let originalMealTypes = [makeMealType(id: "breakfast", hour: 6, endHour: 10)]
        let spy = SaveFoodConsumedUseCaseSpy()
        let sut = makeSUT(
            saveFoodConsumed: spy,
            fetchMealTypes: FetchMealTypesUseCaseFake(shouldThrow: true),
            selectedDate: loggedAt,
            mealTypes: originalMealTypes
        )
        await sut.onConfirm()
        XCTAssertEqual(spy.capturedMealTypeId, "breakfast", "a failed refetch must fall back to the snapshot captured when the sheet was opened, not discard it")
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onConfirm_whenUserPickedAMealType_usesThatInsteadOfTheTimeBasedDefault() async {
        let cal = Calendar.current
        let loggedAt = cal.date(bySettingHour: 12, minute: 0, second: 0, of: .now) ?? .now
        let mealTypes = [makeMealType(id: "lunch", hour: 11, endHour: 14), makeMealType(id: "dinner", hour: 18, endHour: 21)]
        let spy = SaveFoodConsumedUseCaseSpy()
        let sut = makeSUT(
            saveFoodConsumed: spy,
            fetchMealTypes: FetchMealTypesUseCaseFake(stubbedTypes: mealTypes),
            selectedDate: loggedAt,
            mealTypes: mealTypes
        )
        sut.onMealTypeSelected("dinner")
        await sut.onConfirm()
        XCTAssertEqual(spy.capturedMealTypeId, "dinner", "an explicit pick overrides the time-of-day default, mirroring the edit screen's picker")
    }

    @MainActor
    func test_onConfirm_whenPickedMealTypeNoLongerExistsAfterRefetch_showsAlertAndDoesNotSave() async {
        let mealTypes = [makeMealType(id: "lunch", hour: 11, endHour: 14)]
        let spy = SaveFoodConsumedUseCaseSpy()
        let sut = makeSUT(saveFoodConsumed: spy, fetchMealTypes: FetchMealTypesUseCaseFake(stubbedTypes: []), mealTypes: mealTypes)
        sut.onMealTypeSelected("lunch")
        await sut.onConfirm()
        XCTAssertFalse(spy.wasCalled, "a pin to a meal type deleted since the sheet opened must not be silently written")
        XCTAssertEqual(sut.alertItem?.title, L10n.Common.errorUnknown)
    }

    func test_init_preselectsTheMealTypeResolvedFromTimeOfDay() {
        let cal = Calendar.current
        let loggedAt = cal.date(bySettingHour: 12, minute: 0, second: 0, of: .now) ?? .now
        let sut = makeSUT(selectedDate: loggedAt, mealTypes: [makeMealType(id: "lunch", hour: 11, endHour: 14)])
        XCTAssertEqual(sut.selectedMealTypeId, "lunch")
    }

    func test_init_whenNoWindowMatches_preselectsNoMealType() {
        let cal = Calendar.current
        let loggedAt = cal.date(bySettingHour: 3, minute: 0, second: 0, of: .now) ?? .now
        let sut = makeSUT(selectedDate: loggedAt, mealTypes: [makeMealType(id: "breakfast", hour: 6, endHour: 10)])
        XCTAssertNil(sut.selectedMealTypeId)
    }

    @MainActor
    func test_onAppear_whenTheItemAlreadyHasAPhoto_keepsItWithoutFetching() async throws {
        let photo = try XCTUnwrap(URL(string: "https://example.com/own.jpg"))
        let other = try XCTUnwrap(URL(string: "https://example.com/other.jpg"))
        let sut = makeSUT(
            item: makeFoodItem(photoURL: photo),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(stubbedItem: makeFoodItem(photoURL: other))
        )
        XCTAssertEqual(sut.photoURL, photo, "a search result already carries its photo, so it must show before any request")
        await sut.onAppear()
        XCTAssertEqual(sut.photoURL, photo)
    }

    @MainActor
    func test_onAppear_whenACatalogueSnapshotHasNoPhoto_loadsItFromTheCatalogue() async throws {
        let photo = try XCTUnwrap(URL(string: "https://example.com/catalogue.jpg"))
        let sut = makeSUT(
            item: makeFoodItem(kind: .catalogue),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(stubbedItem: makeFoodItem(photoURL: photo))
        )
        await sut.onAppear()
        XCTAssertEqual(sut.photoURL, photo, "favourites and frequent foods are snapshots that never stored a photo")
    }

    @MainActor
    func test_photoPill_beforeTheCatalogueFetchCompletes_isHiddenNotEmpty() {
        let sut = makeSUT(item: makeFoodItem(kind: .catalogue))
        XCTAssertEqual(sut.photoPillState, .hidden, "an empty pill flashing before the fetch would invite a photo for an item that may already have one")
    }

    @MainActor
    func test_photoPill_whenTheSnapshotHasNoPhotoButTheCatalogueItemDoes_endsInPhotoNotEmpty() async throws {
        let photo = try XCTUnwrap(URL(string: "https://example.com/catalogue.jpg"))
        let sut = makeSUT(
            item: makeFoodItem(kind: .catalogue),
            fetchMyPhotoSuggestion: FetchMyPhotoSuggestionUseCaseFake(hasSuggestion: false),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(stubbedItem: makeFoodItem(photoURL: photo))
        )
        await sut.onAppear()
        XCTAssertEqual(sut.photoPillState, .photo(photo))
    }

    @MainActor
    func test_photoPill_whenTheCatalogueItemHasNoPhoto_isEmpty() async {
        let sut = makeSUT(
            item: makeFoodItem(kind: .catalogue),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(stubbedItem: makeFoodItem())
        )
        await sut.onAppear()
        XCTAssertEqual(sut.photoPillState, .empty)
    }

    @MainActor
    func test_photoPill_whenIAlreadySuggestedAPhoto_isAwaitingApproval() async {
        let sut = makeSUT(
            item: makeFoodItem(kind: .catalogue),
            fetchMyPhotoSuggestion: FetchMyPhotoSuggestionUseCaseFake(hasSuggestion: true),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(stubbedItem: makeFoodItem())
        )
        await sut.onAppear()
        XCTAssertEqual(sut.photoPillState, .awaitingApproval)
    }

    @MainActor
    func test_photoPill_whenTheSuggestionReadFails_isHidden() async {
        let sut = makeSUT(
            item: makeFoodItem(kind: .catalogue),
            fetchMyPhotoSuggestion: FetchMyPhotoSuggestionUseCaseFake(errorToThrow: URLError(.notConnectedToInternet)),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(stubbedItem: makeFoodItem())
        )
        await sut.onAppear()
        XCTAssertEqual(sut.photoPillState, .hidden)
    }

    @MainActor
    func test_photoPill_forAnExternalItemWithoutPhoto_neverOffersASuggestion() async {
        let sut = makeSUT(item: makeFoodItem(kind: .external))
        await sut.onAppear()
        XCTAssertEqual(sut.photoPillState, .hidden)
    }

    @MainActor
    func test_onPhotoSent_onSuccess_movesToAwaitingApproval() async {
        let sut = makeSUT(item: makeFoodItem(kind: .catalogue))
        await sut.onPhotoSent(Data([1]))
        XCTAssertEqual(sut.photoPillState, .awaitingApproval)
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onPhotoSent_onFailure_staysWhereItWasAndAlerts() async {
        let sut = makeSUT(
            item: makeFoodItem(kind: .catalogue),
            submitPhotoSuggestion: SubmitPhotoSuggestionUseCaseFake(errorToThrow: URLError(.timedOut)),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(stubbedItem: makeFoodItem())
        )
        await sut.onAppear()
        await sut.onPhotoSent(Data([1]))
        XCTAssertEqual(sut.photoPillState, .empty)
        XCTAssertNotNil(sut.alertItem)
    }

    @MainActor
    func test_onAppear_calledAgain_doesNotLookUpThePhotoTwice() async throws {
        let photo = try XCTUnwrap(URL(string: "https://example.com/catalogue.jpg"))
        let lookup = CountingFetchFoodItemByBarcodeFake(item: makeFoodItem(photoURL: photo))
        let sut = makeSUT(item: makeFoodItem(kind: .catalogue), fetchFoodItemByBarcode: lookup)
        await sut.onAppear()
        await sut.onAppear()
        XCTAssertEqual(lookup.callCount, 1, "the screen reappears after every pushed child, which must not cost a read each time")
        XCTAssertEqual(sut.photoURL, photo)
    }

    @MainActor
    func test_onAppear_afterAFailedLookup_triesAgain() async throws {
        let lookup = CountingFetchFoodItemByBarcodeFake(item: nil, error: URLError(.timedOut))
        let sut = makeSUT(item: makeFoodItem(kind: .catalogue), fetchFoodItemByBarcode: lookup)
        await sut.onAppear()
        await sut.onAppear()
        XCTAssertEqual(lookup.callCount, 2)
    }

    @MainActor
    func test_onAppear_whenAnExternalSnapshotHasNoPhoto_loadsItFromOpenFoodFacts() async throws {
        let photo = try XCTUnwrap(URL(string: "https://images.openfoodfacts.org/front.jpg"))
        let sut = makeSUT(
            item: makeFoodItem(kind: .external),
            fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(stubbedItem: makeFoodItem(kind: .external, photoURL: photo))
        )
        await sut.onAppear()
        XCTAssertEqual(sut.photoURL, photo)
    }

    @MainActor
    func test_onAppear_whenTheLookupFails_showsNoPhotoInsteadOfAnError() async {
        let sut = makeSUT(
            item: makeFoodItem(kind: .external),
            fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(shouldThrow: true)
        )
        await sut.onAppear()
        XCTAssertNil(sut.photoURL)
        XCTAssertNil(sut.alertItem, "a missing photo must be invisible, never an alert")
    }

    @MainActor
    func test_onAppear_forACreatedMeal_neverLooksUpAPhoto() async {
        let sut = makeSUT(
            item: makeFoodItem(kind: .createdMeal),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(stubbedItem: makeFoodItem(photoURL: URL(string: "https://example.com/x.jpg")))
        )
        await sut.onAppear()
        XCTAssertNil(sut.photoURL)
    }

    @MainActor
    func test_onAppear_whenSelectedDateIsEarlierToday_refreshesItToNowAndUpdatesTheMealTypeDefault() async {
        let cal = Calendar.current
        let staleTime = cal.date(byAdding: .hour, value: -6, to: .now) ?? .now
        let spy = SaveFoodConsumedUseCaseSpy()
        let sut = makeSUT(saveFoodConsumed: spy, selectedDate: staleTime)

        await sut.onAppear()
        await sut.onConfirm()

        let capturedDate = try? XCTUnwrap(spy.capturedDate)
        XCTAssertLessThan(
            abs((capturedDate ?? .distantPast).timeIntervalSinceNow),
            5,
            "the quantity screen must stamp a same-day entry with the time it was actually opened, not a snapshot taken "
                + "hours earlier by the Dashboard — otherwise it keeps landing in whatever meal window was current back then"
        )
    }

    @MainActor
    func test_onAppear_whenUserAlreadyPickedAMealType_doesNotOverrideItWhileRefreshingTheDate() async {
        let cal = Calendar.current
        let staleTime = cal.date(byAdding: .hour, value: -6, to: .now) ?? .now
        let sut = makeSUT(selectedDate: staleTime, mealTypes: [makeMealType(id: "dinner", hour: 18, endHour: 21)])
        sut.onMealTypeSelected("dinner")

        await sut.onAppear()

        XCTAssertEqual(sut.selectedMealTypeId, "dinner", "refreshing the stale date on appear must not clobber an explicit user pick")
    }

    func test_unitOptions_ordersCataloguePortionBeforeGramsBeforeHundredGrams() {
        let slice = FoodPortionDomain(name: "1 plátek", grams: 30)
        let sut = makeSUT(item: makeFoodItem(portions: [slice]))
        XCTAssertEqual(sut.unitOptions, [.portion(slice), .grams, .hundredGrams])
    }

    @MainActor
    func test_unitOptions_ordersPersonalPortionsBeforeCataloguePortionsAndGenericUnits() async {
        let cataloguePortion = FoodPortionDomain(name: "1 balení", grams: 250)
        let personalPortion = FoodPortionDomain(name: "1 hrnek", grams: 40)
        let sut = makeSUT(
            item: makeFoodItem(portions: [cataloguePortion]),
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [personalPortion])
        )
        await sut.onAppear()
        XCTAssertEqual(
            sut.unitOptions,
            [.portion(personalPortion), .portion(cataloguePortion), .grams, .hundredGrams],
            "ADR 0030: the user's own shortcuts lead the list, ahead of the item's canonical portions"
        )
    }

    func test_defaultUnit_withCataloguePortions_returnsFirstPortion() {
        let firstPortion = FoodPortionDomain(name: "1 balení", grams: 80)
        let secondPortion = FoodPortionDomain(name: "1 plátek", grams: 30)
        let item = makeFoodItem(portions: [firstPortion, secondPortion])
        XCTAssertEqual(
            FoodQuantityViewModel.defaultUnit(for: item),
            .portion(firstPortion),
            "a catalogue-defined portion is the fastest way to log a packaged food, so it must be pre-selected"
        )
    }

    func test_defaultUnit_withoutCataloguePortions_returnsGrams() {
        let item = makeFoodItem(portions: [])
        XCTAssertEqual(FoodQuantityViewModel.defaultUnit(for: item), .grams)
    }

    @MainActor
    func test_onAppear_withCatalogueItem_fetchesPersonalPortions() async {
        let stubbedPortion = FoodPortionDomain(name: "1 balení", grams: 33)
        let sut = makeSUT(
            item: makeFoodItem(kind: .catalogue),
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [stubbedPortion])
        )
        await sut.onAppear()
        XCTAssertEqual(sut.personalPortions, [stubbedPortion])
    }

    @MainActor
    func test_onAppear_withPersonalPortions_movesDefaultToFirstPersonalPortion() async {
        let cataloguePortion = FoodPortionDomain(name: "1 balení", grams: 250)
        let personalPortion = FoodPortionDomain(name: "1 hrnek", grams: 40)
        let sut = makeSUT(
            item: makeFoodItem(portions: [cataloguePortion]),
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [personalPortion]),
            unit: FoodQuantityViewModel.defaultUnit(for: makeFoodItem(portions: [cataloguePortion]))
        )
        await sut.onAppear()
        XCTAssertEqual(
            sut.unit,
            .portion(personalPortion),
            "ADR 0030: the first option in the list is always the preselected unit, so once personal portions resolve the default follows them"
        )
        XCTAssertEqual(sut.quantity, 1, "the step-2 reselection must not be treated as a unit change and rescale the quantity")
    }

    @MainActor
    func test_onAppear_withPersonalPortionsAndNoCataloguePortion_resetsQuantityFromTheGramsFallbackDefault() async {
        let personalPortion = FoodPortionDomain(name: "1 hrnek", grams: 40)
        let sut = makeSUT(
            item: makeFoodItem(portions: []),
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [personalPortion]),
            quantity: 100,
            unit: .grams
        )
        await sut.onAppear()
        XCTAssertEqual(
            sut.quantity,
            1,
            "a portion resolving into the plain-grams default (quantity 100, ADR 0030) must reset to 1, " +
                "or the screen would open at 100 × 1 hrnek instead of 1 × 1 hrnek"
        )
    }

    @MainActor
    func test_onAppear_withoutPersonalPortions_keepsSynchronousDefault() async {
        let cataloguePortion = FoodPortionDomain(name: "1 balení", grams: 250)
        let sut = makeSUT(
            item: makeFoodItem(portions: [cataloguePortion]),
            unit: .portion(cataloguePortion)
        )
        await sut.onAppear()
        XCTAssertEqual(sut.unit, .portion(cataloguePortion))
    }

    @MainActor
    func test_onAppear_withExternalItem_doesNotSurfacePersonalPortions() async {
        let stubbedPortion = FoodPortionDomain(name: "1 balení", grams: 33)
        let sut = makeSUT(
            item: makeFoodItem(kind: .external),
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [stubbedPortion])
        )
        await sut.onAppear()
        XCTAssertTrue(
            sut.personalPortions.isEmpty,
            "OpenFoodFacts items have no reliable package size to key a personal portion off (design 0008)"
        )
    }

    func test_canReportIncorrectData_onlyTrueForCatalogueKind() {
        XCTAssertTrue(makeSUT(item: makeFoodItem(kind: .catalogue)).canReportIncorrectData)
        XCTAssertFalse(makeSUT(item: makeFoodItem(kind: .external)).canReportIncorrectData, "an OpenFoodFacts item is not ours to correct")
    }

    @MainActor
    func test_onAppear_whenAlreadyReported_setsHasReportedCurrentItem() async {
        let sut = makeSUT(
            item: makeFoodItem(kind: .catalogue),
            fetchMyFoodItemReport: FetchMyFoodItemReportUseCaseFake(
                stubbedReport: makeReport(barcode: "test")
            )
        )
        await sut.onAppear()
        XCTAssertTrue(sut.hasReportedCurrentItem)
    }

    @MainActor
    func test_onReportSubmitted_whenSucceeds_marksAsReported() async {
        let sut = makeSUT(item: makeFoodItem(kind: .catalogue))
        sut.reportReasonText = "wrong calories"
        await sut.onReportSubmitted()
        XCTAssertTrue(sut.hasReportedCurrentItem)
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onReportSubmitted_whenReasonTooLong_showsAlertAndDoesNotMarkAsReported() async {
        let sut = makeSUT(
            item: makeFoodItem(kind: .catalogue),
            submitFoodItemReport: SubmitFoodItemReportUseCaseFake(errorToThrow: FoodItemReportError.reasonTooLong)
        )
        sut.reportReasonText = String(repeating: "a", count: 501)
        await sut.onReportSubmitted()
        XCTAssertFalse(sut.hasReportedCurrentItem)
        XCTAssertEqual(sut.alertItem?.title, L10n.FoodItemReport.errorReasonTooLong)
    }

    @MainActor
    func test_onPortionsManagerOpened_seedsOneBlankDraftRegardlessOfCurrentGrams() {
        let sut = makeSUT(quantity: 1000, unit: .grams)
        sut.onPortionsManagerOpened()
        XCTAssertEqual(sut.portionDrafts.map(\.name), [""])
        XCTAssertEqual(
            sut.portionDrafts.map(\.gramsText),
            [""],
            "a portion is a reusable shortcut; the quantity being weighed right now (e.g. a whole loaf) is not its size"
        )
    }

    @MainActor
    func test_arePortionDraftsComplete_isFalseUntilEveryDraftHasNameAndGrams() {
        let sut = makeSUT()
        XCTAssertFalse(sut.arePortionDraftsComplete, "the always-present empty row must keep the add button disabled")
        sut.portionDrafts[0].name = "1 balení"
        XCTAssertFalse(sut.arePortionDraftsComplete)
        sut.portionDrafts[0].gramsText = "33"
        XCTAssertTrue(sut.arePortionDraftsComplete)
        sut.onAddPortionDraftTapped()
        XCTAssertFalse(sut.arePortionDraftsComplete, "a freshly added empty row must disable the add button again")
    }

    @MainActor
    func test_canSavePortionDrafts_isTrueWhenAtLeastOneDraftIsCompleteEvenIfAnotherIsEmpty() {
        let sut = makeSUT()
        XCTAssertFalse(sut.canSavePortionDrafts)
        sut.portionDrafts[0].name = "1 balení"
        sut.portionDrafts[0].gramsText = "33"
        sut.onAddPortionDraftTapped()
        XCTAssertTrue(
            sut.canSavePortionDrafts,
            "the row added with the plus button is still empty, but the completed row above it is unsaved and must be savable"
        )
    }

    @MainActor
    func test_onSavePersonalPortions_skipsEmptyDrafts() async {
        let sut = makeSUT()
        sut.portionDrafts = [
            FoodPortionDraft(name: "1 balení", gramsText: "33"),
            FoodPortionDraft(name: "", gramsText: "")
        ]
        await sut.onSavePersonalPortions()
        XCTAssertEqual(sut.personalPortions, [FoodPortionDomain(name: "1 balení", grams: 33)])
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onDeletePortionDraft_whenDeletingTheLastDraft_leavesOneEmptyDraft() {
        let sut = makeSUT()
        sut.portionDrafts[0].name = "1 balení"
        sut.onDeletePortionDraft(sut.portionDrafts[0])
        XCTAssertEqual(sut.portionDrafts.map(\.name), [""], "the screen must always show at least one row")
    }

    @MainActor
    func test_onSavePersonalPortions_whenSaveSucceeds_appendsAllDraftsAndResetsToOneEmptyDraft() async {
        let sut = makeSUT()
        sut.portionDrafts = [
            FoodPortionDraft(name: "1 balení", gramsText: "33"),
            FoodPortionDraft(name: "1 lžíce", gramsText: "15")
        ]
        await sut.onSavePersonalPortions()
        XCTAssertEqual(
            sut.personalPortions,
            [FoodPortionDomain(name: "1 balení", grams: 33), FoodPortionDomain(name: "1 lžíce", grams: 15)]
        )
        XCTAssertNil(sut.alertItem)
        XCTAssertEqual(sut.portionDrafts.map(\.name), [""])
        XCTAssertEqual(sut.portionDrafts.map(\.gramsText), [""])
    }

    @MainActor
    func test_onSavePersonalPortions_whenSaveFails_restoresPreAddSnapshotEvenWithADuplicateNameAndGrams() async {
        let existing = FoodPortionDomain(name: "1 lžíce", grams: 15)
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [existing]),
            saveFoodItemPersonalPortions: SaveFoodItemPersonalPortionsUseCaseFake(shouldThrow: true)
        )
        await sut.onAppear()
        sut.portionDrafts = [FoodPortionDraft(name: existing.name, gramsText: "15")]
        await sut.onSavePersonalPortions()
        XCTAssertEqual(
            sut.personalPortions,
            [existing],
            "a failed save must restore the pre-add snapshot, not filter by (name, grams) equality — " +
                "a value-based filter also drops an already-saved portion that happens to share the new one's name and grams"
        )
        XCTAssertEqual(sut.alertItem?.title, L10n.MyPortions.errorSaveFailed)
    }

    @MainActor
    func test_onSavePersonalPortions_whenTheEarlierLoadFailed_keepsTheStoredPortions() async {
        let stored = FoodPortionDomain(name: "kus", grams: 40)
        let save = SaveFoodItemPersonalPortionsSpy()
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsSequenceFake([
                { throw URLError(.unknown) },
                { [stored] }
            ]),
            saveFoodItemPersonalPortions: save
        )
        await sut.onAppear()
        sut.portionDrafts = [FoodPortionDraft(name: "balení", gramsText: "250")]
        await sut.onSavePersonalPortions()
        XCTAssertEqual(
            save.savedPortions,
            [[stored, FoodPortionDomain(name: "balení", grams: 250)]],
            "saving overwrites the whole list, so the stored portions must be part of it"
        )
    }

    @MainActor
    func test_onSavePersonalPortions_whenPortionsCannotBeLoaded_savesNothing() async {
        let save = SaveFoodItemPersonalPortionsSpy()
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(shouldThrow: true),
            saveFoodItemPersonalPortions: save
        )
        sut.portionDrafts = [FoodPortionDraft(name: "balení", gramsText: "250")]
        await sut.onSavePersonalPortions()
        XCTAssertTrue(save.savedPortions.isEmpty)
        XCTAssertEqual(sut.alertItem?.title, L10n.MyPortions.errorSaveFailed)
        XCTAssertEqual(sut.portionDrafts.map(\.name), ["balení"], "the typed portion must stay for another try")
    }

    @MainActor
    func test_onAppear_resolvingAfterAPortionWasSaved_doesNotDropIt() async {
        let stored = FoodPortionDomain(name: "kus", grams: 40)
        let (started, startedContinuation) = AsyncStream.makeStream(of: Void.self)
        let (gate, gateContinuation) = AsyncStream.makeStream(of: Void.self)
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsSequenceFake([
                {
                    startedContinuation.finish()
                    for await _ in gate {}
                    return [stored]
                },
                { [stored] }
            ])
        )
        let appear = Task { await sut.onAppear() }
        for await _ in started {}
        sut.portionDrafts = [FoodPortionDraft(name: "balení", gramsText: "250")]
        await sut.onSavePersonalPortions()
        gateContinuation.finish()
        await appear.value
        XCTAssertEqual(sut.personalPortions, [stored, FoodPortionDomain(name: "balení", grams: 250)])
    }

    @MainActor
    func test_onSavePersonalPortions_whenGramsFieldIsBlank_showsAlertAndDoesNotSave() async {
        let sut = makeSUT()
        sut.portionDrafts = [FoodPortionDraft(name: "1 balení", gramsText: "")]
        await sut.onSavePersonalPortions()
        XCTAssertTrue(
            sut.personalPortions.isEmpty,
            "an unparseable grams field must not silently save a zero-gram portion"
        )
        XCTAssertEqual(sut.alertItem?.title, L10n.FoodPortion.errorInvalidGrams)
    }

    @MainActor
    func test_onDeletePersonalPortion_whenSaveSucceeds_removesPortion() async {
        let portion = FoodPortionDomain(name: "1 balení", grams: 33)
        let sut = makeSUT(fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [portion]))
        await sut.onAppear()
        await sut.onDeletePersonalPortion(portion)
        XCTAssertTrue(sut.personalPortions.isEmpty)
    }

    @MainActor
    func test_onDeletePersonalPortion_whenSaveFails_restoresPortionAndShowsAlert() async {
        let portion = FoodPortionDomain(name: "1 balení", grams: 33)
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [portion]),
            saveFoodItemPersonalPortions: SaveFoodItemPersonalPortionsUseCaseFake(shouldThrow: true)
        )
        await sut.onAppear()
        await sut.onDeletePersonalPortion(portion)
        XCTAssertEqual(sut.personalPortions, [portion])
        XCTAssertEqual(sut.alertItem?.title, L10n.MyPortions.errorDeleteFailed)
    }

    @MainActor
    func test_onDeletePersonalPortion_whenPortionIsSelectedUnit_switchesToGramsKeepingAmount() async {
        let portion = FoodPortionDomain(name: "1 hrnek", grams: 40)
        let sut = makeSUT(fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [portion]))
        await sut.onAppear()
        sut.quantity = 2
        await sut.onDeletePersonalPortion(portion)
        XCTAssertEqual(sut.unit, .grams, "a deleted portion is no longer a picker option, so it cannot stay selected")
        XCTAssertEqual(sut.grams, 80, "removing a shortcut must not change the amount the user is about to log")
    }

    @MainActor
    func test_onDeletePersonalPortion_whenSaveFails_restoresSelectedUnit() async {
        let portion = FoodPortionDomain(name: "1 hrnek", grams: 40)
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [portion]),
            saveFoodItemPersonalPortions: SaveFoodItemPersonalPortionsUseCaseFake(shouldThrow: true)
        )
        await sut.onAppear()
        await sut.onDeletePersonalPortion(portion)
        XCTAssertEqual(sut.unit, .portion(portion))
        XCTAssertEqual(sut.quantity, 1)
    }

    @MainActor
    func test_unitOptions_forMeal_listsEachPortionOnce() {
        let portion = FoodPortionDomain(name: "1 miska", grams: 250)
        let meal = makeMeal(portions: [portion])
        let sut = makeSUT(item: meal.asFoodItem(), meal: meal)
        XCTAssertEqual(
            sut.unitOptions,
            [.portion(portion), .grams, .hundredGrams],
            "the meal's portions live on the meal itself, so item.portions must not be listed a second time"
        )
    }

    @MainActor
    func test_onSavePersonalPortions_forMeal_writesPortionsToMealAndNotifiesParent() async {
        let existing = FoodPortionDomain(name: "1 miska", grams: 250)
        let meal = makeMeal(portions: [existing])
        var notifiedMeal: MyCreatedMealDomain?
        let sut = makeSUT(item: meal.asFoodItem(), meal: meal, onSaved: {}) { notifiedMeal = $0 }
        sut.portionDrafts = [FoodPortionDraft(name: "1 lžíce", gramsText: "15")]
        await sut.onSavePersonalPortions()
        let expected = [existing, FoodPortionDomain(name: "1 lžíce", grams: 15)]
        XCTAssertEqual(sut.personalPortions, expected)
        XCTAssertEqual(notifiedMeal?.portions, expected, "the parent list must see the new portion, or reopening the meal would lose it")
    }

    @MainActor
    func test_onSavePersonalPortions_forMeal_whenSaveFails_restoresPortionsAndDoesNotNotifyParent() async {
        let existing = FoodPortionDomain(name: "1 miska", grams: 250)
        let meal = makeMeal(portions: [existing])
        var wasNotified = false
        let sut = makeSUT(
            item: meal.asFoodItem(),
            meal: meal,
            updateMyCreatedMeal: UpdateMyCreatedMealUseCaseFake(shouldThrow: true),
            onSaved: {}
        ) { _ in wasNotified = true }
        sut.portionDrafts = [FoodPortionDraft(name: "1 lžíce", gramsText: "15")]
        await sut.onSavePersonalPortions()
        XCTAssertEqual(sut.personalPortions, [existing])
        XCTAssertFalse(wasNotified)
        XCTAssertEqual(sut.alertItem?.title, L10n.MyPortions.errorSaveFailed)
    }

    @MainActor
    func test_onDeletePersonalPortion_forMeal_removesPortionFromMealAndNotifiesParent() async {
        let portion = FoodPortionDomain(name: "1 miska", grams: 250)
        let meal = makeMeal(portions: [portion])
        var notifiedMeal: MyCreatedMealDomain?
        let sut = makeSUT(item: meal.asFoodItem(), meal: meal, onSaved: {}) { notifiedMeal = $0 }
        await sut.onDeletePersonalPortion(portion)
        XCTAssertTrue(sut.personalPortions.isEmpty)
        XCTAssertEqual(notifiedMeal?.portions, [])
    }

    @MainActor
    func test_onAppear_afterTheQuantityWasTyped_keepsTheTypedGrams() async {
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(
                stubbedPortions: [FoodPortionDomain(name: "1 hrnek", grams: 40)]
            ),
            quantity: 100,
            unit: .grams
        )
        sut.onQuantityEdited(250)

        await sut.onAppear()

        XCTAssertEqual(sut.grams, 250, "a late default portion must not replace the typed amount")
    }

    @MainActor
    func test_onAppear_runningAgainAfterTheQuantityChanged_keepsIt() async {
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(
                stubbedPortions: [FoodPortionDomain(name: "1 hrnek", grams: 40)]
            )
        )
        await sut.onAppear()
        sut.quantity = 2.5

        await sut.onAppear()

        XCTAssertEqual(sut.grams, 100, "returning from a pushed screen runs onAppear again and must not reset the amount")
    }

    @MainActor
    func test_onAppear_runningAgainAfterTheSelectedPortionWasDeleted_staysOnGrams() async {
        let first = FoodPortionDomain(name: "1 hrnek", grams: 40)
        let second = FoodPortionDomain(name: "1 balení", grams: 500)
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [first, second])
        )
        await sut.onAppear()
        await sut.onDeletePersonalPortion(first)

        await sut.onAppear()

        XCTAssertEqual(sut.unit, .grams, "the default is chosen once, not again after the user removed it")
        XCTAssertEqual(sut.grams, 40)
    }

    @MainActor
    func test_onConfirm_whenPersonalPortionsArriveWhileConfirming_keepsTheShownAmount() async {
        let (portionsStarted, portionsStartedContinuation) = AsyncStream.makeStream(of: Void.self)
        let (portionsGate, portionsGateContinuation) = AsyncStream.makeStream(of: Void.self)
        let fetchMealTypes = GatedFetchMealTypesFake()
        let sut = makeSUT(
            saveFoodConsumed: SaveFoodConsumedUseCaseFake(shouldThrow: true),
            fetchMealTypes: fetchMealTypes,
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsSequenceFake([
                {
                    portionsStartedContinuation.finish()
                    for await _ in portionsGate {}
                    return [FoodPortionDomain(name: "krajíc", grams: 40)]
                }
            ])
        )
        let appear = Task { await sut.onAppear() }
        for await _ in portionsStarted {}
        let confirm = Task { await sut.onConfirm() }
        for await _ in fetchMealTypes.started {}
        portionsGateContinuation.finish()
        await appear.value
        fetchMealTypes.open()
        await confirm.value

        XCTAssertEqual(sut.grams, 100, "after a failed save the next Add must log what the user confirmed")
        XCTAssertEqual(sut.personalPortions.map(\.name), ["krajíc"])
    }

    @MainActor
    func test_onConfirm_whenTheQuantityChangesWhileConfirming_savesTheConfirmedAmount() async {
        let save = SaveFoodConsumedUseCaseSpy()
        let fetchMealTypes = GatedFetchMealTypesFake()
        let sut = makeSUT(saveFoodConsumed: save, fetchMealTypes: fetchMealTypes, quantity: 100, unit: .grams)
        let confirm = Task { await sut.onConfirm() }
        for await _ in fetchMealTypes.started {}
        sut.onQuantityEdited(40)
        fetchMealTypes.open()
        await confirm.value

        XCTAssertEqual(save.capturedGrams, 100)
    }

    @MainActor
    func test_onSavePersonalPortions_keepsADraftAddedWhileSaving() async {
        let (started, startedContinuation) = AsyncStream.makeStream(of: Void.self)
        let (gate, gateContinuation) = AsyncStream.makeStream(of: Void.self)
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsSequenceFake([
                {
                    startedContinuation.finish()
                    for await _ in gate {}
                    return []
                }
            ])
        )
        sut.portionDrafts = [FoodPortionDraft(name: "balení", gramsText: "250")]
        let save = Task { await sut.onSavePersonalPortions() }
        for await _ in started {}
        XCTAssertTrue(sut.isSavingPortions)
        sut.portionDrafts.append(FoodPortionDraft(name: "kus", gramsText: "40"))
        gateContinuation.finish()
        await save.value

        XCTAssertEqual(sut.portionDrafts.map(\.name), ["kus"], "a row that was not saved must not be thrown away")
        XCTAssertFalse(sut.isSavingPortions)
    }

    @MainActor
    func test_onSavePersonalPortions_whileSaving_ignoresASecondSave() async {
        let spy = SaveFoodItemPersonalPortionsSpy()
        let (started, startedContinuation) = AsyncStream.makeStream(of: Void.self)
        let (gate, gateContinuation) = AsyncStream.makeStream(of: Void.self)
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsSequenceFake([
                {
                    startedContinuation.finish()
                    for await _ in gate {}
                    return []
                },
                { [] }
            ]),
            saveFoodItemPersonalPortions: spy
        )
        sut.portionDrafts = [FoodPortionDraft(name: "balení", gramsText: "250")]
        let first = Task { await sut.onSavePersonalPortions() }
        for await _ in started {}
        await sut.onSavePersonalPortions()
        gateContinuation.finish()
        await first.value

        XCTAssertEqual(spy.savedPortions, [[FoodPortionDomain(name: "balení", grams: 250)]])
    }

    @MainActor
    func test_onSavePersonalPortions_afterAFailedSave_canBeRetried() async {
        let sut = makeSUT(saveFoodItemPersonalPortions: SaveFoodItemPersonalPortionsUseCaseFake(shouldThrow: true))
        sut.portionDrafts = [FoodPortionDraft(name: "balení", gramsText: "250")]
        await sut.onSavePersonalPortions()

        XCTAssertFalse(sut.isSavingPortions)
        XCTAssertEqual(sut.portionDrafts.map(\.name), ["balení"])
    }

    @MainActor
    func test_onAppear_runningAgain_resolvingAfterAPortionWasSaved_doesNotDropIt() async {
        let stored = FoodPortionDomain(name: "kus", grams: 40)
        let (started, startedContinuation) = AsyncStream.makeStream(of: Void.self)
        let (gate, gateContinuation) = AsyncStream.makeStream(of: Void.self)
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsSequenceFake([
                { [stored] },
                {
                    startedContinuation.finish()
                    for await _ in gate {}
                    return [stored]
                }
            ])
        )
        await sut.onAppear()
        let appear = Task { await sut.onAppear() }
        for await _ in started {}
        sut.portionDrafts = [FoodPortionDraft(name: "balení", gramsText: "250")]
        await sut.onSavePersonalPortions()
        gateContinuation.finish()
        await appear.value

        XCTAssertEqual(
            sut.personalPortions,
            [stored, FoodPortionDomain(name: "balení", grams: 250)],
            "the next save writes the whole list, so a stale read would delete the portion from storage"
        )
    }

    @MainActor
    func test_onAppear_resolvingWhileAPortionIsBeingWritten_keepsTheShownList() async {
        let stored = FoodPortionDomain(name: "kus", grams: 40)
        let save = GatedSaveFoodItemPersonalPortionsFake()
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsSequenceFake([{ [stored] }, { [stored] }]),
            saveFoodItemPersonalPortions: save
        )
        await sut.onAppear()
        sut.portionDrafts = [FoodPortionDraft(name: "balení", gramsText: "250")]
        let saving = Task { await sut.onSavePersonalPortions() }
        for await _ in save.started {}
        await sut.onAppear()
        save.open()
        await saving.value

        XCTAssertEqual(sut.personalPortions, [stored, FoodPortionDomain(name: "balení", grams: 250)])
    }

    @MainActor
    func test_onDeletePersonalPortion_whileSaving_isIgnored() async {
        let stored = FoodPortionDomain(name: "kus", grams: 40)
        let save = GatedSaveFoodItemPersonalPortionsFake()
        let sut = makeSUT(
            fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(stubbedPortions: [stored]),
            saveFoodItemPersonalPortions: save
        )
        await sut.onAppear()
        sut.portionDrafts = [FoodPortionDraft(name: "balení", gramsText: "250")]
        let saving = Task { await sut.onSavePersonalPortions() }
        for await _ in save.started {}
        await sut.onDeletePersonalPortion(stored)
        save.open()
        await saving.value

        XCTAssertEqual(
            save.savedPortions,
            [[stored, FoodPortionDomain(name: "balení", grams: 250)]],
            "two writes of the whole list at once can roll back to a list storage no longer holds"
        )
        XCTAssertEqual(sut.personalPortions, [stored, FoodPortionDomain(name: "balení", grams: 250)])
    }

    @MainActor
    func test_onPortionsManagerOpened_whileSaving_keepsTheRowsForARetry() async {
        let save = GatedSaveFoodItemPersonalPortionsFake(shouldThrow: true)
        let sut = makeSUT(saveFoodItemPersonalPortions: save)
        sut.portionDrafts = [FoodPortionDraft(name: "balení", gramsText: "250")]
        let saving = Task { await sut.onSavePersonalPortions() }
        for await _ in save.started {}
        sut.onPortionsManagerOpened()
        save.open()
        await saving.value

        XCTAssertEqual(sut.portionDrafts.map(\.name), ["balení"])
    }

    // MARK: - Helpers

    private func makeMeal(portions: [FoodPortionDomain]) -> MyCreatedMealDomain {
        MyCreatedMealDomain(
            id: "meal",
            name: "Guláš",
            ingredients: [
                MyCreatedMealIngredientDomain(
                    foodItemId: "beef",
                    czName: "Hovězí",
                    skName: "Hovězí",
                    engName: "Beef",
                    grams: 200,
                    nutrition: FoodNutritionValues(
                        energyKJ: 1000,
                        caloriesPerHundredGrams: 240,
                        fat: 15,
                        fatSaturated: 6,
                        fatUnsaturatedFattyAcids: 9,
                        carbohydrate: 0,
                        carbohydratePureSugar: 0,
                        fiber: 0,
                        protein: 26,
                        salt: 0.1
                    )
                )
            ],
            createdAt: .now,
            updatedAt: .now,
            portions: portions
        )
    }

    private func makeSUT(
        item: FoodItemDomain? = nil,
        saveFoodConsumed: any SaveFoodConsumedUseCaseProtocol = SaveFoodConsumedUseCaseFake(),
        recordFoodFrequency: any RecordFoodFrequencyUseCaseProtocol = RecordFoodFrequencyUseCaseFake(),
        fetchMealTypes: any FetchMealTypesUseCaseProtocol = FetchMealTypesUseCaseFake(),
        selectedDate: Date = .now,
        mealTypes: [MealTypeDomain] = [],
        isFavourite: Bool = false,
        addFavouriteFood: any AddFavouriteFoodUseCaseProtocol = AddFavouriteFoodUseCaseFake(),
        removeFavouriteFood: any RemoveFavouriteFoodUseCaseProtocol = RemoveFavouriteFoodUseCaseFake(),
        fetchFoodItemPersonalPortions: any FetchFoodItemPersonalPortionsUseCaseProtocol = FetchFoodItemPersonalPortionsUseCaseFake(),
        saveFoodItemPersonalPortions: any SaveFoodItemPersonalPortionsUseCaseProtocol = SaveFoodItemPersonalPortionsUseCaseFake(),
        fetchMyFoodItemReport: any FetchMyFoodItemReportUseCaseProtocol = FetchMyFoodItemReportUseCaseFake(),
        submitFoodItemReport: any SubmitFoodItemReportUseCaseProtocol = SubmitFoodItemReportUseCaseFake(),
        fetchMyPhotoSuggestion: any FetchMyPhotoSuggestionUseCaseProtocol = FetchMyPhotoSuggestionUseCaseFake(),
        submitPhotoSuggestion: any SubmitPhotoSuggestionUseCaseProtocol = SubmitPhotoSuggestionUseCaseFake(),
        meal: MyCreatedMealDomain? = nil,
        updateMyCreatedMeal: any UpdateMyCreatedMealUseCaseProtocol = UpdateMyCreatedMealUseCaseFake(),
        fetchFoodItemByBarcode: any FetchFoodItemByBarcodeUseCaseProtocol = FetchFoodItemByBarcodeUseCaseFake(),
        fetchFoodByBarcodeExternally: any FetchFoodByBarcodeExternallyUseCaseProtocol = FetchFoodByBarcodeExternallyUseCaseFake(),
        onSaved: @escaping () -> Void = {},
        onMealUpdated: @escaping (MyCreatedMealDomain) -> Void = { _ in },
        onFavouriteChanged: @escaping (String, Bool) -> Void = { _, _ in },
        quantity: Double = 1,
        unit: FoodQuantityUnit = .hundredGrams
    ) -> FoodQuantityViewModel {
        let sut = FoodQuantityViewModel(
            item: item ?? makeFoodItem(),
            saveFoodConsumed: saveFoodConsumed,
            recordFoodFrequency: recordFoodFrequency,
            fetchMealTypes: fetchMealTypes,
            selectedDate: selectedDate,
            mealTypes: mealTypes,
            isFavourite: isFavourite,
            addFavouriteFood: addFavouriteFood,
            removeFavouriteFood: removeFavouriteFood,
            fetchFoodItemPersonalPortions: fetchFoodItemPersonalPortions,
            saveFoodItemPersonalPortions: saveFoodItemPersonalPortions,
            fetchMyFoodItemReport: fetchMyFoodItemReport,
            submitFoodItemReport: submitFoodItemReport,
            fetchMyPhotoSuggestion: fetchMyPhotoSuggestion,
            submitPhotoSuggestion: submitPhotoSuggestion,
            meal: meal,
            updateMyCreatedMeal: updateMyCreatedMeal,
            fetchFoodItemByBarcode: fetchFoodItemByBarcode,
            fetchFoodByBarcodeExternally: fetchFoodByBarcodeExternally,
            onSaved: onSaved,
            onMealUpdated: onMealUpdated,
            onFavouriteChanged: onFavouriteChanged,
            quantity: quantity,
            unit: unit
        )
        addTeardownBlock { [weak sut] in
            XCTAssertNil(sut, "FoodQuantityViewModel leaked — potential retain cycle")
        }
        return sut
    }

    private func makeMealType(id: String, hour: Int, endHour: Int, minute: Int = 0) -> MealTypeDomain {
        MealTypeDomain(id: id, name: "Meal \(id)", startMinutes: hour * 60 + minute, endMinutes: endHour * 60 + minute)
    }

    private func makeFoodItem(
        kind: FoodItemKind = .catalogue,
        caloriesPerHundredGrams: Double = 100,
        fiber: Double? = 0,
        portions: [FoodPortionDomain] = [],
        alcoholByVolume: Double? = nil,
        photoURL: URL? = nil
    ) -> FoodItemDomain {
        FoodItemDomain(
            id: "test",
            kind: kind,
            czName: "Tvaroh",
            skName: "Tvaroh",
            engName: "Cottage cheese",
            weight: 100,
            date: .now,
            energyKJ: 400,
            caloriesPerHundredGrams: caloriesPerHundredGrams,
            fat: 2,
            fatSaturated: 1,
            fatUnsaturatedFattyAcids: 1,
            carbohydrate: 4,
            carbohydratePureSugar: 3,
            fiber: fiber,
            protein: 13,
            salt: 0.1,
            portions: portions,
            alcoholByVolume: alcoholByVolume,
            photoURL: photoURL
        )
    }
}

private final class SaveFoodConsumedUseCaseSpy: SaveFoodConsumedUseCaseProtocol {

    // MARK: - Properties

    private(set) var wasCalled = false
    private(set) var capturedMealTypeId: String?
    private(set) var capturedDate: Date?
    private(set) var capturedGrams: Double?

    // MARK: - Functions

    func callAsFunction(_ item: FoodItemDomain, grams: Double, date: Date, mealTypeId: String?) async throws {
        wasCalled = true
        capturedGrams = grams
        capturedMealTypeId = mealTypeId
        capturedDate = date
    }
}

private final class RecordFoodFrequencyUseCaseSpy: RecordFoodFrequencyUseCaseProtocol {

    // MARK: - Properties

    private(set) var recordedItems: [FoodItemDomain] = []
    private let onRecord: () -> Void

    // MARK: - Init

    init(onRecord: @escaping () -> Void = {}) {
        self.onRecord = onRecord
    }

    // MARK: - Functions

    func callAsFunction(_ item: FoodItemDomain, date: Date) async throws {
        recordedItems.append(item)
        onRecord()
    }
}

private struct RecordFoodFrequencyUseCaseNeverFinishing: RecordFoodFrequencyUseCaseProtocol {

    // MARK: - Functions

    func callAsFunction(_ item: FoodItemDomain, date: Date) async throws {
        try await Task.sleep(for: .seconds(60))
    }
}

private final class CountingFetchFoodItemByBarcodeFake: FetchFoodItemByBarcodeUseCaseProtocol {
    private(set) var callCount = 0
    private let item: FoodItemDomain?
    private let error: Error?

    init(item: FoodItemDomain?, error: Error? = nil) {
        self.item = item
        self.error = error
    }

    func callAsFunction(barcode: String) async throws -> FoodItemDomain? {
        callCount += 1
        if let error { throw error }
        return item
    }
}

private final class FetchFoodItemPersonalPortionsSequenceFake: FetchFoodItemPersonalPortionsUseCaseProtocol {

    // MARK: - Properties

    private var remaining: [() async throws -> [FoodPortionDomain]]

    // MARK: - Init

    init(_ results: [() async throws -> [FoodPortionDomain]]) {
        remaining = results
    }

    // MARK: - Functions

    func callAsFunction(barcode: String) async throws -> [FoodPortionDomain] {
        try await remaining.removeFirst()()
    }
}

private final class SaveFoodItemPersonalPortionsSpy: SaveFoodItemPersonalPortionsUseCaseProtocol {

    // MARK: - Properties

    private(set) var savedPortions: [[FoodPortionDomain]] = []

    // MARK: - Functions

    func callAsFunction(barcode: String, portions: [FoodPortionDomain]) async throws {
        savedPortions.append(portions)
    }
}

private final class GatedSaveFoodItemPersonalPortionsFake: SaveFoodItemPersonalPortionsUseCaseProtocol {

    // MARK: - Properties

    let started: AsyncStream<Void>
    private(set) var savedPortions: [[FoodPortionDomain]] = []
    private let startedContinuation: AsyncStream<Void>.Continuation
    private let gate: AsyncStream<Void>
    private let gateContinuation: AsyncStream<Void>.Continuation
    private let shouldThrow: Bool

    // MARK: - Init

    init(shouldThrow: Bool = false) {
        (started, startedContinuation) = AsyncStream.makeStream(of: Void.self)
        (gate, gateContinuation) = AsyncStream.makeStream(of: Void.self)
        self.shouldThrow = shouldThrow
    }

    // MARK: - Functions

    func callAsFunction(barcode: String, portions: [FoodPortionDomain]) async throws {
        savedPortions.append(portions)
        guard savedPortions.count == 1 else { return }
        startedContinuation.finish()
        for await _ in gate {}
        if shouldThrow { throw URLError(.unknown) }
    }

    func open() {
        gateContinuation.finish()
    }
}

private final class GatedFetchMealTypesFake: FetchMealTypesUseCaseProtocol {

    // MARK: - Properties

    let started: AsyncStream<Void>
    private let startedContinuation: AsyncStream<Void>.Continuation
    private let gate: AsyncStream<Void>
    private let gateContinuation: AsyncStream<Void>.Continuation

    // MARK: - Init

    init() {
        (started, startedContinuation) = AsyncStream.makeStream(of: Void.self)
        (gate, gateContinuation) = AsyncStream.makeStream(of: Void.self)
    }

    // MARK: - Functions

    func callAsFunction() async throws -> [MealTypeDomain] {
        startedContinuation.finish()
        for await _ in gate {}
        return []
    }

    func open() {
        gateContinuation.finish()
    }
}
