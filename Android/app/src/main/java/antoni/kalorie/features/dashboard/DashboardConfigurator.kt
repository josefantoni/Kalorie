package antoni.kalorie.features.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import antoni.kalorie.R
import antoni.kalorie.application.VersionGateStatus
import antoni.kalorie.components.LoaderIndicator
import antoni.kalorie.components.popTransitionSpec
import antoni.kalorie.components.predictivePopTransitionSpec
import antoni.kalorie.components.pushTransitionSpec
import antoni.kalorie.core.auth.AuthProvider
import antoni.kalorie.core.auth.MergeStatusReporting
import antoni.kalorie.core.networking.FirestoreDataProvider
import antoni.kalorie.core.usecases.AssignFoodMealTypeUseCase
import antoni.kalorie.core.usecases.ConfirmMealTypesEmptyUseCase
import antoni.kalorie.core.usecases.CopyFoodsConsumedUseCase
import antoni.kalorie.core.usecases.DeleteFoodConsumedUseCase
import antoni.kalorie.core.usecases.FetchAppSettingsUseCase
import antoni.kalorie.core.usecases.FetchBodyWeightsUseCase
import antoni.kalorie.core.usecases.FetchDailyGoalsUseCase
import antoni.kalorie.core.usecases.FetchFoodsConsumedForMonthUseCase
import antoni.kalorie.core.usecases.FetchFoodsConsumedInRangeUseCase
import antoni.kalorie.core.usecases.FetchMealTypesUseCase
import antoni.kalorie.core.usecases.MaintainerClaimCache
import antoni.kalorie.core.usecases.SaveBodyWeightUseCase
import antoni.kalorie.core.usecases.SaveOnboardingStateUseCase
import antoni.kalorie.core.usecases.SetupDefaultMealsUseCase
import antoni.kalorie.core.utils.ContextStringProvider
import antoni.kalorie.features.account.AccountConfigurator
import antoni.kalorie.features.addfoodsheet.AddFoodSheetConfigurator
import antoni.kalorie.features.dailygoals.DailyGoalsConfigurator
import antoni.kalorie.features.notifications.NotificationsConfigurator
import antoni.kalorie.features.onboarding.OnboardingConfigurator
import antoni.kalorie.features.onboarding.OnboardingSuppressionStore
import antoni.kalorie.features.settings.SettingsConfigurator
import kotlinx.coroutines.launch
import java.io.File

private const val ADD_FOOD_PHOTO_FOLDER = "foodFormDraft"

@Composable
private fun DashboardLaunchLoadingView() {
    val description = stringResource(R.string.onboarding_a11y_loading)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        LoaderIndicator()
    }
}

class DashboardConfigurator(private val maintainerClaimCache: MaintainerClaimCache) {

    // MARK: - Functions

    @Composable
    fun createView(userId: String?, mergeStatusReporting: MergeStatusReporting, versionGateStatus: VersionGateStatus) {
        val languageTag = LocalConfiguration.current.locales[0].toLanguageTag()
        val dataProvider = remember { FirestoreDataProvider() }
        val authProvider = remember { AuthProvider() }
        val context = LocalContext.current.applicationContext
        val stringProvider = remember { ContextStringProvider(context) }
        val signInSpotlightStore = remember { SignInSpotlightStore(context) }
        val reviewPromptStore = remember { ReviewPromptStore(context) }
        val onboardingSuppressionStore = remember { OnboardingSuppressionStore(context) }
        val viewModel = viewModel(key = "$userId/$languageTag") {
            val savedStateHandle = createSavedStateHandle()
            DashboardViewModel(
                fetchMealTypes = FetchMealTypesUseCase(dataProvider, authProvider, stringProvider),
                fetchFoodsConsumedForMonth = FetchFoodsConsumedForMonthUseCase(dataProvider, authProvider),
                fetchFoodsConsumedInRange = FetchFoodsConsumedInRangeUseCase(dataProvider, authProvider),
                setupDefaultMeals = SetupDefaultMealsUseCase(dataProvider, authProvider, stringProvider),
                confirmMealTypesEmpty = ConfirmMealTypesEmptyUseCase(dataProvider, authProvider),
                deleteFoodConsumed = DeleteFoodConsumedUseCase(dataProvider, authProvider),
                copyFoodsConsumed = CopyFoodsConsumedUseCase(dataProvider, authProvider),
                assignFoodMealType = AssignFoodMealTypeUseCase(dataProvider, authProvider),
                fetchBodyWeights = FetchBodyWeightsUseCase(dataProvider, authProvider),
                fetchAppSettings = FetchAppSettingsUseCase(dataProvider, authProvider),
                fetchDailyGoals = FetchDailyGoalsUseCase(dataProvider, authProvider),
                saveBodyWeight = SaveBodyWeightUseCase(dataProvider, authProvider),
                saveOnboardingState = SaveOnboardingStateUseCase(dataProvider, authProvider),
                mergeStatus = mergeStatusReporting,
                versionGate = versionGateStatus,
                authProvider = authProvider,
                signInSpotlightStore = signInSpotlightStore,
                reviewPromptStore = reviewPromptStore,
                onboardingSuppressionStore = onboardingSuppressionStore,
                savedStateHandle = savedStateHandle,
                addFoodPhotoDirectory = File(context.noBackupFilesDir, ADD_FOOD_PHOTO_FOLDER),
            )
        }
        val router = remember(dataProvider, authProvider, mergeStatusReporting, userId, viewModel) {
            DashboardRouter(
                userId = userId,
                accountConfigurator = AccountConfigurator(dataProvider, authProvider, mergeStatusReporting),
                settingsConfigurator = SettingsConfigurator(dataProvider, authProvider, maintainerClaimCache),
                addFoodSheetConfigurator = AddFoodSheetConfigurator(dataProvider, authProvider, viewModel.addFoodDraftStore),
                foodConsumedDetailConfigurator = FoodConsumedDetailConfigurator(dataProvider, authProvider),
                bodyWeightHistoryConfigurator = BodyWeightHistoryConfigurator(dataProvider, authProvider),
                notificationsConfigurator = NotificationsConfigurator(dataProvider, authProvider, maintainerClaimCache),
                dailyGoalsConfigurator = DailyGoalsConfigurator(dataProvider, authProvider),
                onboardingConfigurator = OnboardingConfigurator(dataProvider, authProvider),
            )
        }
        val scope = rememberCoroutineScope()
        val mealTypes by viewModel.mealTypes.collectAsState()
        NavDisplay(
            backStack = viewModel.backStack,
            onBack = { viewModel.backStack.removeLastOrNull() },
            transitionSpec = pushTransitionSpec<DashboardDestination>(),
            popTransitionSpec = popTransitionSpec<DashboardDestination>(),
            predictivePopTransitionSpec = predictivePopTransitionSpec<DashboardDestination>(),
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = { destination ->
                when (destination) {
                    is DashboardDestination.Dashboard -> NavEntry(destination) {
                        val launchState by viewModel.launchState.collectAsState()
                        LaunchedEffect(viewModel) { viewModel.onAppear() }
                        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                            scope.launch { viewModel.onForeground() }
                        }
                        when (val current = launchState) {
                            DashboardLaunchState.Deciding -> DashboardLaunchLoadingView()
                            is DashboardLaunchState.Onboarding -> router.makeOnboardingView(
                                context = current.context,
                                key = "onboarding/${System.identityHashCode(viewModel)}",
                                onGoalsChanged = { history -> viewModel.viewModelScope.launch { viewModel.onGoalsChanged(history) } },
                                onFinished = viewModel::onOnboardingFinished,
                            )
                            DashboardLaunchState.Dashboard -> DashboardView(viewModel = viewModel, router = router)
                        }
                    }
                    is DashboardDestination.BodyWeightHistory -> NavEntry(destination) {
                        val appSettings by viewModel.appSettings.collectAsState()
                        val selectedDay by viewModel.selectedDay.collectAsState()
                        router.makeBodyWeightHistoryView(
                            unit = appSettings.bodyWeightUnit,
                            selectedDay = selectedDay,
                            onBack = { viewModel.backStack.remove(destination) },
                            onChanged = { scope.launch { viewModel.onWeightsChanged() } },
                        )
                    }
                    is DashboardDestination.DailyGoals -> NavEntry(destination) {
                        val appSettings by viewModel.appSettings.collectAsState()
                        val goalHistory by viewModel.goalHistory.collectAsState()
                        router.makeDailyGoalsView(
                            history = goalHistory,
                            appSettings = appSettings,
                            highlightsMuscleFocus = destination.highlightsMuscleFocus,
                            onBack = { viewModel.backStack.remove(destination) },
                            onUnitChanged = viewModel::onBodyWeightUnitChanged,
                            onHeightUnitChanged = viewModel::onHeightUnitChanged,
                            onChanged = { history -> scope.launch { viewModel.onGoalsChanged(history) } },
                        )
                    }
                    is DashboardDestination.FoodConsumedDetail -> NavEntry(destination) {
                        router.makeFoodConsumedDetailView(
                            food = destination.food,
                            mealTypes = mealTypes,
                            onBack = { viewModel.backStack.remove(destination) },
                            onFoodUpdated = { scope.launch { viewModel.onFoodConsumedUpdated() } },
                        )
                    }
                }
            },
        )
    }
}
