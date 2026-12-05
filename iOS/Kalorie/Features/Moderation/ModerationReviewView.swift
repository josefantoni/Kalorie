//
//  ModerationReviewView.swift
//  Kalorie
//
//  Created by Josef Antoni on 10.09.2026.
//

import SwiftUI

struct ModerationReviewView: View {

    // MARK: - Properties

    @StateObject var viewModel: ModerationReviewViewModel
    @Environment(\.dismiss) private var dismiss

    // MARK: - Init

    init(viewModel: ModerationReviewViewModel) {
        self._viewModel = StateObject(wrappedValue: viewModel)
    }

    // MARK: - Body

    var body: some View {
        List {
            if let rejectReason = viewModel.rejectReasonIfAny {
                Section {
                    Text(L10n.AddFood.submissionRejectedReason(reason: rejectReason))
                        .fontWeight(.medium)
                }
            }
            FoodItemFormSections(
                formInput: $viewModel.formInput,
                highlightedFields: viewModel.recognizedFields,
                barcodeRow: .locked,
                showsAlcoholByVolumeField: true,
                nameFields: .allLanguages(originalLanguage: viewModel.formInput.nameLanguage),
                onNutritionLabelScanTapped: {
                    Task { await viewModel.onNutritionLabelCameraTapped() }
                },
                startsList: viewModel.rejectReasonIfAny == nil
            ) { field in
                viewModel.onFormFieldEdited(field)
            }
            if viewModel.showsSimilarCatalogueItemsSection {
                similarCatalogueItemsSection
            }
            approveButtonSection
            rejectButtonSection
        }
        .appSectionSpacing()
        .task { await viewModel.onAppear() }
        .navigationTitle(viewModel.formInput.name)
        .navigationBarTitleDisplayMode(.inline)
        .keyboardDoneToolbar()
        .loader(viewModel.state.isLoading)
        .fullScreenCover(isPresented: $viewModel.isNutritionLabelCameraVisible) {
            NutritionLabelCameraView(
                isRecognizing: viewModel.isRecognizingNutritionLabel,
                hint: viewModel.nutritionLabelCameraHint,
                onRecognized: { reading, ocrText, liveBarcode in
                    await viewModel.onNutritionLabelRecognized(reading, ocrText: ocrText, liveBarcode: liveBarcode)
                },
                onClose: { viewModel.isNutritionLabelCameraVisible = false }
            )
        }
        .promptAlert(item: $viewModel.alertItem)
        .promptAlert(isPresented: $viewModel.isRejectSheetVisible) {
            PromptAlert(
                iconName: .reject,
                title: L10n.Moderation.buttonReject,
                input: PromptCard.Input(
                    placeholder: L10n.Moderation.rejectReasonPlaceholder,
                    text: $viewModel.rejectReason
                ),
                primary: PromptAlert.Action(title: L10n.Moderation.buttonReject, isDestructiveSecondary: true) {
                    Task { await viewModel.onRejectConfirmed() }
                },
                cancel: PromptAlert.Cancel()
            )
        }
        .onChange(of: viewModel.shouldDismiss) {
            if viewModel.shouldDismiss { dismiss() }
        }
    }

    // MARK: - Functions

    private var approveButtonSection: some View {
        Section {
            PrimaryButton(L10n.Moderation.buttonApprove) {
                Task { await viewModel.onApproveTapped() }
            }
            .listRowInsets(EdgeInsets())
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
        }
    }

    private var rejectButtonSection: some View {
        Section {
            PrimaryButton(L10n.Moderation.buttonReject, style: .destructive) {
                viewModel.isRejectSheetVisible = true
            }
            .listRowInsets(EdgeInsets())
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
        }
    }

    @ViewBuilder private var similarCatalogueItemsSection: some View {
        if viewModel.isSimilarCatalogueItemsSectionAvailable {
            Section(header: Text(L10n.Moderation.similarItemsSectionTitle)) {
                if viewModel.similarCatalogueItems.isEmpty {
                    Text(L10n.Moderation.similarItemsEmpty)
                        .foregroundStyle(.secondary)
                } else {
                    ForEach(viewModel.similarCatalogueItems, id: \.id) { item in
                        VStack(alignment: .leading) {
                            Text(item.displayName)
                            Text(verbatim: "\(Int(item.caloriesPerHundredGrams)) \(L10n.Common.unitKcal) / 100 \(item.measure.unitSymbol)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                }
            }
        }
    }
}

#if DEBUG
// MARK: - Preview

#Preview {
    NavigationStack {
        ModerationReviewView(
            viewModel: ModerationReviewViewModel(
                submission: FoodItemSubmissionDomain(
                    id: "sub-1",
                    barcode: "12345678",
                    submittedBy: "user-1",
                    status: .pending,
                    submittedAt: .now,
                    rejectReason: "nějaký text",
                    nameLanguage: "sk",
                    item: FoodItemDomain(
                        id: "12345678",
                        kind: .catalogue,
                        czName: "",
                        skName: "Tvaroh",
                        engName: "",
                        weight: 200,
                        date: .now,
                        energyKJ: 335,
                        caloriesPerHundredGrams: 80,
                        fat: 0.5,
                        fatSaturated: 0.3,
                        fatUnsaturatedFattyAcids: 0.2,
                        carbohydrate: 4,
                        carbohydratePureSugar: 3,
                        fiber: 0,
                        protein: 13,
                        salt: 0.1
                    )
                ),
                approveSubmission: ApproveSubmissionUseCaseFake(),
                rejectSubmission: RejectSubmissionUseCaseFake(),
                searchFoodItems: SearchFoodItemsUseCaseFake(),
                modelExtractor: NutritionLabelModelExtractorFake(),
                cameraAuthorizationProvider: CameraAuthorizationProviderFake()
            ) {}
        )
    }
}
#endif
