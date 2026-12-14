package antoni.kalorie.features.addfoodsheet

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import antoni.kalorie.R
import antoni.kalorie.components.FoodItemFormField
import antoni.kalorie.core.foodphoto.PendingPhotoRequest
import antoni.kalorie.core.models.FoodFrequencyEntry
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemFormPhoto
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.models.FoodItemSubmissionDomain
import antoni.kalorie.core.models.FoodItemSubmissionError
import antoni.kalorie.core.models.FoodItemSubmissionStatus
import antoni.kalorie.core.models.MyCreatedMealDomain
import antoni.kalorie.core.models.displayName
import antoni.kalorie.core.nutritionlabelrecognition.NutritionLabelReading
import antoni.kalorie.core.usecases.DeleteMyCreatedMealUseCaseProtocol
import antoni.kalorie.core.usecases.DeleteMySubmissionUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFavouriteFoodsUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodByBarcodeExternallyUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodFrequencyUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodItemByBarcodeUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMyCreatedMealsUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMySubmissionsUseCaseProtocol
import antoni.kalorie.core.usecases.RefreshFavouriteFoodUseCaseProtocol
import antoni.kalorie.core.usecases.SearchFoodExternallyUseCaseProtocol
import antoni.kalorie.core.usecases.SearchFoodItemsUseCaseProtocol
import antoni.kalorie.core.usecases.SubmitFoodItemUseCaseProtocol
import antoni.kalorie.core.usecases.UpdateMySubmissionUseCaseProtocol
import antoni.kalorie.core.utils.AlertItem
import antoni.kalorie.core.utils.CameraAccess
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.LoadingState
import antoni.kalorie.core.utils.Log
import antoni.kalorie.core.utils.NutritionLabelPrefilling
import antoni.kalorie.core.utils.isFirestoreUnreachable
import antoni.kalorie.textkit.matchesSearchQuery
import antoni.kalorie.textkit.searchQuery
import antoni.kalorie.textkit.startsWithSearchQuery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.io.IOException
import java.time.Instant
import java.util.UUID

@Serializable
enum class AddFoodSheetMode(@StringRes val titleRes: Int) {
    SEARCH(R.string.addFood_mode_search),
    NEW_ITEM(R.string.addFood_mode_newItem),
    CREATE_MEAL(R.string.addFood_mode_createMeal),
}

class AddFoodSheetViewModel(
    private val searchFoodItems: SearchFoodItemsUseCaseProtocol,
    private val submitFoodItem: SubmitFoodItemUseCaseProtocol,
    private val fetchMySubmissions: FetchMySubmissionsUseCaseProtocol,
    private val updateMySubmission: UpdateMySubmissionUseCaseProtocol,
    private val deleteMySubmission: DeleteMySubmissionUseCaseProtocol,
    private val searchFoodExternally: SearchFoodExternallyUseCaseProtocol,
    private val fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseProtocol,
    private val fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseProtocol,
    private val fetchFavouriteFoods: FetchFavouriteFoodsUseCaseProtocol,
    private val refreshFavouriteFood: RefreshFavouriteFoodUseCaseProtocol,
    private val fetchFoodFrequency: FetchFoodFrequencyUseCaseProtocol,
    private val fetchMyCreatedMeals: FetchMyCreatedMealsUseCaseProtocol,
    private val deleteMyCreatedMeal: DeleteMyCreatedMealUseCaseProtocol,
    private val contributionHintStore: HintVisibilityStoreProtocol,
    private val draftStore: AddFoodDraftStore,
    private val now: () -> Instant = { Instant.now() },
    private val onFoodSaved: () -> Unit = {},
    isScannerVisible: Boolean = false,
) : ViewModel(),
    NutritionLabelPrefilling {

    // MARK: - Properties

    val localFoodItems = MutableStateFlow<List<FoodItemDomain>>(emptyList())
    val externalFoodItems = MutableStateFlow<List<FoodItemDomain>>(emptyList())
    private val _isExternalSearchLoading = MutableStateFlow(false)
    val isExternalSearchLoading: StateFlow<Boolean> = _isExternalSearchLoading
    val favouriteFoods = MutableStateFlow<List<FoodItemDomain>>(emptyList())
    private val _favouriteIds = MutableStateFlow<Set<String>>(emptySet())
    val favouriteIds: StateFlow<Set<String>> = _favouriteIds
    val recommendedFoods = MutableStateFlow<List<FoodItemDomain>>(emptyList())
    val foodFrequency = MutableStateFlow<Map<String, FoodFrequencyEntry>>(emptyMap())
    val searchText = MutableStateFlow("")
    private val _mode = MutableStateFlow(AddFoodSheetMode.SEARCH)
    val mode: StateFlow<AddFoodSheetMode> = _mode
    val myCreatedMeals = MutableStateFlow<List<MyCreatedMealDomain>>(emptyList())
    val isMealDeleteConfirmationVisible = MutableStateFlow(false)
    private val _state = MutableStateFlow<LoadingState<Unit>>(LoadingState.Idle)
    val state: StateFlow<LoadingState<Unit>> = _state
    override val formInput = MutableStateFlow(FoodItemFormInput())
    override val recognizedFields = MutableStateFlow<Set<FoodItemFormField>>(emptySet())
    override val isNutritionLabelCameraVisible = MutableStateFlow(false)
    override val nutritionLabelCameraHintRes = MutableStateFlow<Int?>(null)
    val cameraAccess = MutableStateFlow(CameraAccess.NOT_DETERMINED)
    private var isNutritionLabelCameraReviewPending = false
    private var lastSearchedQuery: String? = null
    val finishedSearchQuery = MutableStateFlow<String?>(null)
    val failedSearchQuery = MutableStateFlow<String?>(null)
    val isReviewPushed = MutableStateFlow(false)
    val mySubmissions = MutableStateFlow<List<FoodItemSubmissionDomain>>(emptyList())
    val isSubmissionConfirmationVisible = MutableStateFlow(false)
    private val _rejectionReasonBeingEdited = MutableStateFlow<String?>(null)
    val rejectionReasonBeingEdited: StateFlow<String?> = _rejectionReasonBeingEdited
    val isSubmissionDeleteConfirmationVisible = MutableStateFlow(false)
    val isMissingBarcodeConfirmationVisible = MutableStateFlow(false)
    private val _isContributionHintVisible = MutableStateFlow(contributionHintStore.isHintVisible(now()))
    val isContributionHintVisible: StateFlow<Boolean> = _isContributionHintVisible
    val isBarcodeRescanVisible = MutableStateFlow(false)
    val rescannedBarcode = MutableStateFlow("")
    private val editingSubmissionIdState = MutableStateFlow<String?>(null)
    private val previousPhotoUrlState = MutableStateFlow<String?>(null)
    val pendingPhotoRequest = MutableStateFlow<PendingPhotoRequest?>(null)
    private var draftPhotoPath: String? = null
    private var draftPhotoBytes: ByteArray? = null
    private var pendingSubmission: PendingSubmission? = null
    private var isDraftClosed = false
    private var submissionPendingDeletion: FoodItemSubmissionDomain? = null
    private var mealPendingDeletion: MyCreatedMealDomain? = null
    val isScannerVisible = MutableStateFlow(isScannerVisible)
    val lastScannedBarcode = MutableStateFlow("")
    private val _isBarcodeSearchLoading = MutableStateFlow(false)
    val isBarcodeSearchLoading: StateFlow<Boolean> = _isBarcodeSearchLoading
    val alertItem = MutableStateFlow<AlertItem?>(null)
    val isPushedToQuantityView = MutableStateFlow(false)
    private val _selectedFoodItem = MutableStateFlow<FoodItemDomain?>(null)
    val selectedFoodItem: StateFlow<FoodItemDomain?> = _selectedFoodItem
    private val _shouldDismiss = MutableStateFlow(false)
    val shouldDismiss: StateFlow<Boolean> = _shouldDismiss

    @StringRes val searchExampleRes: Int = searchExamples.random()

    val isEditingSubmission: Boolean
        get() = editingSubmissionIdState.value != null

    val hasNoSearchResults: Boolean
        get() = searchText.value.isNotEmpty() &&
            searchText.value == finishedSearchQuery.value &&
            displayedResults.isEmpty() &&
            externalFoodItems.value.isEmpty() &&
            !isExternalSearchLoading.value

    val hasSearchFailed: Boolean
        get() = searchText.value.isNotEmpty() &&
            searchText.value == failedSearchQuery.value &&
            displayedResults.isEmpty() &&
            !isExternalSearchLoading.value

    val isSearchQueryTooShort: Boolean
        get() = isTooShortForExternalSearch(searchText.value)

    val displayedResults: List<FoodItemDomain>
        get() {
            if (searchText.value.isEmpty()) return localFoodItems.value
            val query = searchQuery(searchText.value)
            val matchingFavourites = favouriteFoods.value.filter {
                matchesSearchQuery(it.displayName, query)
            }
            val matchingMeals = myCreatedMeals.value
                .map { it.asFoodItem() }
                .filter { matchesSearchQuery(it.displayName, query) }
            val matchingSubmissions = mySubmissions.value
                .map { it.item }
                .filter { matchesSearchQuery(it.displayName, query) }
            val candidates = foodFrequency.value.entries
                .sortedBy { it.key }
                .map { it.value.item }
                .filter {
                    it.kind != FoodItemKind.CREATED_MEAL && matchesSearchQuery(it.displayName, query)
                }
            val seenIds = matchingFavourites.map { it.id }.toMutableSet()
            val rest = (matchingMeals + matchingSubmissions + localFoodItems.value + candidates).filter { seenIds.add(it.id) }
            val ranked = rankedByFrequency(matchingFavourites, usesRecency = false) + rankedByFrequency(rest, usesRecency = true)
            val (startingWithQuery, others) = ranked.partition { startsWithSearchQuery(it.displayName, query) }
            return startingWithQuery + others
        }

    init {
        draftStore.load()?.let { restore(it) }
        viewModelScope.launch {
            merge(
                formInput.map { Unit },
                _mode.map { Unit },
                isReviewPushed.map { Unit },
                recognizedFields.map { Unit },
                _rejectionReasonBeingEdited.map { Unit },
                editingSubmissionIdState.map { Unit },
                previousPhotoUrlState.map { Unit },
                pendingPhotoRequest.map { Unit },
            ).collect { persistDraft() }
        }
    }

    // MARK: - Functions

    fun onContributionHintHidden() {
        contributionHintStore.hiddenAt = now()
        contributionHintStore.hideCount += 1
        _isContributionHintVisible.value = false
    }

    private fun restore(draft: AddFoodDraft) {
        _mode.value = draft.mode
        isReviewPushed.value = draft.isReviewPushed
        recognizedFields.value = draft.recognizedFields
        _rejectionReasonBeingEdited.value = draft.rejectionReasonBeingEdited
        editingSubmissionIdState.value = draft.editingSubmissionId
        previousPhotoUrlState.value = draft.previousPhotoUrl
        pendingPhotoRequest.value = draft.pendingPhotoRequest
        pendingSubmission = draft.pendingSubmission
        val photo = when (val photo = draft.photo) {
            DraftPhoto.None -> FoodItemFormPhoto.None
            is DraftPhoto.Remote -> FoodItemFormPhoto.Remote(photo.url)
            is DraftPhoto.Local -> restoredLocalPhoto(photo.path)
        }
        formInput.value = draft.form.toInput(photo)
    }

    private fun restoredLocalPhoto(path: String): FoodItemFormPhoto {
        val data = draftStore.readPhoto(path) ?: return FoodItemFormPhoto.None
        draftPhotoPath = path
        draftPhotoBytes = data
        return FoodItemFormPhoto.Local(data)
    }

    private fun persistDraft() {
        if (isDraftClosed) return
        val input = formInput.value
        val photo = when (val photo = input.photo) {
            FoodItemFormPhoto.None -> draftPhotoRemoved()
            is FoodItemFormPhoto.Remote -> {
                draftPhotoRemoved()
                DraftPhoto.Remote(photo.url)
            }
            is FoodItemFormPhoto.Local -> localDraftPhoto(photo.data)
        }
        draftStore.save(
            AddFoodDraft(
                mode = _mode.value,
                isReviewPushed = isReviewPushed.value,
                recognizedFields = recognizedFields.value,
                rejectionReasonBeingEdited = _rejectionReasonBeingEdited.value,
                editingSubmissionId = editingSubmissionIdState.value,
                previousPhotoUrl = previousPhotoUrlState.value,
                form = FoodFormDraft.from(input),
                photo = photo,
                pendingPhotoRequest = pendingPhotoRequest.value,
                pendingSubmission = pendingSubmission,
            ),
        )
    }

    private fun localDraftPhoto(data: ByteArray): DraftPhoto {
        if (data !== draftPhotoBytes) {
            draftPhotoPath = writeDraftPhoto(data)
            draftPhotoBytes = data
        }
        return draftPhotoPath?.let { DraftPhoto.Local(it) } ?: DraftPhoto.None
    }

    private fun writeDraftPhoto(data: ByteArray): String? = try {
        draftStore.writePhoto(data, replacing = draftPhotoPath)
    } catch (error: IOException) {
        Log.error(error, Constants.LogCategory.ADD_FOOD_SHEET)
        alertItem.value = AlertItem(
            titleRes = R.string.addFood_error_photoDraftSaveFailed,
            messageRes = R.string.addFood_error_photoDraftSaveFailed_message,
        )
        null
    }

    private fun draftPhotoRemoved(): DraftPhoto {
        draftPhotoPath?.let { draftStore.deletePhoto(it) }
        draftPhotoPath = null
        draftPhotoBytes = null
        return DraftPhoto.None
    }

    fun onContributionHintTapped() {
        onModeSelected(AddFoodSheetMode.NEW_ITEM)
    }

    fun onScannerButtonTapped() {
        _mode.value = AddFoodSheetMode.SEARCH
        isScannerVisible.value = true
    }

    fun onModeSelected(mode: AddFoodSheetMode) {
        if (mode == _mode.value) return
        _mode.value = mode
        isScannerVisible.value = false
        isReviewPushed.value = false
        if (mode != AddFoodSheetMode.NEW_ITEM) return
        startFreshNewItem()
    }

    fun onNutritionLabelPromptTapped() {
        startFreshNewItem()
        cameraAccess.value = CameraAccess.AUTHORIZED
        isNutritionLabelCameraVisible.value = true
    }

    fun onNutritionLabelCameraAccessDenied() {
        startFreshNewItem()
        cameraAccess.value = CameraAccess.DENIED
    }

    fun onAddManuallyTapped() {
        startFreshNewItem()
        isReviewPushed.value = true
    }

    fun onNutritionLabelRecognized(reading: NutritionLabelReading, liveBarcode: String?) {
        if (applyRecognizedNutritionLabel(reading, liveBarcode)) isNutritionLabelCameraReviewPending = true
    }

    fun onNutritionLabelCameraDismissed() {
        if (!isNutritionLabelCameraReviewPending) return
        isNutritionLabelCameraReviewPending = false
        isReviewPushed.value = true
    }

    fun onBarcodeRescanTapped() {
        isBarcodeRescanVisible.value = true
    }

    fun onBarcodeRescanned() {
        if (rescannedBarcode.value.isEmpty()) return
        formInput.value = formInput.value.copy(scannedCode = rescannedBarcode.value)
        rescannedBarcode.value = ""
        isBarcodeRescanVisible.value = false
    }

    fun submissionStatus(item: FoodItemDomain): FoodItemSubmissionStatus? = mySubmissions.value.firstOrNull { it.item.id == item.id }?.status

    fun onSelectRejectedSubmission(item: FoodItemDomain) {
        val submission = mySubmissions.value.firstOrNull { it.item.id == item.id } ?: return
        openEditingForm(submission)
    }

    fun onSelectSubmission(submission: FoodItemSubmissionDomain) {
        if (submission.status != FoodItemSubmissionStatus.REJECTED) {
            onSelectFoodItem(submission.item)
            return
        }
        openEditingForm(submission)
    }

    fun onSubmissionConfirmationDismissed() {
        isSubmissionConfirmationVisible.value = false
        _shouldDismiss.value = true
    }

    fun onDeleteSubmissionRequested(submission: FoodItemSubmissionDomain) {
        submissionPendingDeletion = submission
        isSubmissionDeleteConfirmationVisible.value = true
    }

    suspend fun onDeleteSubmissionConfirmed() {
        val submission = submissionPendingDeletion ?: return
        submissionPendingDeletion = null
        val index = mySubmissions.value.indexOfFirst { it.id == submission.id }
        mySubmissions.value = mySubmissions.value.filter { it.id != submission.id }
        try {
            deleteMySubmission(submission.id, submission.item.photoUrl)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.ADD_FOOD_SHEET)
            if (index >= 0) {
                mySubmissions.value = mySubmissions.value.toMutableList().also { it.add(minOf(index, it.size), submission) }
            }
            alertItem.value = AlertItem(titleRes = R.string.addFood_error_withdrawSubmissionFailed)
        }
    }

    suspend fun onCreateFoodItem() {
        if (formInput.value.scannedCode.isNotEmpty()) {
            writeFoodItem()
            return
        }
        isMissingBarcodeConfirmationVisible.value = true
    }

    suspend fun onMissingBarcodeConfirmed() {
        isMissingBarcodeConfirmationVisible.value = false
        writeFoodItem()
    }

    private suspend fun writeFoodItem() {
        _state.value = LoadingState.Loading
        val item = formInput.value.asFoodItemDomain()
        try {
            val submissionId = editingSubmissionIdState.value
            if (submissionId != null) {
                updateMySubmission(submissionId, item, formInput.value.nameLanguage, formInput.value.photo, previousPhotoUrlState.value)
            } else {
                val nameLanguage = formInput.value.nameLanguage
                submitFoodItem(item, nameLanguage, formInput.value.photo, pendingSubmissionId(item.barcode, nameLanguage))
            }
            // The photo file stays until the sheet is dismissed: a write that ends in the background leaves the system with
            // the draft saved before it, and that draft may still be restored.
            isDraftClosed = true
            draftStore.forgetDraft()
            editingSubmissionIdState.value = null
            previousPhotoUrlState.value = null
            _rejectionReasonBeingEdited.value = null
            isSubmissionConfirmationVisible.value = true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.ADD_FOOD_SHEET)
            alertItem.value = when {
                error.isFirestoreUnreachable ->
                    AlertItem(titleRes = R.string.common_error_offline, messageRes = R.string.common_error_offline_message)
                error is FoodItemSubmissionError.InvalidCode -> AlertItem(titleRes = R.string.addFood_error_invalidCode)
                error is FoodItemSubmissionError.InvalidName -> AlertItem(titleRes = R.string.addFood_error_invalidName)
                error is FoodItemSubmissionError.InvalidCalories -> AlertItem(titleRes = R.string.addFood_error_invalidCalories)
                error is FoodItemSubmissionError.InvalidAlcoholByVolume -> AlertItem(titleRes = R.string.addFood_error_invalidAlcoholByVolume)
                error is FoodItemSubmissionError.InvalidPortion -> AlertItem(titleRes = error.error.alertTitleRes)
                error is FoodItemSubmissionError.ItemAlreadyExists -> AlertItem(titleRes = R.string.addFood_error_itemAlreadyExists)
                error is FoodItemSubmissionError.PhotoMissing -> {
                    recognizedFields.value = recognizedFields.value + FoodItemFormField.PHOTO
                    AlertItem(titleRes = R.string.foodPhoto_error_required)
                }
                error is FoodItemSubmissionError.PhotoUploadFailed -> AlertItem(titleRes = R.string.foodPhoto_error_uploadFailed)
                else -> AlertItem(titleRes = R.string.common_error_unknown)
            }
        } finally {
            _state.value = LoadingState.loaded
        }
    }

    // Saved before the write, so a retry after a process death overwrites the first attempt instead of adding a second
    // submission. The rules refuse an update that changes the barcode or the name language, hence a new id then.
    private fun pendingSubmissionId(barcode: String?, nameLanguage: String): String {
        val pending = pendingSubmission?.takeIf { it.barcode == barcode.orEmpty() && it.nameLanguage == nameLanguage }
            ?: PendingSubmission(UUID.randomUUID().toString().uppercase(), barcode.orEmpty(), nameLanguage)
        pendingSubmission = pending
        persistDraft()
        return pending.id
    }

    private fun startFreshNewItem() {
        pendingSubmission = null
        formInput.value = FoodItemFormInput()
        recognizedFields.value = emptySet()
        editingSubmissionIdState.value = null
        previousPhotoUrlState.value = null
        _rejectionReasonBeingEdited.value = null
    }

    private fun openEditingForm(submission: FoodItemSubmissionDomain) {
        pendingSubmission = null
        formInput.value = FoodItemFormInput.from(submission)
        recognizedFields.value = emptySet()
        editingSubmissionIdState.value = submission.id
        previousPhotoUrlState.value = submission.item.photoUrl
        _rejectionReasonBeingEdited.value = submission.rejectReason
        _mode.value = AddFoodSheetMode.NEW_ITEM
        isReviewPushed.value = true
    }

    fun onDeleteMealRequested(meal: MyCreatedMealDomain) {
        mealPendingDeletion = meal
        isMealDeleteConfirmationVisible.value = true
    }

    suspend fun onDeleteMealConfirmed() {
        val meal = mealPendingDeletion ?: return
        mealPendingDeletion = null
        onDeleteMealConfirmed(meal)
    }

    suspend fun onDeleteMealConfirmed(meal: MyCreatedMealDomain) {
        isPushedToQuantityView.value = false
        val index = myCreatedMeals.value.indexOfFirst { it.id == meal.id }
        myCreatedMeals.value = myCreatedMeals.value.filter { it.id != meal.id }
        try {
            deleteMyCreatedMeal(meal.id)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.ADD_FOOD_SHEET)
            if (index >= 0) {
                myCreatedMeals.value = myCreatedMeals.value.toMutableList().also { it.add(minOf(index, it.size), meal) }
            }
            alertItem.value = AlertItem(titleRes = R.string.myCreatedMeal_error_deleteFailed)
        }
    }

    suspend fun onMyCreatedMealSaved() {
        _mode.value = AddFoodSheetMode.SEARCH
        isPushedToQuantityView.value = false
        try {
            myCreatedMeals.value = fetchMyCreatedMeals()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.warning(error, Constants.LogCategory.ADD_FOOD_SHEET)
        }
    }

    fun isMyCreatedMeal(item: FoodItemDomain): Boolean = item.kind == FoodItemKind.CREATED_MEAL

    fun myCreatedMeal(item: FoodItemDomain): MyCreatedMealDomain? {
        if (!isMyCreatedMeal(item)) return null
        return myCreatedMeals.value.firstOrNull { it.id == item.id }
    }

    fun onMyCreatedMealUpdated(meal: MyCreatedMealDomain) {
        val index = myCreatedMeals.value.indexOfFirst { it.id == meal.id }
        if (index < 0) return
        myCreatedMeals.value = myCreatedMeals.value.toMutableList().also { it[index] = meal }
    }

    fun onScenePhaseActive(isCameraAvailable: Boolean) {
        cameraAccess.value = when {
            isCameraAvailable -> CameraAccess.AUTHORIZED
            cameraAccess.value == CameraAccess.AUTHORIZED -> CameraAccess.DENIED
            else -> cameraAccess.value
        }
        if (isNutritionLabelCameraVisible.value && !isCameraAvailable) isNutritionLabelCameraVisible.value = false
        if (!isScannerVisible.value || isCameraAvailable) return
        isScannerVisible.value = false
        alertItem.value = AlertItem(titleRes = R.string.addFood_camera_permissionAlert)
    }

    suspend fun onBarcodeScanned() {
        val barcode = lastScannedBarcode.value
        if (barcode.isEmpty()) return
        _isBarcodeSearchLoading.value = true
        try {
            try {
                fetchFoodItemByBarcode(barcode)?.let { local ->
                    isScannerVisible.value = false
                    onSelectFoodItem(local)
                    return
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.warning(error, Constants.LogCategory.ADD_FOOD_SHEET)
            }
            try {
                fetchFoodByBarcodeExternally(barcode)?.let { external ->
                    isScannerVisible.value = false
                    onSelectFoodItem(external)
                    return
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.error(error, Constants.LogCategory.ADD_FOOD_SHEET)
                isScannerVisible.value = false
                alertItem.value = AlertItem(titleRes = R.string.addFood_error_loadFailed)
                return
            }
            isScannerVisible.value = false
            alertItem.value = AlertItem(titleRes = R.string.addFood_error_barcodeNotFound)
        } finally {
            lastScannedBarcode.value = ""
            _isBarcodeSearchLoading.value = false
        }
    }

    suspend fun onSearchTextChanged() {
        if (isPushedToQuantityView.value) return
        if (searchText.value.isEmpty()) {
            lastSearchedQuery = null
            finishedSearchQuery.value = null
            failedSearchQuery.value = null
            localFoodItems.value = emptyList()
            externalFoodItems.value = emptyList()
            return
        }
        if (searchText.value == lastSearchedQuery) return
        delay(SEARCH_DEBOUNCE_MILLIS)
        val query = searchText.value
        lastSearchedQuery = null
        finishedSearchQuery.value = null
        failedSearchQuery.value = null
        try {
            localFoodItems.value = searchFoodItems(query)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.warning(error, Constants.LogCategory.ADD_FOOD_SHEET)
            localFoodItems.value = emptyList()
            externalFoodItems.value = emptyList()
            failedSearchQuery.value = query
            return
        }
        if (displayedResults.isNotEmpty() || isTooShortForExternalSearch(query)) {
            externalFoodItems.value = emptyList()
            lastSearchedQuery = query
            finishedSearchQuery.value = query
            return
        }
        _isExternalSearchLoading.value = true
        try {
            externalFoodItems.value = searchFoodExternally(query)
            lastSearchedQuery = query
            finishedSearchQuery.value = query
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.warning(error, Constants.LogCategory.ADD_FOOD_SHEET)
            externalFoodItems.value = emptyList()
            failedSearchQuery.value = query
        } finally {
            _isExternalSearchLoading.value = false
        }
    }

    fun onSelectFoodItem(item: FoodItemDomain) {
        if (isPushedToQuantityView.value) return
        _selectedFoodItem.value = item
        isPushedToQuantityView.value = true
    }

    suspend fun onSelectResult(item: FoodItemDomain) {
        val isFrequencyCandidate = item.kind != FoodItemKind.CREATED_MEAL &&
            foodFrequency.value.containsKey(item.id) &&
            item.id !in _favouriteIds.value &&
            localFoodItems.value.none { it.id == item.id } &&
            mySubmissions.value.none { it.item.id == item.id }
        if (!isFrequencyCandidate) {
            onSelectFoodItem(item)
            return
        }
        if (isPushedToQuantityView.value) return
        onSelectFoodItem(refreshed(item))
    }

    suspend fun onSelectFavouriteFood(item: FoodItemDomain) {
        if (isPushedToQuantityView.value) return
        val resolved = refreshed(item)
        val index = favouriteFoods.value.indexOfFirst { it.id == item.id }
        if (resolved != item && index >= 0) {
            favouriteFoods.value = favouriteFoods.value.toMutableList().also { it[index] = resolved }
        }
        val recommendedIndex = recommendedFoods.value.indexOfFirst { it.id == item.id }
        if (resolved != item && recommendedIndex >= 0) {
            recommendedFoods.value = recommendedFoods.value.toMutableList().also { it[recommendedIndex] = resolved }
        }
        onSelectFoodItem(resolved)
    }

    private suspend fun refreshed(item: FoodItemDomain): FoodItemDomain = try {
        refreshFavouriteFood(item)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.warning(error, Constants.LogCategory.ADD_FOOD_SHEET)
        item
    }

    suspend fun onAppear() {
        coroutineScope {
            val favourites = async {
                try {
                    fetchFavouriteFoods()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.warning(error, Constants.LogCategory.ADD_FOOD_SHEET)
                    null
                }
            }
            val submissions = async {
                try {
                    fetchMySubmissions()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.warning(error, Constants.LogCategory.ADD_FOOD_SHEET)
                    null
                }
            }
            val meals = async {
                try {
                    fetchMyCreatedMeals()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.warning(error, Constants.LogCategory.ADD_FOOD_SHEET)
                    null
                }
            }
            val frequency = async {
                try {
                    fetchFoodFrequency()
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.warning(error, Constants.LogCategory.ADD_FOOD_SHEET)
                    null
                }
            }
            favourites.await()?.let { loaded ->
                favouriteFoods.value = loaded.favourites
                _favouriteIds.value = loaded.favourites.map { it.id }.toSet()
                recommendedFoods.value = loaded.recommended
            }
            meals.await()?.let { myCreatedMeals.value = it }
            submissions.await()?.let { mySubmissions.value = it }
            frequency.await()?.let { foodFrequency.value = it }
        }
    }

    private fun isTooShortForExternalSearch(query: String): Boolean {
        val trimmed = query.trim()
        return trimmed.codePointCount(0, trimmed.length) < EXTERNAL_SEARCH_MIN_LENGTH
    }

    private fun rankedByFrequency(items: List<FoodItemDomain>, usesRecency: Boolean): List<FoodItemDomain> = items.sortedWith { lhs, rhs ->
        val lhsEntry = foodFrequency.value[lhs.id]
        val rhsEntry = foodFrequency.value[rhs.id]
        val byCount = (rhsEntry?.count ?: 0).compareTo(lhsEntry?.count ?: 0)
        when {
            byCount != 0 -> byCount
            usesRecency && lhsEntry != null && rhsEntry != null -> rhsEntry.lastLoggedAt.compareTo(lhsEntry.lastLoggedAt)
            else -> 0
        }
    }

    val visibleRecommendedFoods: List<FoodItemDomain>
        get() {
            if (favouriteFoods.value.size >= Constants.Favourites.RECOMMENDED_FOODS_THRESHOLD) return emptyList()
            return recommendedFoods.value.filter { it.id !in _favouriteIds.value }
        }

    fun isFavourite(item: FoodItemDomain): Boolean = item.id in _favouriteIds.value

    fun onFavouriteChanged(id: String, isFavourite: Boolean, item: FoodItemDomain) {
        favouriteFoods.value = favouriteFoods.value.filter { it.id != id }
        if (isFavourite) {
            _favouriteIds.value = _favouriteIds.value + id
            favouriteFoods.value = listOf(item) + favouriteFoods.value
        } else {
            _favouriteIds.value = _favouriteIds.value - id
        }
    }

    fun onFoodConsumedSaved() {
        onFoodSaved()
        _shouldDismiss.value = true
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MILLIS = 300L
        private const val EXTERNAL_SEARCH_MIN_LENGTH = 3

        val searchExamples = listOf(
            R.string.addFood_search_example_01,
            R.string.addFood_search_example_02,
            R.string.addFood_search_example_03,
            R.string.addFood_search_example_04,
            R.string.addFood_search_example_05,
            R.string.addFood_search_example_06,
            R.string.addFood_search_example_07,
            R.string.addFood_search_example_08,
        )
    }
}
