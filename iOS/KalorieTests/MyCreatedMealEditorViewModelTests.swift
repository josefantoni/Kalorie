//
//  MyCreatedMealEditorViewModelTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 20.08.2026.
//

import XCTest
@testable import Kalorie

final class MyCreatedMealEditorViewModelTests: XCTestCase {

    func test_init_whenCreatingAndHintNeverHidden_showsHint() {
        let sut = makeSUT()
        XCTAssertTrue(sut.isHintVisible, "a user building a first meal has to be told what the screen is for")
    }

    func test_init_whenEditing_hidesHint() {
        let existingMeal = MyCreatedMealDomain(id: "1", name: "Kaše", ingredients: [makeIngredientDomain()], createdAt: .now, updatedAt: .now)
        let sut = makeSUT(existingMeal: existingMeal)
        XCTAssertFalse(sut.isHintVisible, "someone editing a meal already knows what meals are for")
    }

    func test_init_whenHiddenOnceLessThanThreeDaysAgo_hidesHint() {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let store = HintVisibilityStoreFake(hiddenAt: now.addingTimeInterval(-2 * 24 * 60 * 60), hideCount: 1)
        let sut = makeSUT(hintStore: store, now: now)
        XCTAssertFalse(sut.isHintVisible, "Hide must stick for the first interval")
    }

    func test_onHintHidden_storesNowAndCountsTheHide() {
        let now = Date(timeIntervalSince1970: 1_800_000_000)
        let store = HintVisibilityStoreFake(hideCount: 1)
        let sut = makeSUT(hintStore: store, now: now)

        sut.onHintHidden()

        XCTAssertFalse(sut.isHintVisible)
        XCTAssertEqual(store.hiddenAt, now)
        XCTAssertEqual(store.hideCount, 2, "the count stretches the wait before the hint returns")
    }

    func test_canSave_withNoIngredients_isFalse() {
        let sut = makeSUT()
        XCTAssertFalse(sut.canSave)
    }

    func test_canSave_withNameAndIngredientWithValidGrams_isTrue() {
        let sut = makeSUT()
        sut.name = "Kaše"
        sut.onSelectSearchResult(makeFoodItem())
        sut.ingredients[0].gramsText = "50"
        XCTAssertTrue(sut.canSave)
    }

    func test_canSave_withUnparseableGrams_isFalse() {
        let sut = makeSUT()
        sut.name = "Kaše"
        sut.onSelectSearchResult(makeFoodItem())
        sut.ingredients[0].gramsText = ""
        XCTAssertFalse(sut.canSave)
    }

    func test_canSave_whenEditingWithNoChanges_isFalse() {
        let existingMeal = MyCreatedMealDomain(id: "1", name: "Kaše", ingredients: [makeIngredientDomain()], createdAt: .now, updatedAt: .now)
        let sut = makeSUT(existingMeal: existingMeal)
        XCTAssertFalse(sut.canSave, "opening an existing meal for editing must not enable Save until the user actually changes something")
    }

    func test_canSave_whenEditingWithNameChanged_isTrue() {
        let existingMeal = MyCreatedMealDomain(id: "1", name: "Kaše", ingredients: [makeIngredientDomain()], createdAt: .now, updatedAt: .now)
        let sut = makeSUT(existingMeal: existingMeal)
        sut.name = "Jiná kaše"
        XCTAssertTrue(sut.canSave)
    }

    func test_canSave_whenEditingWithGramsChanged_isTrue() {
        let existingMeal = MyCreatedMealDomain(id: "1", name: "Kaše", ingredients: [makeIngredientDomain()], createdAt: .now, updatedAt: .now)
        let sut = makeSUT(existingMeal: existingMeal)
        sut.ingredients[0].gramsText = "75"
        XCTAssertTrue(sut.canSave)
    }

    func test_onSelectSearchResult_appendsIngredientWithoutNavigating() {
        let sut = makeSUT()
        sut.onSelectSearchResult(makeFoodItem(id: "1"))
        sut.onSelectSearchResult(makeFoodItem(id: "2"))
        XCTAssertEqual(sut.ingredients.map { $0.item.id }, ["1", "2"])
    }

    func test_onSelectSearchResult_clearsSearchTextAndResults() async {
        let sut = makeSUT(searchFoodItems: SearchFoodItemsUseCaseFake(stubbedItems: [makeFoodItem()]))
        sut.searchText = "ovesné"
        await sut.onSearchTextChanged()
        XCTAssertFalse(sut.searchResults.isEmpty)

        sut.onSelectSearchResult(makeFoodItem())

        XCTAssertEqual(sut.searchText, "", "picking a result should not leave the query visible, or the results section open, underneath the row it just added")
        XCTAssertTrue(sut.searchResults.isEmpty)
    }

    func test_onSelectSearchResult_returnsTheNewDraftsId() {
        let sut = makeSUT()
        let id = sut.onSelectSearchResult(makeFoodItem())
        XCTAssertEqual(sut.ingredients.last?.id, id, "the view needs the new row's id to move keyboard focus onto it")
    }

    func test_onDeleteIngredient_removesRowAtOffset() {
        let sut = makeSUT()
        sut.onSelectSearchResult(makeFoodItem(id: "1"))
        sut.onSelectSearchResult(makeFoodItem(id: "2"))
        sut.onDeleteIngredient(at: IndexSet(integer: 0))
        XCTAssertEqual(sut.ingredients.map { $0.item.id }, ["2"])
    }

    func test_onScannerButtonTapped_makesScannerVisible() {
        let sut = makeSUT()
        sut.onScannerButtonTapped()
        XCTAssertTrue(sut.isScannerVisible)
    }

    func test_onBarcodeScanned_withEmptyBarcode_doesNothing() async {
        let sut = makeSUT()
        sut.lastScannedBarcode = ""
        await sut.onBarcodeScanned()
        XCTAssertNil(sut.alertItem)
        XCTAssertTrue(sut.ingredients.isEmpty)
    }

    func test_onBarcodeScanned_whenNotFoundLocallyOrExternally_showsNotFoundAlert() async {
        let sut = makeSUT()
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertEqual(sut.alertItem?.title, L10n.AddFood.errorBarcodeNotFound)
        XCTAssertTrue(sut.ingredients.isEmpty)
    }

    func test_onBarcodeScanned_whenNotFound_closesScanner() async {
        let sut = makeSUT()
        sut.isScannerVisible = true
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertFalse(sut.isScannerVisible, "a scanner left open would rescan the same code in frame and repeat the lookup")
    }

    func test_onBarcodeScanned_whenLocalFound_appendsIngredientAndHidesScanner() async {
        let item = makeFoodItem(id: "8594004428464")
        let sut = makeSUT(fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(stubbedItem: item))
        sut.isScannerVisible = true
        sut.lastScannedBarcode = "8594004428464"

        await sut.onBarcodeScanned()

        XCTAssertEqual(sut.ingredients.map { $0.item.id }, ["8594004428464"])
        XCTAssertFalse(sut.isScannerVisible)
        XCTAssertEqual(sut.scannedIngredientId, sut.ingredients.first?.id, "the view needs this to move keyboard focus onto the new row, same as a tapped search result")
        XCTAssertNil(sut.alertItem)
    }

    func test_onBarcodeScanned_whenOnlyExternalFound_appendsIngredientAndHidesScanner() async {
        let item = makeFoodItem(id: "8594004428464")
        let sut = makeSUT(fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(stubbedItem: item))
        sut.isScannerVisible = true
        sut.lastScannedBarcode = "8594004428464"

        await sut.onBarcodeScanned()

        XCTAssertEqual(sut.ingredients.map { $0.item.id }, ["8594004428464"])
        XCTAssertFalse(sut.isScannerVisible)
    }

    func test_onBarcodeScanned_whenExternalFails_showsLoadFailedAlertAndDoesNotAppend() async {
        let sut = makeSUT(fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(shouldThrow: true))
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertEqual(sut.alertItem?.title, L10n.AddFood.errorLoadFailed)
        XCTAssertTrue(sut.ingredients.isEmpty)
    }

    func test_onBarcodeScanned_whenExternalFails_closesScanner() async {
        let sut = makeSUT(fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(shouldThrow: true))
        sut.isScannerVisible = true
        sut.lastScannedBarcode = "8594004428464"
        await sut.onBarcodeScanned()
        XCTAssertFalse(sut.isScannerVisible, "a scanner left open would rescan the same code in frame and repeat the failing lookup")
    }

    func test_onSearchTextChanged_whenLocalEmptyAndQueryLongEnough_fallsBackToExternal() async {
        let externalItem = makeFoodItem(id: "off-1")
        let sut = makeSUT(
            searchFoodItems: SearchFoodItemsUseCaseFake(stubbedItems: []),
            searchFoodExternally: SearchFoodExternallyUseCaseFake(stubbedItems: [externalItem])
        )
        sut.searchText = "tvaroh"

        await sut.onSearchTextChanged()

        XCTAssertEqual(
            sut.externalSearchResults.map(\.id),
            ["off-1"],
            "a food only on OpenFoodFacts must still be reachable as an ingredient"
        )
    }

    func test_onSearchTextChanged_whenQueryIsTwoLettersAndASpace_doesNotFallBackToExternal() async {
        let sut = makeSUT(
            searchFoodItems: SearchFoodItemsUseCaseFake(stubbedItems: []),
            searchFoodExternally: SearchFoodExternallyUseCaseFake(stubbedItems: [makeFoodItem(id: "off-1")])
        )
        sut.searchText = "ab "

        await sut.onSearchTextChanged()

        XCTAssertTrue(sut.externalSearchResults.isEmpty, "a trailing space must not push a two-letter query over the minimum, as in the add-food sheet")
    }

    func test_onSearchTextChanged_whenLocalResultsExist_doesNotFallBackToExternal() async {
        let sut = makeSUT(
            searchFoodItems: SearchFoodItemsUseCaseFake(stubbedItems: [makeFoodItem()]),
            searchFoodExternally: SearchFoodExternallyUseCaseFake(stubbedItems: [makeFoodItem(id: "off-1")])
        )
        sut.searchText = "ovesné"

        await sut.onSearchTextChanged()

        XCTAssertTrue(sut.externalSearchResults.isEmpty, "the catalogue already answered the query — hitting OpenFoodFacts on top would be a wasted network call")
    }

    func test_onGramsFieldDefocused_withEmptyGrams_fillsDefaultOfHundred() {
        let sut = makeSUT()
        let id = sut.onSelectSearchResult(makeFoodItem())

        sut.onGramsFieldDefocused(id: id)

        XCTAssertEqual(sut.ingredients.first?.gramsText, "100", "leaving a freshly added row untouched should fall back to a sane default instead of blocking Save with no explanation")
    }

    func test_onGramsFieldDefocused_withUserEnteredGrams_doesNotOverwrite() {
        let sut = makeSUT()
        let id = sut.onSelectSearchResult(makeFoodItem())
        sut.ingredients[0].gramsText = "50"

        sut.onGramsFieldDefocused(id: id)

        XCTAssertEqual(sut.ingredients.first?.gramsText, "50")
    }

    func test_onSaveTapped_whenCannotSave_doesNotShowConfirmation() {
        let sut = makeSUT()
        sut.onSaveTapped()
        XCTAssertFalse(sut.isSaveConfirmationVisible)
    }

    func test_onSaveTapped_whenCanSave_showsConfirmation() {
        let sut = makeSUT()
        sut.name = "Kaše"
        sut.onSelectSearchResult(makeFoodItem())
        sut.ingredients[0].gramsText = "50"
        sut.onSaveTapped()
        XCTAssertTrue(sut.isSaveConfirmationVisible)
    }

    @MainActor
    func test_onSaveConfirmed_whenCreating_createsMealAndDismisses() async {
        var onSavedCalled = false
        let sut = makeSUT { onSavedCalled = true }
        sut.name = "Kaše"
        sut.onSelectSearchResult(makeFoodItem())
        sut.ingredients[0].gramsText = "50"

        await sut.onSaveConfirmed()

        XCTAssertTrue(onSavedCalled)
        XCTAssertTrue(sut.shouldDismiss)
        XCTAssertNil(sut.alertItem)
    }

    @MainActor
    func test_onSaveConfirmed_whenEmbeddedWithDismissesOnSaveFalse_savesButLeavesTheHostInPlace() async {
        var onSavedCalled = false
        let sut = makeSUT(onSaved: { onSavedCalled = true }, dismissesOnSave: false)
        sut.name = "Kaše"
        sut.onSelectSearchResult(makeFoodItem())
        sut.ingredients[0].gramsText = "50"

        await sut.onSaveConfirmed()

        XCTAssertTrue(onSavedCalled, "the host (the add-food sheet) still needs to know the meal was saved")
        XCTAssertFalse(sut.shouldDismiss, "embedded in a sheet, dismiss() would close the whole sheet rather than just this mode")
    }

    @MainActor
    func test_onSaveConfirmed_whenCreateFails_showsAlertAndDoesNotDismiss() async {
        let sut = makeSUT(createMyCreatedMeal: CreateMyCreatedMealUseCaseFake(shouldThrow: true))
        sut.name = "Kaše"
        sut.onSelectSearchResult(makeFoodItem())
        sut.ingredients[0].gramsText = "50"

        await sut.onSaveConfirmed()

        XCTAssertNotNil(sut.alertItem)
        XCTAssertFalse(sut.shouldDismiss)
    }

    @MainActor
    func test_onSaveConfirmed_whenEditing_preservesCreatedAt() async {
        var updatedMeal: MyCreatedMealDomain?
        let updateUseCase = UpdateMyCreatedMealUseCaseSpy { updatedMeal = $0 }
        let originalCreatedAt = Date(timeIntervalSince1970: 1_000)
        let existingMeal = MyCreatedMealDomain(
            id: "meal-1",
            name: "Kaše",
            ingredients: [makeIngredientDomain()],
            createdAt: originalCreatedAt,
            updatedAt: originalCreatedAt
        )
        let sut = makeSUT(updateMyCreatedMeal: updateUseCase, existingMeal: existingMeal)

        await sut.onSaveConfirmed()

        XCTAssertEqual(updatedMeal?.id, "meal-1")
        XCTAssertEqual(updatedMeal?.createdAt, originalCreatedAt)
        XCTAssertTrue(sut.shouldDismiss)
    }

    func test_isEditing_reflectsWhetherAnExistingMealWasPassed() {
        let sut = makeSUT()
        XCTAssertFalse(sut.isEditing)

        let editingSUT = makeSUT(existingMeal: MyCreatedMealDomain(id: "1", name: "Kaše", ingredients: [makeIngredientDomain()], createdAt: .now, updatedAt: .now))
        XCTAssertTrue(editingSUT.isEditing)
    }

    @MainActor
    func test_onAppear_whenCatalogueWasCorrected_updatesIngredientAndMarksMealAsChanged() async {
        let sut = makeSUT(
            fetchFoodItemsByIds: FetchFoodItemsByIdsUseCaseFake(stubbedItems: [makeFoodItem(calories: 140)]),
            existingMeal: makeExistingMeal()
        )
        XCTAssertFalse(sut.hasChanges)
        await sut.onAppear()
        XCTAssertEqual(sut.ingredients.first?.item.caloriesPerHundredGrams, 140)
        XCTAssertTrue(sut.hasChanges)
    }

    @MainActor
    func test_onAppear_whenOnlySlovakNameWasCorrected_updatesIngredientAndMarksMealAsChanged() async {
        let sut = makeSUT(
            fetchFoodItemsByIds: FetchFoodItemsByIdsUseCaseFake(stubbedItems: [makeFoodItem(skName: "Ovsené vločky")]),
            existingMeal: makeExistingMeal()
        )
        XCTAssertFalse(sut.hasChanges)
        await sut.onAppear()
        XCTAssertEqual(sut.ingredients.first?.item.skName, "Ovsené vločky")
        XCTAssertTrue(sut.hasChanges)
    }

    @MainActor
    func test_onAppear_keepsTheEnteredGrams() async {
        let sut = makeSUT(
            fetchFoodItemsByIds: FetchFoodItemsByIdsUseCaseFake(stubbedItems: [makeFoodItem(calories: 140)]),
            existingMeal: makeExistingMeal()
        )
        let gramsBefore = sut.ingredients.first?.gramsText
        await sut.onAppear()
        XCTAssertEqual(sut.ingredients.first?.gramsText, gramsBefore)
    }

    @MainActor
    func test_onAppear_whenNothingChanged_doesNotMarkMealAsChanged() async {
        let sut = makeSUT(
            fetchFoodItemsByIds: FetchFoodItemsByIdsUseCaseFake(stubbedItems: [makeFoodItem()]),
            existingMeal: makeExistingMeal()
        )
        await sut.onAppear()
        XCTAssertFalse(sut.hasChanges)
    }

    @MainActor
    func test_onAppear_whenIngredientIsNotInCatalogue_keepsItsSnapshot() async {
        let sut = makeSUT(
            fetchFoodItemsByIds: FetchFoodItemsByIdsUseCaseFake(stubbedItems: [makeFoodItem(id: "other", calories: 1)]),
            existingMeal: makeExistingMeal()
        )
        await sut.onAppear()
        XCTAssertEqual(sut.ingredients.first?.item.caloriesPerHundredGrams, 155)
        XCTAssertFalse(sut.hasChanges)
    }

    @MainActor
    func test_onAppear_whenFetchFails_keepsSnapshotsUntouched() async {
        let sut = makeSUT(
            fetchFoodItemsByIds: FetchFoodItemsByIdsUseCaseFake(stubbedItems: [makeFoodItem(calories: 140)], shouldThrow: true),
            existingMeal: makeExistingMeal()
        )
        await sut.onAppear()
        XCTAssertEqual(sut.ingredients.first?.item.caloriesPerHundredGrams, 155)
        XCTAssertFalse(sut.hasChanges)
    }

    @MainActor
    func test_onAppear_whenCreatingNewMeal_doesNotFetch() async {
        let sut = makeSUT(fetchFoodItemsByIds: FetchFoodItemsByIdsUseCaseFake(stubbedItems: [makeFoodItem(calories: 140)], shouldThrow: true))
        await sut.onAppear()
        XCTAssertTrue(sut.ingredients.isEmpty)
    }

    // MARK: - Helpers

    private func makeExistingMeal() -> MyCreatedMealDomain {
        MyCreatedMealDomain(id: "meal-1", name: "Kaše", ingredients: [makeIngredientDomain()], createdAt: .now, updatedAt: .now)
    }

    private func makeSUT(
        searchFoodItems: any SearchFoodItemsUseCaseProtocol = SearchFoodItemsUseCaseFake(),
        searchFoodExternally: any SearchFoodExternallyUseCaseProtocol = SearchFoodExternallyUseCaseFake(),
        fetchFoodItemByBarcode: any FetchFoodItemByBarcodeUseCaseProtocol = FetchFoodItemByBarcodeUseCaseFake(),
        fetchFoodByBarcodeExternally: any FetchFoodByBarcodeExternallyUseCaseProtocol = FetchFoodByBarcodeExternallyUseCaseFake(),
        fetchFoodItemsByIds: any FetchFoodItemsByIdsUseCaseProtocol = FetchFoodItemsByIdsUseCaseFake(),
        createMyCreatedMeal: any CreateMyCreatedMealUseCaseProtocol = CreateMyCreatedMealUseCaseFake(),
        updateMyCreatedMeal: any UpdateMyCreatedMealUseCaseProtocol = UpdateMyCreatedMealUseCaseFake(),
        hintStore: any HintVisibilityStoreProtocol = HintVisibilityStoreFake(),
        existingMeal: MyCreatedMealDomain? = nil,
        now: Date = .now,
        onSaved: @escaping () -> Void = {},
        dismissesOnSave: Bool = true
    ) -> MyCreatedMealEditorViewModel {
        let sut = MyCreatedMealEditorViewModel(
            searchFoodItems: searchFoodItems,
            searchFoodExternally: searchFoodExternally,
            fetchFoodItemByBarcode: fetchFoodItemByBarcode,
            fetchFoodByBarcodeExternally: fetchFoodByBarcodeExternally,
            fetchFoodItemsByIds: fetchFoodItemsByIds,
            createMyCreatedMeal: createMyCreatedMeal,
            updateMyCreatedMeal: updateMyCreatedMeal,
            hintStore: hintStore,
            existingMeal: existingMeal,
            now: { now },
            onSaved: onSaved,
            dismissesOnSave: dismissesOnSave
        )
        addTeardownBlock { [weak sut] in
            XCTAssertNil(sut, "MyCreatedMealEditorViewModel leaked — potential retain cycle")
        }
        return sut
    }

    private func makeFoodItem(id: String = "12345", skName: String = "Ovesné vločky", calories: Double = 155) -> FoodItemDomain {
        FoodItemDomain(
            id: id,
            kind: .catalogue,
            czName: "Ovesné vločky",
            skName: skName,
            engName: "Oats",
            weight: 100,
            date: .now,
            energyKJ: 648,
            caloriesPerHundredGrams: calories,
            fat: 10,
            fatSaturated: 3,
            fatUnsaturatedFattyAcids: 3,
            carbohydrate: 1,
            carbohydratePureSugar: 0,
            fiber: 0,
            protein: 13,
            salt: 0.3
        )
    }

    private func makeIngredientDomain() -> MyCreatedMealIngredientDomain {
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
    }
}

private final class UpdateMyCreatedMealUseCaseSpy: UpdateMyCreatedMealUseCaseProtocol {

    // MARK: - Properties

    private let onUpdate: (MyCreatedMealDomain) -> Void

    // MARK: - Init

    init(onUpdate: @escaping (MyCreatedMealDomain) -> Void) {
        self.onUpdate = onUpdate
    }

    // MARK: - Functions

    func callAsFunction(_ meal: MyCreatedMealDomain) async throws {
        onUpdate(meal)
    }
}
