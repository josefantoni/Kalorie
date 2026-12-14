//
//  AddFoodSheetViewModelTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 27.07.2026.
//

import XCTest
@testable import Kalorie

final class AddFoodSheetViewModelTests: XCTestCase {

    func test_onScannerButtonTapped_makesScannerVisible() {
        let sut = makeSUT()
        sut.onScannerButtonTapped()
        XCTAssertTrue(sut.isScannerVisible)
        XCTAssertEqual(sut.mode, .search)
    }

    func test_onScannerButtonTapped_whenScannerAlreadyVisible_keepsScannerVisible() {
        let sut = makeSUT(isScannerVisible: true)
        sut.onScannerButtonTapped()
        XCTAssertTrue(sut.isScannerVisible)
    }

    func test_onScenePhaseActive_whenScannerVisibleAndCameraStillAvailable_keepsScannerVisible() {
        let sut = makeSUT(isScannerVisible: true)
        sut.onScenePhaseActive(isCameraAvailable: true)
        XCTAssertTrue(sut.isScannerVisible)
        XCTAssertNil(sut.alertItem)
    }

    func test_onScenePhaseActive_whenScannerVisibleAndCameraNoLongerAvailable_hidesScannerAndShowsAlert() {
        let sut = makeSUT(isScannerVisible: true)
        sut.onScenePhaseActive(isCameraAvailable: false)
        XCTAssertFalse(sut.isScannerVisible)
        XCTAssertEqual(sut.alertItem?.title, L10n.AddFood.cameraPermissionAlert)
    }

    func test_onScenePhaseActive_whenScannerNotVisible_doesNothing() {
        let sut = makeSUT(isScannerVisible: false)
        sut.onScenePhaseActive(isCameraAvailable: false)
        XCTAssertFalse(sut.isScannerVisible)
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onNutritionLabelPromptTapped_notDeterminedAndGranted_opensCamera() async {
        let provider = CameraAuthorizationProviderFake(status: .notDetermined, requestAccessResult: true)
        let sut = makeSUT(cameraAuthorizationProvider: provider)

        await sut.onNutritionLabelPromptTapped()

        XCTAssertTrue(sut.isNutritionLabelCameraVisible, "granting access after the system prompt must open the camera immediately, not require a second tap")
    }

    @MainActor
    func test_onNutritionLabelPromptTapped_notDeterminedAndRefused_recordsDeniedAndKeepsCameraClosed() async {
        let provider = CameraAuthorizationProviderFake(status: .notDetermined, requestAccessResult: false)
        let sut = makeSUT(cameraAuthorizationProvider: provider)

        await sut.onNutritionLabelPromptTapped()

        XCTAssertEqual(sut.cameraAccess, .denied, "the prompt must switch to the denied state inline instead of waiting for the next scenePhase refresh")
        XCTAssertFalse(sut.isNutritionLabelCameraVisible)
    }

    @MainActor
    func test_onNutritionLabelPromptTapped_afterEditingRejectedSubmission_startsAFreshUneditedItem() async {
        let submission = makeSubmission(id: "sub-1", barcode: "sub-item", status: .rejected, rejectReason: "Wrong calories")
        let sut = makeSUT(
            fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [submission]),
            cameraAuthorizationProvider: CameraAuthorizationProviderFake(status: .authorized)
        )
        await sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id: "sub-item", czName: "Ovar"))
        XCTAssertTrue(sut.isEditingSubmission)

        await sut.onNutritionLabelPromptTapped()

        XCTAssertFalse(sut.isEditingSubmission, "starting a new capture from the prompt must not silently resubmit into the previous rejected submission")
        XCTAssertNil(sut.rejectionReasonBeingEdited)
        XCTAssertEqual(sut.formInput.scannedCode, "")
    }

    @MainActor
    func test_onNutritionLabelRecognized_onSuccess_closesCameraAndPushesOnlyAfterDismissed() async {
        let reading = NutritionLabelReading(caloriesPerHundredGrams: 80, fat: 12, carbohydrate: 55, protein: 10)
        let sut = makeSUT()
        sut.isNutritionLabelCameraVisible = true

        await sut.onNutritionLabelRecognized(reading, ocrText: "", liveBarcode: nil)

        XCTAssertFalse(sut.isNutritionLabelCameraVisible)
        XCTAssertFalse(sut.isReviewPushed, "the push must wait for the cover's own onDismiss, or SwiftUI can drop it while the cover is still animating out")

        sut.onNutritionLabelCameraDismissed()

        XCTAssertTrue(sut.isReviewPushed)
    }

    @MainActor
    func test_onNutritionLabelCameraDismissed_afterAnEmptyReading_doesNotPush() async {
        let sut = makeSUT()
        sut.isNutritionLabelCameraVisible = true

        await sut.onNutritionLabelRecognized(NutritionLabelReading(), ocrText: "", liveBarcode: nil)
        sut.onNutritionLabelCameraDismissed()

        XCTAssertFalse(sut.isReviewPushed, "closing the camera manually after a failed read must not push an empty form")
    }

    @MainActor
    func test_onNutritionLabelRecognized_nothingRecognized_keepsCameraOpenSetsHintAndLeavesFormUntouched() async {
        let sut = makeSUT()
        sut.isNutritionLabelCameraVisible = true

        await sut.onNutritionLabelRecognized(NutritionLabelReading(), ocrText: "", liveBarcode: nil)

        XCTAssertTrue(sut.isNutritionLabelCameraVisible, "nothing recognised must not close the live camera")
        XCTAssertEqual(sut.nutritionLabelCameraHint, L10n.AddFood.nutritionLabelNothingRecognized)
        XCTAssertNil(sut.alertItem, "the hint renders inside the fullScreenCover; an alert underneath it would never be seen")
        XCTAssertEqual(sut.formInput.name, "")
    }

    @MainActor
    func test_onNutritionLabelRecognized_readingWithOnlyABarcode_isTreatedAsNothingRecognized() async {
        let sut = makeSUT()
        sut.isNutritionLabelCameraVisible = true

        await sut.onNutritionLabelRecognized(NutritionLabelReading(scannedCode: "12345678"), ocrText: "", liveBarcode: nil)

        XCTAssertTrue(sut.isNutritionLabelCameraVisible, "a barcode alone is not a nutrition table read and must not count as a successful capture")
        XCTAssertEqual(sut.nutritionLabelCameraHint, L10n.AddFood.nutritionLabelNothingRecognized)
    }

    @MainActor
    func test_onNutritionLabelRecognized_liveBarcodeFillsScannedCodeWhenReadingHadNone() async {
        let reading = NutritionLabelReading(caloriesPerHundredGrams: 80, fat: 12, carbohydrate: 55, protein: 10)
        let sut = makeSUT()

        await sut.onNutritionLabelRecognized(reading, ocrText: "", liveBarcode: "8594004428464")

        XCTAssertEqual(sut.formInput.scannedCode, "8594004428464")
    }

    @MainActor
    func test_onNutritionLabelRecognized_liveBarcodeDoesNotOverwriteALockedBarcode() async {
        let submission = makeSubmission(id: "sub-1", barcode: "87654321", status: .rejected, rejectReason: "Wrong calories")
        let reading = NutritionLabelReading(caloriesPerHundredGrams: 80, fat: 12, carbohydrate: 55, protein: 10)
        let sut = makeSUT(
            fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [submission])
        )
        await sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id: "87654321", czName: "Ovar"))

        await sut.onNutritionLabelRecognized(reading, ocrText: "", liveBarcode: "8594004428464")

        XCTAssertEqual(sut.formInput.scannedCode, "87654321", "the resubmission's barcode is locked; a live scan must never silently redirect it to a different item")
    }

    @MainActor
    func test_onNutritionLabelRecognized_modelCandidateFillsWhatTheLiveReadLeftEmpty() async {
        let reading = NutritionLabelReading(fat: 12)
        let sut = makeSUT(modelExtractor: NutritionLabelModelExtractorFake(stubbedCandidate: NutritionLabelModelCandidate(name: "Tvaroh")))

        await sut.onNutritionLabelRecognized(reading, ocrText: "Tvaroh\nTuky 12 g", liveBarcode: nil)

        XCTAssertEqual(sut.formInput.name, "Tvaroh", "the on-device model is the only source of the name; dropping it with the still photo would lose it")
        XCTAssertEqual(sut.formInput.fat, 12)
    }

    func test_onBarcodeScanned_withEmptyBarcode_doesNothing() async {
        let sut = makeSUT()
        sut.lastScannedBarcode = ""
        await sut.onBarcodeScanned()
        XCTAssertNil(sut.alertItem)
        XCTAssertFalse(sut.isBarcodeSearchLoading)
    }

    func test_onBarcodeScanned_whenNotFound_showsNotFoundAlert() async {
        let sut = makeSUT()
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertNil(sut.alertItem, "an alert shown while the scanner cover is dismissing is dropped by SwiftUI")
        sut.onScannerDismissed()
        XCTAssertEqual(sut.alertItem?.title, L10n.AddFood.errorBarcodeNotFound)
    }

    func test_onBarcodeScanned_whenNotFound_closesScanner() async {
        let sut = makeSUT()
        sut.isScannerVisible = true
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertFalse(sut.isScannerVisible, "a scanner left open would rescan the same code in frame and repeat the lookup")
    }

    func test_onBarcodeScanned_whenNotFound_stopsLoading() async {
        let sut = makeSUT()
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertFalse(sut.isBarcodeSearchLoading)
    }

    func test_onBarcodeScanned_whenLocalFound_navigatesToQuantityView() async {
        let item = makeFoodItem(id: "8594004428464")
        let sut = makeSUT(fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(stubbedItem: item))
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertTrue(sut.isPushedToQuantityView)
        XCTAssertFalse(sut.isScannerVisible)
        XCTAssertNil(sut.alertItem)
    }

    func test_onBarcodeScanned_whenExternalFound_navigatesToQuantityView() async {
        let item = makeFoodItem(id: "8594004428464")
        let sut = makeSUT(fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(stubbedItem: item))
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertTrue(sut.isPushedToQuantityView)
        XCTAssertFalse(sut.isScannerVisible)
    }

    func test_onBarcodeScanned_whenExternalFails_showsLoadFailedAlert() async {
        let sut = makeSUT(fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(shouldThrow: true))
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertNil(sut.alertItem)
        sut.onScannerDismissed()
        XCTAssertEqual(sut.alertItem?.title, L10n.AddFood.errorLoadFailed)
    }

    func test_onBarcodeScanned_whenExternalFails_closesScanner() async {
        let sut = makeSUT(fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(shouldThrow: true))
        sut.isScannerVisible = true
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertFalse(sut.isScannerVisible, "a scanner left open would rescan the same code in frame and repeat the failing lookup")
    }

    func test_onSearchTextChanged_whenLocalSearchFails_localItemsAreEmptyAndNoAlert() async {
        let sut = makeSUT(searchFoodItems: SearchFoodItemsUseCaseFake(shouldThrow: true))
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        XCTAssertTrue(sut.localFoodItems.isEmpty)
        XCTAssertNil(sut.alertItem)
    }

    func test_onSearchTextChanged_whenLocalSearchFails_dropsResultsOfThePreviousQuery() async {
        let sut = makeSUT(searchFoodItems: SearchFoodItemsUseCaseFake(shouldThrow: true))
        sut.localFoodItems = [makeFoodItem(id: "stale-local")]
        sut.externalFoodItems = [makeFoodItem(id: "stale-external")]
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        XCTAssertTrue(sut.localFoodItems.isEmpty, "stale results would read as results for the query the user typed last")
        XCTAssertTrue(sut.externalFoodItems.isEmpty)
    }

    func test_onSearchTextChanged_whenExternalSearchFails_externalItemsAreEmptyAndNoAlert() async {
        let sut = makeSUT(searchFoodExternally: SearchFoodExternallyUseCaseFake(shouldThrow: true))
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        XCTAssertTrue(sut.externalFoodItems.isEmpty)
        XCTAssertNil(sut.alertItem)
    }

    func test_onSearchTextChanged_whenRunAgainForTheSameQuery_keepsExternalResults() async {
        let sut = makeSUT(searchFoodExternally: SearchFoodExternallyUseCaseFake(stubbedItems: [makeFoodItem(id: "beer")]))
        sut.searchText = "Beer"
        await sut.onSearchTextChanged()
        XCTAssertEqual(sut.externalFoodItems.map(\.id), ["beer"])
        sut.externalFoodItems = [makeFoodItem(id: "beer"), makeFoodItem(id: "marker")]
        await sut.onSearchTextChanged()
        XCTAssertEqual(
            sut.externalFoodItems.map(\.id),
            ["beer", "marker"],
            "returning from the detail restarts the search task, and a repeated lookup that fails would wipe results the user already has"
        )
    }

    func test_onSearchTextChanged_whenQueryChanges_searchesAgain() async {
        let sut = makeSUT(searchFoodExternally: SearchFoodExternallyUseCaseFake(stubbedItems: [makeFoodItem(id: "beer")]))
        sut.searchText = "Beer"
        await sut.onSearchTextChanged()
        sut.externalFoodItems = []
        sut.searchText = "Beers"
        await sut.onSearchTextChanged()
        XCTAssertEqual(sut.externalFoodItems.map(\.id), ["beer"])
    }

    func test_hasNoSearchResults_whenBothSearchesFinishWithNothing_isTrue() async {
        let sut = makeSUT()
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        XCTAssertTrue(sut.hasNoSearchResults)
    }

    func test_hasNoSearchResults_whenAQueryTooShortForTheExternalSearchMatchesNothing_isTrue() async {
        let sut = makeSUT()
        sut.searchText = "xy"
        await sut.onSearchTextChanged()
        XCTAssertTrue(sut.hasNoSearchResults, "a blank list under a short query gives no hint that more letters are needed")
        XCTAssertTrue(sut.isSearchQueryTooShort)
    }

    func test_isSearchQueryTooShort_atTheExternalSearchMinimum_isFalse() {
        let sut = makeSUT()
        sut.searchText = "xyz"
        XCTAssertFalse(sut.isSearchQueryTooShort)
    }

    func test_hasSearchFailed_whenExternalSearchFails_isTrueAndHasNoSearchResultsStaysFalse() async {
        let sut = makeSUT(searchFoodExternally: SearchFoodExternallyUseCaseFake(shouldThrow: true))
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        XCTAssertTrue(sut.hasSearchFailed, "a failed lookup left the screen blank, as if the app had done nothing")
        XCTAssertFalse(sut.hasNoSearchResults, "claiming the food is not in the catalogue would be untrue when the lookup never completed")
    }

    func test_hasSearchFailed_whenLocalSearchFails_isTrue() async {
        let sut = makeSUT(searchFoodItems: SearchFoodItemsUseCaseFake(shouldThrow: true))
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        XCTAssertTrue(sut.hasSearchFailed)
    }

    func test_hasSearchFailed_whenTheQueryChangesAfterAFailure_isFalseUntilTheNewOneFails() async {
        let sut = makeSUT(searchFoodExternally: SearchFoodExternallyUseCaseFake(shouldThrow: true))
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        sut.searchText = "tvarohy"
        XCTAssertFalse(sut.hasSearchFailed)
    }

    func test_hasSearchFailed_whenAFailureIsFollowedByASuccessfulSearchForTheSameText_isFalse() async {
        let sut = makeSUT(searchFoodExternally: SearchFoodExternallyUseCaseFailingOnceFake())
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        XCTAssertTrue(sut.hasSearchFailed)
        await sut.onSearchTextChanged()
        XCTAssertFalse(sut.hasSearchFailed, "a stale failure would keep saying the search failed for a query that now succeeded")
    }

    func test_hasNoSearchResults_whenExternalSearchFindsSomething_isFalse() async {
        let sut = makeSUT(searchFoodExternally: SearchFoodExternallyUseCaseFake(stubbedItems: [makeFoodItem(id: "beer")]))
        sut.searchText = "Beer"
        await sut.onSearchTextChanged()
        XCTAssertFalse(sut.hasNoSearchResults, "an empty state above found rows would contradict the list")
    }

    func test_hasNoSearchResults_whenQueryChangesAfterAFinishedSearch_isFalseUntilTheNewOneFinishes() async {
        let sut = makeSUT()
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        sut.searchText = "tvarohy"
        XCTAssertFalse(sut.hasNoSearchResults, "the verdict belongs to the previous query and would flash for the one still being typed")
    }

    func test_hasNoSearchResults_whenTextIsCleared_isFalse() async {
        let sut = makeSUT()
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        sut.searchText = ""
        await sut.onSearchTextChanged()
        XCTAssertFalse(sut.hasNoSearchResults)
    }

    func test_hasNoSearchResults_whenRunAgainForTheSameQuery_staysTrue() async {
        let sut = makeSUT()
        sut.searchText = "tvaroh"
        await sut.onSearchTextChanged()
        await sut.onSearchTextChanged()
        XCTAssertTrue(sut.hasNoSearchResults, "returning from the detail restarts the search task and must not drop the verdict")
    }

    @MainActor
    func test_onSelectFoodItem_setsSelectedFoodItemAndNavigates() {
        let sut = makeSUT()
        sut.onSelectFoodItem(makeFoodItem(id: "abc"))
        XCTAssertEqual(sut.selectedFoodItem?.id, "abc")
        XCTAssertTrue(sut.isPushedToQuantityView)
    }

    @MainActor
    func test_onSelectFoodItem_whenCalledTwice_firstItemWins() {
        let sut = makeSUT()
        sut.onSelectFoodItem(makeFoodItem(id: "A"))
        sut.onSelectFoodItem(makeFoodItem(id: "B"))
        XCTAssertEqual(sut.selectedFoodItem?.id, "A")
        XCTAssertTrue(sut.isPushedToQuantityView)
    }

    @MainActor
    func test_onSelectFavouriteFood_whenCatalogueCorrectedItem_selectsAndReplacesWithFreshItem() async {
        let stale = makeFoodItem(id: "fav", czName: "Ovar")
        let corrected = makeFoodItem(id: "fav", czName: "Ovar opravený")
        let sut = makeSUT(
            fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedItems: [stale]),
            refreshFavouriteFood: RefreshFavouriteFoodUseCaseFake(stubbedItem: corrected)
        )
        await sut.onAppear()
        await sut.onSelectFavouriteFood(stale)
        XCTAssertEqual(sut.selectedFoodItem, corrected)
        XCTAssertEqual(sut.favouriteFoods, [corrected])
        XCTAssertTrue(sut.isPushedToQuantityView)
    }

    @MainActor
    func test_visibleRecommendedFoods_withFewerThanFiveFavourites_listsRecommendationsInOrderWithoutTheFavouritedOnes() async {
        let egg = makeFoodItem(id: "egg", czName: "Vejce")
        let oats = makeFoodItem(id: "oats", czName: "Ovesné vločky")
        let banana = makeFoodItem(id: "banana", czName: "Banán")
        let sut = makeSUT(
            fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedItems: [oats], stubbedRecommended: [egg, oats, banana])
        )
        await sut.onAppear()
        XCTAssertEqual(sut.visibleRecommendedFoods.map(\.id), ["egg", "banana"])
    }

    @MainActor
    func test_visibleRecommendedFoods_withFiveFavourites_isEmpty() async {
        let favourites = (1...5).map { makeFoodItem(id: "fav\($0)", czName: "Jídlo \($0)") }
        let sut = makeSUT(
            fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedItems: favourites, stubbedRecommended: [makeFoodItem(id: "egg", czName: "Vejce")])
        )
        await sut.onAppear()
        XCTAssertEqual(sut.visibleRecommendedFoods, [])
    }

    @MainActor
    func test_visibleRecommendedFoods_whenTheHeartIsRemovedFromARecommendation_bringsItBack() async {
        let egg = makeFoodItem(id: "egg", czName: "Vejce")
        let sut = makeSUT(fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedRecommended: [egg]))
        await sut.onAppear()

        sut.onFavouriteChanged(id: "egg", isFavourite: true, item: egg)
        XCTAssertEqual(sut.favouriteFoods, [egg])
        XCTAssertEqual(sut.visibleRecommendedFoods, [])

        sut.onFavouriteChanged(id: "egg", isFavourite: false, item: egg)
        XCTAssertEqual(sut.favouriteFoods, [])
        XCTAssertEqual(sut.visibleRecommendedFoods, [egg])
    }

    @MainActor
    func test_onSelectFavouriteFood_onARecommendation_replacesItWithTheFreshItem() async {
        let stale = makeFoodItem(id: "egg", czName: "Vejce")
        let corrected = makeFoodItem(id: "egg", czName: "Vejce slepičí")
        let sut = makeSUT(
            fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedRecommended: [stale]),
            refreshFavouriteFood: RefreshFavouriteFoodUseCaseFake(stubbedItem: corrected)
        )
        await sut.onAppear()
        await sut.onSelectFavouriteFood(stale)
        XCTAssertEqual(sut.selectedFoodItem, corrected)
        XCTAssertEqual(sut.visibleRecommendedFoods, [corrected])
    }

    @MainActor
    func test_onSelectFavouriteFood_whenRefreshFails_stillSelectsTheStoredSnapshot() async {
        let stale = makeFoodItem(id: "fav", czName: "Ovar")
        let sut = makeSUT(refreshFavouriteFood: RefreshFavouriteFoodUseCaseFake(shouldThrow: true))
        await sut.onSelectFavouriteFood(stale)
        XCTAssertEqual(sut.selectedFoodItem, stale)
        XCTAssertTrue(sut.isPushedToQuantityView)
    }

    @MainActor
    func test_displayedResults_hoistsMatchingFavouritesAboveCreatedMealsAndCatalog() async {
        let sut = makeSUT(
            fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedItems: [makeFoodItem(id: "fav", czName: "Ovar")]),
            fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseFake(stubbedMeals: [makeMeal(id: "meal", name: "Ovesná kaše")])
        )
        await sut.onAppear()
        sut.localFoodItems = [makeFoodItem(id: "cat", czName: "Ovoce")]
        sut.searchText = "ov"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["fav", "meal", "cat"])
    }

    @MainActor
    func test_displayedResults_ranksMoreOftenLoggedFoodsFirstAndKeepsUncountedInTheirOrder() async {
        let sut = makeSUT(fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: [
            "b": makeFrequencyEntry(id: "b", count: 2),
            "c": makeFrequencyEntry(id: "c", count: 5)
        ]))
        await sut.onAppear()
        sut.localFoodItems = [
            makeFoodItem(id: "a", czName: "Ovoce A"),
            makeFoodItem(id: "b", czName: "Ovoce B"),
            makeFoodItem(id: "c", czName: "Ovoce C"),
            makeFoodItem(id: "d", czName: "Ovoce D")
        ]
        sut.searchText = "ovoce"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["c", "b", "a", "d"])
    }

    @MainActor
    func test_displayedResults_withEqualCounts_listsMoreRecentlyLoggedFirst() async {
        let sut = makeSUT(fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: [
            "a": makeFrequencyEntry(id: "a", count: 3, lastLoggedAt: Date(timeIntervalSince1970: 100)),
            "b": makeFrequencyEntry(id: "b", count: 3, lastLoggedAt: Date(timeIntervalSince1970: 200))
        ]))
        await sut.onAppear()
        sut.localFoodItems = [makeFoodItem(id: "a", czName: "Ovoce A"), makeFoodItem(id: "b", czName: "Ovoce B")]
        sut.searchText = "ovoce"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["b", "a"])
    }

    @MainActor
    func test_displayedResults_addsFrequentFoodTheCatalogueQueryCutOff() async {
        let sut = makeSUT(fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: [
            "cut": makeFrequencyEntry(id: "cut", czName: "Polotučné mléko", count: 9)
        ]))
        await sut.onAppear()
        sut.localFoodItems = [makeFoodItem(id: "other", czName: "Mléčný nápoj")]
        sut.searchText = "mlék"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["cut", "other"])
    }

    @MainActor
    func test_displayedResults_doesNotAddFrequentFoodThatDoesNotMatchTheQuery() async {
        let sut = makeSUT(fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: [
            "x": makeFrequencyEntry(id: "x", czName: "Chléb", count: 9)
        ]))
        await sut.onAppear()
        sut.searchText = "mlék"
        XCTAssertTrue(sut.displayedResults.isEmpty)
    }

    @MainActor
    func test_displayedResults_doesNotAddCreatedMealSnapshotButRanksTheLiveMealByItsCount() async {
        let sut = makeSUT(
            fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseFake(stubbedMeals: [makeMeal(id: "meal", name: "Kaše ovesná")]),
            fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: [
                "meal": makeFrequencyEntry(id: "meal", czName: "Stará kaše", kind: .createdMeal, count: 4),
                "deleted": makeFrequencyEntry(id: "deleted", czName: "Smazaná kaše", kind: .createdMeal, count: 8)
            ])
        )
        await sut.onAppear()
        sut.localFoodItems = [makeFoodItem(id: "cat", czName: "Kaše")]
        sut.searchText = "kaše"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["meal", "cat"])
        XCTAssertEqual(sut.displayedResults.first?.displayName, "Kaše ovesná")
    }

    @MainActor
    func test_displayedResults_keepsFavouritesAboveMoreOftenLoggedFoodsAndSortsThemByCount() async {
        let sut = makeSUT(
            fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedItems: [
                makeFoodItem(id: "fav1", czName: "Ovar 1"),
                makeFoodItem(id: "fav2", czName: "Ovar 2")
            ]),
            fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: [
                "fav2": makeFrequencyEntry(id: "fav2", count: 1),
                "cat": makeFrequencyEntry(id: "cat", count: 50)
            ])
        )
        await sut.onAppear()
        sut.localFoodItems = [makeFoodItem(id: "cat", czName: "Ovar 3")]
        sut.searchText = "ovar"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["fav2", "fav1", "cat"])
    }

    @MainActor
    func test_displayedResults_listsAFoodStartingWithTheQueryAboveAFavouriteThatOnlyContainsIt() async {
        let sut = makeSUT(fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedItems: [
            makeFoodItem(id: "fav", czName: "Polotučné mléko")
        ]))
        await sut.onAppear()
        sut.localFoodItems = [makeFoodItem(id: "cat", czName: "Mléko kozí")]
        sut.searchText = "mléko"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["cat", "fav"])
    }

    @MainActor
    func test_displayedResults_doesNotAddAFrequentFoodMatchingOnlyTheLastTypedWord() async {
        let sut = makeSUT(fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: [
            "x": makeFrequencyEntry(id: "x", czName: "Choco Mini Stars Milka", count: 9)
        ]))
        await sut.onAppear()
        sut.searchText = "kuřecí st"
        XCTAssertTrue(sut.displayedResults.isEmpty)
    }

    @MainActor
    func test_displayedResults_amongNamesStartingWithTheQuery_keepsFavouritesFirstThenCounts() async {
        let sut = makeSUT(
            fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedItems: [
                makeFoodItem(id: "fav1", czName: "Ovar 1"),
                makeFoodItem(id: "fav2", czName: "Ovar 2")
            ]),
            fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: [
                "fav2": makeFrequencyEntry(id: "fav2", count: 1),
                "cat2": makeFrequencyEntry(id: "cat2", count: 50)
            ])
        )
        await sut.onAppear()
        sut.localFoodItems = [
            makeFoodItem(id: "contains", czName: "Pečený ovar"),
            makeFoodItem(id: "cat1", czName: "Ovar 3"),
            makeFoodItem(id: "cat2", czName: "Ovar 4")
        ]
        sut.searchText = "ovar"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["fav2", "fav1", "cat2", "cat1", "contains"])
    }

    @MainActor
    func test_displayedResults_whenFrequencyFetchFails_keepsTodaysOrder() async {
        let sut = makeSUT(fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(shouldThrow: true))
        await sut.onAppear()
        sut.localFoodItems = [makeFoodItem(id: "a", czName: "Ovoce A"), makeFoodItem(id: "b", czName: "Ovoce B")]
        sut.searchText = "ovoce"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["a", "b"])
    }

    @MainActor
    func test_onSelectResult_whenFrequencyCandidate_refreshesStaleSnapshotBeforeSelecting() async {
        let stale = makeFoodItem(id: "cut", czName: "Mléko")
        let fresh = makeFoodItem(id: "cut", czName: "Mléko opravené")
        let sut = makeSUT(
            refreshFavouriteFood: RefreshFavouriteFoodUseCaseFake(stubbedItem: fresh),
            fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: ["cut": FoodFrequencyEntry(count: 1, lastLoggedAt: .now, item: stale)])
        )
        await sut.onAppear()
        await sut.onSelectResult(stale)
        XCTAssertEqual(sut.selectedFoodItem, fresh)
    }

    @MainActor
    func test_onSelectResult_whenExternalFrequencyCandidate_refreshesStaleSnapshotBeforeSelecting() async {
        let stale = makeFoodItem(id: "ext", czName: "Mléko", kind: .external)
        let fresh = makeFoodItem(id: "ext", czName: "Mléko z katalogu")
        let sut = makeSUT(
            refreshFavouriteFood: RefreshFavouriteFoodUseCaseFake(stubbedItem: fresh),
            fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: ["ext": FoodFrequencyEntry(count: 1, lastLoggedAt: .now, item: stale)])
        )
        await sut.onAppear()
        await sut.onSelectResult(stale)
        XCTAssertEqual(sut.selectedFoodItem, fresh)
    }

    @MainActor
    func test_onSelectResult_whenFoodCameFromTheCatalogueQuery_selectsItAsIs() async {
        let item = makeFoodItem(id: "cat", czName: "Mléko")
        let sut = makeSUT(
            refreshFavouriteFood: RefreshFavouriteFoodUseCaseFake(stubbedItem: makeFoodItem(id: "cat", czName: "Jiné")),
            fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(stubbedEntries: ["cat": makeFrequencyEntry(id: "cat", count: 1)])
        )
        await sut.onAppear()
        sut.localFoodItems = [item]
        await sut.onSelectResult(item)
        XCTAssertEqual(sut.selectedFoodItem, item)
    }

    @MainActor
    func test_displayedResults_withSingleLetter_stillListsMatchingFavourite() async {
        let sut = makeSUT(fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedItems: [makeFoodItem(id: "fav", czName: "Ovar")]))
        await sut.onAppear()
        sut.searchText = "o"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["fav"])
    }

    @MainActor
    func test_displayedResults_matchesFavouriteWithoutDiacritics() async {
        let sut = makeSUT(fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedItems: [makeFoodItem(id: "fav", czName: "Rohlík")]))
        await sut.onAppear()
        sut.searchText = "rohlik"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["fav"])
    }

    @MainActor
    func test_displayedResults_matchesFavouriteByNonFirstWord() async {
        let sut = makeSUT(fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(stubbedItems: [makeFoodItem(id: "fav", czName: "Polotučné mléko")]))
        await sut.onAppear()
        sut.searchText = "mlék"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["fav"])
    }

    @MainActor
    func test_displayedResults_createdMeal_isMatchedByCzNameOnly() async {
        let sut = makeSUT(fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseFake(stubbedMeals: [makeMeal(id: "meal", name: "Ovesná kaše")]))
        await sut.onAppear()
        sut.searchText = "ovesna"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["meal"])
        sut.searchText = "kaše"
        XCTAssertEqual(sut.displayedResults.map(\.id), ["meal"])
        sut.searchText = "oats"
        XCTAssertTrue(sut.displayedResults.isEmpty)
    }

    @MainActor
    func test_displayedResults_createdMeal_hasCreatedMealKind() async {
        let sut = makeSUT(fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseFake(stubbedMeals: [makeMeal(id: "meal", name: "Ovesná kaše")]))
        await sut.onAppear()
        sut.searchText = "ov"
        XCTAssertEqual(sut.displayedResults.first { $0.id == "meal" }?.kind, .createdMeal)
    }

    @MainActor
    func test_isMyCreatedMeal_returnsTrueOnlyForCreatedMealKind() {
        let sut = makeSUT()
        XCTAssertTrue(sut.isMyCreatedMeal(makeFoodItem(kind: .createdMeal)))
        XCTAssertFalse(sut.isMyCreatedMeal(makeFoodItem(kind: .catalogue)))
        XCTAssertFalse(sut.isMyCreatedMeal(makeFoodItem(kind: .external)))
    }

    @MainActor
    func test_displayedResults_includesMatchingOwnSubmission() async {
        let sut = makeSUT(fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [makeSubmission(barcode: "sub-item", status: .rejected)]))
        await sut.onAppear()
        sut.searchText = "ov"
        XCTAssertTrue(sut.displayedResults.map(\.id).contains("sub-item"))
    }

    @MainActor
    func test_submissionStatus_forMatchingSubmission_returnsItsStatus() async {
        let sut = makeSUT(fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [makeSubmission(barcode: "sub-item", status: .rejected)]))
        await sut.onAppear()
        XCTAssertEqual(sut.submissionStatus(for: makeFoodItem(id: "sub-item")), .rejected)
        XCTAssertNil(sut.submissionStatus(for: makeFoodItem(id: "other-item")))
    }

    @MainActor
    func test_onSelectRejectedSubmission_prefillsFormAndShowsRejectionReason() async {
        let submission = makeSubmission(id: "sub-1", barcode: "87654321", status: .rejected, rejectReason: "Wrong calories")
        let sut = makeSUT(fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [submission]))
        await sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id: "87654321", czName: "Ovar"))
        XCTAssertEqual(sut.mode, .newItem)
        XCTAssertEqual(sut.formInput.scannedCode, "87654321")
        XCTAssertEqual(sut.formInput.name, "Ovar")
        XCTAssertEqual(sut.rejectionReasonBeingEdited, "Wrong calories")
        XCTAssertTrue(sut.isEditingSubmission, "the barcode must be locked while resubmitting, or approving it can orphan entries logged under the old barcode")
        XCTAssertTrue(sut.isReviewPushed, "editing a rejected submission must push the review screen directly, skipping the camera prompt")
    }

    @MainActor
    func test_onModeSelected_afterClosingRejectedSubmissionEdit_reopensAsFreshFormAndSubmitsNewItem() async {
        let submission = makeSubmission(id: "sub-1", barcode: "sub-item", status: .rejected, rejectReason: "Wrong calories")
        let submitFoodItem = SubmitFoodItemUseCaseSpy()
        let updateMySubmission = UpdateMySubmissionUseCaseSpy()
        let sut = makeSUT(
            submitFoodItem: submitFoodItem,
            fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [submission]),
            updateMySubmission: updateMySubmission
        )
        await sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id: "sub-item", czName: "Ovar"))
        XCTAssertEqual(sut.mode, .newItem)

        sut.onModeSelected(.search)
        XCTAssertEqual(sut.mode, .search, "closing the form must not leave it silently pointed at the old submission")
        XCTAssertFalse(sut.isReviewPushed, "leaving the newItem tab must close a review pushed for the old submission")

        sut.onModeSelected(.newItem)
        XCTAssertEqual(sut.mode, .newItem)
        XCTAssertNil(sut.rejectionReasonBeingEdited)
        XCTAssertEqual(sut.formInput.scannedCode, "")
        XCTAssertFalse(sut.isEditingSubmission, "a freshly reopened form must allow a barcode again")
        XCTAssertFalse(sut.isReviewPushed, "reopening the tab must show the capture prompt again, not the old review screen")

        sut.formInput.scannedCode = "99999999"
        sut.formInput.name = "Nová položka"
        sut.formInput.weightOfProduct = 100
        sut.formInput.caloriesPerHundredGrams = 50
        await sut.onCreateFoodItem()

        XCTAssertEqual(submitFoodItem.receivedItem?.id, "99999999", "a freshly reopened form must submit a new submission")
        XCTAssertNil(updateMySubmission.receivedId, "it must not silently overwrite the previously edited submission")
    }

    @MainActor
    func test_onModeSelected_withAlreadyActiveMode_keepsHalfTypedForm() async {
        let sut = makeSUT()
        sut.onModeSelected(.newItem)
        sut.formInput.name = "Ovar"

        sut.onModeSelected(.newItem)

        XCTAssertEqual(sut.formInput.name, "Ovar", "re-tapping the active segment must not wipe a half-typed form")
    }

    @MainActor
    func test_onSelectSubmission_forRejectedSubmission_opensThatExactSubmissionDespiteDuplicateBarcode() async {
        let rejected = makeSubmission(id: "sub-old", barcode: "shared-barcode", status: .rejected, rejectReason: "Wrong calories")
        let pending = makeSubmission(id: "sub-new", barcode: "shared-barcode", status: .pending)
        let sut = makeSUT(fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [pending, rejected]))
        await sut.onAppear()

        sut.onSelectSubmission(rejected)

        XCTAssertEqual(sut.mode, .newItem)
        XCTAssertEqual(sut.rejectionReasonBeingEdited, "Wrong calories")
    }

    @MainActor
    func test_onSelectSubmission_forPendingSubmission_navigatesToFoodItemDespiteDuplicateBarcode() async {
        let rejected = makeSubmission(id: "sub-old", barcode: "shared-barcode", status: .rejected, rejectReason: "Wrong calories")
        let pending = makeSubmission(id: "sub-new", barcode: "shared-barcode", status: .pending)
        let sut = makeSUT(fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [pending, rejected]))
        await sut.onAppear()

        sut.onSelectSubmission(pending)

        XCTAssertTrue(sut.isPushedToQuantityView)
        XCTAssertEqual(sut.mode, .search)
    }

    @MainActor
    func test_onCreateFoodItem_withNoEditingSubmission_submitsNewFoodItem() async {
        let submitFoodItem = SubmitFoodItemUseCaseSpy()
        let sut = makeSUT(submitFoodItem: submitFoodItem)
        sut.formInput.scannedCode = "12345678"
        sut.formInput.name = "Tvaroh"
        sut.formInput.weightOfProduct = 200
        sut.formInput.caloriesPerHundredGrams = 80
        await sut.onCreateFoodItem()
        XCTAssertEqual(submitFoodItem.receivedItem?.id, "12345678")
        XCTAssertTrue(sut.isSubmissionConfirmationVisible)
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onCreateFoodItem_whenResubmittingRejectedSubmission_callsUpdateMySubmission() async {
        let submission = makeSubmission(id: "sub-1", barcode: "87654321", status: .rejected, rejectReason: "Wrong calories")
        let updateMySubmission = UpdateMySubmissionUseCaseSpy()
        let sut = makeSUT(
            fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [submission]),
            updateMySubmission: updateMySubmission
        )
        await sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id: "87654321", czName: "Ovar"))
        sut.formInput.weightOfProduct = 200
        sut.formInput.caloriesPerHundredGrams = 80

        await sut.onCreateFoodItem()

        XCTAssertEqual(updateMySubmission.receivedId, "sub-1")
        XCTAssertTrue(sut.isSubmissionConfirmationVisible)
        XCTAssertNil(sut.rejectionReasonBeingEdited, "resolving the resubmission must clear the rejection banner")
    }

    @MainActor
    func test_onCreateFoodItem_whenEditingSlovakSubmission_sendsTheSubmissionsNameLanguage() async {
        let submission = makeSubmission(id: "sub-1", barcode: "87654321", status: .rejected, rejectReason: "Wrong calories", nameLanguage: "sk")
        let updateMySubmission = UpdateMySubmissionUseCaseSpy()
        let sut = makeSUT(
            fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [submission]),
            updateMySubmission: updateMySubmission
        )
        await sut.onAppear()
        sut.onSelectRejectedSubmission(makeFoodItem(id: "87654321", czName: "Ovar"))
        sut.formInput.weightOfProduct = 200
        sut.formInput.caloriesPerHundredGrams = 80

        await sut.onCreateFoodItem()

        XCTAssertEqual(updateMySubmission.receivedNameLanguage, "sk", "an edit must keep the language the submission was written in, not take the device language")
    }

    @MainActor
    func test_onCreateFoodItem_withNoEditingSubmission_sendsTheFormsNameLanguage() async {
        let submitFoodItem = SubmitFoodItemUseCaseSpy()
        let sut = makeSUT(submitFoodItem: submitFoodItem)
        sut.formInput.scannedCode = "12345678"
        sut.formInput.nameLanguage = "sk"
        sut.formInput.name = "Tvaroh"
        sut.formInput.weightOfProduct = 200
        sut.formInput.caloriesPerHundredGrams = 80

        await sut.onCreateFoodItem()

        XCTAssertEqual(submitFoodItem.receivedNameLanguage, "sk")
    }

    @MainActor
    func test_onCreateFoodItem_whenBarcodeAlreadyExists_showsAlertAndKeepsFormOpen() async {
        let sut = makeSUT(submitFoodItem: SubmitFoodItemUseCaseFake(errorToThrow: FoodItemSubmissionError.itemAlreadyExists))
        sut.formInput.scannedCode = "12345678"
        sut.formInput.name = "Tvaroh"
        sut.formInput.weightOfProduct = 200
        sut.formInput.caloriesPerHundredGrams = 80
        await sut.onCreateFoodItem()
        XCTAssertEqual(sut.alertItem?.title, L10n.AddFood.errorItemAlreadyExists)
        XCTAssertFalse(sut.isSubmissionConfirmationVisible)
    }

    @MainActor
    func test_onCreateFoodItem_whenPhotoIsMissing_highlightsThePhotoSlotUntilThePhotoIsEdited() async {
        let sut = makeSUT(submitFoodItem: SubmitFoodItemUseCaseFake(errorToThrow: FoodItemSubmissionError.photoMissing))
        sut.formInput.scannedCode = "12345678"
        sut.formInput.name = "Tvaroh"
        sut.formInput.weightOfProduct = 200
        sut.formInput.caloriesPerHundredGrams = 80
        await sut.onCreateFoodItem()
        XCTAssertEqual(sut.alertItem?.title, L10n.FoodPhoto.errorRequired)
        XCTAssertTrue(sut.recognizedFields.contains(.photo))
        XCTAssertFalse(sut.isSubmissionConfirmationVisible)

        sut.onFormFieldEdited(.photo)

        XCTAssertFalse(sut.recognizedFields.contains(.photo), "the red outline must go away as soon as a photo is chosen")
    }

    @MainActor
    func test_onCreateFoodItem_passesTheFormsPhotoToTheUseCase() async {
        let submitFoodItem = SubmitFoodItemUseCaseSpy()
        let sut = makeSUT(submitFoodItem: submitFoodItem)
        sut.formInput.scannedCode = "12345678"
        sut.formInput.name = "Tvaroh"
        sut.formInput.weightOfProduct = 200
        sut.formInput.caloriesPerHundredGrams = 80
        sut.formInput.photo = .local(Data([1, 2, 3]))
        await sut.onCreateFoodItem()
        XCTAssertEqual(submitFoodItem.receivedPhoto, .local(Data([1, 2, 3])))
    }

    @MainActor
    func test_onCreateFoodItem_withEmptyBarcode_showsConfirmationAndWritesNothingUntilConfirmed() async {
        let submitFoodItem = SubmitFoodItemUseCaseSpy()
        let sut = makeSUT(submitFoodItem: submitFoodItem)
        sut.formInput.name = "Kukuřice"
        sut.formInput.weightOfProduct = 200
        sut.formInput.caloriesPerHundredGrams = 80

        await sut.onCreateFoodItem()

        XCTAssertTrue(sut.isMissingBarcodeConfirmationVisible, "a food with no barcode must be confirmed explicitly before it is submitted")
        XCTAssertNil(submitFoodItem.receivedItem, "nothing may be written before the maintainer confirms")
        XCTAssertFalse(sut.isSubmissionConfirmationVisible)
    }

    @MainActor
    func test_onMissingBarcodeConfirmed_submitsTheBarcodelessItemAndHidesTheConfirmation() async {
        let submitFoodItem = SubmitFoodItemUseCaseSpy()
        let sut = makeSUT(submitFoodItem: submitFoodItem)
        sut.formInput.name = "Kukuřice"
        sut.formInput.weightOfProduct = 200
        sut.formInput.caloriesPerHundredGrams = 80
        await sut.onCreateFoodItem()

        await sut.onMissingBarcodeConfirmed()

        XCTAssertFalse(sut.isMissingBarcodeConfirmationVisible)
        XCTAssertEqual(submitFoodItem.receivedItem?.id, "", "the writer, not the form, assigns the submission's identity when there is no barcode")
        XCTAssertTrue(sut.isSubmissionConfirmationVisible)
    }

    @MainActor
    func test_onAddManuallyTapped_resetsFormAndPushesReviewWithoutOpeningCamera() {
        let sut = makeSUT()

        sut.onAddManuallyTapped()

        XCTAssertTrue(sut.isReviewPushed)
        XCTAssertFalse(sut.isNutritionLabelCameraVisible, "manual entry must skip the capture flow entirely")
        XCTAssertEqual(sut.formInput.scannedCode, "")
        XCTAssertEqual(sut.formInput.name, "")
    }

    @MainActor
    func test_onSubmissionConfirmationDismissed_dismissesSheet() {
        let sut = makeSUT()
        sut.isSubmissionConfirmationVisible = true
        sut.onSubmissionConfirmationDismissed()
        XCTAssertFalse(sut.isSubmissionConfirmationVisible)
        XCTAssertTrue(sut.shouldDismiss)
    }

    @MainActor
    func test_onDeleteSubmissionRequested_withoutConfirming_deletesNothing() async {
        let deleteMySubmission = DeleteMySubmissionUseCaseSpy()
        let submission = makeSubmission(id: "sub-1", barcode: "sub-item", status: .pending)
        let sut = makeSUT(
            fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [submission]),
            deleteMySubmission: deleteMySubmission
        )
        await sut.onAppear()

        sut.onDeleteSubmissionRequested(submission)

        XCTAssertTrue(sut.isSubmissionDeleteConfirmationVisible)
        XCTAssertNil(deleteMySubmission.receivedId)
        XCTAssertEqual(sut.mySubmissions.map(\.id), ["sub-1"])
    }

    @MainActor
    func test_onDeleteSubmissionConfirmed_onSuccess_removesEntryAndClearsSubmissionStatus() async {
        let deleteMySubmission = DeleteMySubmissionUseCaseSpy()
        let submission = makeSubmission(id: "sub-1", barcode: "sub-item", status: .rejected, rejectReason: "Wrong calories")
        let sut = makeSUT(
            fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [submission]),
            deleteMySubmission: deleteMySubmission
        )
        await sut.onAppear()
        sut.onDeleteSubmissionRequested(submission)

        await sut.onDeleteSubmissionConfirmed()

        XCTAssertEqual(deleteMySubmission.receivedId, "sub-1")
        XCTAssertTrue(sut.mySubmissions.isEmpty)
        XCTAssertNil(sut.submissionStatus(for: makeFoodItem(id: "sub-item")))
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onDeleteSubmissionConfirmed_onFailure_restoresEntryAndShowsAlert() async {
        let deleteMySubmission = DeleteMySubmissionUseCaseSpy(errorToThrow: URLError(.unknown))
        let submission = makeSubmission(id: "sub-1", barcode: "sub-item", status: .pending)
        let sut = makeSUT(
            fetchMySubmissions: FetchMySubmissionsUseCaseFake(stubbedSubmissions: [submission]),
            deleteMySubmission: deleteMySubmission
        )
        await sut.onAppear()
        sut.onDeleteSubmissionRequested(submission)

        await sut.onDeleteSubmissionConfirmed()

        XCTAssertEqual(deleteMySubmission.receivedId, "sub-1")
        XCTAssertEqual(sut.mySubmissions.map(\.id), ["sub-1"], "a failed withdrawal must restore the entry, not silently drop it")
        XCTAssertEqual(sut.alertItem?.title, L10n.AddFood.errorWithdrawSubmissionFailed)
    }

    @MainActor
    func test_onDeleteMealConfirmed_removesRowOptimistically() async {
        let sut = makeSUT(fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseFake(stubbedMeals: [makeMeal(id: "1", name: "A"), makeMeal(id: "2", name: "B")]))
        await sut.onAppear()

        sut.onDeleteMealRequested(sut.myCreatedMeals[0])
        XCTAssertTrue(sut.isMealDeleteConfirmationVisible)
        await sut.onDeleteMealConfirmed()

        XCTAssertEqual(sut.myCreatedMeals.map(\.id), ["2"])
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onDeleteMealConfirmed_whenDeleteFails_restoresRowAndShowsAlert() async {
        let sut = makeSUT(
            fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseFake(stubbedMeals: [makeMeal(id: "1", name: "A"), makeMeal(id: "2", name: "B")]),
            deleteMyCreatedMeal: DeleteMyCreatedMealUseCaseFake(shouldThrow: true)
        )
        await sut.onAppear()

        sut.onDeleteMealRequested(sut.myCreatedMeals[0])
        await sut.onDeleteMealConfirmed()

        XCTAssertEqual(sut.myCreatedMeals.map(\.id), ["1", "2"], "a failed delete must restore the row at its original position")
        XCTAssertEqual(sut.alertItem?.title, L10n.MyCreatedMeal.errorDeleteFailed)
    }

    @MainActor
    func test_onDeleteMealConfirmed_withoutAPendingRequest_doesNothing() async {
        let sut = makeSUT(fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseFake(stubbedMeals: [makeMeal(id: "1", name: "A")]))
        await sut.onAppear()

        await sut.onDeleteMealConfirmed()

        XCTAssertEqual(sut.myCreatedMeals.map(\.id), ["1"])
    }

    @MainActor
    func test_onMyCreatedMealSaved_returnsToSearchWithTheNewMealImmediatelyLoggable() async {
        let sut = makeSUT(
            fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseFake(stubbedMeals: [makeMeal(id: "new-meal", name: "Ovesná kaše")])
        )
        sut.onModeSelected(.createMeal)

        await sut.onMyCreatedMealSaved()

        XCTAssertEqual(sut.mode, .search)
        XCTAssertEqual(sut.myCreatedMeals.map(\.id), ["new-meal"], "a meal just composed must be loggable without reopening the sheet")
    }

    @MainActor
    func test_init_whenNeverHidden_showsContributionHint() {
        let sut = makeSUT(contributionHintStore: HintVisibilityStoreFake(hiddenAt: nil))

        XCTAssertTrue(sut.isContributionHintVisible, "a user who never hid the card must be told they can add a food")
    }

    @MainActor
    func test_init_whenHiddenOnceLessThanThreeDaysAgo_hidesContributionHint() {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let store = HintVisibilityStoreFake(hiddenAt: now.addingTimeInterval(-(3 * 24 * 60 * 60 - 60 * 60)), hideCount: 1)
        let sut = makeSUT(contributionHintStore: store, now: now)

        XCTAssertFalse(sut.isContributionHintVisible, "a card hidden 2 days 23 h ago must stay hidden, or Hide would be pointless")
    }

    @MainActor
    func test_init_whenHiddenOnceThreeDaysAgo_showsContributionHint() {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let store = HintVisibilityStoreFake(hiddenAt: now.addingTimeInterval(-3 * 24 * 60 * 60), hideCount: 1)
        let sut = makeSUT(contributionHintStore: store, now: now)

        XCTAssertTrue(sut.isContributionHintVisible, "the first reminder comes back after 3 days, and the boundary is inclusive")
    }

    @MainActor
    func test_init_whenHiddenTwiceFourDaysAgo_hidesContributionHint() {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let store = HintVisibilityStoreFake(hiddenAt: now.addingTimeInterval(-4 * 24 * 60 * 60), hideCount: 2)
        let sut = makeSUT(contributionHintStore: store, now: now)

        XCTAssertFalse(sut.isContributionHintVisible, "each dismissal must push the next reminder further out: the second one waits 5 days")
    }

    @MainActor
    func test_init_whenHiddenTwiceFiveDaysAgo_showsContributionHint() {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let store = HintVisibilityStoreFake(hiddenAt: now.addingTimeInterval(-5 * 24 * 60 * 60), hideCount: 2)
        let sut = makeSUT(contributionHintStore: store, now: now)

        XCTAssertTrue(sut.isContributionHintVisible)
    }

    @MainActor
    func test_init_whenHiddenManyTimes_capsTheIntervalAtThirtyDays() {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let almost = HintVisibilityStoreFake(hiddenAt: now.addingTimeInterval(-29 * 24 * 60 * 60), hideCount: 12)
        let enough = HintVisibilityStoreFake(hiddenAt: now.addingTimeInterval(-30 * 24 * 60 * 60), hideCount: 12)

        XCTAssertFalse(makeSUT(contributionHintStore: almost, now: now).isContributionHintVisible)
        XCTAssertTrue(makeSUT(contributionHintStore: enough, now: now).isContributionHintVisible, "a monthly reminder is the intended floor, so the wait never grows past 30 days")
    }

    @MainActor
    func test_init_whenHiddenBeforeTheCountWasStored_treatsItAsTheFirstHide() {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let store = HintVisibilityStoreFake(hiddenAt: now.addingTimeInterval(-3 * 24 * 60 * 60), hideCount: 0)
        let sut = makeSUT(contributionHintStore: store, now: now)

        XCTAssertTrue(sut.isContributionHintVisible, "a timestamp without a count must not crash or wait longer than the first interval")
    }

    @MainActor
    func test_onContributionHintHidden_storesNowAndCountsTheHide() {
        let store = HintVisibilityStoreFake(hideCount: 2)
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let sut = makeSUT(contributionHintStore: store, now: now)

        sut.onContributionHintHidden()

        XCTAssertFalse(sut.isContributionHintVisible)
        XCTAssertEqual(store.hiddenAt, now, "the timestamp is what makes the card return")
        XCTAssertEqual(store.hideCount, 3, "the count is what stretches the wait to the next Fibonacci step")
    }

    @MainActor
    func test_onContributionHintTapped_switchesToNewItemMode() {
        let sut = makeSUT()

        sut.onContributionHintTapped()

        XCTAssertEqual(sut.mode, .newItem, "tapping the card must do exactly what the New item segment does")
    }

    // MARK: - Helpers

    private func makeSUT(
        searchFoodItems: any SearchFoodItemsUseCaseProtocol = SearchFoodItemsUseCaseFake(),
        submitFoodItem: any SubmitFoodItemUseCaseProtocol = SubmitFoodItemUseCaseFake(),
        fetchMySubmissions: any FetchMySubmissionsUseCaseProtocol = FetchMySubmissionsUseCaseFake(),
        updateMySubmission: any UpdateMySubmissionUseCaseProtocol = UpdateMySubmissionUseCaseFake(),
        deleteMySubmission: any DeleteMySubmissionUseCaseProtocol = DeleteMySubmissionUseCaseFake(),
        searchFoodExternally: any SearchFoodExternallyUseCaseProtocol = SearchFoodExternallyUseCaseFake(),
        fetchFoodItemByBarcode: any FetchFoodItemByBarcodeUseCaseProtocol = FetchFoodItemByBarcodeUseCaseFake(),
        fetchFoodByBarcodeExternally: any FetchFoodByBarcodeExternallyUseCaseProtocol = FetchFoodByBarcodeExternallyUseCaseFake(),
        fetchFavouriteFoods: any FetchFavouriteFoodsUseCaseProtocol = FetchFavouriteFoodsUseCaseFake(),
        refreshFavouriteFood: any RefreshFavouriteFoodUseCaseProtocol = RefreshFavouriteFoodUseCaseFake(),
        fetchMyCreatedMeals: any FetchMyCreatedMealsUseCaseProtocol = FetchMyCreatedMealsUseCaseFake(),
        deleteMyCreatedMeal: any DeleteMyCreatedMealUseCaseProtocol = DeleteMyCreatedMealUseCaseFake(),
        fetchFoodFrequency: any FetchFoodFrequencyUseCaseProtocol = FetchFoodFrequencyUseCaseFake(),
        modelExtractor: any NutritionLabelModelExtractorProtocol = NutritionLabelModelExtractorFake(),
        cameraAuthorizationProvider: any CameraAuthorizationProviderProtocol = CameraAuthorizationProviderFake(),
        contributionHintStore: any HintVisibilityStoreProtocol = HintVisibilityStoreFake(),
        now: Date = Date(timeIntervalSince1970: 1_800_000_000),
        isScannerVisible: Bool = false
    ) -> AddFoodSheetViewModel {
        AddFoodSheetViewModel(
            searchFoodItems: searchFoodItems,
            submitFoodItem: submitFoodItem,
            fetchMySubmissions: fetchMySubmissions,
            updateMySubmission: updateMySubmission,
            deleteMySubmission: deleteMySubmission,
            searchFoodExternally: searchFoodExternally,
            fetchFoodItemByBarcode: fetchFoodItemByBarcode,
            fetchFoodByBarcodeExternally: fetchFoodByBarcodeExternally,
            fetchFavouriteFoods: fetchFavouriteFoods,
            refreshFavouriteFood: refreshFavouriteFood,
            fetchFoodFrequency: fetchFoodFrequency,
            fetchMyCreatedMeals: fetchMyCreatedMeals,
            deleteMyCreatedMeal: deleteMyCreatedMeal,
            modelExtractor: modelExtractor,
            cameraAuthorizationProvider: cameraAuthorizationProvider,
            contributionHintStore: contributionHintStore,
            now: { now },
            isScannerVisible: isScannerVisible
        )
    }

    private func makeSubmission(id: String = "sub-1", barcode: String = "12345678", status: FoodItemSubmissionStatus = .pending, rejectReason: String? = nil, nameLanguage: String = "cs") -> FoodItemSubmissionDomain {
        FoodItemSubmissionDomain(
            id: id,
            barcode: barcode,
            submittedBy: "test-user",
            status: status,
            submittedAt: .now,
            rejectReason: rejectReason,
            nameLanguage: nameLanguage,
            item: makeFoodItem(id: barcode, czName: "Ovar")
        )
    }

    private func makeFrequencyEntry(
        id: String,
        czName: String = "Ovoce",
        kind: FoodItemKind = .catalogue,
        count: Int = 1,
        lastLoggedAt: Date = Date(timeIntervalSince1970: 0)
    ) -> FoodFrequencyEntry {
        FoodFrequencyEntry(count: count, lastLoggedAt: lastLoggedAt, item: makeFoodItem(id: id, czName: czName, kind: kind))
    }

    private func makeFoodItem(id: String = "test-id", czName: String = "Tvaroh", kind: FoodItemKind = .catalogue) -> FoodItemDomain {
        FoodItemDomain(
            id: id,
            kind: kind,
            czName: czName,
            skName: czName,
            engName: czName,
            weight: 100,
            date: .now,
            energyKJ: 500,
            caloriesPerHundredGrams: 80,
            fat: 0.5,
            fatSaturated: 0.2,
            fatUnsaturatedFattyAcids: 0.3,
            carbohydrate: 4,
            carbohydratePureSugar: 3,
            fiber: 0,
            protein: 13,
            salt: 0.1
        )
    }

    private func makeMeal(id: String, name: String) -> MyCreatedMealDomain {
        MyCreatedMealDomain(
            id: id,
            name: name,
            ingredients: [
                MyCreatedMealIngredientDomain(
                    foodItemId: "12345",
                    czName: "Ovesné vločky",
                    skName: "Ovesné vločky",
                    engName: "Oats",
                    grams: 50,
                    nutrition: FoodNutritionValues(
                        energyKJ: 648,
                        caloriesPerHundredGrams: 155,
                        fat: 10,
                        fatSaturated: 3,
                        fatUnsaturatedFattyAcids: 3,
                        carbohydrate: 1,
                        carbohydratePureSugar: 0,
                        fiber: 0,
                        protein: 13,
                        salt: 0.3
                    )
                )
            ],
            createdAt: .now,
            updatedAt: .now
        )
    }
}

private final class SearchFoodExternallyUseCaseFailingOnceFake: SearchFoodExternallyUseCaseProtocol {

    // MARK: - Properties

    private var hasFailed = false

    // MARK: - Functions

    func callAsFunction(query: String) async throws -> [FoodItemDomain] {
        guard hasFailed else {
            hasFailed = true
            throw SearchFoodExternallyError.invalidURL
        }
        return []
    }
}

private final class SubmitFoodItemUseCaseSpy: SubmitFoodItemUseCaseProtocol {

    // MARK: - Properties

    private(set) var receivedItem: FoodItemDomain?
    private(set) var receivedNameLanguage: String?
    private(set) var receivedPhoto: FoodItemFormPhoto?

    // MARK: - Functions

    func callAsFunction(_ item: FoodItemDomain, nameLanguage: String, photo: FoodItemFormPhoto) async throws -> FoodItemSubmissionDomain {
        receivedItem = item
        receivedNameLanguage = nameLanguage
        receivedPhoto = photo
        return FoodItemSubmissionDomain(id: "new-id", barcode: item.id, submittedBy: "test-user", status: .pending, submittedAt: .now, rejectReason: nil, nameLanguage: nameLanguage, item: item)
    }
}

private final class UpdateMySubmissionUseCaseSpy: UpdateMySubmissionUseCaseProtocol {

    // MARK: - Properties

    private(set) var receivedId: String?
    private(set) var receivedItem: FoodItemDomain?
    private(set) var receivedNameLanguage: String?

    // MARK: - Functions

    func callAsFunction(id: String, item: FoodItemDomain, nameLanguage: String, photo: FoodItemFormPhoto, previousPhotoURL: URL?) async throws -> FoodItemSubmissionDomain {
        receivedId = id
        receivedItem = item
        receivedNameLanguage = nameLanguage
        return FoodItemSubmissionDomain(id: id, barcode: item.id, submittedBy: "test-user", status: .pending, submittedAt: .now, rejectReason: nil, nameLanguage: nameLanguage, item: item)
    }
}

private final class DeleteMySubmissionUseCaseSpy: DeleteMySubmissionUseCaseProtocol {

    // MARK: - Properties

    private(set) var receivedId: String?
    private let errorToThrow: Error?

    // MARK: - Init

    init(errorToThrow: Error? = nil) {
        self.errorToThrow = errorToThrow
    }

    // MARK: - Functions

    func callAsFunction(id: String, photoURL: URL?) async throws {
        receivedId = id
        if let errorToThrow { throw errorToThrow }
    }
}
