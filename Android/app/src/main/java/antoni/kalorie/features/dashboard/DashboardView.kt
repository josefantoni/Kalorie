package antoni.kalorie.features.dashboard

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.draganddrop.toAndroidDragEvent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import antoni.kalorie.BuildConfig
import antoni.kalorie.R
import antoni.kalorie.components.ADD_FOOD_BUTTON_EXPANDED_SIZE
import antoni.kalorie.components.ADD_FOOD_BUTTON_RESIZE_MILLIS
import antoni.kalorie.components.AccentPullToRefreshBox
import antoni.kalorie.components.AddFoodButton
import antoni.kalorie.components.AppColors
import antoni.kalorie.components.CopyIcon
import antoni.kalorie.components.FoodConsumedView
import antoni.kalorie.components.LoaderIndicator
import antoni.kalorie.components.PromptAlert
import antoni.kalorie.components.PromptCardAction
import antoni.kalorie.components.RevealingSwipeToDeleteRow
import antoni.kalorie.components.SectionCard
import antoni.kalorie.components.SectionCardDivider
import antoni.kalorie.components.SheetSystemBarsAppearance
import antoni.kalorie.components.SpotlightTargetAction
import antoni.kalorie.components.SpotlightView
import antoni.kalorie.components.excludingBottom
import antoni.kalorie.core.models.FoodConsumedDomain
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.isLoading
import antoni.kalorie.core.utils.isSameDay
import antoni.kalorie.features.onboarding.OnboardingFarewellView
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import kotlin.math.ceil

private val FAB_CLEARANCE = 88.dp
private val AUTOSCROLL_EDGE = 72.dp
private const val AUTOSCROLL_STEP_PX = 12f
private const val UNASSIGNED_SECTION_KEY = "unassigned"
private const val REVIEW_PROMPT_ITEM_KEY = "reviewPrompt"
private const val DRAGGED_FOOD_LABEL = "dragged-food-consumed"

private const val ADD_FOOD_PULSE_INTERVAL_MILLIS = 4000
private const val ADD_FOOD_FIRST_REST_MILLIS = 12000
private const val ADD_FOOD_REPEAT_REST_MILLIS = 20000
private const val ADD_FOOD_ANIMATION_MILLIS = 8400L
private const val PULSE_DURATION_MILLIS = 350
private const val PULSE_SCALE = 1.2f
private const val SPOTLIGHT_FADE_MILLIS = 250
private const val FAREWELL_FADE_MILLIS = 500
private const val FAB_LONG_PRESS_MILLIS = 600L

private fun areAnimationsEnabled(context: Context): Boolean = Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

private enum class SelectedDayKind {
    PAST,
    TODAY,
    FUTURE,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardView(viewModel: DashboardViewModel, router: DashboardRouter) {
    // MARK: - Properties

    val state by viewModel.state.collectAsState()
    val mealTypes by viewModel.mealTypes.collectAsState()
    val foodsConsumed by viewModel.foodsConsumed.collectAsState()
    val selectedDay by viewModel.selectedDay.collectAsState()
    val activeDays by viewModel.activeDaysInMonth.collectAsState()
    val showCalendarSheet by viewModel.showCalendarSheet.collectAsState()
    val notificationBell = router.makeNotificationBellViewModel()
    val isMaintainer by notificationBell.isMaintainer.collectAsState()
    val hasPendingNotifications by notificationBell.hasPendingNotifications.collectAsState()
    val isNotificationsSheetVisible by notificationBell.isSheetVisible.collectAsState()
    val showSettings by viewModel.showSettings.collectAsState()
    val showAccountSheet by viewModel.showAccountSheet.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val hasLoadedSettings by viewModel.hasLoadedSettings.collectAsState()
    val showAddFoodSheet by viewModel.showAddFoodSheet.collectAsState()
    val alertItem by viewModel.alertItem.collectAsState()
    val isDeleteConfirmationVisible by viewModel.isDeleteConfirmationVisible.collectAsState()
    val copyPopoverIndex by viewModel.copyPopoverIndex.collectAsState()
    val groupedFoods = remember(mealTypes, foodsConsumed) { viewModel.groupedFoods }
    val dailyMacros = remember(foodsConsumed) { viewModel.dailyMacros }
    val scope = rememberCoroutineScope()
    val macroPopoverIndex by viewModel.macroPopoverIndex.collectAsState()
    val isSignInSpotlightVisible by viewModel.isSignInSpotlightVisible.collectAsState()
    val isReviewCardVisible by viewModel.isReviewCardVisible.collectAsState()
    val isOnboardingFarewellVisible by viewModel.isOnboardingFarewellVisible.collectAsState()
    val uriHandler = LocalUriHandler.current
    var accountIconBounds by remember { mutableStateOf(Rect.Zero) }
    var isRefreshing by remember { mutableStateOf(false) }
    val fabInteractionSource = remember { MutableInteractionSource() }
    val isFabPressed by fabInteractionSource.collectIsPressedAsState()
    var fabLongPressFired by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var hoveredDropTargets by remember { mutableStateOf(emptySet<String>()) }
    val onDropTargetHover: (String, Boolean) -> Unit = { targetId, isHovered ->
        hoveredDropTargets = if (isHovered) hoveredDropTargets + targetId else hoveredDropTargets - targetId
    }
    var openSwipeRowId by remember { mutableStateOf<String?>(null) }
    val haptic = LocalHapticFeedback.current
    val moveFeedbackTrigger by viewModel.moveFeedbackTrigger.collectAsState()
    val currentFoodsConsumed by rememberUpdatedState(foodsConsumed)
    val isWeightPopoverVisible by viewModel.isWeightPopoverVisible.collectAsState()
    val isGoalInfoVisible by viewModel.isGoalInfoVisible.collectAsState()
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var isAddFoodExpanded by remember { mutableStateOf(false) }
    var isAddFoodAnimationPlaying by remember { mutableStateOf(false) }
    val addFoodPulseScale = remember { Animatable(1f) }
    val isEmptyStateVisible = foodsConsumed.isEmpty() && !state.isLoading
    val isPresentingAnotherScreen = showSettings ||
        showAddFoodSheet ||
        showCalendarSheet ||
        showAccountSheet ||
        isNotificationsSheetVisible ||
        alertItem != null ||
        isDeleteConfirmationVisible ||
        isWeightPopoverVisible ||
        isGoalInfoVisible ||
        viewModel.isWeightHistoryPushed ||
        viewModel.isGoalsScreenPushed ||
        isSignInSpotlightVisible ||
        isOnboardingFarewellVisible
    val isAddFoodSequenceActive = isEmptyStateVisible &&
        lifecycleState.isAtLeast(Lifecycle.State.RESUMED) &&
        !isPresentingAnotherScreen &&
        areAnimationsEnabled(LocalContext.current)

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) openSwipeRowId = null
    }
    LaunchedEffect(isFabPressed) {
        if (isFabPressed && BuildConfig.DEBUG) {
            delay(FAB_LONG_PRESS_MILLIS)
            fabLongPressFired = true
            viewModel.onSignInSpotlightDebugTriggered()
        }
    }
    val initialMoveFeedbackTrigger = remember { moveFeedbackTrigger }
    LaunchedEffect(moveFeedbackTrigger) {
        if (moveFeedbackTrigger != initialMoveFeedbackTrigger) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
    }
    LaunchedEffect(isAddFoodSequenceActive) {
        isAddFoodAnimationPlaying = false
        isAddFoodExpanded = false
        addFoodPulseScale.snapTo(1f)
        if (!isAddFoodSequenceActive) return@LaunchedEffect
        var restMillis = ADD_FOOD_FIRST_REST_MILLIS
        while (true) {
            repeat((restMillis / ADD_FOOD_PULSE_INTERVAL_MILLIS).toInt()) {
                addFoodPulseScale.animateTo(PULSE_SCALE, tween(PULSE_DURATION_MILLIS, easing = FastOutSlowInEasing))
                addFoodPulseScale.animateTo(1f, tween(PULSE_DURATION_MILLIS, easing = FastOutSlowInEasing))
                delay((ADD_FOOD_PULSE_INTERVAL_MILLIS - 2 * PULSE_DURATION_MILLIS).toLong())
            }
            isAddFoodExpanded = true
            delay(ADD_FOOD_BUTTON_RESIZE_MILLIS.toLong())
            isAddFoodAnimationPlaying = true
            delay(ADD_FOOD_ANIMATION_MILLIS)
            isAddFoodAnimationPlaying = false
            isAddFoodExpanded = false
            delay(ADD_FOOD_BUTTON_RESIZE_MILLIS.toLong())
            restMillis = ADD_FOOD_REPEAT_REST_MILLIS
        }
    }
    LaunchedEffect(Unit) { notificationBell.onAppear() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch { notificationBell.onForeground() }
    }
    DayChangeEffect { scope.launch { viewModel.onForeground() } }

    // MARK: - Body

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = if (isOnboardingFarewellVisible) Modifier.clearAndSetSemantics {} else Modifier,
            floatingActionButtonPosition = FabPosition.Center,
            floatingActionButton = {
                if (foodsConsumed.isNotEmpty() || isEmptyStateVisible) {
                    AddFoodButton(
                        isExpanded = isAddFoodExpanded,
                        isAnimationPlaying = isAddFoodAnimationPlaying,
                        onClick = {
                            if (fabLongPressFired) {
                                fabLongPressFired = false
                            } else {
                                viewModel.showAddFoodSheet.value = !viewModel.showAddFoodSheet.value
                            }
                        },
                        interactionSource = fabInteractionSource,
                        modifier = Modifier.graphicsLayer {
                            scaleX = addFoodPulseScale.value
                            scaleY = addFoodPulseScale.value
                        },
                    )
                }
            },
            topBar = {
                TopAppBar(
                    title = {},
                    navigationIcon = {
                        IconButton(
                            onClick = { viewModel.showAccountSheet.value = !viewModel.showAccountSheet.value },
                            modifier = Modifier.onGloballyPositioned { accountIconBounds = it.boundsInWindow() },
                        ) {
                            Icon(
                                Icons.Outlined.AccountCircle,
                                contentDescription = stringResource(R.string.account_navigationTitle),
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = notificationBell::onBellTapped) {
                            BadgedBox(badge = { if (hasPendingNotifications) Badge(containerColor = AppColors.error) }) {
                                Icon(
                                    Icons.Outlined.Notifications,
                                    contentDescription = stringResource(R.string.notifications_bell_accessibility),
                                )
                            }
                        }
                        IconButton(onClick = { viewModel.showSettings.value = !viewModel.showSettings.value }) {
                            Icon(
                                Icons.Outlined.Settings,
                                contentDescription = stringResource(R.string.dashboard_button_settings),
                            )
                        }
                    },
                )
            },
        ) { innerPadding ->
            val bottomInset = innerPadding.calculateBottomPadding()
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding.excludingBottom())) {
                Column(modifier = Modifier.fillMaxSize()) {
                    DayPickerView(
                        selectedDay = selectedDay,
                        onSelectedDayChange = { viewModel.selectedDay.value = it },
                        activeDays = activeDays,
                        onDayChanged = { day -> scope.launch { viewModel.onDayChanged(day) } },
                        onTapSelectedDay = { viewModel.showCalendarSheet.value = true },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    )

                    AccentPullToRefreshBox(
                        isRefreshing = isRefreshing,
                        onRefresh = {
                            scope.launch {
                                isRefreshing = true
                                coroutineScope {
                                    launch { notificationBell.onRefresh() }
                                    viewModel.onRefresh()
                                }
                                isRefreshing = false
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .closeSwipeRowOnTapOutside { openSwipeRowId = null },
                            contentPadding = PaddingValues(top = 8.dp, bottom = FAB_CLEARANCE + bottomInset),
                        ) {
                            if (foodsConsumed.isNotEmpty()) {
                                item {
                                    viewModel.goalHistory.collectAsState().value
                                    viewModel.selectedDay.collectAsState().value
                                    viewModel.hasLoadedSettings.collectAsState().value
                                    viewModel.hasLoadedGoals.collectAsState().value
                                    val isGoalVisible = viewModel.isGoalCircleVisible
                                    MacroSummaryView(
                                        macros = dailyMacros,
                                        goalGrams = if (isGoalVisible) viewModel.selectedGoal?.macroGrams else null,
                                        showsGoalPercent = appSettings.showGoalPercent,
                                        showsGoalBars = appSettings.showGoalBars,
                                        leadingAccessory = { GoalAccessoryView(viewModel = viewModel) },
                                    ) {
                                        WeightAccessoryView(viewModel = viewModel)
                                    }
                                }
                                if (isReviewCardVisible) {
                                    item(key = REVIEW_PROMPT_ITEM_KEY) {
                                        ReviewPromptCard(
                                            onRate = {
                                                viewModel.onReviewRateTapped()
                                                uriHandler.openUri(Constants.Store.PLAY_STORE_URL)
                                            },
                                            onNotNow = viewModel::onReviewNotNowTapped,
                                            modifier = Modifier.animateItem(),
                                        )
                                    }
                                }
                            }
                            groupedFoods.forEachIndexed { index, group ->
                                val sectionKey = group.mealType?.id ?: UNASSIGNED_SECTION_KEY
                                val onDropped: (String) -> Boolean = { id ->
                                    val mealType = group.mealType
                                    val dropped = currentFoodsConsumed.firstOrNull { it.id == id }
                                    if (mealType != null && dropped != null) {
                                        viewModel.onFoodDropped(dropped, mealType)
                                        true
                                    } else {
                                        false
                                    }
                                }
                                item(key = "header-$sectionKey") {
                                    val headerDropTarget = rememberMealDropTarget(
                                        targetId = "header-$sectionKey",
                                        onHoverChange = onDropTargetHover,
                                        onDropped = onDropped,
                                    )
                                    val sectionName = group.mealType?.name ?: stringResource(R.string.dashboard_section_unassignedFoods)
                                    SectionHeader(
                                        modifier = if (group.mealType != null) {
                                            Modifier.dragAndDropTarget(shouldStartDragAndDrop = ::isDraggedFood, target = headerDropTarget)
                                        } else {
                                            Modifier
                                        },
                                        name = sectionName,
                                        foods = group.foods,
                                        isPopoverVisible = macroPopoverIndex == index,
                                        onPopoverRequested = { viewModel.macroPopoverIndex.value = index },
                                        onPopoverDismissed = { viewModel.macroPopoverIndex.value = null },
                                        onCopyRequested = { viewModel.onCopyRequested(group.mealType, index) },
                                        copyView = {
                                            MealSectionCopyView(
                                                viewModel = viewModel,
                                                isVisible = copyPopoverIndex == index,
                                                name = sectionName,
                                                mealType = group.mealType,
                                                foods = group.foods,
                                            )
                                        },
                                    )
                                }
                                item(key = "card-$sectionKey") {
                                    val dropTarget = rememberMealDropTarget(
                                        targetId = "card-$sectionKey",
                                        onHoverChange = onDropTargetHover,
                                        onDropped = onDropped,
                                    )
                                    SectionCard(
                                        modifier = if (group.mealType != null) {
                                            Modifier.dragAndDropTarget(shouldStartDragAndDrop = ::isDraggedFood, target = dropTarget)
                                        } else {
                                            Modifier
                                        },
                                        border = if (group.mealType != null && ("header-$sectionKey" in hoveredDropTargets || "card-$sectionKey" in hoveredDropTargets)) {
                                            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                        } else {
                                            null
                                        },
                                    ) {
                                        group.foods.forEachIndexed { foodIndex, food ->
                                            key(food.id) {
                                                RevealingSwipeToDeleteRow(
                                                    id = food.id,
                                                    openRowId = openSwipeRowId,
                                                    onOpenRowChange = { openSwipeRowId = it },
                                                    onDeleteRequested = { viewModel.onDeleteRequested(food) },
                                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                                ) {
                                                    FoodConsumedView(
                                                        food,
                                                        modifier = Modifier
                                                            .tapBeforeChildren {
                                                                if (openSwipeRowId == null) {
                                                                    viewModel.backStack.add(DashboardDestination.FoodConsumedDetail(food))
                                                                }
                                                            }
                                                            .dragAndDropSource(
                                                                transferData = {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    DragAndDropTransferData(ClipData.newPlainText(DRAGGED_FOOD_LABEL, food.id))
                                                                },
                                                            ),
                                                    )
                                                }
                                                if (foodIndex < group.foods.lastIndex) SectionCardDivider()
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        DragAutoscrollEdge(
                            listState = listState,
                            direction = -1f,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                        DragAutoscrollEdge(
                            listState = listState,
                            direction = 1f,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomInset),
                        )

                        if (isEmptyStateVisible) {
                            EmptyStateView(
                                selectedDay = selectedDay,
                                showsWeight = hasLoadedSettings && appSettings.showBodyWeight,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(bottom = ADD_FOOD_BUTTON_EXPANDED_SIZE + 16.dp + bottomInset),
                            ) {
                                WeightAccessoryView(viewModel = viewModel)
                            }
                        }
                    }
                }

                if (state.isLoading) {
                    Box(
                        modifier = Modifier.fillMaxSize().clickable(enabled = false) {},
                        contentAlignment = Alignment.Center,
                    ) {
                        LoaderIndicator()
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isSignInSpotlightVisible,
            enter = fadeIn(tween(SPOTLIGHT_FADE_MILLIS)),
            exit = fadeOut(tween(SPOTLIGHT_FADE_MILLIS)),
        ) {
            SpotlightView(
                targetBounds = accountIconBounds,
                title = stringResource(R.string.dashboard_signInSpotlight_title),
                message = stringResource(R.string.dashboard_signInSpotlight_message),
                onDismiss = viewModel::onSignInSpotlightDismissed,
                targetAction = SpotlightTargetAction(
                    stringResource(R.string.dashboard_signInSpotlight_actionSignIn),
                    viewModel::onSignInSpotlightSignInTapped,
                ),
            )
        }

        AnimatedVisibility(
            visible = isOnboardingFarewellVisible,
            enter = fadeIn(tween(FAREWELL_FADE_MILLIS)),
            exit = fadeOut(tween(FAREWELL_FADE_MILLIS)),
        ) {
            OnboardingFarewellView(onFinished = viewModel::onOnboardingFarewellFinished)
        }
    }

    if (showCalendarSheet) {
        ModalBottomSheet(
            onDismissRequest = viewModel::onCalendarDismissed,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            contentWindowInsets = { WindowInsets.safeDrawing },
        ) {
            SheetSystemBarsAppearance()
            MonthCalendarView(
                selectedDay = selectedDay,
                activeDays = activeDays,
                onDaySelected = { day -> scope.launch { viewModel.onDaySelected(day) } },
                onMonthChanged = { month -> scope.launch { viewModel.onCalendarMonthChanged(month) } },
            )
        }
    }

    if (showAddFoodSheet) {
        router.makeAddFoodSheetView(
            date = selectedDay,
            mealTypes = mealTypes,
            onDismiss = {
                viewModel.onAddFoodSheetDismissed()
                scope.launch { notificationBell.onDotRefreshNeeded() }
            },
            onFoodSaved = { scope.launch { viewModel.onFoodAdded() } },
        )
    }

    if (showAccountSheet) {
        router.makeAccountView(onDismiss = { viewModel.showAccountSheet.value = false })
    }

    if (isNotificationsSheetVisible) {
        val onNotificationsDismiss = {
            notificationBell.isSheetVisible.value = false
            viewModel.onNotificationsDismissed()
            scope.launch { notificationBell.onSheetDismissed() }
            Unit
        }
        router.makeNotificationsView(
            isMaintainer = isMaintainer,
            onDismiss = onNotificationsDismiss,
            onOpenGoals = {
                viewModel.onNotificationsOpenGoalsRequested()
                onNotificationsDismiss()
            },
        )
    }

    if (showSettings) {
        router.makeSettingsView(
            mealTypes = mealTypes,
            appSettings = appSettings,
            hasLoadedAppSettings = hasLoadedSettings,
            onDismiss = {
                viewModel.onSettingsDismissed()
                scope.launch { notificationBell.onSheetDismissed() }
            },
            onMealTypesChanged = { scope.launch { viewModel.onMealTypesChanged() } },
            onAppSettingsChanged = viewModel::onAppSettingsChanged,
        )
    }

    alertItem?.let { item ->
        PromptAlert(item = item) { viewModel.alertItem.value = null }
    }

    if (isDeleteConfirmationVisible) {
        PromptAlert(
            icon = Icons.Filled.Delete,
            title = stringResource(R.string.dashboard_confirm_deleteFood),
            primary = PromptCardAction(stringResource(R.string.common_button_yes), isDestructive = true) {
                viewModel.isDeleteConfirmationVisible.value = false
                scope.launch { viewModel.onDeleteConfirmed() }
            },
            secondary = PromptCardAction(stringResource(R.string.common_button_no)) {
                viewModel.isDeleteConfirmationVisible.value = false
            },
        )
    }
}

// MARK: - Functions

@Composable
private fun SectionHeader(
    modifier: Modifier = Modifier,
    name: String,
    foods: List<FoodConsumedDomain>,
    isPopoverVisible: Boolean,
    onPopoverRequested: () -> Unit,
    onPopoverDismissed: () -> Unit,
    onCopyRequested: () -> Unit,
    copyView: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
        Row(
            modifier = modifier.fillMaxWidth().padding(start = 32.dp, end = 24.dp, top = 14.dp).height(22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.offset(y = (-7).dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box {
                    IconButton(onClick = onCopyRequested, modifier = Modifier.requiredSize(36.dp)) {
                        Icon(
                            CopyIcon,
                            contentDescription = stringResource(R.string.dashboard_button_copy),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    copyView()
                }
                Box {
                    IconButton(onClick = onPopoverRequested, modifier = Modifier.requiredSize(36.dp)) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = isPopoverVisible, onDismissRequest = onPopoverDismissed, shape = RoundedCornerShape(12.dp)) {
                        MealSectionMacroView(name = name, foods = foods)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToDeleteRow(
    onDeleteRequested: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    isEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val currentOnDeleteRequested by rememberUpdatedState(onDeleteRequested)
    val dismissState = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        gesturesEnabled = isEnabled,
        onDismiss = {
            currentOnDeleteRequested()
            scope.launch { dismissState.reset() }
        },
        backgroundContent = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppColors.error)
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, tint = Color.White)
            }
        },
    ) {
        Surface(modifier = Modifier.fillMaxWidth(), color = containerColor) {
            content()
        }
    }
}

private fun Modifier.closeSwipeRowOnTapOutside(onClose: () -> Unit): Modifier = composed {
    val currentOnClose by rememberUpdatedState(onClose)
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
            if (waitForUpOrCancellation(pass = PointerEventPass.Final) != null) currentOnClose()
        }
    }
}

private fun Modifier.tapBeforeChildren(onTap: () -> Unit): Modifier = composed {
    val currentOnTap by rememberUpdatedState(onTap)
    val interactionSource = remember { MutableInteractionSource() }
    indication(interactionSource, ripple()).semantics(mergeDescendants = true) {
        onClick {
            currentOnTap()
            true
        }
    }.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val press = PressInteraction.Press(down.position)
            interactionSource.tryEmit(press)
            val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
            interactionSource.tryEmit(if (up != null) PressInteraction.Release(press) else PressInteraction.Cancel(press))
            if (
                up != null &&
                up.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis &&
                (up.position - down.position).getDistance() <= viewConfiguration.touchSlop
            ) {
                currentOnTap()
            }
        }
    }
}

private fun isDraggedFood(event: DragAndDropEvent): Boolean = event.toAndroidDragEvent().clipDescription?.label == DRAGGED_FOOD_LABEL

@Composable
private fun rememberMealDropTarget(
    targetId: String,
    onHoverChange: (String, Boolean) -> Unit,
    onDropped: (String) -> Boolean,
): DragAndDropTarget {
    val currentOnHoverChange by rememberUpdatedState(onHoverChange)
    val currentOnDropped by rememberUpdatedState(onDropped)
    return remember(targetId) {
        object : DragAndDropTarget {
            override fun onEntered(event: DragAndDropEvent) = currentOnHoverChange(targetId, true)

            override fun onExited(event: DragAndDropEvent) = currentOnHoverChange(targetId, false)

            override fun onEnded(event: DragAndDropEvent) = currentOnHoverChange(targetId, false)

            override fun onDrop(event: DragAndDropEvent): Boolean {
                currentOnHoverChange(targetId, false)
                val id = event.toAndroidDragEvent().clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
                return id != null && currentOnDropped(id)
            }
        }
    }
}

@Composable
private fun DragAutoscrollEdge(listState: LazyListState, direction: Float, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val target = remember {
        object : DragAndDropTarget {
            private var job: Job? = null

            private fun stop() {
                job?.cancel()
                job = null
            }

            override fun onEntered(event: DragAndDropEvent) {
                stop()
                job = scope.launch {
                    while (isActive) {
                        listState.scrollBy(direction * AUTOSCROLL_STEP_PX)
                        withFrameNanos {}
                    }
                }
            }

            override fun onExited(event: DragAndDropEvent) = stop()

            override fun onEnded(event: DragAndDropEvent) = stop()

            override fun onDrop(event: DragAndDropEvent): Boolean {
                stop()
                return false
            }
        }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(AUTOSCROLL_EDGE)
            .dragAndDropTarget(shouldStartDragAndDrop = ::isDraggedFood, target = target),
    )
}

// A wrapped Text fills the whole available width, which pushes the icon beside it away from the
// text; SwiftUI sizes it to its widest line instead.
@Composable
private fun Modifier.widthOfWidestLine(text: String, style: TextStyle): Modifier {
    val textMeasurer = rememberTextMeasurer()
    return layout { measurable, constraints ->
        val result = textMeasurer.measure(text, style, constraints = Constraints(maxWidth = constraints.maxWidth))
        val width = (0 until result.lineCount)
            .maxOf { result.getLineRight(it) - result.getLineLeft(it) }
            .let { ceil(it).toInt() }
            .coerceAtMost(constraints.maxWidth)
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}

@Composable
private fun EmptyStateView(
    selectedDay: Instant,
    showsWeight: Boolean,
    modifier: Modifier = Modifier,
    weightAccessory: @Composable () -> Unit,
) {
    val now = Instant.now()
    val kind = when {
        selectedDay.isSameDay(now) -> SelectedDayKind.TODAY
        selectedDay < now -> SelectedDayKind.PAST
        else -> SelectedDayKind.FUTURE
    }
    val titleRes = when (kind) {
        SelectedDayKind.TODAY -> R.string.dashboard_empty_title
        SelectedDayKind.PAST -> R.string.dashboard_empty_title_past
        SelectedDayKind.FUTURE -> R.string.dashboard_empty_title_future
    }
    val descriptionRes = when (kind) {
        SelectedDayKind.TODAY -> R.string.dashboard_empty_description
        SelectedDayKind.PAST -> R.string.dashboard_empty_description_past
        SelectedDayKind.FUTURE -> R.string.dashboard_empty_description_future
    }

    val showsWeightHint = kind == SelectedDayKind.TODAY && showsWeight

    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(25.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.AutoMirrored.Outlined.List, contentDescription = null)
            val title = stringResource(titleRes)
            val titleStyle = MaterialTheme.typography.titleLarge
            Text(
                text = title,
                style = titleStyle,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthOfWidestLine(title, titleStyle),
            )
            Spacer(Modifier.width(24.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(descriptionRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (showsWeightHint) {
                    Text(
                        text = stringResource(R.string.dashboard_empty_weigh),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            if (showsWeightHint) {
                weightAccessory()
            }
        }
    }
}

@Composable
private fun DayChangeEffect(onDayChanged: () -> Unit) {
    val context = LocalContext.current
    val currentOnDayChanged by rememberUpdatedState(onDayChanged)

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                currentOnDayChanged()
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_DATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
}
