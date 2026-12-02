package antoni.kalorie.features.dashboard

import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import antoni.kalorie.BuildConfig
import antoni.kalorie.R
import antoni.kalorie.application.VersionGateStatus
import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.auth.MergeStatusReporting
import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.BodyWeightDayKey
import antoni.kalorie.core.models.BodyWeightDomain
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.BodyWeightWindow
import antoni.kalorie.core.models.DailyGoalDomain
import antoni.kalorie.core.models.DailyGoalHistory
import antoni.kalorie.core.models.FoodConsumedDomain
import antoni.kalorie.core.models.HeightUnit
import antoni.kalorie.core.models.MealTypeDomain
import antoni.kalorie.core.models.mealType
import antoni.kalorie.core.models.resolvedMealTypeId
import antoni.kalorie.core.usecases.AssignFoodMealTypeUseCaseProtocol
import antoni.kalorie.core.usecases.ConfirmMealTypesEmptyUseCaseProtocol
import antoni.kalorie.core.usecases.CopyFoodsConsumedUseCaseProtocol
import antoni.kalorie.core.usecases.DeleteFoodConsumedUseCaseProtocol
import antoni.kalorie.core.usecases.FetchAppSettingsUseCaseProtocol
import antoni.kalorie.core.usecases.FetchBodyWeightsUseCaseProtocol
import antoni.kalorie.core.usecases.FetchDailyGoalsUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodsConsumedForMonthUseCaseProtocol
import antoni.kalorie.core.usecases.FetchFoodsConsumedInRangeUseCaseProtocol
import antoni.kalorie.core.usecases.FetchMealTypesUseCaseProtocol
import antoni.kalorie.core.usecases.SaveBodyWeightUseCaseProtocol
import antoni.kalorie.core.usecases.SaveOnboardingStateUseCaseProtocol
import antoni.kalorie.core.usecases.SetupDefaultMealsUseCaseProtocol
import antoni.kalorie.core.utils.AlertItem
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.LoadingState
import antoni.kalorie.core.utils.Log
import antoni.kalorie.core.utils.formatCacheKey
import antoni.kalorie.core.utils.isFirestoreUnreachable
import antoni.kalorie.core.utils.isSameDay
import antoni.kalorie.core.utils.zoned
import antoni.kalorie.features.addfoodsheet.AddFoodDraftStore
import antoni.kalorie.features.addfoodsheet.SavedStateAddFoodDraftStore
import antoni.kalorie.features.onboarding.OnboardingContext
import antoni.kalorie.features.onboarding.OnboardingSuppressionStoreProtocol
import antoni.kalorie.macrokit.Macros
import antoni.kalorie.macrokit.OnboardingStart
import antoni.kalorie.macrokit.onboardingOutcome
import antoni.kalorie.macrokit.onboardingStart
import antoni.kalorie.macrokit.total
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private const val COPY_CHECKMARK_MILLIS = 1000L
private const val WEIGHT_CHECKMARK_MILLIS = 1000L
private val SIGN_IN_SPOTLIGHT_INTERVAL = Duration.ofDays(7)
private const val REVIEW_LOGGING_DAYS_REQUIRED = 3
private val REVIEW_SNOOZE_DAYS = listOf(3L, 5L, 8L, 13L)
private const val REVIEW_REPEAT_DAYS = 21L
private const val SHOW_ADD_FOOD_SHEET_KEY = "showAddFoodSheet"
private const val SELECTED_DAY_KEY = "selectedDay"

data class DailyMacros(
    val calories: Int,
    val protein: Double,
    val carbs: Double,
    val carbohydrateSugar: Double,
    val fat: Double,
    val fatSaturated: Double,
    val fiber: Double,
    val salt: Double,
) {
    constructor(foods: List<FoodConsumedDomain>) : this(
        foods
            .map {
                Macros(
                    calories = it.calories,
                    protein = it.protein,
                    carbohydrate = it.carbohydrate,
                    carbohydrateSugar = it.carbohydrateSugar,
                    fat = it.fat,
                    fatSaturated = it.fatSaturated ?: 0.0,
                    fatUnsaturated = it.fatUnsaturated,
                    fiber = it.fiber ?: 0.0,
                    salt = it.salt,
                )
            }
            .total(),
    )

    private constructor(total: Macros) : this(
        calories = total.calories,
        protein = total.protein,
        carbs = total.carbohydrate,
        carbohydrateSugar = total.carbohydrateSugar,
        fat = total.fat,
        fatSaturated = total.fatSaturated,
        fiber = total.fiber,
        salt = total.salt,
    )
}

data class FoodGroup(
    val mealType: MealTypeDomain?,
    val foods: List<FoodConsumedDomain>,
)

sealed interface DashboardLaunchState {
    data object Deciding : DashboardLaunchState
    data object Dashboard : DashboardLaunchState
    data class Onboarding(val context: OnboardingContext) : DashboardLaunchState
}

class DashboardViewModel(
    private val fetchMealTypes: FetchMealTypesUseCaseProtocol,
    private val fetchFoodsConsumedForMonth: FetchFoodsConsumedForMonthUseCaseProtocol,
    private val fetchFoodsConsumedInRange: FetchFoodsConsumedInRangeUseCaseProtocol,
    private val setupDefaultMeals: SetupDefaultMealsUseCaseProtocol,
    private val confirmMealTypesEmpty: ConfirmMealTypesEmptyUseCaseProtocol,
    private val deleteFoodConsumed: DeleteFoodConsumedUseCaseProtocol,
    private val copyFoodsConsumed: CopyFoodsConsumedUseCaseProtocol,
    private val assignFoodMealType: AssignFoodMealTypeUseCaseProtocol,
    private val fetchBodyWeights: FetchBodyWeightsUseCaseProtocol,
    private val fetchAppSettings: FetchAppSettingsUseCaseProtocol,
    private val fetchDailyGoals: FetchDailyGoalsUseCaseProtocol,
    private val saveBodyWeight: SaveBodyWeightUseCaseProtocol,
    private val saveOnboardingState: SaveOnboardingStateUseCaseProtocol,
    private val mergeStatus: MergeStatusReporting,
    private val versionGate: VersionGateStatus,
    private val authProvider: AuthProviderProtocol,
    private val signInSpotlightStore: SignInSpotlightStoreProtocol,
    private val reviewPromptStore: ReviewPromptStoreProtocol,
    private val onboardingSuppressionStore: OnboardingSuppressionStoreProtocol,
    private val now: () -> Instant = { Instant.now() },
    private val savedStateHandle: SavedStateHandle = SavedStateHandle(),
    addFoodPhotoDirectory: File? = null,
) : ViewModel() {

    // MARK: - Properties

    private val _state = MutableStateFlow<LoadingState<Unit>>(LoadingState.Loading)
    val state: StateFlow<LoadingState<Unit>> = _state
    val mealTypes = MutableStateFlow<List<MealTypeDomain>>(emptyList())
    val foodsConsumed = MutableStateFlow<List<FoodConsumedDomain>>(emptyList())
    val selectedDay = MutableStateFlow(restoredSelectedDay())
    val showSettings = MutableStateFlow(false)
    val showAddFoodSheet = savedStateHandle.getMutableStateFlow(SHOW_ADD_FOOD_SHEET_KEY, false)
    val addFoodDraftStore: AddFoodDraftStore = SavedStateAddFoodDraftStore(savedStateHandle, addFoodPhotoDirectory)
    val showCalendarSheet = MutableStateFlow(false)
    val showAccountSheet = MutableStateFlow(false)
    val alertItem = MutableStateFlow<AlertItem?>(null)
    val backStack = mutableStateListOf<DashboardDestination>(DashboardDestination.Dashboard)
    val isDeleteConfirmationVisible = MutableStateFlow(false)
    val copyPopoverIndex = MutableStateFlow<Int?>(null)
    val macroPopoverIndex = MutableStateFlow<Int?>(null)
    private val _isSignInSpotlightVisible = MutableStateFlow(false)
    val isSignInSpotlightVisible: StateFlow<Boolean> = _isSignInSpotlightVisible
    private val _isOnboardingFarewellVisible = MutableStateFlow(false)
    val isOnboardingFarewellVisible: StateFlow<Boolean> = _isOnboardingFarewellVisible
    private val _isReviewCardVisible = MutableStateFlow(false)
    val isReviewCardVisible: StateFlow<Boolean> = _isReviewCardVisible
    val copyTargetDay = MutableStateFlow(Instant.now())
    val copyTargetMealTypeId = MutableStateFlow<String?>(null)
    private val _isCopying = MutableStateFlow(false)
    val isCopying: StateFlow<Boolean> = _isCopying
    private val _showCopyCheckmark = MutableStateFlow(false)
    val showCopyCheckmark: StateFlow<Boolean> = _showCopyCheckmark
    private val _activeDaysInMonth = MutableStateFlow<Set<Int>>(emptySet())
    val activeDaysInMonth: StateFlow<Set<Int>> = _activeDaysInMonth
    private val _moveFeedbackTrigger = MutableStateFlow(0)
    val moveFeedbackTrigger: StateFlow<Int> = _moveFeedbackTrigger
    private val _recentWeights = MutableStateFlow<List<BodyWeightDomain>>(emptyList())
    val recentWeights: StateFlow<List<BodyWeightDomain>> = _recentWeights
    private val _laterWeights = MutableStateFlow<List<BodyWeightDomain>>(emptyList())
    val laterWeights: StateFlow<List<BodyWeightDomain>> = _laterWeights
    private val _shownWeightsKey = MutableStateFlow<String?>(null)
    val shownWeightsKey: StateFlow<String?> = _shownWeightsKey
    private val _appSettings = MutableStateFlow(AppSettingsDomain.defaults)
    val appSettings: StateFlow<AppSettingsDomain> = _appSettings
    private val _hasLoadedSettings = MutableStateFlow(false)
    val hasLoadedSettings: StateFlow<Boolean> = _hasLoadedSettings
    private val _goalHistory = MutableStateFlow(DailyGoalHistory.empty)
    val goalHistory: StateFlow<DailyGoalHistory> = _goalHistory
    private val _hasLoadedGoals = MutableStateFlow(false)
    val hasLoadedGoals: StateFlow<Boolean> = _hasLoadedGoals
    val isGoalInfoVisible = MutableStateFlow(false)
    val isWeightPopoverVisible = MutableStateFlow(false)
    val weightPickerKilograms = MutableStateFlow(Constants.BodyWeight.DEFAULT_KILOGRAMS)
    private val _isSavingWeight = MutableStateFlow(false)
    val isSavingWeight: StateFlow<Boolean> = _isSavingWeight
    private val _showWeightCheckmark = MutableStateFlow(false)
    val showWeightCheckmark: StateFlow<Boolean> = _showWeightCheckmark
    private val _launchState = MutableStateFlow<DashboardLaunchState>(DashboardLaunchState.Deciding)
    val launchState: StateFlow<DashboardLaunchState> = _launchState

    private var activeDaysMonth = Instant.now()
    private var isViewingToday = true
    private var hasCompletedInitialLoad = false
    private var isLaunchLoadRetryPending = false
    private var monthCache = mutableMapOf<String, List<FoodConsumedDomain>>()
    private val cachedMonthKeys = mutableSetOf<String>()
    private var foodPendingDeletion: FoodConsumedDomain? = null
    private var weightCache = mutableMapOf<String, BodyWeightWindow>()
    private var weightCacheGeneration = 0
    private var weightPickerDay: Instant? = null
    private var settingsChangeCount = 0
    private var goalsChangeCount = 0
    private var isGoalsRequestedFromNotifications = false
    private var isSilentOnboardingResolutionPending = false

    // MARK: - Computed Properties

    val isWeightHistoryPushed: Boolean
        get() = backStack.any { it == DashboardDestination.BodyWeightHistory }

    val isGoalsScreenPushed: Boolean
        get() = backStack.any { it is DashboardDestination.DailyGoals }

    val isGoalCircleVisible: Boolean
        get() {
            if (!_hasLoadedSettings.value || !_hasLoadedGoals.value || !_appSettings.value.showDailyGoal) return false
            val selectedKey = BodyWeightDayKey.make(selectedDay.value)
            return selectedGoal != null || selectedKey >= BodyWeightDayKey.make(now())
        }

    val selectedGoal: DailyGoalDomain?
        get() = _goalHistory.value.goal(BodyWeightDayKey.make(selectedDay.value))

    val goalProgress: Double?
        get() {
            val kcalGoal = selectedGoal?.kcalGoal?.takeIf { it > 0 } ?: return null
            return dailyMacros.calories / kcalGoal
        }

    val isWeightCircleVisible: Boolean
        get() = _hasLoadedSettings.value && _appSettings.value.showBodyWeight

    val canLogWeight: Boolean
        get() {
            val selectedKey = BodyWeightDayKey.make(selectedDay.value)
            val todayKey = BodyWeightDayKey.make(now())
            if (_shownWeightsKey.value != selectedKey) return false
            return selectedKey in Constants.BodyWeight.FIRST_DAY_KEY..todayKey
        }

    val hasWeightForSelectedDay: Boolean
        get() = _recentWeights.value.firstOrNull()?.dayKey == BodyWeightDayKey.make(selectedDay.value)

    val dailyMacros: DailyMacros
        get() = DailyMacros(foodsConsumed.value)

    val groupedFoods: List<FoodGroup>
        get() {
            val foodsByMealTypeId = mutableMapOf<String, MutableList<FoodConsumedDomain>>()
            val unassigned = mutableListOf<FoodConsumedDomain>()

            for (food in foodsConsumed.value) {
                val resolvedMealTypeId = mealTypes.value.resolvedMealTypeId(food)
                if (resolvedMealTypeId != null) {
                    foodsByMealTypeId.getOrPut(resolvedMealTypeId) { mutableListOf() } += food
                } else {
                    unassigned += food
                }
            }

            val result = mealTypes.value
                .sortedBy { it.startMinutes }
                .mapNotNull { mealType -> foodsByMealTypeId[mealType.id]?.let { FoodGroup(mealType, it) } }
                .toMutableList()
            if (unassigned.isNotEmpty()) {
                result += FoodGroup(mealType = null, foods = unassigned)
            }
            return result
        }

    private val isAnyPresentationActive: Boolean
        get() = _launchState.value != DashboardLaunchState.Dashboard ||
            _isOnboardingFarewellVisible.value ||
            showSettings.value ||
            showAddFoodSheet.value ||
            showCalendarSheet.value ||
            showAccountSheet.value ||
            alertItem.value != null ||
            isDeleteConfirmationVisible.value ||
            copyPopoverIndex.value != null ||
            macroPopoverIndex.value != null ||
            isWeightPopoverVisible.value ||
            isWeightHistoryPushed

    private val isOnboardingInTheWay: Boolean
        get() = _launchState.value is DashboardLaunchState.Onboarding || _isOnboardingFarewellVisible.value

    private val isReviewCardDue: Boolean
        get() {
            if (_launchState.value != DashboardLaunchState.Dashboard ||
                _isOnboardingFarewellVisible.value ||
                reviewPromptStore.isCompleted ||
                reviewPromptStore.loggingDays.size < REVIEW_LOGGING_DAYS_REQUIRED ||
                _isSignInSpotlightVisible.value ||
                showAddFoodSheet.value ||
                foodsConsumed.value.isEmpty()
            ) {
                return false
            }
            val currentInstant = now()
            val spotlightShownAt = signInSpotlightStore.lastShownAt
            if (spotlightShownAt != null && BodyWeightDayKey.make(spotlightShownAt) == BodyWeightDayKey.make(currentInstant)) return false
            val dismissCount = reviewPromptStore.dismissCount
            if (dismissCount == 0) return true
            val lastDismissedAt = reviewPromptStore.lastDismissedAt ?: return true
            return Duration.between(lastDismissedAt, currentInstant) >= Duration.ofDays(REVIEW_SNOOZE_DAYS.getOrElse(dismissCount - 1) { REVIEW_REPEAT_DAYS })
        }

    init {
        viewModelScope.launch {
            selectedDay.collect { savedStateHandle[SELECTED_DAY_KEY] = it.epochSecond }
        }
    }

    // MARK: - Functions

    private fun restoredSelectedDay(): Instant {
        if (savedStateHandle.get<Boolean>(SHOW_ADD_FOOD_SHEET_KEY) != true) return Instant.now()
        return savedStateHandle.get<Long>(SELECTED_DAY_KEY)?.let { Instant.ofEpochSecond(it) } ?: Instant.now()
    }

    suspend fun onAppear() {
        if (hasCompletedInitialLoad) return
        if (!showAddFoodSheet.value) selectedDay.value = Instant.now()
        isViewingToday = selectedDay.value.isSameDay(Instant.now())
        _state.value = LoadingState.Loading
        coroutineScope {
            val launch = async { resolveLaunch(selectedDay.value) }
            var loadFailure: Exception? = null
            perform(onFailure = { loadFailure = it }) {
                refreshMealTypes()
                loadMonth(selectedDay.value)
                foodsConsumed.value = foodsFromCache(selectedDay.value)
                hideReviewCardIfNotDue()
                showActiveDays(selectedDay.value)
                launch.await()
                showSignInSpotlightIfNeeded()
                updateReviewCardVisibility()
            }
            loadFailure?.let { error ->
                launch.await()
                if (isOnboardingInTheWay) {
                    isLaunchLoadRetryPending = true
                } else {
                    alertItem.value = unknownErrorAlertItem(error)
                }
            }
        }
        _state.value = LoadingState.loaded
        hasCompletedInitialLoad = _launchState.value != DashboardLaunchState.Deciding
        resolveOnboardingSilentlyIfNeeded()
    }

    fun onOnboardingFinished(settings: AppSettingsDomain) {
        onAppSettingsChanged(settings)
        _isOnboardingFarewellVisible.value = true
        _launchState.value = DashboardLaunchState.Dashboard
    }

    fun onOnboardingFarewellFinished() {
        if (!_isOnboardingFarewellVisible.value) return
        _isOnboardingFarewellVisible.value = false
        showSignInSpotlightIfNeeded()
        updateReviewCardVisibility()
        val hasDayChanged = isViewingToday && !selectedDay.value.isSameDay(Instant.now())
        if (!isLaunchLoadRetryPending && !hasDayChanged) return
        isLaunchLoadRetryPending = false
        viewModelScope.launch { onRefresh() }
    }

    suspend fun onRefresh() {
        if (!hasCompletedInitialLoad) return
        advanceSelectedDayIfNeeded()
        invalidateWeightCache()
        coroutineScope {
            val settings = async { refreshSettings() }
            val weights = async { loadWeights(selectedDay.value) }
            perform {
                refreshMealTypes()
                invalidateCache(selectedDay.value)
                loadMonth(selectedDay.value)
                foodsConsumed.value = foodsFromCache(selectedDay.value)
                hideReviewCardIfNotDue()
                showActiveDays(selectedDay.value)
                settings.await()
                weights.await()
                showSignInSpotlightIfNeeded()
                updateReviewCardVisibility()
            }
        }
    }

    suspend fun onForeground() {
        if (!hasCompletedInitialLoad || _launchState.value != DashboardLaunchState.Dashboard || _isOnboardingFarewellVisible.value) return
        advanceSelectedDayIfNeeded()
        coroutineScope {
            val settings = async { refreshSettings() }
            val weights = async { loadWeights(selectedDay.value, forceReload = true) }
            perform {
                refreshMealTypes()
                reloadDay(selectedDay.value)
                foodsConsumed.value = foodsFromCache(selectedDay.value)
                hideReviewCardIfNotDue()
                settings.await()
                weights.await()
                showSignInSpotlightIfNeeded()
                updateReviewCardVisibility()
            }
        }
    }

    fun onSignInSpotlightSignInTapped() {
        _isSignInSpotlightVisible.value = false
        showAccountSheet.value = true
    }

    fun onSignInSpotlightDismissed() {
        _isSignInSpotlightVisible.value = false
    }

    suspend fun onFoodAdded() {
        recordLoggingDay()
        onFoodConsumedUpdated()
    }

    fun onReviewRateTapped() {
        if (!_isReviewCardVisible.value) return
        reviewPromptStore.isCompleted = true
        updateReviewCardVisibility()
    }

    fun onReviewNotNowTapped() {
        if (!_isReviewCardVisible.value) return
        reviewPromptStore.dismissCount += 1
        reviewPromptStore.lastDismissedAt = now()
        updateReviewCardVisibility()
    }

    fun onSettingsDismissed() {
        showSettings.value = false
        updateReviewCardVisibility()
    }

    fun onSignInSpotlightDebugTriggered() {
        if (BuildConfig.DEBUG) _isSignInSpotlightVisible.value = true
    }

    suspend fun onFoodConsumedUpdated() {
        perform {
            reloadDay(selectedDay.value)
            foodsConsumed.value = foodsFromCache(selectedDay.value)
            hideReviewCardIfNotDue()
            showSignInSpotlightIfNeeded()
            updateReviewCardVisibility()
        }
    }

    fun onAddFoodSheetDismissed() {
        showAddFoodSheet.value = false
        addFoodDraftStore.clear()
        showSignInSpotlightIfNeeded()
        updateReviewCardVisibility()
    }

    fun onDeleteRequested(food: FoodConsumedDomain) {
        foodPendingDeletion = food
        isDeleteConfirmationVisible.value = true
    }

    suspend fun onDeleteConfirmed() {
        val food = foodPendingDeletion ?: return
        foodPendingDeletion = null
        perform(onFailure = { alertItem.value = AlertItem(titleRes = R.string.dashboard_error_deleteFailed) }) {
            deleteFoodConsumed(id = food.id)
            reloadDay(selectedDay.value)
            foodsConsumed.value = foodsFromCache(selectedDay.value)
            updateReviewCardVisibility()
        }
    }

    fun onFoodDropped(food: FoodConsumedDomain, mealType: MealTypeDomain) {
        viewModelScope.launch { onFoodMoved(food, mealType) }
    }

    suspend fun onFoodMoved(food: FoodConsumedDomain, mealType: MealTypeDomain) {
        if (mealTypes.value.resolvedMealTypeId(food) == mealType.id) return
        replaceInCache(food.copy(mealTypeId = mealType.id))
        perform(
            onFailure = {
                if (cachedFood(food)?.mealTypeId == mealType.id) replaceInCache(food)
                alertItem.value = AlertItem(titleRes = R.string.dashboard_error_moveFailed)
            },
        ) {
            assignFoodMealType(food, mealTypeId = mealType.id)
            _moveFeedbackTrigger.value += 1
        }
    }

    fun onCopyRequested(mealType: MealTypeDomain?, index: Int) {
        val now = Instant.now()
        copyTargetDay.value = now
        copyTargetMealTypeId.value = mealTypes.value.mealType(now)?.id ?: mealType?.id ?: mealTypes.value.firstOrNull()?.id
        copyPopoverIndex.value = index
    }

    fun canCopy(mealType: MealTypeDomain?): Boolean {
        val targetMealTypeId = copyTargetMealTypeId.value
        if (_isCopying.value || _showCopyCheckmark.value || targetMealTypeId == null) return false
        val isSameDay = copyTargetDay.value.isSameDay(selectedDay.value)
        return !(isSameDay && targetMealTypeId == mealType?.id)
    }

    suspend fun onCopyConfirmed(foods: List<FoodConsumedDomain>, mealType: MealTypeDomain?) {
        val targetMealTypeId = copyTargetMealTypeId.value
        if (!canCopy(mealType) || targetMealTypeId == null) return
        _isCopying.value = true
        var isCopied = false
        perform(onFailure = { alertItem.value = AlertItem(titleRes = R.string.dashboard_error_copyFailed) }) {
            copyFoodsConsumed(foods, copyTargetDay.value, targetMealTypeId, mealTypes.value)
            isCopied = true
        }
        _isCopying.value = false
        if (!isCopied) return
        _showCopyCheckmark.value = true
        // The caller's scope can be cancelled mid-delay (rotation); the flags must still reset or Copy stays disabled.
        try {
            reloadAfterCopy()
            delay(COPY_CHECKMARK_MILLIS)
        } finally {
            copyPopoverIndex.value = null
            _showCopyCheckmark.value = false
        }
    }

    suspend fun onMealTypesChanged() {
        perform { refreshMealTypes() }
    }

    suspend fun onDayChanged(date: Instant) {
        isViewingToday = date.isSameDay(Instant.now())
        coroutineScope {
            val weights = async { loadWeights(date) }
            loadFoods(date)
            weights.await()
        }
    }

    suspend fun onDaySelected(date: Instant) {
        isViewingToday = date.isSameDay(Instant.now())
        selectedDay.value = date
        showCalendarSheet.value = false
        coroutineScope {
            val weights = async { loadWeights(date) }
            loadFoods(date)
            weights.await()
        }
    }

    fun onWeightBadgeTapped() {
        if (!canLogWeight) return
        weightPickerKilograms.value = _recentWeights.value.firstOrNull()?.kilograms ?: Constants.BodyWeight.DEFAULT_KILOGRAMS
        weightPickerDay = selectedDay.value
        _showWeightCheckmark.value = false
        isWeightPopoverVisible.value = true
    }

    suspend fun onWeightConfirmed() {
        if (_isSavingWeight.value || _showWeightCheckmark.value) return
        _isSavingWeight.value = true
        try {
            saveBodyWeight(weightPickerKilograms.value, weightPickerDay ?: selectedDay.value)
        } catch (error: CancellationException) {
            _isSavingWeight.value = false
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.DASHBOARD)
            alertItem.value = AlertItem(titleRes = R.string.dashboard_error_weightSaveFailed)
            _isSavingWeight.value = false
            return
        }
        _isSavingWeight.value = false
        _showWeightCheckmark.value = true
        try {
            onWeightsChanged()
            delay(WEIGHT_CHECKMARK_MILLIS)
        } finally {
            isWeightPopoverVisible.value = false
        }
    }

    suspend fun onWeightsChanged() {
        invalidateWeightCache()
        val key = BodyWeightDayKey.make(selectedDay.value)
        val isLoaded = reloadWeights(selectedDay.value)
        if (!isLoaded && _shownWeightsKey.value == key) clearShownWeights()
    }

    fun onWeightCircleTapped() {
        if (!isWeightHistoryPushed) backStack.add(DashboardDestination.BodyWeightHistory)
    }

    suspend fun onGoalsChanged(history: DailyGoalHistory) {
        goalsChangeCount += 1
        _goalHistory.value = history
        _hasLoadedGoals.value = true
        onWeightsChanged()
    }

    fun onGoalCircleTapped() {
        if (!isGoalsScreenPushed) backStack.add(DashboardDestination.DailyGoals())
    }

    fun onNotificationsOpenGoalsRequested() {
        isGoalsRequestedFromNotifications = true
    }

    fun onNotificationsDismissed() {
        if (!isGoalsRequestedFromNotifications) return
        isGoalsRequestedFromNotifications = false
        if (!isGoalsScreenPushed) backStack.add(DashboardDestination.DailyGoals(highlightsMuscleFocus = true))
    }

    fun onAppSettingsChanged(settings: AppSettingsDomain) {
        settingsChangeCount += 1
        _appSettings.value = settings
        _hasLoadedSettings.value = true
    }

    fun onBodyWeightUnitChanged(unit: BodyWeightUnit) {
        onAppSettingsChanged(_appSettings.value.copy(bodyWeightUnit = unit))
    }

    fun onHeightUnitChanged(unit: HeightUnit) {
        onAppSettingsChanged(_appSettings.value.copy(heightUnit = unit))
    }

    suspend fun onCalendarMonthChanged(month: Instant) {
        if (monthCacheKey(month) in cachedMonthKeys) {
            showActiveDays(month)
        } else {
            perform {
                loadMonth(month)
                showActiveDays(month)
            }
        }
    }

    fun onCalendarDismissed() {
        showCalendarSheet.value = false
        showActiveDays(selectedDay.value)
    }

    // MARK: - Private

    private fun showSignInSpotlightIfNeeded() {
        if (!authProvider.isAnonymous || monthCache.values.none { it.isNotEmpty() } || _isSignInSpotlightVisible.value || isAnyPresentationActive) return
        val currentInstant = now()
        val lastShownAt = signInSpotlightStore.lastShownAt
        if (lastShownAt != null && Duration.between(lastShownAt, currentInstant) < SIGN_IN_SPOTLIGHT_INTERVAL) return
        signInSpotlightStore.lastShownAt = currentInstant
        _isSignInSpotlightVisible.value = true
    }

    private fun recordLoggingDay() {
        if (reviewPromptStore.loggingDays.size >= REVIEW_LOGGING_DAYS_REQUIRED) return
        reviewPromptStore.loggingDays += BodyWeightDayKey.make(now())
    }

    private fun updateReviewCardVisibility() {
        _isReviewCardVisible.value = isReviewCardDue
    }

    private fun hideReviewCardIfNotDue() {
        if (_isReviewCardVisible.value && !isReviewCardDue) _isReviewCardVisible.value = false
    }

    private suspend fun perform(
        onFailure: (Exception) -> Unit = { alertItem.value = unknownErrorAlertItem(it) },
        block: suspend () -> Unit,
    ) {
        try {
            block()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.DASHBOARD)
            onFailure(error)
        }
    }

    private fun unknownErrorAlertItem(error: Throwable): AlertItem = if (error.isFirestoreUnreachable) {
        AlertItem(titleRes = R.string.common_error_offline, messageRes = R.string.common_error_offline_message)
    } else {
        AlertItem(titleRes = R.string.common_error_unknown, messageRes = R.string.common_error_unknown_message)
    }

    private suspend fun reloadAfterCopy() {
        if (monthCacheKey(copyTargetDay.value) !in cachedMonthKeys) return
        perform {
            reloadDay(copyTargetDay.value)
            if (copyTargetDay.value.isSameDay(selectedDay.value)) {
                foodsConsumed.value = foodsFromCache(selectedDay.value)
                updateReviewCardVisibility()
            }
        }
    }

    private suspend fun resolveLaunch(date: Instant) {
        if (_launchState.value != DashboardLaunchState.Deciding) {
            refreshSettings()
            loadWeights(date)
            return
        }
        mergeStatus.waitUntilMergeFinished()
        coroutineScope {
            val settings = async { refreshSettings() }
            val weights = async { loadWeights(date) }
            settings.await()
            weights.await()
        }
        // On an outdated client the launch stays undecided, so the onAppear after the update screen is gone decides again.
        if (versionGate.waitUntilAnswered()) return
        decideOnboarding()
    }

    private fun decideOnboarding() {
        val isSuppressed = authProvider.isAnonymous && onboardingSuppressionStore.isSuppressedForAnonymousUser
        if (!_hasLoadedSettings.value || !_hasLoadedGoals.value || isSuppressed) {
            _launchState.value = DashboardLaunchState.Dashboard
            return
        }
        val start = onboardingStart(
            state = _appSettings.value.onboardingState,
            hasGoal = _goalHistory.value.entries.isNotEmpty(),
        )
        isSilentOnboardingResolutionPending = start == OnboardingStart.RESOLVE_SILENTLY
        _launchState.value = if (start == OnboardingStart.GOAL) {
            DashboardLaunchState.Onboarding(OnboardingContext(_goalHistory.value, _appSettings.value))
        } else {
            DashboardLaunchState.Dashboard
        }
    }

    private suspend fun resolveOnboardingSilentlyIfNeeded() {
        if (!isSilentOnboardingResolutionPending) return
        isSilentOnboardingResolutionPending = false
        val onboardingState = onboardingOutcome(anyStepSkipped = false).wireValue
        perform(onFailure = {}) {
            saveOnboardingState(onboardingState)
            _appSettings.value = _appSettings.value.copy(onboardingState = onboardingState)
        }
    }

    private suspend fun refreshSettings() {
        val changeCountBeforeRead = settingsChangeCount
        val goalsChangeCountBeforeRead = goalsChangeCount
        coroutineScope {
            val settingsRead = async { runCatchingCancellable { fetchAppSettings() } }
            val goalsRead = async { runCatchingCancellable { fetchDailyGoals() } }
            settingsRead.await()?.let { settings ->
                if (changeCountBeforeRead == settingsChangeCount) {
                    _appSettings.value = settings
                    _hasLoadedSettings.value = true
                }
            }
            goalsRead.await()?.let { history ->
                if (goalsChangeCountBeforeRead == goalsChangeCount) {
                    _goalHistory.value = history
                    _hasLoadedGoals.value = true
                }
            }
        }
    }

    private suspend fun <T> runCatchingCancellable(block: suspend () -> T): T? = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Log.error(error, Constants.LogCategory.DASHBOARD)
        null
    }

    private suspend fun loadWeights(date: Instant, forceReload: Boolean = false) {
        reloadWeights(date, forceReload)
    }

    private suspend fun reloadWeights(date: Instant, forceReload: Boolean = false): Boolean {
        val key = BodyWeightDayKey.make(date)
        val cached = weightCache[key]
        if (!forceReload && cached != null) {
            if (BodyWeightDayKey.make(selectedDay.value) == key) show(cached, key)
            return true
        }
        if (_shownWeightsKey.value != key && BodyWeightDayKey.make(selectedDay.value) == key) clearShownWeights()
        val generation = weightCacheGeneration
        return try {
            val window = coroutineScope {
                val earlier = async { fetchBodyWeights.upTo(date) }
                val later = async { loadLaterWeights(date) }
                BodyWeightWindow(earlier = earlier.await(), later = later.await())
            }
            if (generation != weightCacheGeneration) return true
            weightCache[key] = window
            if (BodyWeightDayKey.make(selectedDay.value) == key) show(window, key)
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.DASHBOARD)
            false
        }
    }

    private fun invalidateWeightCache() {
        weightCache = mutableMapOf()
        weightCacheGeneration += 1
    }

    private suspend fun loadLaterWeights(date: Instant): List<BodyWeightDomain> {
        if (BodyWeightDayKey.make(date) >= BodyWeightDayKey.make(now())) return emptyList()
        return fetchBodyWeights.after(date)
    }

    private fun clearShownWeights() {
        _shownWeightsKey.value = null
        _recentWeights.value = emptyList()
        _laterWeights.value = emptyList()
    }

    private fun show(window: BodyWeightWindow, key: String) {
        _shownWeightsKey.value = key
        _recentWeights.value = window.earlier
        _laterWeights.value = window.later
    }

    private suspend fun refreshMealTypes() {
        var types = fetchMealTypes()
        if (types.isEmpty() && confirmMealTypesEmpty()) {
            types = setupDefaultMeals()
        }
        mealTypes.value = types
    }

    private fun advanceSelectedDayIfNeeded() {
        if (!isViewingToday) return
        if (selectedDay.value.isSameDay(Instant.now())) return
        selectedDay.value = Instant.now()
    }

    private suspend fun loadFoods(date: Instant) {
        if (monthCacheKey(date) in cachedMonthKeys) {
            foodsConsumed.value = foodsFromCache(date)
            updateReviewCardVisibility()
            showActiveDays(date)
        } else {
            perform {
                loadMonth(date)
                foodsConsumed.value = foodsFromCache(date)
                updateReviewCardVisibility()
                showActiveDays(date)
            }
        }
    }

    private suspend fun loadMonth(date: Instant) {
        val foods = fetchFoodsConsumedForMonth(date)
        populateCache(foods, date)
    }

    private suspend fun reloadDay(date: Instant) {
        if (monthCacheKey(date) in cachedMonthKeys) {
            val day = date.zoned().toLocalDate().atStartOfDay(ZoneId.systemDefault()).toInstant()
            val foods = fetchFoodsConsumedInRange(day, day)
            monthCache[dayCacheKey(day)] = foods
            _activeDaysInMonth.value = computeActiveDays(activeDaysMonth)
        } else {
            loadMonth(date)
            showActiveDays(date)
        }
    }

    private fun showActiveDays(month: Instant) {
        activeDaysMonth = month
        _activeDaysInMonth.value = computeActiveDays(month)
    }

    private fun monthCacheKey(date: Instant): String = date.formatCacheKey(Constants.DateFormat.MONTH_CACHE_KEY)

    private fun dayCacheKey(date: Instant): String = date.formatCacheKey(Constants.DateFormat.DAY_CACHE_KEY)

    private fun populateCache(foods: List<FoodConsumedDomain>, month: Instant) {
        val key = monthCacheKey(month)
        monthCache = monthCache.filterKeys { !it.startsWith(key) }.toMutableMap()
        cachedMonthKeys += key
        for ((dayKey, dayFoods) in foods.groupBy { dayCacheKey(it.date) }) {
            monthCache[dayKey] = monthCache[dayKey].orEmpty() + dayFoods
        }
    }

    private fun replaceInCache(food: FoodConsumedDomain) {
        val key = dayCacheKey(food.date)
        val foods = monthCache[key] ?: return
        val index = foods.indexOfFirst { it.id == food.id }
        if (index < 0) return
        monthCache[key] = foods.toMutableList().also { it[index] = food }
        if (dayCacheKey(selectedDay.value) == key) {
            foodsConsumed.value = foodsFromCache(selectedDay.value)
            updateReviewCardVisibility()
        }
    }

    private fun cachedFood(food: FoodConsumedDomain): FoodConsumedDomain? = monthCache[dayCacheKey(food.date)]?.firstOrNull { it.id == food.id }

    private fun foodsFromCache(date: Instant): List<FoodConsumedDomain> = monthCache[dayCacheKey(date)].orEmpty()

    private fun computeActiveDays(month: Instant): Set<Int> {
        val key = monthCacheKey(month)
        val result = mutableSetOf<Int>()
        for ((dayKey, foods) in monthCache) {
            if (!dayKey.startsWith(key) || foods.isEmpty()) continue
            val parts = dayKey.split("-")
            val day = parts.getOrNull(2)?.toIntOrNull()
            if (parts.size == 3 && day != null) {
                result += day
            }
        }
        return result
    }

    private fun invalidateCache(date: Instant) {
        val key = monthCacheKey(date)
        monthCache = monthCache.filterKeys { !it.startsWith(key) }.toMutableMap()
        cachedMonthKeys -= key
    }
}
