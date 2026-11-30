package antoni.kalorie.features.foodquantity

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.ViewModel
import antoni.kalorie.R
import antoni.kalorie.components.FoodPhotoPillState
import antoni.kalorie.components.FoodPortionDraft
import antoni.kalorie.core.extensions.formatted
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.models.FoodPortionDomain
import antoni.kalorie.core.models.FoodPortionError
import antoni.kalorie.core.models.FoodPortionValidation
import antoni.kalorie.core.models.MealTypeDomain
import antoni.kalorie.core.models.MyCreatedMealDomain
import antoni.kalorie.core.models.ScaledMacros
import antoni.kalorie.core.models.mealType
import antoni.kalorie.core.models.scaled
import antoni.kalorie.core.usecases.AddFavouriteFoodUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodByBarcodeExternallyUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodItemByBarcodeUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodItemPersonalPortionsUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMealTypesUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMyFoodItemReportUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMyPhotoSuggestionUseCaseProtocol
import antoni.kalorie.core.usecases.RecordFoodFrequencyUseCaseProtocol
import antoni.kalorie.core.usecases.RemoveFavouriteFoodUseCaseProtocol
import antoni.kalorie.core.usecases.SaveFoodConsumedUseCaseProtocol
import antoni.kalorie.core.usecases.SaveFoodItemPersonalPortionsUseCaseProtocol
import antoni.kalorie.core.usecases.SubmitFoodItemReportUseCaseProtocol
import antoni.kalorie.core.usecases.SubmitPhotoSuggestionUseCaseProtocol
import antoni.kalorie.core.usecases.UpdateMyCreatedMealUseCaseProtocol
import antoni.kalorie.core.utils.AlertItem
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.FavouriteToggling
import antoni.kalorie.core.utils.FoodItemReporting
import antoni.kalorie.core.utils.FoodPhotoSuggesting
import antoni.kalorie.core.utils.LoadingState
import antoni.kalorie.core.utils.Log
import antoni.kalorie.core.utils.isLoading
import antoni.kalorie.core.utils.isSameDay
import antoni.kalorie.macrokit.isAlcoholicDrink
import antoni.kalorie.textkit.parseDecimalInput
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Instant

sealed interface FoodQuantityUnit {
    data object HundredGrams : FoodQuantityUnit
    data object Grams : FoodQuantityUnit
    data class Portion(val portion: FoodPortionDomain) : FoodQuantityUnit

    // MARK: - Properties

    val gramsPerUnit: Double
        get() = when (this) {
            HundredGrams -> 100.0
            Grams -> 1.0
            is Portion -> portion.grams
        }
}

class FoodQuantityViewModel(
    val item: FoodItemDomain,
    private val saveFoodConsumed: SaveFoodConsumedUseCaseProtocol,
    private val recordFoodFrequency: RecordFoodFrequencyUseCaseProtocol,
    private val applicationScope: CoroutineScope,
    private val fetchMealTypes: FetchMealTypesUseCaseProtocol,
    private var selectedDate: Instant,
    mealTypes: List<MealTypeDomain>,
    isFavourite: Boolean,
    private val addFavouriteFood: AddFavouriteFoodUseCaseProtocol,
    private val removeFavouriteFood: RemoveFavouriteFoodUseCaseProtocol,
    private val fetchFoodItemPersonalPortions: FetchFoodItemPersonalPortionsUseCaseProtocol,
    private val saveFoodItemPersonalPortions: SaveFoodItemPersonalPortionsUseCaseProtocol,
    private val fetchFoodItemByBarcode: FetchFoodItemByBarcodeUseCaseProtocol,
    private val fetchFoodByBarcodeExternally: FetchFoodByBarcodeExternallyUseCaseProtocol,
    private val fetchMyFoodItemReport: FetchMyFoodItemReportUseCaseProtocol,
    private val submitFoodItemReport: SubmitFoodItemReportUseCaseProtocol,
    private val fetchMyPhotoSuggestion: FetchMyPhotoSuggestionUseCaseProtocol,
    private val submitPhotoSuggestion: SubmitPhotoSuggestionUseCaseProtocol,
    private var meal: MyCreatedMealDomain?,
    private val updateMyCreatedMeal: UpdateMyCreatedMealUseCaseProtocol,
    private val onSaved: () -> Unit,
    private val onMealUpdated: (MyCreatedMealDomain) -> Unit,
    private val onFavouriteChanged: (String, Boolean) -> Unit,
    quantity: Double = 1.0,
    unit: FoodQuantityUnit = FoodQuantityUnit.HundredGrams,
) : ViewModel(),
    FavouriteToggling,
    FoodItemReporting,
    FoodPhotoSuggesting {

    // MARK: - Properties

    val unit = MutableStateFlow(unit)
    val quantity = MutableStateFlow(quantity)
    private val _state = MutableStateFlow<LoadingState<Unit>>(LoadingState.Idle)
    val state: StateFlow<LoadingState<Unit>> = _state
    override val alertItem = MutableStateFlow<AlertItem?>(null)
    override val isFavourite = MutableStateFlow(isFavourite)
    override val isTogglingFavourite = MutableStateFlow(false)
    override val hasReportedCurrentItem = MutableStateFlow(false)
    override val isSubmittingReport = MutableStateFlow(false)
    override val isReportReasonAlertVisible = MutableStateFlow(false)
    override val reportReasonText = MutableStateFlow("")
    private val _mealTypes = MutableStateFlow(mealTypes)
    val mealTypes: StateFlow<List<MealTypeDomain>> = _mealTypes
    val selectedMealTypeId = MutableStateFlow(mealTypes.mealType(selectedDate)?.id)
    private val _personalPortions = MutableStateFlow(meal?.portions ?: emptyList())
    val personalPortions: StateFlow<List<FoodPortionDomain>> = _personalPortions
    val backStack = mutableStateListOf<FoodQuantityDestination>(FoodQuantityDestination.Quantity)
    val portionDrafts = MutableStateFlow(listOf(FoodPortionDraft.blank))
    private val _isSavingPortions = MutableStateFlow(false)
    val isSavingPortions: StateFlow<Boolean> = _isSavingPortions
    private val _isDeletingPortion = MutableStateFlow(false)
    val isDeletingPortion: StateFlow<Boolean> = _isDeletingPortion
    private val _showPortionCheckmark = MutableStateFlow(false)
    val showPortionCheckmark: StateFlow<Boolean> = _showPortionCheckmark
    override val photoPillState = MutableStateFlow<FoodPhotoPillState>(
        item.photoUrl?.let { FoodPhotoPillState.Photo(it) } ?: FoodPhotoPillState.Hidden,
    )
    private var hasLookedUpPhoto = false
    private var hasUserSelectedUnit = false
    private var hasUserEditedQuantity = false
    private var hasResolvedPersonalPortions = false
    private var isPersistingPortions = false
    private var personalPortionsRevision = 0
    private var hasUserSelectedMealType = false

    val grams: Double
        get() = quantity.value * unit.value.gramsPerUnit

    private val scaledMacros: ScaledMacros
        get() = item.scaled(toGrams = grams)

    val scaledCalories: Int get() = scaledMacros.calories
    val scaledProtein: Double get() = scaledMacros.protein
    val scaledCarbohydrate: Double get() = scaledMacros.carbohydrate
    val scaledCarbohydrateSugar: Double get() = scaledMacros.carbohydrateSugar
    val scaledFat: Double get() = scaledMacros.fat
    val scaledFatSaturated: Double? get() = scaledMacros.fatSaturated
    val scaledFiber: Double? get() = scaledMacros.fiber
    val scaledSalt: Double get() = scaledMacros.salt

    val isAlcoholicDrink: Boolean get() = isAlcoholicDrink(item.alcoholByVolume)
    val formattedAlcoholByVolume: String get() = (item.alcoholByVolume ?: 0.0).formatted(1, "%")

    val arePortionDraftsComplete: Boolean
        get() = portionDrafts.value.all { it.isComplete }

    val canSavePortionDrafts: Boolean
        get() = portionDrafts.value.any { it.isComplete }

    private val isWritingPortions: Boolean
        get() = _isSavingPortions.value || _isDeletingPortion.value

    val isPersonalPortionsAvailable: Boolean
        get() = item.kind == FoodItemKind.CATALOGUE || meal != null

    val canReportIncorrectData: Boolean
        get() = item.kind == FoodItemKind.CATALOGUE

    val unitOptions: List<FoodQuantityUnit>
        get() = (_personalPortions.value + (if (meal == null) item.portions else emptyList())).map { FoodQuantityUnit.Portion(it) } +
            listOf(FoodQuantityUnit.Grams, FoodQuantityUnit.HundredGrams)

    // MARK: - Functions

    suspend fun onAppear() {
        if (selectedDate.isSameDay(Instant.now())) {
            selectedDate = Instant.now()
            if (!hasUserSelectedMealType) {
                selectedMealTypeId.value = _mealTypes.value.mealType(selectedDate)?.id
            }
        }
        coroutineScope {
            val photoLoad = launch { loadPhoto() }
            loadReportStateAndPersonalPortions()
            photoLoad.join()
        }
    }

    private suspend fun loadReportStateAndPersonalPortions() {
        if (canReportIncorrectData) {
            loadReportState(item.id, fetchMyFoodItemReport)
        }
        if (item.kind != FoodItemKind.CATALOGUE) return
        try {
            val revision = personalPortionsRevision
            val loaded = fetchFoodItemPersonalPortions(item.id)
            // A read that overlaps a write may hold the list from before it.
            if (revision != personalPortionsRevision || isPersistingPortions) return
            _personalPortions.value = loaded
            val firstPersonalPortion = _personalPortions.value.firstOrNull()
            if (!hasResolvedPersonalPortions && !_state.value.isLoading && !hasUserSelectedUnit && !hasUserEditedQuantity && firstPersonalPortion != null) {
                quantity.value = 1.0
                unit.value = FoodQuantityUnit.Portion(firstPersonalPortion)
            }
            hasResolvedPersonalPortions = true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.warning(error, Constants.LogCategory.FOOD_QUANTITY)
        }
    }

    private suspend fun loadPhoto() {
        if (item.photoUrl != null || hasLookedUpPhoto) return
        try {
            when (item.kind) {
                FoodItemKind.CATALOGUE -> resolveCataloguePhotoPill(fetchFoodItemByBarcode(item.id), fetchMyPhotoSuggestion)
                FoodItemKind.EXTERNAL -> fetchFoodByBarcodeExternally(item.id)?.photoUrl?.let {
                    photoPillState.value = FoodPhotoPillState.Photo(it)
                }
                FoodItemKind.CREATED_MEAL -> Unit
            }
            hasLookedUpPhoto = true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.warning(error, Constants.LogCategory.FOOD_QUANTITY)
        }
    }

    suspend fun onPhotoSent(photo: ByteArray) {
        onPhotoSent(photo, item.id, submitPhotoSuggestion)
    }

    suspend fun onReportSubmitted() {
        onReportSubmitted(item.id, submitFoodItemReport)
    }

    fun onUnitSelected(newUnit: FoodQuantityUnit) {
        hasUserSelectedUnit = true
        val currentGrams = quantity.value * unit.value.gramsPerUnit
        unit.value = newUnit
        quantity.value = if (newUnit is FoodQuantityUnit.Portion) 1.0 else currentGrams / newUnit.gramsPerUnit
    }

    fun onQuantityEdited(newQuantity: Double) {
        hasUserEditedQuantity = true
        quantity.value = newQuantity
    }

    fun onMealTypeSelected(mealTypeId: String) {
        hasUserSelectedMealType = true
        selectedMealTypeId.value = mealTypeId
    }

    fun onPortionsManagerOpened() {
        if (_isSavingPortions.value) return
        portionDrafts.value = listOf(FoodPortionDraft.blank)
    }

    fun onAddPortionDraftTapped() {
        portionDrafts.value = portionDrafts.value + FoodPortionDraft.blank
    }

    fun onDeletePortionDraft(draft: FoodPortionDraft) {
        portionDrafts.value = portionDrafts.value.filter { it.id != draft.id }.ifEmpty { listOf(FoodPortionDraft.blank) }
    }

    suspend fun onSavePersonalPortions() {
        if (isWritingPortions) return
        val filledDrafts = portionDrafts.value.filter(::isFilled)
        if (filledDrafts.isEmpty()) return
        val newPortions = mutableListOf<FoodPortionDomain>()
        for (draft in filledDrafts) {
            val grams = parseDecimalInput(draft.gramsText) ?: 0.0
            val error = FoodPortionValidation.validate(name = draft.name, grams = grams)
            if (error != null) {
                alertItem.value = AlertItem(titleRes = error.alertTitleRes)
                return
            }
            newPortions.add(FoodPortionDomain(name = draft.name, grams = grams))
        }
        var isSaved = false
        _isSavingPortions.value = true
        // Leaving the portions screen cancels the caller, which must not drop a save already asked for.
        applicationScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                isSaved = save(newPortions)
                if (isSaved) removeDrafts(filledDrafts)
            } finally {
                _isSavingPortions.value = false
            }
        }.join()
        if (!isSaved) return
        _showPortionCheckmark.value = true
        try {
            delay(CHECKMARK_DURATION_MILLIS)
        } finally {
            _showPortionCheckmark.value = false
        }
    }

    private suspend fun save(newPortions: List<FoodPortionDomain>): Boolean {
        if (!loadPersonalPortionsBeforeSaving()) return false
        val original = _personalPortions.value
        _personalPortions.value = original + newPortions
        try {
            persistPersonalPortions()
            return true
        } catch (error: CancellationException) {
            throw error
        } catch (error: FoodPortionError) {
            Log.error(error, Constants.LogCategory.FOOD_QUANTITY)
            _personalPortions.value = original
            alertItem.value = AlertItem(titleRes = error.alertTitleRes)
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.FOOD_QUANTITY)
            _personalPortions.value = original
            alertItem.value = AlertItem(titleRes = R.string.myPortions_error_saveFailed)
        }
        return false
    }

    private fun isFilled(draft: FoodPortionDraft): Boolean = draft.name.isNotBlank() || draft.gramsText.isNotEmpty()

    private fun removeDrafts(savedDrafts: List<FoodPortionDraft>) {
        portionDrafts.value = portionDrafts.value
            .filter { it !in savedDrafts && isFilled(it) }
            .ifEmpty { listOf(FoodPortionDraft.blank) }
    }

    // Saving overwrites the whole stored list, so it must never start from a list that was not loaded.
    private suspend fun loadPersonalPortionsBeforeSaving(): Boolean {
        if (item.kind != FoodItemKind.CATALOGUE || hasResolvedPersonalPortions) return true
        return try {
            _personalPortions.value = fetchFoodItemPersonalPortions(item.id)
            hasResolvedPersonalPortions = true
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.FOOD_QUANTITY)
            alertItem.value = AlertItem(titleRes = R.string.myPortions_error_saveFailed)
            false
        }
    }

    suspend fun onDeletePersonalPortion(portion: FoodPortionDomain) {
        if (isWritingPortions) return
        _isDeletingPortion.value = true
        // Leaving the portions screen cancels the caller, which must not drop a delete already asked for.
        applicationScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                delete(portion)
            } finally {
                _isDeletingPortion.value = false
            }
        }.join()
    }

    private suspend fun delete(portion: FoodPortionDomain) {
        val original = _personalPortions.value
        val originalUnit = unit.value
        val originalQuantity = quantity.value
        _personalPortions.value = original.filter { it != portion }
        if (unitOptions.none { it == unit.value }) {
            quantity.value = grams
            unit.value = FoodQuantityUnit.Grams
        }
        try {
            persistPersonalPortions()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.FOOD_QUANTITY)
            _personalPortions.value = original
            unit.value = originalUnit
            quantity.value = originalQuantity
            alertItem.value = AlertItem(titleRes = R.string.myPortions_error_deleteFailed)
        }
    }

    private suspend fun persistPersonalPortions() {
        isPersistingPortions = true
        personalPortionsRevision++
        try {
            writePersonalPortions()
        } finally {
            isPersistingPortions = false
            personalPortionsRevision++
        }
    }

    private suspend fun writePersonalPortions() {
        val currentMeal = meal
        if (currentMeal == null) {
            saveFoodItemPersonalPortions(item.id, _personalPortions.value)
            return
        }
        val updated = currentMeal.copy(portions = _personalPortions.value)
        updateMyCreatedMeal(updated)
        meal = updated
        onMealUpdated(updated)
    }

    suspend fun onFavouriteToggled() {
        val itemId = item.id
        toggleFavourite(
            item = item,
            removalId = itemId,
            addFavouriteFood = addFavouriteFood,
            removeFavouriteFood = removeFavouriteFood,
        ) { newValue -> onFavouriteChanged(itemId, newValue) }
    }

    suspend fun onConfirm() {
        if (_state.value.isLoading) return
        val confirmedGrams = grams
        if (confirmedGrams <= 0) {
            alertItem.value = AlertItem(titleRes = R.string.foodQuantity_error_invalidQuantity)
            return
        }
        _state.value = LoadingState.Loading
        try {
            try {
                _mealTypes.value = fetchMealTypes()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.warning(error, Constants.LogCategory.FOOD_QUANTITY)
            }
            val mealTypeId: String?
            if (hasUserSelectedMealType) {
                val selectedId = selectedMealTypeId.value
                if (selectedId == null || _mealTypes.value.none { it.id == selectedId }) {
                    alertItem.value = AlertItem(titleRes = R.string.common_error_unknown)
                    return
                }
                mealTypeId = selectedId
            } else {
                mealTypeId = _mealTypes.value.mealType(selectedDate)?.id
            }
            saveFoodConsumed(item, grams = confirmedGrams, date = selectedDate, mealTypeId = mealTypeId)
            applicationScope.launch {
                try {
                    recordFoodFrequency(item, date = Instant.now())
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Log.warning(error, Constants.LogCategory.FOOD_QUANTITY)
                }
            }
            onSaved()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.FOOD_QUANTITY)
            alertItem.value = AlertItem(titleRes = R.string.common_error_unknown)
        } finally {
            _state.value = LoadingState.loaded
        }
    }

    companion object {
        private const val CHECKMARK_DURATION_MILLIS = 2_000L

        fun defaultUnit(item: FoodItemDomain): FoodQuantityUnit = item.portions.firstOrNull()?.let { FoodQuantityUnit.Portion(it) } ?: FoodQuantityUnit.Grams
    }
}
