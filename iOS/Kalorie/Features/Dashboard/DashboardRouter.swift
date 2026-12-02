//
//  DashboardRouter.swift
//  Kalorie
//
//  Created by Josef Antoni on 29.06.2026.
//

import Foundation

struct DashboardRouter {

    // MARK: - Properties

    private let settingsConfigurator: SettingsConfigurator
    private let addFoodSheetConfigurator: AddFoodSheetConfigurator
    private let foodConsumedDetailConfigurator: FoodConsumedDetailConfigurator
    private let accountConfigurator: AccountConfigurator
    private let bodyWeightHistoryConfigurator: BodyWeightHistoryConfigurator
    private let notificationsConfigurator: NotificationsConfigurator
    private let dailyGoalsConfigurator: DailyGoalsConfigurator
    private let onboardingConfigurator: OnboardingConfigurator

    // MARK: - Init

    init(
        settingsConfigurator: SettingsConfigurator,
        addFoodSheetConfigurator: AddFoodSheetConfigurator,
        foodConsumedDetailConfigurator: FoodConsumedDetailConfigurator,
        accountConfigurator: AccountConfigurator,
        bodyWeightHistoryConfigurator: BodyWeightHistoryConfigurator,
        notificationsConfigurator: NotificationsConfigurator,
        dailyGoalsConfigurator: DailyGoalsConfigurator,
        onboardingConfigurator: OnboardingConfigurator
    ) {
        self.settingsConfigurator = settingsConfigurator
        self.addFoodSheetConfigurator = addFoodSheetConfigurator
        self.foodConsumedDetailConfigurator = foodConsumedDetailConfigurator
        self.accountConfigurator = accountConfigurator
        self.bodyWeightHistoryConfigurator = bodyWeightHistoryConfigurator
        self.notificationsConfigurator = notificationsConfigurator
        self.dailyGoalsConfigurator = dailyGoalsConfigurator
        self.onboardingConfigurator = onboardingConfigurator
    }

    // MARK: - Functions

    func makeNotificationBellViewModel() -> NotificationBellViewModel {
        notificationsConfigurator.createBellViewModel()
    }

    func makeNotificationsView(isMaintainer: Bool, onOpenGoals: @escaping () -> Void) -> NotificationsView {
        notificationsConfigurator.createView(isMaintainer: isMaintainer, onOpenGoals: onOpenGoals)
    }

    func makeSettingsView(
        mealTypes: [MealTypeDomain],
        appSettings: AppSettingsDomain,
        hasLoadedAppSettings: Bool,
        onMealTypesChanged: @escaping () -> Void = {},
        onAppSettingsChanged: @escaping (AppSettingsDomain) -> Void = { _ in }
    ) -> SettingsView {
        settingsConfigurator.createView(
            mealTypes: mealTypes,
            appSettings: appSettings,
            hasLoadedAppSettings: hasLoadedAppSettings,
            onMealTypesChanged: onMealTypesChanged,
            onAppSettingsChanged: onAppSettingsChanged
        )
    }

    func makeAddFoodSheetView(
        for date: Date,
        mealTypes: [MealTypeDomain],
        onFoodSaved: @escaping () -> Void = {},
        withBarcodeScan: Bool = false
    ) -> AddFoodSheetView {
        addFoodSheetConfigurator.createView(
            date: date,
            mealTypes: mealTypes,
            onFoodSaved: onFoodSaved,
            withBarcodeScan: withBarcodeScan
        )
    }

    func makeFoodConsumedDetailView(
        food: FoodConsumedDomain,
        mealTypes: [MealTypeDomain],
        onFoodUpdated: @escaping () -> Void = {}
    ) -> FoodConsumedDetailView {
        foodConsumedDetailConfigurator.createView(food: food, mealTypes: mealTypes, onFoodUpdated: onFoodUpdated)
    }

    func makeAccountView() -> AccountView {
        accountConfigurator.createView()
    }

    func makeBodyWeightHistoryView(unit: BodyWeightUnit, selectedDay: Date, onChanged: @escaping () -> Void) -> BodyWeightHistoryView {
        bodyWeightHistoryConfigurator.createView(unit: unit, selectedDay: selectedDay, onChanged: onChanged)
    }

    func makeDailyGoalsView(
        history: DailyGoalHistory,
        appSettings: AppSettingsDomain,
        highlightsMuscleFocus: Bool,
        onUnitChanged: @escaping (BodyWeightUnit) -> Void,
        onHeightUnitChanged: @escaping (HeightUnit) -> Void,
        onChanged: @escaping (DailyGoalHistory) -> Void
    ) -> DailyGoalsView {
        dailyGoalsConfigurator.createView(
            history: history,
            unit: appSettings.bodyWeightUnit,
            heightUnit: appSettings.heightUnit,
            highlightsMuscleFocus: highlightsMuscleFocus,
            onUnitChanged: onUnitChanged,
            onHeightUnitChanged: onHeightUnitChanged,
            onChanged: onChanged
        )
    }

    func makeOnboardingView(
        context: OnboardingContext,
        onGoalsChanged: @escaping (DailyGoalHistory) -> Void,
        onFinished: @escaping (AppSettingsDomain) -> Void
    ) -> OnboardingView {
        onboardingConfigurator.createView(
            context: context,
            onGoalsChanged: onGoalsChanged,
            onFinished: onFinished
        )
    }
}
