//
//  ModerationReviewViewModelTests.swift
//  KalorieTests
//
//  Created by Josef Antoni on 12.09.2026.
//

import XCTest
@testable import Kalorie

final class ModerationReviewViewModelTests: XCTestCase {

    @MainActor
    func test_onApproveTapped_preservesTheOriginalSubmissionsDate() async {
        let originalDate = Date(timeIntervalSince1970: 1_700_000_000)
        let submission = makeSubmission(date: originalDate)
        let approveSubmission = ApproveSubmissionUseCaseSpy()
        let sut = makeSUT(submission: submission, approveSubmission: approveSubmission)

        sut.formInput.name = "Opravený název"
        await sut.onApproveTapped()

        XCTAssertEqual(approveSubmission.receivedItem?.date, originalDate, "approving must not silently reset the submission's original date")
        XCTAssertTrue(sut.shouldDismiss)
    }

    @MainActor
    func test_onApproveTapped_preservesTheOriginalEnglishName() async {
        let submission = makeSubmission(engName: "Cottage cheese")
        let approveSubmission = ApproveSubmissionUseCaseSpy()
        let sut = makeSUT(submission: submission, approveSubmission: approveSubmission)

        sut.formInput.name = "Opravený název"
        await sut.onApproveTapped()

        XCTAssertEqual(approveSubmission.receivedItem?.engName, "Cottage cheese", "editing an unrelated field must not blank the English name")
    }

    @MainActor
    func test_onApproveTapped_passesTheFormsPhotoSoAMaintainerReplacementIsPublished() async {
        let approveSubmission = ApproveSubmissionUseCaseSpy()
        let sut = makeSUT(submission: makeSubmission(), approveSubmission: approveSubmission)

        sut.formInput.photo = .local(Data([1, 2]))
        await sut.onApproveTapped()

        XCTAssertEqual(approveSubmission.receivedPhoto, .local(Data([1, 2])))
    }

    @MainActor
    func test_onApproveTapped_whenThePhotoIsMissing_asksForOneAndStaysOpen() async {
        let approveSubmission = ApproveSubmissionUseCaseSpy()
        approveSubmission.errorToThrow = ApproveSubmissionError.photoMissing
        let sut = makeSUT(submission: makeSubmission(), approveSubmission: approveSubmission)

        await sut.onApproveTapped()

        XCTAssertEqual(sut.alertItem?.title, L10n.FoodPhoto.errorRequired)
        XCTAssertFalse(sut.shouldDismiss, "a missing photo is fixed on this screen, so it must not close")
    }

    @MainActor
    func test_onApproveTapped_withoutBarcode_keepsTheSubmissionsUUIDAsTheItemId() async {
        let submission = makeSubmission(barcode: nil)
        let approveSubmission = ApproveSubmissionUseCaseSpy()
        let sut = makeSUT(submission: submission, approveSubmission: approveSubmission)

        await sut.onApproveTapped()

        XCTAssertEqual(approveSubmission.receivedItem?.id, submission.item.id, "a barcode-less item's identity is its UUID; approval must not replace it with an empty id")
    }

    @MainActor
    func test_onApproveTapped_whenValidationFails_showsFieldSpecificMessageAndDoesNotDismiss() async {
        let approveSubmission = ApproveSubmissionUseCaseSpy()
        approveSubmission.errorToThrow = CreateFoodItemError.invalidCalories
        let sut = makeSUT(submission: makeSubmission(), approveSubmission: approveSubmission)

        await sut.onApproveTapped()

        XCTAssertEqual(sut.alertItem?.title, L10n.AddFood.errorInvalidCalories)
        XCTAssertFalse(sut.shouldDismiss)
    }

    @MainActor
    func test_onApproveTapped_whenBarcodeCollides_showsAlreadyExistsMessage() async {
        let approveSubmission = ApproveSubmissionUseCaseSpy()
        approveSubmission.errorToThrow = CreateFoodItemError.itemAlreadyExists
        let sut = makeSUT(submission: makeSubmission(), approveSubmission: approveSubmission)

        await sut.onApproveTapped()

        XCTAssertEqual(sut.alertItem?.title, L10n.Moderation.errorAlreadyExists)
        XCTAssertFalse(sut.shouldDismiss)
    }

    @MainActor
    func test_onApproveTapped_whenSubmissionAlreadyResolved_showsMessageAndDismisses() async {
        let approveSubmission = ApproveSubmissionUseCaseSpy()
        approveSubmission.errorToThrow = ApproveSubmissionError.alreadyResolved
        let sut = makeSUT(submission: makeSubmission(), approveSubmission: approveSubmission)

        await sut.onApproveTapped()

        XCTAssertEqual(sut.alertItem?.title, L10n.Moderation.errorAlreadyResolved)
        XCTAssertTrue(sut.shouldDismiss)
    }

    @MainActor
    func test_onApproveTapped_whenSubmissionChangedSinceReview_showsMessageAndDismisses() async {
        let approveSubmission = ApproveSubmissionUseCaseSpy()
        approveSubmission.errorToThrow = ApproveSubmissionError.changedSinceReview
        let sut = makeSUT(submission: makeSubmission(), approveSubmission: approveSubmission)

        await sut.onApproveTapped()

        XCTAssertEqual(sut.alertItem?.title, L10n.Moderation.errorChangedSinceReview)
        XCTAssertTrue(sut.shouldDismiss)
    }

    @MainActor
    func test_onRejectConfirmed_whenSubmissionChangedSinceReview_showsMessageAndDismisses() async {
        let rejectSubmission = RejectSubmissionUseCaseFake(errorToThrow: RejectSubmissionError.changedSinceReview)
        let sut = makeSUT(submission: makeSubmission(), rejectSubmission: rejectSubmission)
        sut.rejectReason = "Wrong calories"

        await sut.onRejectConfirmed()

        XCTAssertEqual(sut.alertItem?.title, L10n.Moderation.errorChangedSinceReview)
        XCTAssertTrue(sut.shouldDismiss)
    }

    @MainActor
    func test_onNutritionLabelRecognized_onSuccess_closesCameraAndMergesWithoutTouchingFilledFields() async {
        let submission = makeSubmission()
        let sut = makeSUT(submission: submission)
        sut.isNutritionLabelCameraVisible = true
        let originalFat = sut.formInput.fat

        await sut.onNutritionLabelRecognized(NutritionLabelReading(fat: 999, fiber: 1), ocrText: "", liveBarcode: nil)

        XCTAssertFalse(sut.isNutritionLabelCameraVisible, "a successful capture on an already-open form must close the camera without a push")
        XCTAssertEqual(sut.formInput.fat, originalFat, "a field already holding a submitted value must never be overwritten by the photo")
        XCTAssertEqual(sut.formInput.fiber, 1, "a field still at its default must be filled")
    }

    @MainActor
    func test_onAppear_withBarcode_doesNotSearchForSimilarItems() async {
        let searchFoodItems = SearchFoodItemsUseCaseSpy()
        let sut = makeSUT(submission: makeSubmission(barcode: "12345678"), searchFoodItems: searchFoodItems)

        await sut.onAppear()

        XCTAssertNil(searchFoodItems.receivedQuery, "a submission with a barcode already has an unambiguous identity; searching for duplicates would just be noise")
        XCTAssertFalse(sut.showsSimilarCatalogueItemsSection)
    }

    @MainActor
    func test_onAppear_withoutBarcode_searchesByNameAndPublishesResults() async {
        let match = makeFoodItem(id: "existing", czName: "Tvaroh")
        let searchFoodItems = SearchFoodItemsUseCaseSpy(stubbedItems: [match])
        let sut = makeSUT(submission: makeSubmission(barcode: nil), searchFoodItems: searchFoodItems)

        await sut.onAppear()

        XCTAssertEqual(searchFoodItems.receivedQuery, "Tvaroh")
        XCTAssertEqual(sut.similarCatalogueItems.map(\.id), ["existing"])
        XCTAssertTrue(sut.showsSimilarCatalogueItemsSection)
        XCTAssertTrue(sut.isSimilarCatalogueItemsSectionAvailable)
    }

    @MainActor
    func test_onAppear_looksUpSimilarNamesNotATypedQuery() async {
        let searchFoodItems = SearchFoodItemsUseCaseSpy()
        let sut = makeSUT(submission: makeSubmission(barcode: nil), searchFoodItems: searchFoodItems)

        await sut.onAppear()

        XCTAssertEqual(searchFoodItems.receivedMode, .similarName, "a typed search requires every word of the submitted name, which would hide the duplicates the maintainer is looking for")
    }

    @MainActor
    func test_onAppear_searchesInTheSubmissionsLanguageNotTheMaintainersDeviceLanguage() async {
        let searchFoodItems = SearchFoodItemsUseCaseSpy()
        let sut = makeSUT(submission: makeSubmission(barcode: nil, nameLanguage: "sk"), searchFoodItems: searchFoodItems)

        await sut.onAppear()

        XCTAssertEqual(searchFoodItems.receivedLanguageCode, "sk", "a Slovak submission must be compared with the Slovak catalogue names, or a duplicate on a Czech maintainer's device goes unseen")
    }

    @MainActor
    func test_onAppear_searchesByTheNameInTheSubmissionsOwnLanguage() async {
        let searchFoodItems = SearchFoodItemsUseCaseSpy()
        let submission = makeSubmission(barcode: nil, czName: "", skName: "Zemiaky", engName: "", nameLanguage: "sk")
        let sut = makeSUT(submission: submission, searchFoodItems: searchFoodItems)

        await sut.onAppear()

        XCTAssertEqual(searchFoodItems.receivedQuery, "Zemiaky", "a Slovak submission has no Czech name; searching it would query an empty string and let a duplicate through")
    }

    @MainActor
    func test_onAppear_whenSearchFails_marksSectionUnavailableButDoesNotBlockApproval() async {
        let searchFoodItems = SearchFoodItemsUseCaseSpy(shouldThrow: true)
        let approveSubmission = ApproveSubmissionUseCaseSpy()
        let sut = makeSUT(submission: makeSubmission(barcode: nil), approveSubmission: approveSubmission, searchFoodItems: searchFoodItems)

        await sut.onAppear()
        XCTAssertFalse(sut.isSimilarCatalogueItemsSectionAvailable, "a failed lookup must hide the section rather than show a stale or misleading empty state")

        await sut.onApproveTapped()
        XCTAssertNotNil(approveSubmission.receivedItem, "the similar-items lookup is an aid to the maintainer, not a gate on approval")
    }

    // MARK: - Helpers

    private func makeFoodItem(id: String, czName: String) -> FoodItemDomain {
        FoodItemDomain(
            id: id,
            kind: .catalogue,
            czName: czName,
            skName: czName,
            engName: "",
            weight: 100,
            date: .now,
            energyKJ: 100,
            caloriesPerHundredGrams: 50,
            fat: 1,
            fatSaturated: 0,
            fatUnsaturatedFattyAcids: 1,
            carbohydrate: 1,
            carbohydratePureSugar: 1,
            fiber: 0,
            protein: 1,
            salt: 0.1
        )
    }

    private func makeSUT(
        submission: FoodItemSubmissionDomain,
        approveSubmission: any ApproveSubmissionUseCaseProtocol = ApproveSubmissionUseCaseFake(),
        rejectSubmission: any RejectSubmissionUseCaseProtocol = RejectSubmissionUseCaseFake(),
        searchFoodItems: any SearchFoodItemsUseCaseProtocol = SearchFoodItemsUseCaseFake(),
        modelExtractor: any NutritionLabelModelExtractorProtocol = NutritionLabelModelExtractorFake(),
        cameraAuthorizationProvider: any CameraAuthorizationProviderProtocol = CameraAuthorizationProviderFake()
    ) -> ModerationReviewViewModel {
        ModerationReviewViewModel(
            submission: submission,
            approveSubmission: approveSubmission,
            rejectSubmission: rejectSubmission,
            searchFoodItems: searchFoodItems,
            modelExtractor: modelExtractor,
            cameraAuthorizationProvider: cameraAuthorizationProvider
        ) {}
    }

    private func makeSubmission(
        id: String = "sub-1",
        barcode: String? = "12345678",
        date: Date = .now,
        czName: String = "Tvaroh",
        skName: String = "Tvaroh",
        engName: String = "Cottage cheese",
        nameLanguage: String = "cs"
    ) -> FoodItemSubmissionDomain {
        FoodItemSubmissionDomain(
            id: id,
            barcode: barcode,
            submittedBy: "some-user",
            status: .pending,
            submittedAt: .now,
            rejectReason: nil,
            nameLanguage: nameLanguage,
            item: FoodItemDomain(
                id: barcode ?? "9A5E1B2C-8D3F-4A6E-9C1D-7B2A4E5F6C8D",
                kind: .catalogue,
                czName: czName,
                skName: skName,
                engName: engName,
                weight: 200,
                date: date,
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
        )
    }
}

private final class ApproveSubmissionUseCaseSpy: ApproveSubmissionUseCaseProtocol {

    // MARK: - Properties

    private(set) var receivedItem: FoodItemDomain?
    private(set) var receivedPhoto: FoodItemFormPhoto?
    var errorToThrow: Error?

    // MARK: - Functions

    func callAsFunction(submission: FoodItemSubmissionDomain, item: FoodItemDomain, photo: FoodItemFormPhoto) async throws {
        receivedItem = item
        receivedPhoto = photo
        if let errorToThrow { throw errorToThrow }
    }
}

private final class SearchFoodItemsUseCaseSpy: SearchFoodItemsUseCaseProtocol {

    // MARK: - Properties

    private(set) var receivedQuery: String?
    private(set) var receivedLanguageCode: String?
    private(set) var receivedMode: FoodSearchMode?
    private let stubbedItems: [FoodItemDomain]
    private let shouldThrow: Bool

    // MARK: - Init

    init(stubbedItems: [FoodItemDomain] = [], shouldThrow: Bool = false) {
        self.stubbedItems = stubbedItems
        self.shouldThrow = shouldThrow
    }

    // MARK: - Functions

    func callAsFunction(query: String, languageCode: String?, mode: FoodSearchMode) async throws -> [FoodItemDomain] {
        receivedQuery = query
        receivedLanguageCode = languageCode
        receivedMode = mode
        if shouldThrow { throw NSError(domain: "SearchFoodItemsUseCaseSpy", code: 0) }
        return stubbedItems
    }
}
