//
//  DashboardConfigurator.swift
//  Kalorie
//
//  Created by Josef Antoni on 29.06.2026.
//

import Foundation

struct DashboardConfigurator {

    // MARK: - Properties

    let maintainerClaimCache: MaintainerClaimCache

    // MARK: - Functions

    func createView(
        mergeStatusReporting: any MergeStatusReporting,
        versionGateStatus: any VersionGateStatus
    ) -> DashboardView {
        let dataProvider = FirestoreDataProvider()
        let authProvider = AuthProvider()
        return DashboardView(
            viewModel: DashboardViewModel(
                fetchMealTypes: FetchMealTypesUseCase(dataProvider: dataProvider, authProvider: authProvider),
                fetchFoodsConsumedForMonth: FetchFoodsConsumedForMonthUseCase(dataProvider: dataProvider, authProvider: authProvider),
                fetchFoodsConsumedInRange: FetchFoodsConsumedInRangeUseCase(dataProvider: dataProvider, authProvider: authProvider),
                setupDefaultMeals: SetupDefaultMealsUseCase(dataProvider: dataProvider, authProvider: authProvider),
                confirmMealTypesEmpty: ConfirmMealTypesEmptyUseCase(dataProvider: dataProvider, authProvider: authProvider),
                deleteFoodConsumed: DeleteFoodConsumedUseCase(dataProvider: dataProvider, authProvider: authProvider),
                copyFoodsConsumed: CopyFoodsConsumedUseCase(dataProvider: dataProvider, authProvider: authProvider),
                assignFoodMealType: AssignFoodMealTypeUseCase(dataProvider: dataProvider, authProvider: authProvider),
                fetchBodyWeights: FetchBodyWeightsUseCase(dataProvider: dataProvider, authProvider: authProvider),
                fetchAppSettings: FetchAppSettingsUseCase(dataProvider: dataProvider, authProvider: authProvider),
                fetchDailyGoals: FetchDailyGoalsUseCase(dataProvider: dataProvider, authProvider: authProvider),
                saveBodyWeight: SaveBodyWeightUseCase(dataProvider: dataProvider, authProvider: authProvider),
                saveOnboardingState: SaveOnboardingStateUseCase(dataProvider: dataProvider, authProvider: authProvider),
                mergeStatus: mergeStatusReporting,
                versionGate: versionGateStatus,
                authProvider: authProvider,
                signInSpotlightStore: SignInSpotlightStore(),
                reviewPromptStore: ReviewPromptStore(),
                onboardingSuppressionStore: OnboardingSuppressionStore()
            ),
            router: DashboardRouter(
                settingsConfigurator: SettingsConfigurator(maintainerClaimCache: maintainerClaimCache),
                addFoodSheetConfigurator: AddFoodSheetConfigurator(dataProvider: dataProvider, authProvider: authProvider),
                foodConsumedDetailConfigurator: FoodConsumedDetailConfigurator(dataProvider: dataProvider, authProvider: authProvider),
                accountConfigurator: AccountConfigurator(dataProvider: dataProvider, authProvider: authProvider, mergeStatusReporting: mergeStatusReporting),
                bodyWeightHistoryConfigurator: BodyWeightHistoryConfigurator(dataProvider: dataProvider, authProvider: authProvider),
                notificationsConfigurator: NotificationsConfigurator(
                    dataProvider: dataProvider,
                    authProvider: authProvider,
                    maintainerClaimCache: maintainerClaimCache
                ),
                dailyGoalsConfigurator: DailyGoalsConfigurator(dataProvider: dataProvider, authProvider: authProvider),
                onboardingConfigurator: OnboardingConfigurator(dataProvider: dataProvider, authProvider: authProvider)
            )
        )
    }
}
