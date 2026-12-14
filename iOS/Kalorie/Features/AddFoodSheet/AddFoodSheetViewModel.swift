//
//  AddFoodSheetViewModel.swift
//  Kalorie
//
//  Created by Josef Antoni on 18.06.2024.
//

import Foundation
import TextKit
import UIKit

struct FoodItemFormInput {

    // MARK: - Properties

    var scannedCode = ""
    var nameLanguage = NameRulesKt.nameLanguage(languageCode: Locale.currentLanguageCode)
    var czName = ""
    var skName = ""
    var engName = ""
    var weightOfProduct: Double = 100
    var energyKJ: Double = 0
    var caloriesPerHundredGrams: Double = 0
    var fat: Double = 0
    var fatSaturated: Double? = 0
    var fatUnsaturatedFattyAcids: Double = 0
    var carbohydrate: Double = 0
    var carbohydratePureSugar: Double = 0
    var fiber: Double? = 0
    var protein: Double = 0
    var salt: Double = 0
    var portions: [FoodPortionDraft] = [FoodPortionDraft.blank]
    var measure: FoodMeasure = .grams
    var alcoholByVolume: Double?
    var photo: FoodItemFormPhoto = .none
}

extension FoodItemFormInput {

    // MARK: - Properties

    var name: String {
        get {
            switch nameLanguage {
            case "cs": czName
            case "sk": skName
            default: engName
            }
        }
        set {
            switch nameLanguage {
            case "cs": czName = newValue
            case "sk": skName = newValue
            default: engName = newValue
            }
        }
    }

    // MARK: - Init

    init(submission: FoodItemSubmissionDomain) {
        self.init(item: submission.item)
        nameLanguage = submission.nameLanguage
    }

    init(item: FoodItemDomain) {
        self.init(
            scannedCode: item.barcode ?? "",
            czName: item.czName,
            skName: item.skName,
            engName: item.engName,
            weightOfProduct: item.weight,
            energyKJ: item.energyKJ,
            caloriesPerHundredGrams: item.caloriesPerHundredGrams,
            fat: item.fat,
            fatSaturated: item.fatSaturated,
            fatUnsaturatedFattyAcids: item.fatUnsaturatedFattyAcids,
            carbohydrate: item.carbohydrate,
            carbohydratePureSugar: item.carbohydratePureSugar,
            fiber: item.fiber,
            protein: item.protein,
            salt: item.salt,
            portions: item.portions.isEmpty
                ? [FoodPortionDraft.blank]
                : item.portions.map { FoodPortionDraft(name: $0.name, gramsText: String(format: "%g", $0.grams)) },
            measure: item.measure,
            alcoholByVolume: item.alcoholByVolume,
            photo: item.kind == .catalogue ? item.photoURL.map(FoodItemFormPhoto.remote) ?? .none : .none
        )
    }

    // MARK: - Functions

    func asFoodItemDomain(id: String? = nil, kind: FoodItemKind = .catalogue, date: Date = .now) -> FoodItemDomain {
        FoodItemDomain(
            id: id ?? scannedCode,
            kind: kind,
            czName: czName.trimmingCharacters(in: .whitespacesAndNewlines),
            skName: skName.trimmingCharacters(in: .whitespacesAndNewlines),
            engName: engName.trimmingCharacters(in: .whitespacesAndNewlines),
            weight: weightOfProduct,
            date: date,
            energyKJ: energyKJ,
            caloriesPerHundredGrams: caloriesPerHundredGrams,
            fat: fat,
            fatSaturated: fatSaturated,
            fatUnsaturatedFattyAcids: fatUnsaturatedFattyAcids,
            carbohydrate: carbohydrate,
            carbohydratePureSugar: carbohydratePureSugar,
            fiber: fiber,
            protein: protein,
            salt: salt,
            portions: Self.parsedPortions(portions),
            measure: measure,
            alcoholByVolume: (alcoholByVolume ?? 0) > 0 ? alcoholByVolume : nil,
            photoURL: remotePhotoURL
        )
    }

    private var remotePhotoURL: URL? {
        guard case .remote(let url) = photo else { return nil }
        return url
    }

    static func parsedPortions(_ drafts: [FoodPortionDraft]) -> [FoodPortionDomain] {
        drafts.compactMap { draft in
            let grams = draft.gramsText.decimalInputValue ?? 0
            guard grams >= 1 else { return nil }
            return FoodPortionDomain(name: draft.name, grams: grams)
        }
    }

    @discardableResult
    mutating func applying(_ reading: NutritionLabelReading, alreadyRecognizedFields: Set<FoodItemFormField> = []) -> Set<FoodItemFormField> {
        var applied: Set<FoodItemFormField> = []

        // A field already filled by an earlier scan is tracked via alreadyRecognizedFields, not by
        // checking `current == 0`: a legitimately-zero macro (e.g. 0g salt) would otherwise look
        // indistinguishable from "never set" and a noisier rescan could silently overwrite it.
        func fillIfEmpty(_ current: inout Double, with value: Double?, field: FoodItemFormField) {
            guard !alreadyRecognizedFields.contains(field), current == 0, let value else { return }
            current = value
            applied.insert(field)
        }
        func fillIfEmpty(_ current: inout Double?, with value: Double?, field: FoodItemFormField) {
            guard !alreadyRecognizedFields.contains(field), (current ?? 0) == 0, let value else { return }
            current = value
            applied.insert(field)
        }

        if
            scannedCode.isEmpty,
            let value = reading.scannedCode
        {
            scannedCode = value
        }
        if
            name.isEmpty,
            let value = reading.name
        {
            name = value
            applied.insert(.name)
        }
        if
            measure == .grams,
            let value = reading.measure
        {
            measure = value
            applied.insert(.measure)
        }
        fillIfEmpty(&energyKJ, with: reading.energyKJ, field: .energyKJ)
        fillIfEmpty(&caloriesPerHundredGrams, with: reading.caloriesPerHundredGrams, field: .calories)
        fillIfEmpty(&fat, with: reading.fat, field: .fat)
        fillIfEmpty(&fatSaturated, with: reading.fatSaturated, field: .fatSaturated)
        fillIfEmpty(&fatUnsaturatedFattyAcids, with: reading.fatUnsaturatedFattyAcids, field: .fatUnsaturated)
        fillIfEmpty(&carbohydrate, with: reading.carbohydrate, field: .carbohydrate)
        fillIfEmpty(&carbohydratePureSugar, with: reading.carbohydratePureSugar, field: .carbohydrateSugar)
        fillIfEmpty(&fiber, with: reading.fiber, field: .fiber)
        fillIfEmpty(&protein, with: reading.protein, field: .protein)
        fillIfEmpty(&salt, with: reading.salt, field: .salt)
        if
            isPortionsEmpty,
            let value = reading.portions,
            !value.isEmpty
        {
            portions = value.map { FoodPortionDraft(name: $0.name, gramsText: String(format: "%g", $0.grams)) }
        }

        return applied
    }

    private var isPortionsEmpty: Bool {
        portions.allSatisfy { $0.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty && $0.gramsText.isEmpty }
    }
}

enum AddFoodSheetMode: CaseIterable, Identifiable, Equatable {
    case search
    case newItem
    case createMeal

    var id: Self { self }

    var title: String {
        switch self {
        case .search:
            L10n.AddFood.modeSearch
        case .newItem:
            L10n.AddFood.modeNewItem
        case .createMeal:
            L10n.AddFood.modeCreateMeal
        }
    }
}

final class AddFoodSheetViewModel: ObservableObject, NutritionLabelPrefilling {

    // MARK: - Properties

    @Published private(set) var state: LoadingState<Void> = .idle
    @Published var recognizedFields: Set<FoodItemFormField> = []
    @Published var isRecognizingNutritionLabel = false
    @Published var isNutritionLabelCameraVisible = false
    @Published var nutritionLabelCameraHint: String?
    @Published var cameraAccess: CameraAccess
    @Published var isReviewPushed = false
    @Published var isMealDeleteConfirmationVisible = false
    @Published var isBarcodeRescanVisible = false
    @Published var rescannedBarcode = ""
    @Published var localFoodItems: [FoodItemDomain] = []
    @Published var externalFoodItems: [FoodItemDomain] = []
    @Published private(set) var isExternalSearchLoading = false
    @Published var searchText = ""
    @Published var formInput = FoodItemFormInput()
    @Published private(set) var mode: AddFoodSheetMode = .search
    @Published var isScannerVisible: Bool
    @Published var alertItem: AlertItem?
    @Published private(set) var shouldDismiss = false
    @Published var isPushedToQuantityView = false
    @Published private(set) var selectedFoodItem: FoodItemDomain?
    @Published var lastScannedBarcode = ""
    @Published private(set) var isBarcodeSearchLoading = false
    @Published private(set) var favouriteFoods: [FoodItemDomain] = []
    @Published private(set) var favouriteIds: Set<String> = []
    @Published private(set) var recommendedFoods: [FoodItemDomain] = []
    @Published private(set) var foodFrequency: [String: FoodFrequencyEntry] = [:]
    @Published private(set) var myCreatedMeals: [MyCreatedMealDomain] = []
    @Published private(set) var mySubmissions: [FoodItemSubmissionDomain] = []
    @Published var isSubmissionConfirmationVisible = false
    @Published private(set) var rejectionReasonBeingEdited: String?
    @Published var isSubmissionDeleteConfirmationVisible = false
    @Published var isMissingBarcodeConfirmationVisible = false
    @Published private(set) var isContributionHintVisible: Bool
    let searchPlaceholder: String

    var isEditingSubmission: Bool { editingSubmissionId != nil }

    var visibleRecommendedFoods: [FoodItemDomain] {
        guard favouriteFoods.count < Constants.Favourites.recommendedFoodsThreshold else { return [] }
        return recommendedFoods.filter { !favouriteIds.contains($0.id) }
    }

    private let searchFoodItems: any SearchFoodItemsUseCaseProtocol
    private let submitFoodItem: any SubmitFoodItemUseCaseProtocol
    private let fetchMySubmissions: any FetchMySubmissionsUseCaseProtocol
    private let updateMySubmission: any UpdateMySubmissionUseCaseProtocol
    private let deleteMySubmission: any DeleteMySubmissionUseCaseProtocol
    private let searchFoodExternally: any SearchFoodExternallyUseCaseProtocol
    private let fetchFoodItemByBarcode: any FetchFoodItemByBarcodeUseCaseProtocol
    private let fetchFoodByBarcodeExternally: any FetchFoodByBarcodeExternallyUseCaseProtocol
    private let fetchFavouriteFoods: any FetchFavouriteFoodsUseCaseProtocol
    private let refreshFavouriteFood: any RefreshFavouriteFoodUseCaseProtocol
    private let fetchFoodFrequency: any FetchFoodFrequencyUseCaseProtocol
    private let fetchMyCreatedMeals: any FetchMyCreatedMealsUseCaseProtocol
    private let deleteMyCreatedMeal: any DeleteMyCreatedMealUseCaseProtocol
    private let modelExtractor: any NutritionLabelModelExtractorProtocol
    private let cameraAuthorizationProvider: any CameraAuthorizationProviderProtocol
    private let contributionHintStore: any HintVisibilityStoreProtocol
    private let now: () -> Date
    private let onFoodSaved: () -> Void

    private var editingSubmissionId: String?
    private var isNutritionLabelCameraReviewPending = false
    private var pendingScannerAlert: AlertItem?
    @Published private var finishedSearchQuery: String?
    @Published private var failedSearchQuery: String?
    private var lastSearchedQuery: String?
    private var submissionPendingDeletion: FoodItemSubmissionDomain?
    private var mealPendingDeletion: MyCreatedMealDomain?

    var hasNoSearchResults: Bool {
        !searchText.isEmpty
            && searchText == finishedSearchQuery
            && displayedResults.isEmpty
            && externalFoodItems.isEmpty
            && !isExternalSearchLoading
    }

    var hasSearchFailed: Bool {
        !searchText.isEmpty
            && searchText == failedSearchQuery
            && displayedResults.isEmpty
            && !isExternalSearchLoading
    }

    private static func isTooShortForExternalSearch(_ query: String) -> Bool {
        query.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count < Constants.Search.externalMinimumQueryLength
    }

    var isSearchQueryTooShort: Bool {
        Self.isTooShortForExternalSearch(searchText)
    }

    var displayedResults: [FoodItemDomain] {
        guard !searchText.isEmpty else { return localFoodItems }
        let query = SearchTermsKt.searchQuery(query: searchText)
        let matchingFavourites = favouriteFoods.filter {
            SearchTermsKt.matchesSearchQuery(name: $0.displayName, query: query)
        }
        let matchingMeals = myCreatedMeals
            .map { $0.asFoodItem() }
            .filter { SearchTermsKt.matchesSearchQuery(name: $0.displayName, query: query) }
        let matchingSubmissions = mySubmissions
            .map(\.item)
            .filter { SearchTermsKt.matchesSearchQuery(name: $0.displayName, query: query) }
        let candidates = foodFrequency
            .sorted { $0.key < $1.key }
            .map(\.value.item)
            .filter {
                $0.kind != .createdMeal
                    && SearchTermsKt.matchesSearchQuery(name: $0.displayName, query: query)
            }
        var seenIds = Set(matchingFavourites.map(\.id))
        let rest = (matchingMeals + matchingSubmissions + localFoodItems + candidates)
            .filter { seenIds.insert($0.id).inserted }
        let ranked = rankedByFrequency(matchingFavourites, usesRecency: false) + rankedByFrequency(rest, usesRecency: true)
        let startsWithQuery = { (item: FoodItemDomain) in
            SearchTermsKt.startsWithSearchQuery(name: item.displayName, query: query)
        }
        return ranked.filter(startsWithQuery) + ranked.filter { !startsWithQuery($0) }
    }

    private func rankedByFrequency(_ items: [FoodItemDomain], usesRecency: Bool) -> [FoodItemDomain] {
        items.enumerated()
            .sorted { lhs, rhs in
                let lhsEntry = foodFrequency[lhs.element.id]
                let rhsEntry = foodFrequency[rhs.element.id]
                let lhsCount = lhsEntry?.count ?? 0
                let rhsCount = rhsEntry?.count ?? 0
                if lhsCount != rhsCount { return lhsCount > rhsCount }
                if
                    usesRecency,
                    let lhsLoggedAt = lhsEntry?.lastLoggedAt,
                    let rhsLoggedAt = rhsEntry?.lastLoggedAt,
                    lhsLoggedAt != rhsLoggedAt
                {
                    return lhsLoggedAt > rhsLoggedAt
                }
                return lhs.offset < rhs.offset
            }
            .map(\.element)
    }

    // MARK: - Init

    init(
        searchFoodItems: any SearchFoodItemsUseCaseProtocol,
        submitFoodItem: any SubmitFoodItemUseCaseProtocol,
        fetchMySubmissions: any FetchMySubmissionsUseCaseProtocol,
        updateMySubmission: any UpdateMySubmissionUseCaseProtocol,
        deleteMySubmission: any DeleteMySubmissionUseCaseProtocol,
        searchFoodExternally: any SearchFoodExternallyUseCaseProtocol,
        fetchFoodItemByBarcode: any FetchFoodItemByBarcodeUseCaseProtocol,
        fetchFoodByBarcodeExternally: any FetchFoodByBarcodeExternallyUseCaseProtocol,
        fetchFavouriteFoods: any FetchFavouriteFoodsUseCaseProtocol,
        refreshFavouriteFood: any RefreshFavouriteFoodUseCaseProtocol,
        fetchFoodFrequency: any FetchFoodFrequencyUseCaseProtocol,
        fetchMyCreatedMeals: any FetchMyCreatedMealsUseCaseProtocol,
        deleteMyCreatedMeal: any DeleteMyCreatedMealUseCaseProtocol,
        modelExtractor: any NutritionLabelModelExtractorProtocol,
        cameraAuthorizationProvider: any CameraAuthorizationProviderProtocol,
        contributionHintStore: any HintVisibilityStoreProtocol,
        now: @escaping () -> Date = { Date.now },
        onFoodSaved: @escaping () -> Void = {},
        isScannerVisible: Bool = false
    ) {
        self.isScannerVisible = isScannerVisible
        self.searchFoodItems = searchFoodItems
        self.submitFoodItem = submitFoodItem
        self.fetchMySubmissions = fetchMySubmissions
        self.updateMySubmission = updateMySubmission
        self.deleteMySubmission = deleteMySubmission
        self.searchFoodExternally = searchFoodExternally
        self.fetchFoodItemByBarcode = fetchFoodItemByBarcode
        self.fetchFoodByBarcodeExternally = fetchFoodByBarcodeExternally
        self.fetchFavouriteFoods = fetchFavouriteFoods
        self.refreshFavouriteFood = refreshFavouriteFood
        self.fetchFoodFrequency = fetchFoodFrequency
        self.fetchMyCreatedMeals = fetchMyCreatedMeals
        self.deleteMyCreatedMeal = deleteMyCreatedMeal
        self.modelExtractor = modelExtractor
        self.cameraAuthorizationProvider = cameraAuthorizationProvider
        self.cameraAccess = cameraAuthorizationProvider.status
        self.contributionHintStore = contributionHintStore
        self.now = now
        self.onFoodSaved = onFoodSaved
        self.isContributionHintVisible = contributionHintStore.isHintVisible(now: now())
        let example = L10n.AddFood.searchExamples.randomElement() ?? ""
        self.searchPlaceholder = L10n.AddFood.searchPlaceholder(example: example)
    }

    // MARK: - Functions

    func onContributionHintHidden() {
        contributionHintStore.hiddenAt = now()
        contributionHintStore.hideCount += 1
        isContributionHintVisible = false
    }

    @MainActor
    func onContributionHintTapped() {
        onModeSelected(.newItem)
    }

    func onScannerButtonTapped() {
        mode = .search
        isScannerVisible = true
    }

    @MainActor
    func onModeSelected(_ mode: AddFoodSheetMode) {
        guard mode != self.mode else { return }
        self.mode = mode
        isScannerVisible = false
        isReviewPushed = false
        guard mode == .newItem else { return }
        formInput = FoodItemFormInput()
        recognizedFields = []
        editingSubmissionId = nil
        rejectionReasonBeingEdited = nil
    }

    @MainActor
    func onNutritionLabelPromptTapped() async {
        formInput = FoodItemFormInput()
        recognizedFields = []
        editingSubmissionId = nil
        rejectionReasonBeingEdited = nil
        await openNutritionLabelCamera(using: cameraAuthorizationProvider) {
            cameraAccess = .denied
        }
    }

    @MainActor
    func onAddManuallyTapped() {
        formInput = FoodItemFormInput()
        recognizedFields = []
        editingSubmissionId = nil
        rejectionReasonBeingEdited = nil
        isReviewPushed = true
    }

    @MainActor
    func onNutritionLabelRecognized(_ reading: NutritionLabelReading, ocrText: String, liveBarcode: String?) async {
        let succeeded = await applyRecognizedNutritionLabel(reading, ocrText: ocrText, liveBarcode: liveBarcode, using: modelExtractor)
        if succeeded {
            isNutritionLabelCameraReviewPending = true
        }
    }

    func onNutritionLabelCameraDismissed() {
        guard isNutritionLabelCameraReviewPending else { return }
        isNutritionLabelCameraReviewPending = false
        isReviewPushed = true
    }

    func onDeleteMealRequested(_ meal: MyCreatedMealDomain) {
        mealPendingDeletion = meal
        isMealDeleteConfirmationVisible = true
    }

    @MainActor
    func onDeleteMealConfirmed() async {
        guard let meal = mealPendingDeletion else { return }
        mealPendingDeletion = nil
        await onDeleteMealConfirmed(meal)
    }

    @MainActor
    func onDeleteMealConfirmed(_ meal: MyCreatedMealDomain) async {
        isPushedToQuantityView = false
        let index = myCreatedMeals.firstIndex { $0.id == meal.id }
        myCreatedMeals.removeAll { $0.id == meal.id }
        do {
            try await deleteMyCreatedMeal(id: meal.id)
        } catch {
            Log.error(error, category: Constants.LogCategory.addFoodSheet)
            if let index { myCreatedMeals.insert(meal, at: min(index, myCreatedMeals.count)) }
            alertItem = AlertItem(title: L10n.MyCreatedMeal.errorDeleteFailed)
        }
    }

    func onBarcodeRescanTapped() {
        isBarcodeRescanVisible = true
    }

    func onBarcodeRescanned() {
        guard !rescannedBarcode.isEmpty else { return }
        formInput.scannedCode = rescannedBarcode
        rescannedBarcode = ""
        isBarcodeRescanVisible = false
    }

    func onScenePhaseActive(isCameraAvailable: Bool) {
        cameraAccess = cameraAuthorizationProvider.status
        if isNutritionLabelCameraVisible, cameraAccess != .authorized {
            isNutritionLabelCameraVisible = false
        }
        guard isScannerVisible, !isCameraAvailable else { return }
        isScannerVisible = false
        alertItem = AlertItem(title: L10n.AddFood.cameraPermissionAlert)
    }

    @MainActor
    func onBarcodeScanned() async {
        let barcode = lastScannedBarcode
        guard !barcode.isEmpty else { return }
        isBarcodeSearchLoading = true
        defer {
            lastScannedBarcode = ""
            isBarcodeSearchLoading = false
        }
        do {
            if let local = try await fetchFoodItemByBarcode(barcode: barcode) {
                isScannerVisible = false
                onSelectFoodItem(local)
                return
            }
        } catch is CancellationError {
            return
        } catch {
            Log.warning(error, category: Constants.LogCategory.addFoodSheet)
        }
        do {
            if let external = try await fetchFoodByBarcodeExternally(barcode: barcode) {
                isScannerVisible = false
                onSelectFoodItem(external)
                return
            }
        } catch is CancellationError {
            return
        } catch let error as URLError where error.code == .cancelled {
            return
        } catch {
            Log.error(error, category: Constants.LogCategory.addFoodSheet)
            dismissScanner(thenAlert: AlertItem(title: L10n.AddFood.errorLoadFailed))
            return
        }
        dismissScanner(thenAlert: AlertItem(title: L10n.AddFood.errorBarcodeNotFound))
    }

    func onScannerDismissed() {
        guard let alert = pendingScannerAlert else { return }
        pendingScannerAlert = nil
        alertItem = alert
    }

    // SwiftUI drops an alert presented while the scanner cover is still dismissing, so it waits for onScannerDismissed.
    private func dismissScanner(thenAlert alert: AlertItem) {
        pendingScannerAlert = alert
        isScannerVisible = false
    }

    @MainActor
    func onSearchTextChanged() async {
        guard !isPushedToQuantityView else { return }
        guard !searchText.isEmpty else {
            lastSearchedQuery = nil
            finishedSearchQuery = nil
            failedSearchQuery = nil
            localFoodItems = []
            externalFoodItems = []
            return
        }
        guard searchText != lastSearchedQuery else { return }
        do {
            try await Task.sleep(for: .milliseconds(300))
        } catch {
            return
        }
        let query = searchText
        lastSearchedQuery = nil
        finishedSearchQuery = nil
        failedSearchQuery = nil
        do {
            localFoodItems = try await searchFoodItems(query: query)
        } catch is CancellationError {
            return
        } catch {
            Log.warning(error, category: Constants.LogCategory.addFoodSheet)
            localFoodItems = []
            externalFoodItems = []
            failedSearchQuery = query
            return
        }
        guard displayedResults.isEmpty && !Self.isTooShortForExternalSearch(query) else {
            externalFoodItems = []
            lastSearchedQuery = query
            finishedSearchQuery = query
            return
        }
        isExternalSearchLoading = true
        defer { isExternalSearchLoading = false }
        do {
            externalFoodItems = try await searchFoodExternally(query: query)
            lastSearchedQuery = query
            finishedSearchQuery = query
        } catch is CancellationError {
            return
        } catch let error as URLError where error.code == .cancelled {
            return
        } catch {
            Log.warning(error, category: Constants.LogCategory.addFoodSheet)
            externalFoodItems = []
            failedSearchQuery = query
        }
    }

    @MainActor
    func onSelectFoodItem(_ item: FoodItemDomain) {
        guard !isPushedToQuantityView else { return }
        selectedFoodItem = item
        isPushedToQuantityView = true
    }

    @MainActor
    func onSelectResult(_ item: FoodItemDomain) async {
        guard
            item.kind != .createdMeal,
            foodFrequency[item.id] != nil,
            !favouriteIds.contains(item.id),
            !localFoodItems.contains(where: { $0.id == item.id }),
            !mySubmissions.contains(where: { $0.item.id == item.id })
        else {
            onSelectFoodItem(item)
            return
        }
        guard !isPushedToQuantityView else { return }
        onSelectFoodItem(await refreshed(item))
    }

    @MainActor
    func onSelectFavouriteFood(_ item: FoodItemDomain) async {
        guard !isPushedToQuantityView else { return }
        let resolved = await refreshed(item)
        if resolved != item, let index = favouriteFoods.firstIndex(where: { $0.id == item.id }) {
            favouriteFoods[index] = resolved
        }
        if resolved != item, let index = recommendedFoods.firstIndex(where: { $0.id == item.id }) {
            recommendedFoods[index] = resolved
        }
        onSelectFoodItem(resolved)
    }

    private func refreshed(_ item: FoodItemDomain) async -> FoodItemDomain {
        do {
            return try await refreshFavouriteFood(item)
        } catch {
            Log.warning(error, category: Constants.LogCategory.addFoodSheet)
            return item
        }
    }

    func onFoodConsumedSaved() {
        onFoodSaved()
        shouldDismiss = true
    }

    @MainActor
    func onMyCreatedMealSaved() async {
        mode = .search
        isPushedToQuantityView = false
        do {
            myCreatedMeals = try await fetchMyCreatedMeals()
        } catch {
            Log.warning(error, category: Constants.LogCategory.addFoodSheet)
        }
    }

    @MainActor
    func onAppear() async {
        async let favourites = fetchFavouriteFoods()
        async let meals = fetchMyCreatedMeals()
        async let submissions = fetchMySubmissions()
        async let frequency = fetchFoodFrequency()
        do {
            let loaded = try await favourites
            favouriteFoods = loaded.favourites
            favouriteIds = Set(loaded.favourites.map(\.id))
            recommendedFoods = loaded.recommended
        } catch {
            Log.warning(error, category: Constants.LogCategory.addFoodSheet)
        }
        do {
            myCreatedMeals = try await meals
        } catch {
            Log.warning(error, category: Constants.LogCategory.addFoodSheet)
        }
        do {
            mySubmissions = try await submissions
        } catch {
            Log.warning(error, category: Constants.LogCategory.addFoodSheet)
        }
        do {
            foodFrequency = try await frequency
        } catch {
            Log.warning(error, category: Constants.LogCategory.addFoodSheet)
        }
    }

    func isFavourite(_ item: FoodItemDomain) -> Bool {
        favouriteIds.contains(item.id)
    }

    func isMyCreatedMeal(_ item: FoodItemDomain) -> Bool {
        item.kind == .createdMeal
    }

    func myCreatedMeal(for item: FoodItemDomain) -> MyCreatedMealDomain? {
        guard isMyCreatedMeal(item) else { return nil }
        return myCreatedMeals.first { $0.id == item.id }
    }

    func onMyCreatedMealUpdated(_ meal: MyCreatedMealDomain) {
        guard let index = myCreatedMeals.firstIndex(where: { $0.id == meal.id }) else { return }
        myCreatedMeals[index] = meal
    }

    func submissionStatus(for item: FoodItemDomain) -> FoodItemSubmissionStatus? {
        mySubmissions.first { $0.item.id == item.id }?.status
    }

    @MainActor
    func onSelectRejectedSubmission(_ item: FoodItemDomain) {
        guard let submission = mySubmissions.first(where: { $0.item.id == item.id }) else { return }
        openEditingForm(for: submission)
    }

    @MainActor
    func onSelectSubmission(_ submission: FoodItemSubmissionDomain) {
        guard submission.status == .rejected else {
            onSelectFoodItem(submission.item)
            return
        }
        openEditingForm(for: submission)
    }

    func onSubmissionConfirmationDismissed() {
        isSubmissionConfirmationVisible = false
        shouldDismiss = true
    }

    func onDeleteSubmissionRequested(_ submission: FoodItemSubmissionDomain) {
        submissionPendingDeletion = submission
        isSubmissionDeleteConfirmationVisible = true
    }

    @MainActor
    func onDeleteSubmissionConfirmed() async {
        guard let submission = submissionPendingDeletion else { return }
        submissionPendingDeletion = nil
        let index = mySubmissions.firstIndex { $0.id == submission.id }
        mySubmissions.removeAll { $0.id == submission.id }
        do {
            try await deleteMySubmission(id: submission.id, photoURL: submission.item.photoURL)
        } catch {
            Log.error(error, category: Constants.LogCategory.addFoodSheet)
            if let index { mySubmissions.insert(submission, at: min(index, mySubmissions.count)) }
            alertItem = AlertItem(title: L10n.AddFood.errorWithdrawSubmissionFailed)
        }
    }

    func onFavouriteChanged(id: String, isFavourite: Bool, item: FoodItemDomain) {
        favouriteFoods.removeAll { $0.id == id }
        if isFavourite {
            favouriteIds.insert(id)
            favouriteFoods.insert(item, at: 0)
        } else {
            favouriteIds.remove(id)
        }
    }

    @MainActor
    func onCreateFoodItem() async {
        guard formInput.scannedCode.isEmpty else {
            await writeFoodItem()
            return
        }
        isMissingBarcodeConfirmationVisible = true
    }

    @MainActor
    func onMissingBarcodeConfirmed() async {
        isMissingBarcodeConfirmationVisible = false
        await writeFoodItem()
    }

    // MARK: - Private

    @MainActor
    private func writeFoodItem() async {
        state = .loading
        defer { state = .loaded }
        let item = formInput.asFoodItemDomain()
        do {
            if let editingSubmissionId {
                let previousPhotoURL = mySubmissions.first { $0.id == editingSubmissionId }?.item.photoURL
                _ = try await updateMySubmission(
                    id: editingSubmissionId,
                    item: item,
                    nameLanguage: formInput.nameLanguage,
                    photo: formInput.photo,
                    previousPhotoURL: previousPhotoURL
                )
            } else {
                _ = try await submitFoodItem(item, nameLanguage: formInput.nameLanguage, photo: formInput.photo)
            }
            editingSubmissionId = nil
            rejectionReasonBeingEdited = nil
            isSubmissionConfirmationVisible = true
        } catch {
            Log.error(error, category: Constants.LogCategory.addFoodSheet)
            guard !error.isFirestoreUnreachable else {
                alertItem = AlertItem(title: L10n.Common.errorOffline, message: L10n.Common.errorOfflineMessage)
                return
            }
            switch error as? FoodItemSubmissionError {
            case .invalidCode:
                alertItem = AlertItem(title: L10n.AddFood.errorInvalidCode)
            case .invalidName:
                alertItem = AlertItem(title: L10n.AddFood.errorInvalidName)
            case .invalidCalories:
                alertItem = AlertItem(title: L10n.AddFood.errorInvalidCalories)
            case .invalidAlcoholByVolume:
                alertItem = AlertItem(title: L10n.AddFood.errorInvalidAlcoholByVolume)
            case .invalidPortion(let portionError):
                alertItem = AlertItem(title: portionError.alertTitle)
            case .itemAlreadyExists:
                alertItem = AlertItem(title: L10n.AddFood.errorItemAlreadyExists)
            case .photoMissing:
                recognizedFields.insert(.photo)
                alertItem = AlertItem(title: L10n.FoodPhoto.errorRequired)
            case .photoUploadFailed:
                alertItem = AlertItem(title: L10n.FoodPhoto.errorUploadFailed)
            case nil:
                alertItem = AlertItem(title: L10n.Common.errorUnknown)
            }
        }
    }

    @MainActor
    private func openEditingForm(for submission: FoodItemSubmissionDomain) {
        formInput = FoodItemFormInput(submission: submission)
        recognizedFields = []
        editingSubmissionId = submission.id
        rejectionReasonBeingEdited = submission.rejectReason
        mode = .newItem
        isReviewPushed = true
    }

}
