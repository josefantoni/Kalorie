package antoni.kalorie.features.dashboard

import androidx.compose.runtime.Composable
import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.DailyGoalHistory
import antoni.kalorie.core.models.FoodConsumedDomain
import antoni.kalorie.core.models.HeightUnit
import antoni.kalorie.core.models.MealTypeDomain
import antoni.kalorie.features.account.AccountConfigurator
import antoni.kalorie.features.addfoodsheet.AddFoodSheetConfigurator
import antoni.kalorie.features.dailygoals.DailyGoalsConfigurator
import antoni.kalorie.features.dailygoals.DailyGoalsPresentation
import antoni.kalorie.features.notifications.NotificationBellViewModel
import antoni.kalorie.features.notifications.NotificationsConfigurator
import antoni.kalorie.features.onboarding.OnboardingConfigurator
import antoni.kalorie.features.onboarding.OnboardingContext
import antoni.kalorie.features.settings.SettingsConfigurator
import java.time.Instant

class DashboardRouter(
    private val userId: String?,
    private val accountConfigurator: AccountConfigurator,
    private val settingsConfigurator: SettingsConfigurator,
    private val addFoodSheetConfigurator: AddFoodSheetConfigurator,
    private val foodConsumedDetailConfigurator: FoodConsumedDetailConfigurator,
    private val bodyWeightHistoryConfigurator: BodyWeightHistoryConfigurator,
    private val notificationsConfigurator: NotificationsConfigurator,
    private val dailyGoalsConfigurator: DailyGoalsConfigurator,
    private val onboardingConfigurator: OnboardingConfigurator,
) {

    // MARK: - Functions

    @Composable
    fun makeNotificationBellViewModel(): NotificationBellViewModel = notificationsConfigurator.createBellViewModel(userId)

    @Composable
    fun makeNotificationsView(isMaintainer: Boolean, onDismiss: () -> Unit, onOpenGoals: () -> Unit) {
        notificationsConfigurator.createView(isMaintainer = isMaintainer, onDismiss = onDismiss, onOpenGoals = onOpenGoals)
    }

    @Composable
    fun makeAccountView(onDismiss: () -> Unit) {
        accountConfigurator.createView(onDismiss = onDismiss)
    }

    @Composable
    fun makeSettingsView(
        mealTypes: List<MealTypeDomain>,
        appSettings: AppSettingsDomain,
        hasLoadedAppSettings: Boolean,
        onDismiss: () -> Unit,
        onMealTypesChanged: () -> Unit = {},
        onAppSettingsChanged: (AppSettingsDomain) -> Unit = {},
    ) {
        settingsConfigurator.createView(
            mealTypes = mealTypes,
            onDismiss = onDismiss,
            appSettings = appSettings,
            hasLoadedAppSettings = hasLoadedAppSettings,
            onMealTypesChanged = onMealTypesChanged,
            onAppSettingsChanged = onAppSettingsChanged,
        )
    }

    @Composable
    fun makeAddFoodSheetView(date: Instant, mealTypes: List<MealTypeDomain>, onDismiss: () -> Unit, onFoodSaved: () -> Unit = {}) {
        addFoodSheetConfigurator.createView(date = date, mealTypes = mealTypes, onDismiss = onDismiss, onFoodSaved = onFoodSaved)
    }

    @Composable
    fun makeFoodConsumedDetailView(
        food: FoodConsumedDomain,
        mealTypes: List<MealTypeDomain>,
        onBack: () -> Unit,
        onFoodUpdated: () -> Unit = {},
    ) {
        foodConsumedDetailConfigurator.createView(food = food, mealTypes = mealTypes, onBack = onBack, onFoodUpdated = onFoodUpdated)
    }

    @Composable
    fun makeBodyWeightHistoryView(unit: BodyWeightUnit, selectedDay: Instant, onBack: () -> Unit, onChanged: () -> Unit) {
        bodyWeightHistoryConfigurator.createView(unit = unit, selectedDay = selectedDay, onBack = onBack, onChanged = onChanged)
    }

    @Composable
    fun makeDailyGoalsView(
        history: DailyGoalHistory,
        appSettings: AppSettingsDomain,
        highlightsMuscleFocus: Boolean,
        onBack: () -> Unit,
        onUnitChanged: (BodyWeightUnit) -> Unit,
        onHeightUnitChanged: (HeightUnit) -> Unit,
        onChanged: (DailyGoalHistory) -> Unit,
    ) {
        dailyGoalsConfigurator.createView(
            history = history,
            unit = appSettings.bodyWeightUnit,
            heightUnit = appSettings.heightUnit,
            presentation = DailyGoalsPresentation.Pushed(onBack),
            highlightsMuscleFocus = highlightsMuscleFocus,
            onUnitChanged = onUnitChanged,
            onHeightUnitChanged = onHeightUnitChanged,
            onChanged = onChanged,
        )
    }

    @Composable
    fun makeOnboardingView(
        context: OnboardingContext,
        key: String,
        onGoalsChanged: (DailyGoalHistory) -> Unit,
        onFinished: (AppSettingsDomain) -> Unit,
    ) {
        onboardingConfigurator.createView(
            context = context,
            key = key,
            onGoalsChanged = onGoalsChanged,
            onFinished = onFinished,
        )
    }
}
