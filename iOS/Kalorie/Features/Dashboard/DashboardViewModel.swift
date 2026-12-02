//
//  DashboardViewModel.swift
//  Kalorie
//
//  Created by Josef Antoni on 05.06.2024.
//

import Foundation
import MacroKit

struct DailyMacros {
    let calories: Int
    let protein: Double
    let carbs: Double
    let carbohydrateSugar: Double
    let fat: Double
    let fatSaturated: Double
    let fiber: Double
    let salt: Double

    init(
        calories: Int,
        protein: Double,
        carbs: Double,
        carbohydrateSugar: Double,
        fat: Double,
        fatSaturated: Double,
        fiber: Double,
        salt: Double
    ) {
        self.calories = calories
        self.protein = protein
        self.carbs = carbs
        self.carbohydrateSugar = carbohydrateSugar
        self.fat = fat
        self.fatSaturated = fatSaturated
        self.fiber = fiber
        self.salt = salt
    }

    init(foods: [FoodConsumedDomain]) {
        let macros = foods.map {
            Macros(
                calories: Int32($0.calories),
                protein: $0.protein,
                carbohydrate: $0.carbohydrate,
                carbohydrateSugar: $0.carbohydrateSugar,
                fat: $0.fat,
                fatSaturated: $0.fatSaturated ?? 0,
                fatUnsaturated: $0.fatUnsaturated,
                fiber: $0.fiber ?? 0,
                salt: $0.salt
            )
        }
        let total = MacrosKt.total(macros)
        calories = Int(total.calories)
        protein = total.protein
        carbs = total.carbohydrate
        carbohydrateSugar = total.carbohydrateSugar
        fat = total.fat
        fatSaturated = total.fatSaturated
        fiber = total.fiber
        salt = total.salt
    }
}

enum DashboardLaunchState: Equatable {
    case deciding
    case dashboard
    case onboarding(OnboardingContext)
}

final class DashboardViewModel: ObservableObject {

    // MARK: - Constants

    private static let signInSpotlightInterval: TimeInterval = 7 * 24 * 60 * 60
    private static let reviewLoggingDaysRequired = 3
    private static let reviewSnoozeDays = [3, 5, 8, 13]
    private static let reviewRepeatDays = 21

    // MARK: - Properties

    @Published private(set) var state: LoadingState<Void> = .loading
    @Published var mealTypes: [MealTypeDomain] = []
    @Published var foodsConsumed: [FoodConsumedDomain] = [] {
        didSet { hideReviewCardIfNotDue() }
    }
    @Published var selectedDay = Date.now
    @Published var showSettings = false
    @Published var showAddFoodSheet = false
    @Published var showCalendarSheet = false
    @Published var showAccountSheet = false
    @Published var alertItem: AlertItem?
    @Published var isDeleteConfirmationVisible = false
    @Published var copyPopoverIndex: Int?
    @Published var macroPopoverIndex: Int?
    @Published private(set) var isSignInSpotlightVisible = false
    @Published private(set) var isOnboardingFarewellVisible = false
    @Published private(set) var isReviewCardVisible = false
    @Published var copyTargetDay = Date.now
    @Published var copyTargetMealTypeId: String?
    @Published private(set) var isCopying = false
    @Published private(set) var showCopyCheckmark = false
    @Published private(set) var activeDaysInMonth: Set<Int> = []
    @Published private(set) var moveFeedbackTrigger = 0
    @Published private(set) var recentWeights: [BodyWeightDomain] = []
    @Published private(set) var laterWeights: [BodyWeightDomain] = []
    @Published private(set) var appSettings = AppSettingsDomain.defaults
    @Published private(set) var hasLoadedSettings = false
    @Published private(set) var goalHistory = DailyGoalHistory.empty
    @Published private(set) var hasLoadedGoals = false
    @Published var isGoalInfoVisible = false
    @Published var isGoalsScreenPushed = false {
        didSet {
            if !isGoalsScreenPushed { highlightsMuscleFocus = false }
        }
    }
    @Published private(set) var highlightsMuscleFocus = false
    private var isGoalsRequestedFromNotifications = false
    @Published var isWeightPopoverVisible = false
    @Published var isWeightHistoryPushed = false
    @Published var weightPickerKilograms = Constants.BodyWeight.defaultKilograms
    @Published private(set) var isSavingWeight = false
    @Published private(set) var showWeightCheckmark = false
    @Published private(set) var launchState = DashboardLaunchState.deciding

    private var activeDaysMonth = Date.now
    private var isViewingToday = true
    private var hasCompletedInitialLoad = false
    private var isLaunchLoadRetryPending = false
    private var monthCache: [String: [FoodConsumedDomain]] = [:]
    private var cachedMonthKeys: Set<String> = []
    private var weightCache: [String: BodyWeightWindow] = [:]
    private var weightCacheGeneration = 0
    private var weightPickerDay: Date?
    private var foodPendingDeletion: FoodConsumedDomain?
    private var dayChangeObserver: NSObjectProtocol?
    private var shownWeightsKey: String?
    private var settingsChangeCount = 0
    private var goalsChangeCount = 0
    private var isSilentOnboardingResolutionPending = false

    private let fetchMealTypes: any FetchMealTypesUseCaseProtocol
    private let fetchFoodsConsumedForMonth: any FetchFoodsConsumedForMonthUseCaseProtocol
    private let fetchFoodsConsumedInRange: any FetchFoodsConsumedInRangeUseCaseProtocol
    private let setupDefaultMeals: any SetupDefaultMealsUseCaseProtocol
    private let confirmMealTypesEmpty: any ConfirmMealTypesEmptyUseCaseProtocol
    private let deleteFoodConsumed: any DeleteFoodConsumedUseCaseProtocol
    private let copyFoodsConsumed: any CopyFoodsConsumedUseCaseProtocol
    private let assignFoodMealType: any AssignFoodMealTypeUseCaseProtocol
    private let fetchBodyWeights: any FetchBodyWeightsUseCaseProtocol
    private let fetchAppSettings: any FetchAppSettingsUseCaseProtocol
    private let fetchDailyGoals: any FetchDailyGoalsUseCaseProtocol
    private let saveBodyWeight: any SaveBodyWeightUseCaseProtocol
    private let saveOnboardingState: any SaveOnboardingStateUseCaseProtocol
    private let mergeStatus: any MergeStatusReporting
    private let versionGate: any VersionGateStatus
    private let authProvider: any AuthProviderProtocol
    private let signInSpotlightStore: any SignInSpotlightStoreProtocol
    private let reviewPromptStore: any ReviewPromptStoreProtocol
    private let onboardingSuppressionStore: any OnboardingSuppressionStoreProtocol
    private let now: () -> Date

    // MARK: - Init

    init(
        fetchMealTypes: any FetchMealTypesUseCaseProtocol,
        fetchFoodsConsumedForMonth: any FetchFoodsConsumedForMonthUseCaseProtocol,
        fetchFoodsConsumedInRange: any FetchFoodsConsumedInRangeUseCaseProtocol,
        setupDefaultMeals: any SetupDefaultMealsUseCaseProtocol,
        confirmMealTypesEmpty: any ConfirmMealTypesEmptyUseCaseProtocol,
        deleteFoodConsumed: any DeleteFoodConsumedUseCaseProtocol,
        copyFoodsConsumed: any CopyFoodsConsumedUseCaseProtocol,
        assignFoodMealType: any AssignFoodMealTypeUseCaseProtocol,
        fetchBodyWeights: any FetchBodyWeightsUseCaseProtocol,
        fetchAppSettings: any FetchAppSettingsUseCaseProtocol,
        fetchDailyGoals: any FetchDailyGoalsUseCaseProtocol,
        saveBodyWeight: any SaveBodyWeightUseCaseProtocol,
        saveOnboardingState: any SaveOnboardingStateUseCaseProtocol,
        mergeStatus: any MergeStatusReporting,
        versionGate: any VersionGateStatus,
        authProvider: any AuthProviderProtocol,
        signInSpotlightStore: any SignInSpotlightStoreProtocol,
        reviewPromptStore: any ReviewPromptStoreProtocol,
        onboardingSuppressionStore: any OnboardingSuppressionStoreProtocol,
        now: @escaping () -> Date = { Date.now }
    ) {
        self.authProvider = authProvider
        self.signInSpotlightStore = signInSpotlightStore
        self.reviewPromptStore = reviewPromptStore
        self.onboardingSuppressionStore = onboardingSuppressionStore
        self.now = now
        self.fetchMealTypes = fetchMealTypes
        self.fetchFoodsConsumedForMonth = fetchFoodsConsumedForMonth
        self.fetchFoodsConsumedInRange = fetchFoodsConsumedInRange
        self.setupDefaultMeals = setupDefaultMeals
        self.confirmMealTypesEmpty = confirmMealTypesEmpty
        self.deleteFoodConsumed = deleteFoodConsumed
        self.copyFoodsConsumed = copyFoodsConsumed
        self.assignFoodMealType = assignFoodMealType
        self.fetchBodyWeights = fetchBodyWeights
        self.fetchAppSettings = fetchAppSettings
        self.fetchDailyGoals = fetchDailyGoals
        self.saveBodyWeight = saveBodyWeight
        self.saveOnboardingState = saveOnboardingState
        self.mergeStatus = mergeStatus
        self.versionGate = versionGate
        observeDayChange()
    }

    deinit {
        if let dayChangeObserver {
            NotificationCenter.default.removeObserver(dayChangeObserver)
        }
    }

    // MARK: - Computed Properties

    var dailyMacros: DailyMacros { DailyMacros(foods: foodsConsumed) }

    var isGoalCircleVisible: Bool {
        guard
            hasLoadedSettings,
            hasLoadedGoals,
            appSettings.showDailyGoal
        else { return false }
        let selectedKey = BodyWeightDayKey.make(from: selectedDay)
        return selectedGoal != nil || selectedKey >= BodyWeightDayKey.make(from: now())
    }

    var selectedGoal: DailyGoalDomain? { goalHistory.goal(onDayKey: BodyWeightDayKey.make(from: selectedDay)) }

    var goalProgress: Double? {
        guard
            let kcalGoal = selectedGoal?.kcalGoal,
            kcalGoal > 0
        else { return nil }
        return Double(dailyMacros.calories) / kcalGoal
    }

    var isWeightCircleVisible: Bool { hasLoadedSettings && appSettings.showBodyWeight }

    var canLogWeight: Bool {
        let selectedKey = BodyWeightDayKey.make(from: selectedDay)
        let todayKey = BodyWeightDayKey.make(from: now())
        guard shownWeightsKey == selectedKey else { return false }
        return selectedKey >= Constants.BodyWeight.firstDayKey && selectedKey <= todayKey
    }

    var hasWeightForSelectedDay: Bool { recentWeights.first?.dayKey == BodyWeightDayKey.make(from: selectedDay) }

    var groupedFoods: [(mealType: MealTypeDomain?, foods: [FoodConsumedDomain])] {
        var foodsByMealTypeId: [String: [FoodConsumedDomain]] = [:]
        var unassigned: [FoodConsumedDomain] = []

        for food in foodsConsumed {
            if let resolvedMealTypeId = mealTypes.resolvedMealTypeId(for: food) {
                foodsByMealTypeId[resolvedMealTypeId, default: []].append(food)
            } else {
                unassigned.append(food)
            }
        }

        var result: [(mealType: MealTypeDomain?, foods: [FoodConsumedDomain])] = mealTypes
            .sorted { $0.startMinutes < $1.startMinutes }
            .compactMap { mealType in
                foodsByMealTypeId[mealType.id].map { (mealType: mealType, foods: $0) }
            }
        if !unassigned.isEmpty {
            result.append((mealType: nil, foods: unassigned))
        }

        return result
    }

    private var isAnyPresentationActive: Bool {
        launchState != .dashboard
            || isOnboardingFarewellVisible
            || showSettings
            || showAddFoodSheet
            || showCalendarSheet
            || showAccountSheet
            || alertItem != nil
            || isDeleteConfirmationVisible
            || copyPopoverIndex != nil
            || macroPopoverIndex != nil
            || isWeightPopoverVisible
            || isWeightHistoryPushed
    }

    private var isOnboardingInTheWay: Bool {
        if case .onboarding = launchState { return true }
        return isOnboardingFarewellVisible
    }

    private var isReviewCardDue: Bool {
        guard
            launchState == .dashboard,
            !isOnboardingFarewellVisible,
            !reviewPromptStore.isCompleted,
            reviewPromptStore.loggingDays.count >= Self.reviewLoggingDaysRequired,
            !isSignInSpotlightVisible,
            !showAddFoodSheet,
            !foodsConsumed.isEmpty
        else { return false }
        let currentDate = now()
        if
            let spotlightShownAt = signInSpotlightStore.lastShownAt,
            BodyWeightDayKey.make(from: spotlightShownAt) == BodyWeightDayKey.make(from: currentDate)
        {
            return false
        }
        let dismissCount = reviewPromptStore.dismissCount
        guard dismissCount > 0 else { return true }
        guard let lastDismissedAt = reviewPromptStore.lastDismissedAt else { return true }
        let snoozeDays = Self.reviewSnoozeDays.indices.contains(dismissCount - 1)
            ? Self.reviewSnoozeDays[dismissCount - 1]
            : Self.reviewRepeatDays
        let interval = TimeInterval(snoozeDays * 24 * 60 * 60)
        return currentDate.timeIntervalSince(lastDismissedAt) >= interval
    }

    // MARK: - Functions

    @MainActor
    func onAppear() async {
        guard !hasCompletedInitialLoad else { return }
        selectedDay = Date.now
        isViewingToday = true
        state = .loading
        async let launch: Void = resolveLaunch(for: selectedDay)
        do {
            try await refreshMealTypes()
            try await loadMonth(for: selectedDay)
            foodsConsumed = foodsFromCache(for: selectedDay)
            showActiveDays(for: selectedDay)
            await launch
            state = .loaded
            showSignInSpotlightIfNeeded()
            updateReviewCardVisibility()
        } catch {
            await launch
            Log.error(error, category: Constants.LogCategory.dashboard)
            if isOnboardingInTheWay {
                isLaunchLoadRetryPending = true
            } else {
                alertItem = unknownErrorAlertItem(for: error)
            }
            state = .loaded
        }
        hasCompletedInitialLoad = launchState != .deciding
        await resolveOnboardingSilentlyIfNeeded()
    }

    func onOnboardingFinished(_ settings: AppSettingsDomain) {
        onAppSettingsChanged(settings)
        isOnboardingFarewellVisible = true
        launchState = .dashboard
    }

    func onOnboardingFarewellFinished() {
        guard isOnboardingFarewellVisible else { return }
        isOnboardingFarewellVisible = false
        showSignInSpotlightIfNeeded()
        updateReviewCardVisibility()
        let hasDayChanged = isViewingToday && !Calendar.current.isDate(selectedDay, inSameDayAs: Date.now)
        guard isLaunchLoadRetryPending || hasDayChanged else { return }
        isLaunchLoadRetryPending = false
        Task { @MainActor [weak self] in await self?.onRefresh() }
    }

    @MainActor
    func onRefresh() async {
        guard hasCompletedInitialLoad else { return }
        advanceSelectedDayIfNeeded()
        invalidateWeightCache()
        async let settings: Void = refreshSettings()
        async let weights: Void = loadWeights(for: selectedDay)
        do {
            try await refreshMealTypes()
            invalidateCache(for: selectedDay)
            try await loadMonth(for: selectedDay)
            foodsConsumed = foodsFromCache(for: selectedDay)
            showActiveDays(for: selectedDay)
            await settings
            await weights
            showSignInSpotlightIfNeeded()
            updateReviewCardVisibility()
        } catch {
            await settings
            await weights
            Log.error(error, category: Constants.LogCategory.dashboard)
            alertItem = unknownErrorAlertItem(for: error)
        }
    }

    @MainActor
    func onForeground() async {
        guard
            hasCompletedInitialLoad,
            launchState == .dashboard,
            !isOnboardingFarewellVisible
        else { return }
        advanceSelectedDayIfNeeded()
        async let settings: Void = refreshSettings()
        async let weights: Void = loadWeights(for: selectedDay, forceReload: true)
        do {
            try await refreshMealTypes()
            try await reloadDay(selectedDay)
            foodsConsumed = foodsFromCache(for: selectedDay)
            await settings
            await weights
            showSignInSpotlightIfNeeded()
            updateReviewCardVisibility()
        } catch {
            await settings
            await weights
            Log.error(error, category: Constants.LogCategory.dashboard)
            alertItem = unknownErrorAlertItem(for: error)
        }
    }

    func onSignInSpotlightSignInTapped() {
        isSignInSpotlightVisible = false
        showAccountSheet = true
    }

    func onNotificationsOpenGoalsRequested() {
        isGoalsRequestedFromNotifications = true
    }

    func onNotificationsDismissed() {
        guard isGoalsRequestedFromNotifications else { return }
        isGoalsRequestedFromNotifications = false
        highlightsMuscleFocus = true
        isGoalsScreenPushed = true
    }

    func onSignInSpotlightDismissed() {
        isSignInSpotlightVisible = false
    }

    @MainActor
    func onFoodAdded() async {
        recordLoggingDay()
        await onFoodConsumedUpdated()
    }

    func onReviewRateTapped() {
        guard isReviewCardVisible else { return }
        reviewPromptStore.isCompleted = true
        updateReviewCardVisibility()
    }

    func onReviewNotNowTapped() {
        guard isReviewCardVisible else { return }
        reviewPromptStore.dismissCount += 1
        reviewPromptStore.lastDismissedAt = now()
        updateReviewCardVisibility()
    }

    @MainActor
    func onFoodConsumedUpdated() async {
        do {
            try await reloadDay(selectedDay)
            foodsConsumed = foodsFromCache(for: selectedDay)
            showSignInSpotlightIfNeeded()
            updateReviewCardVisibility()
        } catch {
            Log.error(error, category: Constants.LogCategory.dashboard)
            alertItem = unknownErrorAlertItem(for: error)
        }
    }

    func onSettingsDismissed() {
        updateReviewCardVisibility()
    }

    func onAddFoodSheetDismissed() {
        showSignInSpotlightIfNeeded()
        updateReviewCardVisibility()
    }

    func onDeleteRequested(_ food: FoodConsumedDomain) {
        foodPendingDeletion = food
        isDeleteConfirmationVisible = true
    }

    @MainActor
    func onDeleteConfirmed() async {
        guard let food = foodPendingDeletion else { return }
        foodPendingDeletion = nil
        do {
            try await deleteFoodConsumed(id: food.id)
            try await reloadDay(selectedDay)
            foodsConsumed = foodsFromCache(for: selectedDay)
            updateReviewCardVisibility()
        } catch {
            Log.error(error, category: Constants.LogCategory.dashboard)
            alertItem = AlertItem(title: L10n.Dashboard.errorDeleteFailed)
        }
    }

    @MainActor
    @discardableResult
    func onFoodsDropped(_ providers: [NSItemProvider], on mealType: MealTypeDomain) -> Task<Void, Never> {
        Task { [weak self] in
            guard
                let id = await DraggedFoodConsumed.loadId(from: providers),
                let self,
                let food = foodsConsumed.first(where: { $0.id == id })
            else { return }
            await onFoodMoved(food, to: mealType)
        }
    }

    @MainActor
    func onFoodMoved(_ food: FoodConsumedDomain, to mealType: MealTypeDomain) async {
        guard mealTypes.resolvedMealTypeId(for: food) != mealType.id else { return }
        replaceInCache(food.copy(mealTypeId: mealType.id))
        do {
            try await assignFoodMealType(food, mealTypeId: mealType.id)
            moveFeedbackTrigger += 1
        } catch {
            Log.error(error, category: Constants.LogCategory.dashboard)
            if cachedFood(food)?.mealTypeId == mealType.id { replaceInCache(food) }
            alertItem = AlertItem(title: L10n.Dashboard.errorMoveFailed)
        }
    }

    func onCopyRequested(from mealType: MealTypeDomain?, at index: Int) {
        copyTargetDay = Date.now
        copyTargetMealTypeId = mealTypes.mealType(at: Date.now)?.id ?? mealType?.id ?? mealTypes.first?.id
        copyPopoverIndex = index
    }

    func canCopy(from mealType: MealTypeDomain?) -> Bool {
        guard
            !isCopying,
            !showCopyCheckmark,
            let targetMealTypeId = copyTargetMealTypeId
        else {
            return false
        }
        let isSameDay = Calendar.current.isDate(copyTargetDay, inSameDayAs: selectedDay)
        return !(isSameDay && targetMealTypeId == mealType?.id)
    }

    @MainActor
    func onCopyConfirmed(_ foods: [FoodConsumedDomain], from mealType: MealTypeDomain?) async {
        guard
            canCopy(from: mealType),
            let targetMealTypeId = copyTargetMealTypeId
        else {
            return
        }
        isCopying = true
        do {
            try await copyFoodsConsumed(foods, toDay: copyTargetDay, mealTypeId: targetMealTypeId, mealTypes: mealTypes)
        } catch {
            Log.error(error, category: Constants.LogCategory.dashboard)
            alertItem = AlertItem(title: L10n.Dashboard.errorCopyFailed)
            isCopying = false
            return
        }
        isCopying = false
        showCopyCheckmark = true
        await reloadAfterCopy()
        try? await Task.sleep(for: .seconds(1))
        copyPopoverIndex = nil
        showCopyCheckmark = false
    }

    @MainActor
    func onMealTypesChanged() async {
        do {
            try await refreshMealTypes()
        } catch {
            Log.error(error, category: Constants.LogCategory.dashboard)
            alertItem = unknownErrorAlertItem(for: error)
        }
    }

    @MainActor
    func onDayChanged(_ date: Date) async {
        isViewingToday = Calendar.current.isDate(date, inSameDayAs: Date.now)
        async let weights: Void = loadWeights(for: date)
        await loadFoods(for: date)
        await weights
    }

    @MainActor
    func onDaySelected(_ date: Date) async {
        isViewingToday = Calendar.current.isDate(date, inSameDayAs: Date.now)
        selectedDay = date
        showCalendarSheet = false
        async let weights: Void = loadWeights(for: date)
        await loadFoods(for: date)
        await weights
    }

    func onWeightBadgeTapped() {
        guard canLogWeight else { return }
        let initial = recentWeights.first?.kilograms ?? Constants.BodyWeight.defaultKilograms
        weightPickerKilograms = initial
        weightPickerDay = selectedDay
        showWeightCheckmark = false
        isWeightPopoverVisible = true
    }

    @MainActor
    func onWeightConfirmed() async {
        guard
            !isSavingWeight,
            !showWeightCheckmark
        else { return }
        isSavingWeight = true
        do {
            try await saveBodyWeight(kilograms: weightPickerKilograms, for: weightPickerDay ?? selectedDay)
        } catch {
            Log.error(error, category: Constants.LogCategory.dashboard)
            alertItem = AlertItem(title: L10n.Dashboard.errorWeightSaveFailed)
            isSavingWeight = false
            return
        }
        isSavingWeight = false
        showWeightCheckmark = true
        await onWeightsChanged()
        try? await Task.sleep(for: .seconds(1))
        isWeightPopoverVisible = false
    }

    @MainActor
    func onWeightsChanged() async {
        invalidateWeightCache()
        let key = BodyWeightDayKey.make(from: selectedDay)
        let isLoaded = await reloadWeights(for: selectedDay)
        if
            !isLoaded,
            shownWeightsKey == key
        {
            clearShownWeights()
        }
    }

    @MainActor
    func onGoalsChanged(_ history: DailyGoalHistory) async {
        goalsChangeCount += 1
        goalHistory = history
        hasLoadedGoals = true
        await onWeightsChanged()
    }

    func onAppSettingsChanged(_ settings: AppSettingsDomain) {
        settingsChangeCount += 1
        appSettings = settings
        hasLoadedSettings = true
    }

    func onBodyWeightUnitChanged(_ unit: BodyWeightUnit) {
        var settings = appSettings
        settings.bodyWeightUnit = unit
        onAppSettingsChanged(settings)
    }

    func onHeightUnitChanged(_ unit: HeightUnit) {
        var settings = appSettings
        settings.heightUnit = unit
        onAppSettingsChanged(settings)
    }

    @MainActor
    func onCalendarMonthChanged(to month: Date) async {
        let key = monthCacheKey(for: month)
        if cachedMonthKeys.contains(key) {
            showActiveDays(for: month)
        } else {
            do {
                try await loadMonth(for: month)
                showActiveDays(for: month)
            } catch {
                Log.error(error, category: Constants.LogCategory.dashboard)
                alertItem = unknownErrorAlertItem(for: error)
            }
        }
    }

    @MainActor
    func onCalendarDismissed() {
        showActiveDays(for: selectedDay)
    }

    // MARK: - Private

    @MainActor
    private func resolveLaunch(for date: Date) async {
        await mergeStatus.waitUntilMergeFinished()
        async let settings: Void = refreshSettings()
        async let weights: Void = loadWeights(for: date)
        await settings
        await weights
        // On an outdated client the launch stays undecided, so the onAppear after the update screen is gone decides again.
        guard await !versionGate.waitUntilAnswered() else { return }
        decideOnboarding()
    }

    private func decideOnboarding() {
        guard
            hasLoadedSettings,
            hasLoadedGoals,
            !(authProvider.isAnonymous && onboardingSuppressionStore.isSuppressedForAnonymousUser)
        else {
            launchState = .dashboard
            return
        }
        let start = OnboardingKt.onboardingStart(
            state: appSettings.onboardingState,
            hasGoal: !goalHistory.entries.isEmpty
        )
        isSilentOnboardingResolutionPending = start == .resolveSilently
        launchState = start == .goal
            ? .onboarding(OnboardingContext(history: goalHistory, appSettings: appSettings))
            : .dashboard
    }

    @MainActor
    private func resolveOnboardingSilentlyIfNeeded() async {
        guard isSilentOnboardingResolutionPending else { return }
        isSilentOnboardingResolutionPending = false
        let state = OnboardingKt.onboardingOutcome(anyStepSkipped: false).wireValue
        do {
            try await saveOnboardingState(state)
            appSettings.onboardingState = state
        } catch {
            Log.error(error, category: Constants.LogCategory.dashboard)
        }
    }

    @MainActor
    private func refreshSettings() async {
        let changeCountBeforeRead = settingsChangeCount
        let goalsChangeCountBeforeRead = goalsChangeCount
        async let settingsRead = fetchAppSettings()
        async let goalsRead = fetchDailyGoals()
        do {
            let settings = try await settingsRead
            if changeCountBeforeRead == settingsChangeCount {
                appSettings = settings
                hasLoadedSettings = true
            }
        } catch {
            guard !Task.isCancelled else { return }
            Log.error(error, category: Constants.LogCategory.dashboard)
        }
        do {
            let history = try await goalsRead
            if goalsChangeCountBeforeRead == goalsChangeCount {
                goalHistory = history
                hasLoadedGoals = true
            }
        } catch {
            guard !Task.isCancelled else { return }
            Log.error(error, category: Constants.LogCategory.dashboard)
        }
    }

    @MainActor
    private func loadWeights(for date: Date, forceReload: Bool = false) async {
        _ = await reloadWeights(for: date, forceReload: forceReload)
    }

    @MainActor
    private func reloadWeights(for date: Date, forceReload: Bool = false) async -> Bool {
        let key = BodyWeightDayKey.make(from: date)
        if
            !forceReload,
            let cached = weightCache[key]
        {
            if BodyWeightDayKey.make(from: selectedDay) == key {
                show(cached, for: key)
            }
            return true
        }
        if
            shownWeightsKey != key,
            BodyWeightDayKey.make(from: selectedDay) == key
        {
            clearShownWeights()
        }
        let generation = weightCacheGeneration
        do {
            async let earlier = fetchBodyWeights(upTo: date)
            async let later = loadLaterWeights(after: date)
            let window = BodyWeightWindow(earlier: try await earlier, later: try await later)
            guard generation == weightCacheGeneration else { return true }
            weightCache[key] = window
            if BodyWeightDayKey.make(from: selectedDay) == key {
                show(window, for: key)
            }
            return true
        } catch {
            if !Task.isCancelled {
                Log.error(error, category: Constants.LogCategory.dashboard)
            }
            return false
        }
    }

    private func invalidateWeightCache() {
        weightCache = [:]
        weightCacheGeneration += 1
    }

    private func loadLaterWeights(after date: Date) async throws -> [BodyWeightDomain] {
        guard BodyWeightDayKey.make(from: date) < BodyWeightDayKey.make(from: now()) else { return [] }
        return try await fetchBodyWeights(after: date)
    }

    private func clearShownWeights() {
        shownWeightsKey = nil
        recentWeights = []
        laterWeights = []
    }

    private func show(_ window: BodyWeightWindow, for key: String) {
        shownWeightsKey = key
        recentWeights = window.earlier
        laterWeights = window.later
    }

    private func showSignInSpotlightIfNeeded() {
        guard
            authProvider.isAnonymous,
            monthCache.values.contains(where: { !$0.isEmpty }),
            !isSignInSpotlightVisible,
            !isAnyPresentationActive
        else { return }
        let currentDate = now()
        if let lastShownAt = signInSpotlightStore.lastShownAt {
            guard currentDate.timeIntervalSince(lastShownAt) >= Self.signInSpotlightInterval else { return }
        }
        signInSpotlightStore.lastShownAt = currentDate
        isSignInSpotlightVisible = true
    }

    private func recordLoggingDay() {
        guard reviewPromptStore.loggingDays.count < Self.reviewLoggingDaysRequired else { return }
        reviewPromptStore.loggingDays.insert(BodyWeightDayKey.make(from: now()))
    }

    private func updateReviewCardVisibility() {
        let isVisible = isReviewCardDue
        if isReviewCardVisible != isVisible {
            isReviewCardVisible = isVisible
        }
    }

    private func hideReviewCardIfNotDue() {
        if isReviewCardVisible && !isReviewCardDue {
            isReviewCardVisible = false
        }
    }

    private func unknownErrorAlertItem(for error: Error) -> AlertItem {
        if error.isFirestoreUnreachable {
            AlertItem(title: L10n.Common.errorOffline, message: L10n.Common.errorOfflineMessage)
        } else {
            AlertItem(title: L10n.Common.errorUnknown, message: L10n.Common.errorUnknownMessage)
        }
    }

    @MainActor
    private func reloadAfterCopy() async {
        guard cachedMonthKeys.contains(monthCacheKey(for: copyTargetDay)) else { return }
        do {
            try await reloadDay(copyTargetDay)
            if Calendar.current.isDate(copyTargetDay, inSameDayAs: selectedDay) {
                foodsConsumed = foodsFromCache(for: selectedDay)
                updateReviewCardVisibility()
            }
        } catch {
            Log.error(error, category: Constants.LogCategory.dashboard)
            alertItem = unknownErrorAlertItem(for: error)
        }
    }

    @MainActor
    private func refreshMealTypes() async throws {
        var types = try await fetchMealTypes()
        if
            types.isEmpty,
            try await confirmMealTypesEmpty()
        {
            types = try await setupDefaultMeals()
        }
        mealTypes = types
    }

    private func advanceSelectedDayIfNeeded() {
        guard isViewingToday else { return }
        guard !Calendar.current.isDate(selectedDay, inSameDayAs: Date.now) else { return }
        selectedDay = Date.now
    }

    private func observeDayChange() {
        dayChangeObserver = NotificationCenter.default.addObserver(
            forName: .NSCalendarDayChanged,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor in await self?.onForeground() }
        }
    }

    @MainActor
    private func loadFoods(for date: Date) async {
        let key = monthCacheKey(for: date)
        if cachedMonthKeys.contains(key) {
            foodsConsumed = foodsFromCache(for: date)
            updateReviewCardVisibility()
            showActiveDays(for: date)
        } else {
            do {
                try await loadMonth(for: date)
                foodsConsumed = foodsFromCache(for: date)
                updateReviewCardVisibility()
                showActiveDays(for: date)
            } catch {
                Log.error(error, category: Constants.LogCategory.dashboard)
                alertItem = unknownErrorAlertItem(for: error)
            }
        }
    }

    @MainActor
    private func loadMonth(for date: Date) async throws {
        let foods = try await fetchFoodsConsumedForMonth(for: date)
        populateCache(with: foods, for: date)
    }

    @MainActor
    private func reloadDay(_ date: Date) async throws {
        if cachedMonthKeys.contains(monthCacheKey(for: date)) {
            let day = Calendar.current.startOfDay(for: date)
            monthCache[dayCacheKey(for: day)] = try await fetchFoodsConsumedInRange(from: day, to: day)
            activeDaysInMonth = computeActiveDays(for: activeDaysMonth)
        } else {
            try await loadMonth(for: date)
            showActiveDays(for: date)
        }
    }

    @MainActor
    private func showActiveDays(for month: Date) {
        activeDaysMonth = month
        activeDaysInMonth = computeActiveDays(for: month)
    }

    @MainActor
    private func monthCacheKey(for date: Date) -> String {
        date.formatCacheKey(with: Constants.DateFormat.monthCacheKey)
    }

    @MainActor
    private func dayCacheKey(for date: Date) -> String {
        date.formatCacheKey(with: Constants.DateFormat.dayCacheKey)
    }

    @MainActor
    private func populateCache(with foods: [FoodConsumedDomain], for month: Date) {
        let key = monthCacheKey(for: month)
        monthCache = monthCache.filter { !$0.key.hasPrefix(key) }
        cachedMonthKeys.insert(key)
        for food in foods {
            let dayKey = dayCacheKey(for: food.date)
            monthCache[dayKey, default: []].append(food)
        }
    }

    @MainActor
    private func replaceInCache(_ food: FoodConsumedDomain) {
        let key = dayCacheKey(for: food.date)
        guard let index = monthCache[key]?.firstIndex(where: { $0.id == food.id }) else { return }
        monthCache[key]?[index] = food
        if dayCacheKey(for: selectedDay) == key {
            foodsConsumed = foodsFromCache(for: selectedDay)
            updateReviewCardVisibility()
        }
    }

    @MainActor
    private func cachedFood(_ food: FoodConsumedDomain) -> FoodConsumedDomain? {
        monthCache[dayCacheKey(for: food.date)]?.first { $0.id == food.id }
    }

    @MainActor
    private func foodsFromCache(for date: Date) -> [FoodConsumedDomain] {
        monthCache[dayCacheKey(for: date)] ?? []
    }

    @MainActor
    private func computeActiveDays(for month: Date) -> Set<Int> {
        let key = monthCacheKey(for: month)
        var result = Set<Int>()
        for (dayKey, foods) in monthCache where dayKey.hasPrefix(key) && !foods.isEmpty {
            let parts = dayKey.split(separator: "-")
            if parts.count == 3, let day = Int(parts[2]) {
                result.insert(day)
            }
        }
        return result
    }

    @MainActor
    private func invalidateCache(for date: Date) {
        let key = monthCacheKey(for: date)
        monthCache = monthCache.filter { !$0.key.hasPrefix(key) }
        cachedMonthKeys.remove(key)
    }
}
