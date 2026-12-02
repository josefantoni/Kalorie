//
//  MyCreatedMealEditorViewModel.swift
//  Kalorie
//
//  Created by Josef Antoni on 20.08.2026.
//

import Foundation

struct MyCreatedMealIngredientDraft: Identifiable {

    // MARK: - Properties

    let id = UUID()
    var item: FoodItemDomain
    var gramsText: String
}

final class MyCreatedMealEditorViewModel: ObservableObject {

    // MARK: - Properties

    @Published private(set) var state: LoadingState<Void> = .idle
    @Published var name: String
    @Published var ingredients: [MyCreatedMealIngredientDraft]
    @Published var portions: [FoodPortionDraft]
    @Published var searchText = ""
    @Published private(set) var searchResults: [FoodItemDomain] = []
    @Published private(set) var externalSearchResults: [FoodItemDomain] = []
    @Published private(set) var isExternalSearchLoading = false
    @Published var isScannerVisible = false
    @Published var lastScannedBarcode = ""
    @Published private(set) var isBarcodeSearchLoading = false
    @Published private(set) var scannedIngredientId: UUID?
    @Published var alertItem: AlertItem?
    @Published var isSaveConfirmationVisible = false
    @Published private(set) var shouldDismiss = false
    @Published private(set) var isHintVisible: Bool
    let searchPlaceholder: String

    private let existingMeal: MyCreatedMealDomain?
    private let initialName: String
    private let initialIngredients: [MyCreatedMealIngredientDomain]
    private let initialPortions: [FoodPortionDomain]
    private let searchFoodItems: any SearchFoodItemsUseCaseProtocol
    private let searchFoodExternally: any SearchFoodExternallyUseCaseProtocol
    private let fetchFoodItemByBarcode: any FetchFoodItemByBarcodeUseCaseProtocol
    private let fetchFoodByBarcodeExternally: any FetchFoodByBarcodeExternallyUseCaseProtocol
    private let fetchFoodItemsByIds: any FetchFoodItemsByIdsUseCaseProtocol
    private let createMyCreatedMeal: any CreateMyCreatedMealUseCaseProtocol
    private let updateMyCreatedMeal: any UpdateMyCreatedMealUseCaseProtocol
    private let hintStore: any HintVisibilityStoreProtocol
    private let now: () -> Date
    private let onSaved: () -> Void
    private let dismissesOnSave: Bool

    var isEditing: Bool { existingMeal != nil }

    var title: String { isEditing ? L10n.MyCreatedMeal.titleEdit : L10n.MyCreatedMeal.titleNew }

    var confirmationTitle: String { isEditing ? L10n.MyCreatedMeal.confirmUpdate : L10n.MyCreatedMeal.confirmCreate }

    var ingredientDomains: [MyCreatedMealIngredientDomain] { Self.ingredientDomains(from: ingredients) }

    var portionDomains: [FoodPortionDomain] { Self.parsedPortions(portions) }

    var hasChanges: Bool {
        name != initialName || ingredientDomains != initialIngredients || portionDomains != initialPortions
    }

    var canSave: Bool {
        guard MyCreatedMealValidation.canSave(name: name, ingredients: ingredientDomains, portions: portionDomains) else { return false }
        return !isEditing || hasChanges
    }

    // MARK: - Init

    init(
        searchFoodItems: any SearchFoodItemsUseCaseProtocol,
        searchFoodExternally: any SearchFoodExternallyUseCaseProtocol,
        fetchFoodItemByBarcode: any FetchFoodItemByBarcodeUseCaseProtocol,
        fetchFoodByBarcodeExternally: any FetchFoodByBarcodeExternallyUseCaseProtocol,
        fetchFoodItemsByIds: any FetchFoodItemsByIdsUseCaseProtocol,
        createMyCreatedMeal: any CreateMyCreatedMealUseCaseProtocol,
        updateMyCreatedMeal: any UpdateMyCreatedMealUseCaseProtocol,
        hintStore: any HintVisibilityStoreProtocol,
        existingMeal: MyCreatedMealDomain? = nil,
        now: @escaping () -> Date = { .now },
        onSaved: @escaping () -> Void = {},
        dismissesOnSave: Bool = true
    ) {
        self.existingMeal = existingMeal
        self.hintStore = hintStore
        self.now = now
        self.isHintVisible = existingMeal == nil && hintStore.isHintVisible(now: now())
        self.searchFoodItems = searchFoodItems
        self.searchFoodExternally = searchFoodExternally
        self.fetchFoodItemByBarcode = fetchFoodItemByBarcode
        self.fetchFoodByBarcodeExternally = fetchFoodByBarcodeExternally
        self.fetchFoodItemsByIds = fetchFoodItemsByIds
        self.createMyCreatedMeal = createMyCreatedMeal
        self.updateMyCreatedMeal = updateMyCreatedMeal
        self.onSaved = onSaved
        self.dismissesOnSave = dismissesOnSave
        let example = L10n.AddFood.searchExamples.randomElement() ?? ""
        searchPlaceholder = L10n.MyCreatedMeal.searchPlaceholder(example: example)
        let resolvedName = existingMeal?.name ?? ""
        let resolvedIngredients = (existingMeal?.ingredients ?? []).map { ingredient in
            MyCreatedMealIngredientDraft(
                item: FoodItemDomain(
                    id: ingredient.foodItemId,
                    kind: .catalogue,
                    czName: ingredient.czName,
                    skName: ingredient.skName,
                    engName: ingredient.engName,
                    weight: ingredient.grams,
                    date: .now,
                    nutrition: ingredient.nutrition
                ),
                gramsText: Self.formattedGrams(ingredient.grams)
            )
        }
        let existingPortions = existingMeal?.portions ?? []
        let resolvedPortions = existingPortions.isEmpty
            ? [FoodPortionDraft.blank]
            : existingPortions.map { portion in
                FoodPortionDraft(name: portion.name, gramsText: Self.formattedGrams(portion.grams))
            }
        name = resolvedName
        ingredients = resolvedIngredients
        portions = resolvedPortions
        initialName = resolvedName
        initialIngredients = Self.ingredientDomains(from: resolvedIngredients)
        initialPortions = Self.parsedPortions(resolvedPortions)
    }

    // MARK: - Functions

    func onHintHidden() {
        hintStore.hiddenAt = now()
        hintStore.hideCount += 1
        isHintVisible = false
    }

    @MainActor
    func onAppear() async {
        guard isEditing else { return }
        let freshItems: [FoodItemDomain]
        do {
            freshItems = try await fetchFoodItemsByIds(ids: ingredients.map(\.item.id))
        } catch {
            Log.warning(error, category: Constants.LogCategory.myCreatedMeal)
            return
        }
        let freshById = Dictionary(freshItems.map { ($0.id, $0) }) { first, _ in first }
        for index in ingredients.indices {
            guard
                let fresh = freshById[ingredients[index].item.id],
                fresh.nutrition != ingredients[index].item.nutrition
                    || fresh.czName != ingredients[index].item.czName
                    || fresh.skName != ingredients[index].item.skName
                    || fresh.engName != ingredients[index].item.engName
            else { continue }
            ingredients[index].item = fresh
        }
    }

    @MainActor
    func onSearchTextChanged() async {
        guard !searchText.isEmpty else {
            searchResults = []
            externalSearchResults = []
            return
        }
        do {
            try await Task.sleep(for: .milliseconds(300))
        } catch {
            return
        }
        do {
            searchResults = try await searchFoodItems(query: searchText)
        } catch {
            searchResults = []
        }
        guard searchResults.isEmpty && searchText.trimmingCharacters(in: .whitespacesAndNewlines).unicodeScalars.count >= Constants.Search.externalMinimumQueryLength else {
            externalSearchResults = []
            return
        }
        isExternalSearchLoading = true
        defer { isExternalSearchLoading = false }
        do {
            externalSearchResults = try await searchFoodExternally(query: searchText)
        } catch {
            Log.warning(error, category: Constants.LogCategory.myCreatedMeal)
            externalSearchResults = []
        }
    }

    func onScannerButtonTapped() {
        isScannerVisible = true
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
                scannedIngredientId = onSelectSearchResult(local)
                return
            }
        } catch is CancellationError {
            return
        } catch {
            Log.warning(error, category: Constants.LogCategory.myCreatedMeal)
        }
        do {
            if let external = try await fetchFoodByBarcodeExternally(barcode: barcode) {
                isScannerVisible = false
                scannedIngredientId = onSelectSearchResult(external)
                return
            }
        } catch is CancellationError {
            return
        } catch let error as URLError where error.code == .cancelled {
            return
        } catch {
            Log.error(error, category: Constants.LogCategory.myCreatedMeal)
            isScannerVisible = false
            alertItem = AlertItem(title: L10n.AddFood.errorLoadFailed)
            return
        }
        isScannerVisible = false
        alertItem = AlertItem(title: L10n.AddFood.errorBarcodeNotFound)
    }

    @discardableResult
    func onSelectSearchResult(_ item: FoodItemDomain) -> UUID {
        let draft = MyCreatedMealIngredientDraft(item: item, gramsText: "")
        ingredients.append(draft)
        searchText = ""
        searchResults = []
        externalSearchResults = []
        return draft.id
    }

    func onGramsFieldDefocused(id: UUID) {
        guard
            let index = ingredients.firstIndex(where: { $0.id == id }),
            ingredients[index].gramsText.isEmpty
        else { return }
        ingredients[index].gramsText = "100"
    }

    func onDeleteIngredient(at offsets: IndexSet) {
        ingredients.remove(atOffsets: offsets)
    }

    func onSaveTapped() {
        guard canSave else { return }
        isSaveConfirmationVisible = true
    }

    @MainActor
    func onSaveConfirmed() async {
        guard !state.isLoading else { return }
        state = .loading
        defer { state = .loaded }
        do {
            if let existingMeal {
                try await updateMyCreatedMeal(
                    MyCreatedMealDomain(
                        id: existingMeal.id,
                        name: name,
                        ingredients: ingredientDomains,
                        createdAt: existingMeal.createdAt,
                        updatedAt: existingMeal.updatedAt,
                        portions: portionDomains
                    )
                )
            } else {
                _ = try await createMyCreatedMeal(name: name, ingredients: ingredientDomains, portions: portionDomains)
            }
            onSaved()
            shouldDismiss = dismissesOnSave
        } catch {
            Log.error(error, category: Constants.LogCategory.myCreatedMeal)
            alertItem = AlertItem(title: L10n.MyCreatedMeal.errorSaveFailed)
        }
    }

    // MARK: - Private

    private static func ingredientDomains(from ingredients: [MyCreatedMealIngredientDraft]) -> [MyCreatedMealIngredientDomain] {
        ingredients.map { draft in
            MyCreatedMealIngredientDomain(
                foodItemId: draft.item.id,
                czName: draft.item.czName,
                skName: draft.item.skName,
                engName: draft.item.engName,
                grams: Self.parsedGrams(draft.gramsText),
                nutrition: draft.item.nutrition
            )
        }
    }

    private static func parsedGrams(_ text: String) -> Double {
        text.decimalInputValue ?? 0
    }

    private static func parsedPortions(_ drafts: [FoodPortionDraft]) -> [FoodPortionDomain] {
        drafts.compactMap { draft in
            let grams = parsedGrams(draft.gramsText)
            guard grams >= 1 else { return nil }
            return FoodPortionDomain(name: draft.name, grams: grams)
        }
    }

    private static func formattedGrams(_ value: Double) -> String {
        value.truncatingRemainder(dividingBy: 1) == 0 ? String(Int(value)) : String(value)
    }
}
