//
//  AddFoodSheetView.swift
//  Kalorie
//
//  Created by Josef Antoni on 17.06.2024.
//

import Foundation
import SwiftUI
import UIKit
import VisionKit

struct AddFoodSheetView: View {

    // MARK: - Properties

    @StateObject var viewModel: AddFoodSheetViewModel
    @Environment(\.dismiss) var dismiss
    @Environment(\.scenePhase) private var scenePhase
    @State private var searchFieldBottom: CGFloat = 0
    private let makeFoodQuantityView: (FoodItemDomain, Bool, MyCreatedMealDomain?, @escaping () -> Void, @escaping (String, Bool) -> Void, @escaping (MyCreatedMealDomain) -> Void) -> FoodQuantityView
    private let makeMealEditorView: (@escaping () -> Void) -> MyCreatedMealEditorView
    private let makeEditMealView: (MyCreatedMealDomain, @escaping () -> Void) -> MyCreatedMealEditorView

    // MARK: - Init

    init(
        viewModel: AddFoodSheetViewModel,
        makeFoodQuantityView: @escaping (FoodItemDomain, Bool, MyCreatedMealDomain?, @escaping () -> Void, @escaping (String, Bool) -> Void, @escaping (MyCreatedMealDomain) -> Void) -> FoodQuantityView,
        makeMealEditorView: @escaping (@escaping () -> Void) -> MyCreatedMealEditorView,
        makeEditMealView: @escaping (MyCreatedMealDomain, @escaping () -> Void) -> MyCreatedMealEditorView
    ) {
        self._viewModel = StateObject(wrappedValue: viewModel)
        self.makeFoodQuantityView = makeFoodQuantityView
        self.makeMealEditorView = makeMealEditorView
        self.makeEditMealView = makeEditMealView
    }

    // MARK: - Body

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                Picker("", selection: modeBinding) {
                    ForEach(AddFoodSheetMode.allCases) { mode in
                        Text(mode.title).tag(mode)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal, 16)
                .padding(.top, Constants.Layout.topContentSpacing)
                .padding(.bottom, Constants.Layout.hintCardSpacing - Constants.Layout.topContentSpacing)

                switch viewModel.mode {
                case .search:
                    addFoodItem
                        .keyboardDoneToolbar()
                case .newItem:
                    newItemPrompt
                        .keyboardDoneToolbar()
                case .createMeal:
                    makeMealEditorView {
                        Task { await viewModel.onMyCreatedMealSaved() }
                    }
                }
            }
            .navigationTitle(navigationTitle)
            .navigationBarTitleDisplayMode(.inline)
            .loader(viewModel.state.isLoading)
            .fullScreenCover(
                isPresented: $viewModel.isScannerVisible,
                onDismiss: {
                    viewModel.onScannerDismissed()
                },
                content: {
                    BarcodeScannerOverlay(
                        scannedCode: $viewModel.lastScannedBarcode,
                        isSearching: viewModel.isBarcodeSearchLoading
                    ) {
                        viewModel.isScannerVisible = false
                    }
                }
            )
            .fullScreenCover(isPresented: $viewModel.isNutritionLabelCameraVisible, onDismiss: {
                viewModel.onNutritionLabelCameraDismissed()
            }) {
                NutritionLabelCameraView(
                    isRecognizing: viewModel.isRecognizingNutritionLabel,
                    hint: viewModel.nutritionLabelCameraHint,
                    onRecognized: { reading, ocrText, liveBarcode in
                        await viewModel.onNutritionLabelRecognized(reading, ocrText: ocrText, liveBarcode: liveBarcode)
                    },
                    onClose: { viewModel.isNutritionLabelCameraVisible = false }
                )
            }
            .fullScreenCover(isPresented: $viewModel.isBarcodeRescanVisible) {
                BarcodeScannerOverlay(scannedCode: $viewModel.rescannedBarcode, isSearching: false) {
                    viewModel.isBarcodeRescanVisible = false
                }
            }
            .onChange(of: viewModel.rescannedBarcode) {
                viewModel.onBarcodeRescanned()
            }
            .promptAlert(isPresented: $viewModel.isSubmissionDeleteConfirmationVisible) {
                PromptAlert(
                    iconName: .trash,
                    title: L10n.AddFood.confirmWithdrawSubmission,
                    primary: PromptAlert.Action(title: L10n.Common.buttonYes, isDestructive: true) {
                        Task { await viewModel.onDeleteSubmissionConfirmed() }
                    },
                    secondary: PromptAlert.Action(title: L10n.Common.buttonNo)
                )
            }
            .task { await viewModel.onAppear() }
            .task(id: viewModel.searchText) { await viewModel.onSearchTextChanged() }
            .task(id: viewModel.lastScannedBarcode) {
                guard !viewModel.lastScannedBarcode.isEmpty else { return }
                await viewModel.onBarcodeScanned()
            }
            .onChange(of: viewModel.shouldDismiss) {
                if viewModel.shouldDismiss { dismiss() }
            }
            .onChange(of: scenePhase) { _, newPhase in
                if newPhase == .active {
                    viewModel.onScenePhaseActive(isCameraAvailable: DataScannerViewController.isAvailable)
                }
            }
            .navigationDestination(isPresented: $viewModel.isPushedToQuantityView) {
                if let item = viewModel.selectedFoodItem {
                    let meal = viewModel.myCreatedMeal(for: item)
                    let quantityView = makeFoodQuantityView(item, viewModel.isFavourite(item), meal, viewModel.onFoodConsumedSaved, { id, isFavourite in
                        viewModel.onFavouriteChanged(id: id, isFavourite: isFavourite, item: item)
                    }) { updatedMeal in
                        viewModel.onMyCreatedMealUpdated(updatedMeal)
                    }
                    if let meal {
                        quantityView.mealActions(
                            makeEditorView: {
                                makeEditMealView(meal) {
                                    Task { await viewModel.onMyCreatedMealSaved() }
                                }
                            }
                        ) {
                            Task { await viewModel.onDeleteMealConfirmed(meal) }
                        }
                    } else {
                        quantityView
                    }
                }
            }
            .navigationDestination(isPresented: $viewModel.isReviewPushed) {
                newItemReviewView
            }
            .promptAlert(isPresented: $viewModel.isMealDeleteConfirmationVisible) {
                PromptAlert(
                    iconName: .trash,
                    title: L10n.MyCreatedMeal.confirmDelete,
                    primary: PromptAlert.Action(title: L10n.Common.buttonYes, isDestructive: true) {
                        Task { await viewModel.onDeleteMealConfirmed() }
                    },
                    secondary: PromptAlert.Action(title: L10n.Common.buttonNo)
                )
            }
            .toolbar {
                DismissToolbarItem()
            }
            .toolbarBackground(.hidden, for: .navigationBar)
            .background(Color(.systemGroupedBackground))
        }
        .promptAlert(item: $viewModel.alertItem)
    }

    // MARK: - Functions

    func onSelectResultRow(_ item: FoodItemDomain) {
        if viewModel.submissionStatus(for: item) == .rejected {
            viewModel.onSelectRejectedSubmission(item)
        } else {
            Task { await viewModel.onSelectResult(item) }
        }
    }

    private var navigationTitle: String {
        switch viewModel.mode {
        case .search:
            L10n.AddFood.navigationTitleSearch
        case .newItem:
            L10n.AddFood.navigationTitleNewItem
        case .createMeal:
            ""
        }
    }

    private var modeBinding: Binding<AddFoodSheetMode> {
        Binding(
            get: { viewModel.mode },
            set: { viewModel.onModeSelected($0) }
        )
    }

    var addFoodItem: some View {
        let results = viewModel.displayedResults
        return List {
            Section {
                FloatingLabelTextField(
                    title: viewModel.searchPlaceholder,
                    text: $viewModel.searchText,
                    trailingButton: barcodeScanButton
                )
                .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).maxY } action: { searchFieldBottom = $0 }
                .listRowInsets(.vertical, 0)
            }
            if viewModel.searchText.isEmpty && viewModel.isContributionHintVisible {
                Section {
                    HintCard(
                        message: L10n.AddFood.contributionHintMessage,
                        actionTitle: L10n.AddFood.contributionHintHide,
                        onTap: { viewModel.onContributionHintTapped() },
                        onAction: { viewModel.onContributionHintHidden() }
                    )
                    .listRowInsets(EdgeInsets())
                }
                .listRowBackground(Color.clear)
                .hintCardSectionSpacing()
            }
            if viewModel.searchText.isEmpty && !viewModel.favouriteFoods.isEmpty {
                Section(header: Text(L10n.AddFood.sectionFavourites)) {
                    ForEach(viewModel.favouriteFoods, id: \.id) { item in
                        FoodItemRow(item: item, isFavourite: true)
                            .onTapGesture {
                                Task { await viewModel.onSelectFavouriteFood(item) }
                            }
                    }
                }
            }
            if viewModel.searchText.isEmpty && !viewModel.visibleRecommendedFoods.isEmpty {
                Section(header: Text(L10n.AddFood.sectionRecommended)) {
                    ForEach(viewModel.visibleRecommendedFoods, id: \.id) { item in
                        FoodItemRow(item: item, isFavourite: false)
                            .onTapGesture {
                                Task { await viewModel.onSelectFavouriteFood(item) }
                            }
                    }
                }
            }
            if viewModel.searchText.isEmpty && !viewModel.myCreatedMeals.isEmpty {
                Section(header: Text(L10n.AddFood.sectionMyCreatedMeals)) {
                    ForEach(viewModel.myCreatedMeals, id: \.id) { meal in
                        HStack {
                            FoodItemRow(item: meal.asFoodItem(), isFavourite: false)
                            Image(systemName: BaseImageName.chevronRight.rawValue)
                                .font(.footnote.weight(.semibold))
                                .foregroundStyle(.tertiary)
                        }
                        .contentShape(Rectangle())
                        .onTapGesture {
                            viewModel.onSelectFoodItem(meal.asFoodItem())
                        }
                        .swipeActions(edge: .trailing) {
                            Button(role: .destructive) {
                                viewModel.onDeleteMealRequested(meal)
                            } label: {
                                Image(systemName: BaseImageName.trash.rawValue)
                            }
                        }
                    }
                }
            }
            if viewModel.searchText.isEmpty && !viewModel.mySubmissions.isEmpty {
                Section(header: Text(L10n.AddFood.sectionMySubmissions)) {
                    ForEach(viewModel.mySubmissions, id: \.id) { submission in
                        FoodItemRow(item: submission.item, isFavourite: false, submissionStatus: submission.status)
                            .onTapGesture {
                                viewModel.onSelectSubmission(submission)
                            }
                            .swipeActions(edge: .trailing) {
                                Button(role: .destructive) {
                                    viewModel.onDeleteSubmissionRequested(submission)
                                } label: {
                                    Image(systemName: BaseImageName.trash.rawValue)
                                }
                            }
                    }
                }
            }
            if !results.isEmpty || !viewModel.externalFoodItems.isEmpty {
                Section(header: Text(results.isEmpty ? L10n.AddFood.sectionExternalResults : L10n.AddFood.sectionSearchResults)) {
                    if !results.isEmpty {
                        ForEach(results, id: \.id) { item in
                            FoodItemRow(item: item, isFavourite: viewModel.isFavourite(item), submissionStatus: viewModel.submissionStatus(for: item))
                                .onTapGesture {
                                    onSelectResultRow(item)
                                }
                        }
                    } else {
                        ForEach(viewModel.externalFoodItems, id: \.id) { item in
                            Text(item.displayName)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .contentShape(Rectangle())
                                .onTapGesture {
                                    viewModel.onSelectFoodItem(item)
                                }
                        }
                    }
                }
            }
        }
        .appSectionSpacing()
        .overlay {
            if viewModel.isExternalSearchLoading {
                LoaderIndicator()
                    .frame(height: Constants.ImageSize.extraLarge)
                    .positionedBelowSearchField(bottom: searchFieldBottom)
            } else if viewModel.hasNoSearchResults || viewModel.hasSearchFailed {
                EmptyStateView(imageName: .tray, title: emptyStateTitle, searchFieldBottom: searchFieldBottom)
            }
        }
    }

    private var emptyStateTitle: String {
        if viewModel.hasSearchFailed { return L10n.AddFood.searchFailed }
        return viewModel.isSearchQueryTooShort ? L10n.AddFood.searchTooShort : L10n.AddFood.noResults
    }

    var newItemPrompt: some View {
        Group {
            switch viewModel.cameraAccess {
            case .authorized, .notDetermined:
                VStack(spacing: 24) {
                    Button {
                        Task { await viewModel.onNutritionLabelPromptTapped() }
                    } label: {
                        VStack(spacing: 16) {
                            Image(systemName: BaseImageName.camera.rawValue)
                                .font(.title2)
                                .fontWeight(.semibold)
                                .foregroundStyle(.white)
                                .padding(20)
                                .glassEffect(.regular.tint(.accentColor).interactive(), in: .circle)
                            Text(L10n.AddFood.nutritionLabelPromptBody)
                                .font(.subheadline)
                                .foregroundStyle(.secondary)
                                .multilineTextAlignment(.center)
                        }
                    }
                    .buttonStyle(.plain)
                    addManuallyButton(title: L10n.AddFood.buttonAddManually)
                }
                .padding(32)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .contentShape(Rectangle())
            case .denied:
                VStack(spacing: 16) {
                    promptIcon
                    Text(L10n.AddFood.nutritionLabelDeniedMessage)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                    Button(L10n.AddFood.buttonOpenSettings) {
                        openSettings()
                    }
                    .buttonStyle(.glassProminent)
                    addManuallyButton(title: L10n.AddFood.buttonAddManually)
                }
                .padding(32)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            case .unsupported:
                VStack(spacing: 16) {
                    Text(L10n.AddFood.nutritionLabelUnsupportedMessage)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                    addManuallyButton(title: L10n.AddFood.buttonAddFoodManually)
                }
                .padding(32)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
    }

    private var barcodeScanButton: BadgeButton? {
        guard !ProcessInfo.isRunningOnMac else { return nil }
        return BadgeButton(imageName: .barCode) {
            if DataScannerViewController.isSupported && DataScannerViewController.isAvailable {
                viewModel.onScannerButtonTapped()
            } else {
                viewModel.alertItem = AlertItem(title: L10n.AddFood.cameraPermissionAlert)
            }
        }
    }

    private var promptIcon: some View {
        Image(systemName: BaseImageName.camera.rawValue)
            .font(.system(size: Constants.ImageSize.extraLarge))
            .foregroundStyle(.secondary)
    }

    private func addManuallyButton(title: String) -> some View {
        Button(title) {
            viewModel.onAddManuallyTapped()
        }
        .font(.subheadline)
    }

    private func openSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
        UIApplication.shared.open(url)
    }

    var newItemReviewView: some View {
        List {
            if let rejectionReason = viewModel.rejectionReasonBeingEdited {
                Section {
                    Text(L10n.AddFood.submissionRejectedReason(reason: rejectionReason))
                        .foregroundStyle(Color.error)
                }
            }
            FoodItemFormSections(
                formInput: $viewModel.formInput,
                highlightedFields: viewModel.recognizedFields,
                barcodeRow: viewModel.isEditingSubmission ? .locked : .editable {
                    if DataScannerViewController.isSupported && DataScannerViewController.isAvailable {
                        viewModel.onBarcodeRescanTapped()
                    } else {
                        viewModel.alertItem = AlertItem(title: L10n.AddFood.cameraPermissionAlert)
                    }
                },
                startsList: viewModel.rejectionReasonBeingEdited == nil,
                // Unlabeled trailing closure would be matched backward past the omitted onNutritionLabelScanTapped.
                // swiftlint:disable:next trailing_closure
                onFieldEdited: { field in
                    viewModel.onFormFieldEdited(field)
                }
            )
        }
        .appSectionSpacing()
        .keyboardDoneToolbar()
        .toolbar {
            ToolbarItem(placement: .topBarTrailing) {
                Button(L10n.AddFood.buttonAdd) {
                    Task { await viewModel.onCreateFoodItem() }
                }
                .disabled(viewModel.state.isLoading)
            }
        }
        .loader(viewModel.state.isLoading)
        .navigationTitle(L10n.AddFood.navigationTitleNewItem)
        .navigationBarTitleDisplayMode(.inline)
        .promptAlert(isPresented: $viewModel.isSubmissionConfirmationVisible) {
            PromptAlert(
                iconName: .checkmark,
                title: L10n.AddFood.submissionSubmitted,
                message: L10n.AddFood.submissionSubmittedMessage,
                primary: PromptAlert.Action(title: L10n.Common.ok) {
                    viewModel.onSubmissionConfirmationDismissed()
                }
            )
        }
        .promptAlert(isPresented: $viewModel.isMissingBarcodeConfirmationVisible) {
            PromptAlert(
                iconName: .question,
                title: L10n.AddFood.confirmMissingBarcode,
                primary: PromptAlert.Action(title: L10n.Common.buttonYes) {
                    Task { await viewModel.onMissingBarcodeConfirmed() }
                },
                secondary: PromptAlert.Action(title: L10n.Common.buttonNo)
            )
        }
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    AddFoodSheetView(
        viewModel: AddFoodSheetViewModel(
            searchFoodItems: SearchFoodItemsUseCaseFake(),
            submitFoodItem: SubmitFoodItemUseCaseFake(),
            fetchMySubmissions: FetchMySubmissionsUseCaseFake(),
            updateMySubmission: UpdateMySubmissionUseCaseFake(),
            deleteMySubmission: DeleteMySubmissionUseCaseFake(),
            searchFoodExternally: SearchFoodExternallyUseCaseFake(),
            fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(),
            fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(),
            fetchFavouriteFoods: FetchFavouriteFoodsUseCaseFake(),
            refreshFavouriteFood: RefreshFavouriteFoodUseCaseFake(),
            fetchFoodFrequency: FetchFoodFrequencyUseCaseFake(),
            fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseFake(),
            deleteMyCreatedMeal: DeleteMyCreatedMealUseCaseFake(),
            modelExtractor: NutritionLabelModelExtractorFake(),
            cameraAuthorizationProvider: CameraAuthorizationProviderFake(),
            contributionHintStore: HintVisibilityStoreFake()
        ),
        makeFoodQuantityView: { item, isFavourite, meal, onSaved, onFavouriteChanged, onMealUpdated in
            FoodQuantityView(
                viewModel: FoodQuantityViewModel(
                    item: item,
                    saveFoodConsumed: SaveFoodConsumedUseCaseFake(),
                    recordFoodFrequency: RecordFoodFrequencyUseCaseFake(),
                    fetchMealTypes: FetchMealTypesUseCaseFake(),
                    selectedDate: .now,
                    mealTypes: [],
                    isFavourite: isFavourite,
                    addFavouriteFood: AddFavouriteFoodUseCaseFake(),
                    removeFavouriteFood: RemoveFavouriteFoodUseCaseFake(),
                    fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseFake(),
                    saveFoodItemPersonalPortions: SaveFoodItemPersonalPortionsUseCaseFake(),
                    fetchMyFoodItemReport: FetchMyFoodItemReportUseCaseFake(),
                    submitFoodItemReport: SubmitFoodItemReportUseCaseFake(),
                    fetchMyPhotoSuggestion: FetchMyPhotoSuggestionUseCaseFake(),
                    submitPhotoSuggestion: SubmitPhotoSuggestionUseCaseFake(),
                    meal: meal,
                    updateMyCreatedMeal: UpdateMyCreatedMealUseCaseFake(),
                    fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(),
                    fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(),
                    onSaved: onSaved,
                    onMealUpdated: onMealUpdated,
                    onFavouriteChanged: onFavouriteChanged,
                    quantity: meal != nil ? item.weight : (item.portions.isEmpty ? 100 : 1),
                    unit: meal != nil ? .grams : FoodQuantityViewModel.defaultUnit(for: item)
                )
            )
        },
        makeMealEditorView: { onSaved in
            MyCreatedMealEditorView(
                viewModel: MyCreatedMealEditorViewModel(
                    searchFoodItems: SearchFoodItemsUseCaseFake(),
                    searchFoodExternally: SearchFoodExternallyUseCaseFake(),
                    fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(),
                    fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(),
                    fetchFoodItemsByIds: FetchFoodItemsByIdsUseCaseFake(),
                    createMyCreatedMeal: CreateMyCreatedMealUseCaseFake(),
                    updateMyCreatedMeal: UpdateMyCreatedMealUseCaseFake(),
                    hintStore: HintVisibilityStoreFake(),
                    onSaved: onSaved
                )
            )
        }
    ) { _, onSaved in
        MyCreatedMealEditorView(
            viewModel: MyCreatedMealEditorViewModel(
                searchFoodItems: SearchFoodItemsUseCaseFake(),
                searchFoodExternally: SearchFoodExternallyUseCaseFake(),
                fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseFake(),
                fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseFake(),
                fetchFoodItemsByIds: FetchFoodItemsByIdsUseCaseFake(),
                createMyCreatedMeal: CreateMyCreatedMealUseCaseFake(),
                updateMyCreatedMeal: UpdateMyCreatedMealUseCaseFake(),
                hintStore: HintVisibilityStoreFake(),
                onSaved: onSaved
            )
        )
    }
}
#endif
