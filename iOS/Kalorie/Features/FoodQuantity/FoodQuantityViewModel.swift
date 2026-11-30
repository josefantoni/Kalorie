//
//  FoodQuantityViewModel.swift
//  Kalorie
//
//  Created by Josef Antoni on 24.07.2026.
//

import Foundation
import MacroKit

enum FoodQuantityUnit: Hashable {
    case hundredGrams
    case grams
    case portion(FoodPortionDomain)

    var gramsPerUnit: Double {
        switch self {
        case .hundredGrams: return 100
        case .grams: return 1
        case .portion(let portion): return portion.grams
        }
    }
}

final class FoodQuantityViewModel: ObservableObject, FavouriteToggling, FoodItemReporting, FoodPhotoSuggesting {

    // MARK: - Properties

    @Published var unit: FoodQuantityUnit
    @Published var quantity: Double
    @Published private(set) var state: LoadingState<Void> = .idle
    @Published var alertItem: AlertItem?
    @Published var isFavourite: Bool
    @Published var isTogglingFavourite = false
    @Published private(set) var personalPortions: [FoodPortionDomain] = []
    @Published var isPersonalPortionsManagerPushed = false
    @Published var portionDrafts = [FoodPortionDraft.blank]
    @Published private(set) var isSavingPortions = false
    @Published private(set) var isDeletingPortion = false
    @Published private(set) var showPortionCheckmark = false
    @Published private(set) var mealTypes: [MealTypeDomain]
    @Published var selectedMealTypeId: String?
    @Published var hasReportedCurrentItem = false
    @Published var isSubmittingReport = false
    @Published var isReportReasonAlertVisible = false
    @Published var reportReasonText = ""
    @Published var isAlcoholHintPopoverVisible = false
    @Published var photoPillState: FoodPhotoPillState = .hidden

    let item: FoodItemDomain
    private var meal: MyCreatedMealDomain?
    private let saveFoodConsumed: any SaveFoodConsumedUseCaseProtocol
    private let recordFoodFrequency: any RecordFoodFrequencyUseCaseProtocol
    private let fetchMealTypes: any FetchMealTypesUseCaseProtocol
    private let addFavouriteFood: any AddFavouriteFoodUseCaseProtocol
    private let removeFavouriteFood: any RemoveFavouriteFoodUseCaseProtocol
    private let fetchFoodItemPersonalPortions: any FetchFoodItemPersonalPortionsUseCaseProtocol
    private let saveFoodItemPersonalPortions: any SaveFoodItemPersonalPortionsUseCaseProtocol
    private let fetchMyFoodItemReport: any FetchMyFoodItemReportUseCaseProtocol
    private let submitFoodItemReport: any SubmitFoodItemReportUseCaseProtocol
    private let fetchMyPhotoSuggestion: any FetchMyPhotoSuggestionUseCaseProtocol
    private let submitPhotoSuggestion: any SubmitPhotoSuggestionUseCaseProtocol
    private let updateMyCreatedMeal: any UpdateMyCreatedMealUseCaseProtocol
    private let fetchFoodItemByBarcode: any FetchFoodItemByBarcodeUseCaseProtocol
    private let fetchFoodByBarcodeExternally: any FetchFoodByBarcodeExternallyUseCaseProtocol
    private var selectedDate: Date
    private var hasLookedUpPhoto = false
    private let onSaved: () -> Void
    private let onFavouriteChanged: (String, Bool) -> Void
    private let onMealUpdated: (MyCreatedMealDomain) -> Void
    private var hasUserSelectedUnit = false
    private var hasUserEditedQuantity = false
    private var hasResolvedPersonalPortions = false
    private var isPersistingPortions = false
    private var personalPortionsRevision = 0
    private var hasUserSelectedMealType = false

    var grams: Double { quantity * unit.gramsPerUnit }

    private var scaledMacros: ScaledMacros { item.scaled(toGrams: grams) }

    var scaledCalories: Int { scaledMacros.calories }
    var scaledProtein: Double { scaledMacros.protein }
    var scaledCarbohydrate: Double { scaledMacros.carbohydrate }
    var scaledCarbohydrateSugar: Double { scaledMacros.carbohydrateSugar }
    var scaledFat: Double { scaledMacros.fat }
    var scaledFatSaturated: Double? { scaledMacros.fatSaturated }
    var scaledFiber: Double? { scaledMacros.fiber }
    var scaledSalt: Double { scaledMacros.salt }

    var arePortionDraftsComplete: Bool {
        portionDrafts.allSatisfy(\.isComplete)
    }

    var canSavePortionDrafts: Bool {
        portionDrafts.contains(where: \.isComplete)
    }

    var isWritingPortions: Bool { isSavingPortions || isDeletingPortion }

    var isPersonalPortionsAvailable: Bool { item.kind == .catalogue || meal != nil }
    var canReportIncorrectData: Bool { item.kind == .catalogue }

    var isAlcoholicDrink: Bool {
        MacrosKt.isAlcoholicDrink(alcoholByVolume: item.alcoholByVolume.map { KotlinDouble(value: $0) })
    }

    var formattedAlcoholByVolume: String {
        (item.alcoholByVolume ?? 0).formattedPercentage()
    }

    var photoURL: URL? {
        if case .photo(let url) = photoPillState { url } else { nil }
    }

    var unitOptions: [FoodQuantityUnit] {
        let ownPortions = meal == nil ? item.portions : []
        return personalPortions.map(FoodQuantityUnit.portion) + ownPortions.map(FoodQuantityUnit.portion) + [.grams, .hundredGrams]
    }

    // MARK: - Init

    init(
        item: FoodItemDomain,
        saveFoodConsumed: any SaveFoodConsumedUseCaseProtocol,
        recordFoodFrequency: any RecordFoodFrequencyUseCaseProtocol,
        fetchMealTypes: any FetchMealTypesUseCaseProtocol,
        selectedDate: Date,
        mealTypes: [MealTypeDomain],
        isFavourite: Bool,
        addFavouriteFood: any AddFavouriteFoodUseCaseProtocol,
        removeFavouriteFood: any RemoveFavouriteFoodUseCaseProtocol,
        fetchFoodItemPersonalPortions: any FetchFoodItemPersonalPortionsUseCaseProtocol,
        saveFoodItemPersonalPortions: any SaveFoodItemPersonalPortionsUseCaseProtocol,
        fetchMyFoodItemReport: any FetchMyFoodItemReportUseCaseProtocol,
        submitFoodItemReport: any SubmitFoodItemReportUseCaseProtocol,
        fetchMyPhotoSuggestion: any FetchMyPhotoSuggestionUseCaseProtocol,
        submitPhotoSuggestion: any SubmitPhotoSuggestionUseCaseProtocol,
        meal: MyCreatedMealDomain?,
        updateMyCreatedMeal: any UpdateMyCreatedMealUseCaseProtocol,
        fetchFoodItemByBarcode: any FetchFoodItemByBarcodeUseCaseProtocol,
        fetchFoodByBarcodeExternally: any FetchFoodByBarcodeExternallyUseCaseProtocol,
        onSaved: @escaping () -> Void,
        onMealUpdated: @escaping (MyCreatedMealDomain) -> Void,
        onFavouriteChanged: @escaping (String, Bool) -> Void,
        quantity: Double = 1,
        unit: FoodQuantityUnit = .hundredGrams
    ) {
        self.item = item
        self.saveFoodConsumed = saveFoodConsumed
        self.recordFoodFrequency = recordFoodFrequency
        self.fetchMealTypes = fetchMealTypes
        self.selectedDate = selectedDate
        self.mealTypes = mealTypes
        self.selectedMealTypeId = mealTypes.mealType(at: selectedDate)?.id
        self.isFavourite = isFavourite
        self.addFavouriteFood = addFavouriteFood
        self.removeFavouriteFood = removeFavouriteFood
        self.fetchFoodItemPersonalPortions = fetchFoodItemPersonalPortions
        self.saveFoodItemPersonalPortions = saveFoodItemPersonalPortions
        self.fetchMyFoodItemReport = fetchMyFoodItemReport
        self.submitFoodItemReport = submitFoodItemReport
        self.fetchMyPhotoSuggestion = fetchMyPhotoSuggestion
        self.submitPhotoSuggestion = submitPhotoSuggestion
        self.meal = meal
        self.updateMyCreatedMeal = updateMyCreatedMeal
        self.fetchFoodItemByBarcode = fetchFoodItemByBarcode
        self.fetchFoodByBarcodeExternally = fetchFoodByBarcodeExternally
        self.photoPillState = item.photoURL.map(FoodPhotoPillState.photo) ?? .hidden
        self.personalPortions = meal?.portions ?? []
        self.onSaved = onSaved
        self.onFavouriteChanged = onFavouriteChanged
        self.onMealUpdated = onMealUpdated
        self.quantity = quantity
        self.unit = unit
    }

    // MARK: - Functions

    static func defaultUnit(for item: FoodItemDomain) -> FoodQuantityUnit {
        item.portions.first.map(FoodQuantityUnit.portion) ?? .grams
    }

    @MainActor
    func onAppear() async {
        if Calendar.current.isDateInToday(selectedDate) {
            selectedDate = .now
            if !hasUserSelectedMealType {
                selectedMealTypeId = mealTypes.mealType(at: selectedDate)?.id
            }
        }
        async let photoLoad: Void = loadPhoto()
        await loadReportStateAndPersonalPortions()
        await photoLoad
    }

    @MainActor
    private func loadReportStateAndPersonalPortions() async {
        if canReportIncorrectData {
            await loadReportState(barcode: item.id, fetchMyFoodItemReport: fetchMyFoodItemReport)
        }
        guard item.kind == .catalogue else { return }
        do {
            let revision = personalPortionsRevision
            let loaded = try await fetchFoodItemPersonalPortions(barcode: item.id)
            // A read that overlaps a write may hold the list from before it.
            guard
                revision == personalPortionsRevision,
                !isPersistingPortions
            else { return }
            personalPortions = loaded
            if
                !hasResolvedPersonalPortions,
                !state.isLoading,
                !hasUserSelectedUnit,
                !hasUserEditedQuantity,
                let firstPersonalPortion = personalPortions.first
            {
                quantity = 1
                unit = .portion(firstPersonalPortion)
            }
            hasResolvedPersonalPortions = true
        } catch {
            Log.warning(error, category: Constants.LogCategory.foodQuantity)
        }
    }

    @MainActor
    private func loadPhoto() async {
        guard
            item.photoURL == nil,
            !hasLookedUpPhoto
        else { return }
        do {
            switch item.kind {
            case .catalogue:
                let fetchedItem = try await fetchFoodItemByBarcode(barcode: item.id)
                await resolveCataloguePhotoPill(fetchedItem: fetchedItem, fetchMyPhotoSuggestion: fetchMyPhotoSuggestion)
            case .external:
                if let url = try await fetchFoodByBarcodeExternally(barcode: item.id)?.photoURL {
                    photoPillState = .photo(url)
                }
            case .createdMeal:
                break
            }
            hasLookedUpPhoto = true
        } catch {
            Log.warning(error, category: Constants.LogCategory.foodQuantity)
        }
    }

    @MainActor
    func onPhotoSent(_ photo: Data) async {
        await onPhotoSent(photo, itemId: item.id, submitPhotoSuggestion: submitPhotoSuggestion)
    }

    @MainActor
    func onReportSubmitted() async {
        await onReportSubmitted(barcode: item.id, submitFoodItemReport: submitFoodItemReport)
    }

    func onUnitSelected(_ newUnit: FoodQuantityUnit) {
        hasUserSelectedUnit = true
        let currentGrams = quantity * unit.gramsPerUnit
        unit = newUnit
        if case .portion = newUnit {
            quantity = 1
        } else {
            quantity = currentGrams / newUnit.gramsPerUnit
        }
    }

    func onQuantityEdited(_ newQuantity: Double) {
        hasUserEditedQuantity = true
        quantity = newQuantity
    }

    func onMealTypeSelected(_ mealTypeId: String) {
        hasUserSelectedMealType = true
        selectedMealTypeId = mealTypeId
    }

    func onPortionsManagerOpened() {
        guard !isSavingPortions else { return }
        portionDrafts = [FoodPortionDraft.blank]
    }

    func onAddPortionDraftTapped() {
        portionDrafts.append(FoodPortionDraft.blank)
    }

    func onDeletePortionDraft(_ draft: FoodPortionDraft) {
        portionDrafts.removeAll { $0.id == draft.id }
        if portionDrafts.isEmpty {
            portionDrafts = [FoodPortionDraft.blank]
        }
    }

    @MainActor
    func onSavePersonalPortions() async {
        guard !isWritingPortions else { return }
        let filledDrafts = portionDrafts.filter(isFilled)
        guard !filledDrafts.isEmpty else { return }
        var newPortions: [FoodPortionDomain] = []
        for draft in filledDrafts {
            let grams = draft.gramsText.decimalInputValue ?? 0
            if let error = FoodPortionValidation.validate(name: draft.name, grams: grams) {
                alertItem = AlertItem(title: error.alertTitle)
                return
            }
            newPortions.append(FoodPortionDomain(name: draft.name, grams: grams))
        }
        isSavingPortions = true
        let isSaved = await save(newPortions)
        isSavingPortions = false
        guard isSaved else { return }
        removeDrafts(filledDrafts)
        showPortionCheckmark = true
        try? await Task.sleep(for: .seconds(2))
        showPortionCheckmark = false
    }

    @MainActor
    private func save(_ newPortions: [FoodPortionDomain]) async -> Bool {
        guard await loadPersonalPortionsBeforeSaving() else { return false }
        let original = personalPortions
        personalPortions = original + newPortions
        do {
            try await persistPersonalPortions()
            return true
        } catch let error as FoodPortionError {
            Log.error(error, category: Constants.LogCategory.foodQuantity)
            personalPortions = original
            alertItem = AlertItem(title: error.alertTitle)
        } catch {
            Log.error(error, category: Constants.LogCategory.foodQuantity)
            personalPortions = original
            alertItem = AlertItem(title: L10n.MyPortions.errorSaveFailed)
        }
        return false
    }

    private func isFilled(_ draft: FoodPortionDraft) -> Bool {
        !draft.name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || !draft.gramsText.isEmpty
    }

    private func removeDrafts(_ savedDrafts: [FoodPortionDraft]) {
        portionDrafts.removeAll { savedDrafts.contains($0) || !isFilled($0) }
        if portionDrafts.isEmpty {
            portionDrafts = [FoodPortionDraft.blank]
        }
    }

    // Saving overwrites the whole stored list, so it must never start from a list that was not loaded.
    @MainActor
    private func loadPersonalPortionsBeforeSaving() async -> Bool {
        guard item.kind == .catalogue, !hasResolvedPersonalPortions else { return true }
        do {
            personalPortions = try await fetchFoodItemPersonalPortions(barcode: item.id)
            hasResolvedPersonalPortions = true
            return true
        } catch {
            Log.error(error, category: Constants.LogCategory.foodQuantity)
            alertItem = AlertItem(title: L10n.MyPortions.errorSaveFailed)
            return false
        }
    }

    @MainActor
    func onDeletePersonalPortion(_ portion: FoodPortionDomain) async {
        guard !isWritingPortions else { return }
        isDeletingPortion = true
        defer { isDeletingPortion = false }
        let original = personalPortions
        let originalUnit = unit
        let originalQuantity = quantity
        personalPortions.removeAll { $0 == portion }
        if !unitOptions.contains(unit) {
            quantity = grams
            unit = .grams
        }
        do {
            try await persistPersonalPortions()
        } catch {
            Log.error(error, category: Constants.LogCategory.foodQuantity)
            personalPortions = original
            unit = originalUnit
            quantity = originalQuantity
            alertItem = AlertItem(title: L10n.MyPortions.errorDeleteFailed)
        }
    }

    @MainActor
    private func persistPersonalPortions() async throws {
        isPersistingPortions = true
        personalPortionsRevision += 1
        defer {
            isPersistingPortions = false
            personalPortionsRevision += 1
        }
        guard let meal else {
            try await saveFoodItemPersonalPortions(barcode: item.id, portions: personalPortions)
            return
        }
        let updated = MyCreatedMealDomain(
            id: meal.id,
            name: meal.name,
            ingredients: meal.ingredients,
            createdAt: meal.createdAt,
            updatedAt: meal.updatedAt,
            portions: personalPortions
        )
        try await updateMyCreatedMeal(updated)
        self.meal = updated
        onMealUpdated(updated)
    }

    @MainActor
    func onFavouriteToggled() async {
        let itemId = item.id
        await toggleFavourite(
            item: item,
            removalId: itemId,
            addFavouriteFood: addFavouriteFood,
            removeFavouriteFood: removeFavouriteFood
        ) { [weak self] newValue in
            self?.onFavouriteChanged(itemId, newValue)
        }
    }

    @MainActor
    func onConfirm() async {
        guard !state.isLoading else { return }
        let confirmedGrams = grams
        guard confirmedGrams > 0 else {
            alertItem = AlertItem(title: L10n.FoodQuantity.errorInvalidQuantity)
            return
        }
        state = .loading
        defer { state = .loaded }
        do {
            do {
                mealTypes = try await fetchMealTypes()
            } catch {
                Log.warning(error, category: Constants.LogCategory.foodQuantity)
            }
            let mealTypeId: String?
            if hasUserSelectedMealType {
                guard
                    let selectedMealTypeId,
                    mealTypes.contains(where: { $0.id == selectedMealTypeId })
                else {
                    alertItem = AlertItem(title: L10n.Common.errorUnknown)
                    return
                }
                mealTypeId = selectedMealTypeId
            } else {
                mealTypeId = mealTypes.mealType(at: selectedDate)?.id
            }
            try await saveFoodConsumed(item, grams: confirmedGrams, date: selectedDate, mealTypeId: mealTypeId)
            Task { [recordFoodFrequency, item] in
                do {
                    try await recordFoodFrequency(item, date: .now)
                } catch {
                    Log.warning(error, category: Constants.LogCategory.foodQuantity)
                }
            }
            onSaved()
        } catch {
            Log.error(error, category: Constants.LogCategory.foodQuantity)
            alertItem = AlertItem(title: L10n.Common.errorUnknown)
        }
    }
}
