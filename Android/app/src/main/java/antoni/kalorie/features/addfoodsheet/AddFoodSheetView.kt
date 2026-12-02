package antoni.kalorie.features.addfoodsheet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import antoni.kalorie.R
import antoni.kalorie.components.BadgeButton
import antoni.kalorie.components.BarcodeIcon
import antoni.kalorie.components.BarcodeScannerOverlay
import antoni.kalorie.components.EmptyState
import antoni.kalorie.components.FloatingLabelTextField
import antoni.kalorie.components.FoodItemRow
import antoni.kalorie.components.HintCard
import antoni.kalorie.components.LazySectionStack
import antoni.kalorie.components.LoaderIndicator
import antoni.kalorie.components.PromptAlert
import antoni.kalorie.components.PromptCardAction
import antoni.kalorie.components.SectionCard
import antoni.kalorie.components.SectionCardDivider
import antoni.kalorie.components.SectionGroup
import antoni.kalorie.components.SectionRowMinHeight
import antoni.kalorie.components.SheetSystemBarsAppearance
import antoni.kalorie.components.appSegmentedButtonColors
import antoni.kalorie.components.bottomOnly
import antoni.kalorie.components.excludingBottom
import antoni.kalorie.components.popTransitionSpec
import antoni.kalorie.components.predictivePopTransitionSpec
import antoni.kalorie.components.pushTransitionSpec
import antoni.kalorie.components.rememberScannerAccess
import antoni.kalorie.components.sheetContentWindowInsets
import antoni.kalorie.components.sheetScrollGuard
import antoni.kalorie.components.tintedSurfaceColor
import antoni.kalorie.core.extensions.KeyboardDoneContainer
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemSubmissionStatus
import antoni.kalorie.core.models.MyCreatedMealDomain
import antoni.kalorie.core.models.displayName
import antoni.kalorie.core.utils.AlertItem
import antoni.kalorie.core.utils.isLoading
import antoni.kalorie.features.dashboard.SwipeToDeleteRow
import antoni.kalorie.features.foodquantity.MealActions
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val STATUS_WINDOW_CENTER_FRACTION = 0.48f
private const val STATUS_FREE_AREA_FRACTION = 0.6f
private val STATUS_MIN_GAP = 16.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFoodSheetView(
    viewModel: AddFoodSheetViewModel,
    onDismiss: () -> Unit,
    makeFoodQuantityView: @Composable (
        item: FoodItemDomain,
        isFavourite: Boolean,
        meal: MyCreatedMealDomain?,
        onSaved: () -> Unit,
        onFavouriteChanged: (String, Boolean) -> Unit,
        onMealUpdated: (MyCreatedMealDomain) -> Unit,
        mealActions: MealActions?,
        onBack: () -> Unit,
    ) -> Unit,
    makeMealEditorView: @Composable (
        onSaved: () -> Unit,
        onDismiss: () -> Unit,
        navigationIcon: @Composable () -> Unit,
        header: @Composable () -> Unit,
    ) -> Unit,
    makeEditMealView: @Composable (
        meal: MyCreatedMealDomain,
        onSaved: () -> Unit,
        onDismiss: () -> Unit,
        navigationIcon: @Composable () -> Unit,
    ) -> Unit,
) {
    // MARK: - Properties

    val isPushedToQuantityView by viewModel.isPushedToQuantityView.collectAsState()
    val selectedFoodItem by viewModel.selectedFoodItem.collectAsState()
    val shouldDismiss by viewModel.shouldDismiss.collectAsState()
    val scope = rememberCoroutineScope()
    val isReviewPushed by viewModel.isReviewPushed.collectAsState()
    val state by viewModel.state.collectAsState()
    val alertItem by viewModel.alertItem.collectAsState()
    val isNutritionLabelCameraVisible by viewModel.isNutritionLabelCameraVisible.collectAsState()
    val nutritionLabelCameraHintRes by viewModel.nutritionLabelCameraHintRes.collectAsState()
    val backStack = remember(isPushedToQuantityView, selectedFoodItem, isReviewPushed) {
        buildList<AddFoodSheetDestination> {
            add(AddFoodSheetDestination.Search)
            if (isReviewPushed) add(AddFoodSheetDestination.Review)
            selectedFoodItem?.takeIf { isPushedToQuantityView }?.let { add(AddFoodSheetDestination.FoodQuantity(it)) }
        }
    }

    LaunchedEffect(shouldDismiss) { if (shouldDismiss) onDismiss() }

    LaunchedEffect(isNutritionLabelCameraVisible) { if (!isNutritionLabelCameraVisible) viewModel.onNutritionLabelCameraDismissed() }

    // MARK: - Body

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null,
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = { sheetContentWindowInsets() },
        sheetGesturesEnabled = backStack.size <= 1,
    ) {
        SheetSystemBarsAppearance()
        Box(modifier = Modifier.fillMaxSize().sheetScrollGuard()) {
            NavDisplay(
                backStack = backStack,
                onBack = {
                    when {
                        isPushedToQuantityView -> viewModel.isPushedToQuantityView.value = false
                        isReviewPushed -> viewModel.isReviewPushed.value = false
                        else -> onDismiss()
                    }
                },
                transitionSpec = pushTransitionSpec<AddFoodSheetDestination>(),
                popTransitionSpec = popTransitionSpec<AddFoodSheetDestination>(),
                predictivePopTransitionSpec = predictivePopTransitionSpec<AddFoodSheetDestination>(),
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = { destination ->
                    when (destination) {
                        is AddFoodSheetDestination.Search -> NavEntry(destination) {
                            val mode by viewModel.mode.collectAsState()
                            when (mode) {
                                AddFoodSheetMode.SEARCH -> SearchContent(viewModel = viewModel, onDismiss = onDismiss)
                                AddFoodSheetMode.NEW_ITEM -> NewItemPromptContent(
                                    viewModel = viewModel,
                                    onDismiss = onDismiss,
                                    modePicker = { ModePicker(viewModel) },
                                )
                                AddFoodSheetMode.CREATE_MEAL -> makeMealEditorView(
                                    { scope.launch { viewModel.onMyCreatedMealSaved() } },
                                    onDismiss,
                                    { CloseButton(onDismiss) },
                                    { ModePicker(viewModel) },
                                )
                            }
                        }
                        is AddFoodSheetDestination.Review -> NavEntry(destination) {
                            NewItemReviewContent(viewModel = viewModel, onBack = { viewModel.isReviewPushed.value = false })
                        }
                        is AddFoodSheetDestination.FoodQuantity -> NavEntry(destination) {
                            val meal = viewModel.myCreatedMeal(destination.item)
                            makeFoodQuantityView(
                                destination.item,
                                viewModel.isFavourite(destination.item),
                                meal,
                                viewModel::onFoodConsumedSaved,
                                { id, isFavourite -> viewModel.onFavouriteChanged(id, isFavourite, destination.item) },
                                viewModel::onMyCreatedMealUpdated,
                                meal?.let {
                                    MealActions(
                                        makeEditorView = { onBack ->
                                            makeEditMealView(
                                                it,
                                                { scope.launch { viewModel.onMyCreatedMealSaved() } },
                                                onBack,
                                            ) { BackButton(onBack) }
                                        },
                                        onDelete = { scope.launch { viewModel.onDeleteMealConfirmed(it) } },
                                    )
                                },
                                { viewModel.isPushedToQuantityView.value = false },
                            )
                        }
                    }
                },
            )
            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}, contentAlignment = Alignment.Center) {
                    LoaderIndicator()
                }
            }
        }
    }

    if (isNutritionLabelCameraVisible) {
        Dialog(
            onDismissRequest = { viewModel.isNutritionLabelCameraVisible.value = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
        ) {
            NutritionLabelCameraView(
                hint = nutritionLabelCameraHintRes?.let { stringResource(it) },
                onRecognized = viewModel::onNutritionLabelRecognized,
                onClose = { viewModel.isNutritionLabelCameraVisible.value = false },
            )
        }
    }

    alertItem?.let { alert ->
        PromptAlert(item = alert) { viewModel.alertItem.value = null }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchContent(viewModel: AddFoodSheetViewModel, onDismiss: () -> Unit) {
    // MARK: - Properties

    val searchText by viewModel.searchText.collectAsState()
    val isContributionHintVisible by viewModel.isContributionHintVisible.collectAsState()
    val localFoodItems by viewModel.localFoodItems.collectAsState()
    val favouriteFoods by viewModel.favouriteFoods.collectAsState()
    val favouriteIds by viewModel.favouriteIds.collectAsState()
    val recommendedFoods by viewModel.recommendedFoods.collectAsState()
    val visibleRecommendedFoods = remember(favouriteFoods, favouriteIds, recommendedFoods) { viewModel.visibleRecommendedFoods }
    val scope = rememberCoroutineScope()
    val externalFoodItems by viewModel.externalFoodItems.collectAsState()
    val isExternalSearchLoading by viewModel.isExternalSearchLoading.collectAsState()
    val finishedSearchQuery by viewModel.finishedSearchQuery.collectAsState()
    val failedSearchQuery by viewModel.failedSearchQuery.collectAsState()
    val isScannerVisible by viewModel.isScannerVisible.collectAsState()
    val lastScannedBarcode by viewModel.lastScannedBarcode.collectAsState()
    val isBarcodeSearchLoading by viewModel.isBarcodeSearchLoading.collectAsState()
    val myCreatedMeals by viewModel.myCreatedMeals.collectAsState()
    val mySubmissions by viewModel.mySubmissions.collectAsState()
    val foodFrequency by viewModel.foodFrequency.collectAsState()
    val displayedResults = remember(localFoodItems, favouriteFoods, myCreatedMeals, mySubmissions, foodFrequency, searchText) {
        viewModel.displayedResults
    }
    val hasNoSearchResults = remember(searchText, finishedSearchQuery, displayedResults, externalFoodItems, isExternalSearchLoading) {
        viewModel.hasNoSearchResults
    }
    val hasSearchFailed = remember(searchText, failedSearchQuery, displayedResults, isExternalSearchLoading) {
        viewModel.hasSearchFailed
    }
    val isSearchQueryTooShort = remember(searchText) { viewModel.isSearchQueryTooShort }
    val isStatusLoading = displayedResults.isEmpty() && isExternalSearchLoading
    var containerTop by remember { mutableFloatStateOf(0f) }
    var searchFieldBottom by remember { mutableFloatStateOf(0f) }
    val isSubmissionDeleteConfirmationVisible by viewModel.isSubmissionDeleteConfirmationVisible.collectAsState()
    val isMealDeleteConfirmationVisible by viewModel.isMealDeleteConfirmationVisible.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val scannerAccess = rememberScannerAccess(
        onGranted = viewModel::onScannerButtonTapped,
        onDenied = { viewModel.alertItem.value = AlertItem(titleRes = R.string.addFood_camera_permissionAlert) },
    )

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.onScenePhaseActive(scannerAccess.isAvailable())
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(lastScannedBarcode) {
        if (lastScannedBarcode.isNotEmpty()) viewModel.onBarcodeScanned()
    }

    LaunchedEffect(Unit) { viewModel.onAppear() }

    LaunchedEffect(searchText) { viewModel.onSearchTextChanged() }

    // MARK: - Body

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.addFood_navigationTitle_search)) },
                navigationIcon = {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = null)
                    }
                },
            )
        },
    ) { innerPadding ->
        KeyboardDoneContainer(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding.excludingBottom())
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .onGloballyPositioned {
                    containerTop = it.positionInRoot().y
                },
        ) {
            LazySectionStack(contentPadding = innerPadding.bottomOnly()) {
                item { ModePicker(viewModel) }
                item {
                    SectionCard {
                        FloatingLabelTextField(
                            title = stringResource(R.string.addFood_search_placeholder, stringResource(viewModel.searchExampleRes)),
                            isUnderlineFullWidth = true,
                            text = searchText,
                            onTextChange = { viewModel.searchText.value = it },
                            trailingButton = {
                                BadgeButton(icon = BarcodeIcon, onClick = scannerAccess.open, contentDescription = null)
                            },
                            modifier = Modifier.fillMaxWidth().onGloballyPositioned {
                                searchFieldBottom = it.positionInRoot().y + it.size.height
                            },
                        )
                    }
                }
                if (searchText.isEmpty() && isContributionHintVisible) {
                    item {
                        HintCard(
                            message = stringResource(R.string.addFood_contributionHint_message),
                            actionTitle = stringResource(R.string.addFood_contributionHint_hide),
                            onClick = viewModel::onContributionHintTapped,
                            onAction = viewModel::onContributionHintHidden,
                            color = tintedSurfaceColor(),
                        )
                    }
                }
                if (searchText.isEmpty() && favouriteFoods.isNotEmpty()) {
                    item {
                        SectionGroup(title = stringResource(R.string.addFood_section_favourites)) {
                            SectionCard {
                                favouriteFoods.forEachIndexed { index, item ->
                                    key("favourite-${item.id}") {
                                        FoodItemRow(
                                            item = item,
                                            isFavourite = true,
                                            modifier = Modifier.clickable { scope.launch { viewModel.onSelectFavouriteFood(item) } },
                                        )
                                        if (index < favouriteFoods.lastIndex) SectionCardDivider()
                                    }
                                }
                            }
                        }
                    }
                }
                if (searchText.isEmpty() && visibleRecommendedFoods.isNotEmpty()) {
                    item {
                        SectionGroup(title = stringResource(R.string.addFood_section_recommended)) {
                            SectionCard {
                                visibleRecommendedFoods.forEachIndexed { index, item ->
                                    key("recommended-${item.id}") {
                                        FoodItemRow(
                                            item = item,
                                            isFavourite = false,
                                            modifier = Modifier.clickable { scope.launch { viewModel.onSelectFavouriteFood(item) } },
                                        )
                                        if (index < visibleRecommendedFoods.lastIndex) SectionCardDivider()
                                    }
                                }
                            }
                        }
                    }
                }
                if (searchText.isEmpty() && myCreatedMeals.isNotEmpty()) {
                    item {
                        SectionGroup(title = stringResource(R.string.addFood_section_myCreatedMeals)) {
                            SectionCard {
                                myCreatedMeals.forEachIndexed { index, meal ->
                                    key("meal-${meal.id}") {
                                        SwipeToDeleteRow(onDeleteRequested = { viewModel.onDeleteMealRequested(meal) }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().clickable { viewModel.onSelectFoodItem(meal.asFoodItem()) },
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                FoodItemRow(item = meal.asFoodItem(), isFavourite = false, modifier = Modifier.weight(1f))
                                                Icon(
                                                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(end = 12.dp),
                                                )
                                            }
                                        }
                                        if (index < myCreatedMeals.lastIndex) SectionCardDivider()
                                    }
                                }
                            }
                        }
                    }
                }
                if (searchText.isEmpty() && mySubmissions.isNotEmpty()) {
                    item {
                        SectionGroup(title = stringResource(R.string.addFood_section_mySubmissions)) {
                            SectionCard {
                                mySubmissions.forEachIndexed { index, submission ->
                                    key("submission-${submission.id}") {
                                        SwipeToDeleteRow(onDeleteRequested = { viewModel.onDeleteSubmissionRequested(submission) }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                                            FoodItemRow(
                                                item = submission.item,
                                                isFavourite = false,
                                                submissionStatus = submission.status,
                                                modifier = Modifier.clickable { viewModel.onSelectSubmission(submission) },
                                            )
                                        }
                                        if (index < mySubmissions.lastIndex) SectionCardDivider()
                                    }
                                }
                            }
                        }
                    }
                }
                if (!hasNoSearchResults && !hasSearchFailed && !isStatusLoading && (displayedResults.isNotEmpty() || externalFoodItems.isNotEmpty())) {
                    item {
                        SectionGroup(
                            title = stringResource(
                                if (displayedResults.isNotEmpty()) R.string.addFood_section_searchResults else R.string.addFood_section_externalResults,
                            ),
                        ) {
                            if (displayedResults.isNotEmpty()) {
                                SectionCard {
                                    displayedResults.forEachIndexed { index, item ->
                                        key(item.id) {
                                            FoodItemRow(
                                                item = item,
                                                isFavourite = item.id in favouriteIds,
                                                submissionStatus = viewModel.submissionStatus(item),
                                                modifier = Modifier.clickable {
                                                    if (viewModel.submissionStatus(item) == FoodItemSubmissionStatus.REJECTED) {
                                                        viewModel.onSelectRejectedSubmission(item)
                                                    } else {
                                                        scope.launch { viewModel.onSelectResult(item) }
                                                    }
                                                },
                                            )
                                            if (index < displayedResults.lastIndex) SectionCardDivider()
                                        }
                                    }
                                }
                            } else {
                                SectionCard {
                                    externalFoodItems.forEachIndexed { index, item ->
                                        key(item.id) {
                                            Text(
                                                text = item.displayName,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { viewModel.onSelectFoodItem(item) }
                                                    .heightIn(min = SectionRowMinHeight)
                                                    .wrapContentHeight(Alignment.CenterVertically)
                                                    .padding(horizontal = 16.dp),
                                            )
                                            if (index < externalFoodItems.lastIndex) SectionCardDivider()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (hasNoSearchResults || hasSearchFailed || isStatusLoading) {
                StatusBelowSearchField(
                    searchFieldBottom = (searchFieldBottom - containerTop).coerceAtLeast(0f),
                    windowCenter = LocalWindowInfo.current.containerSize.height * STATUS_WINDOW_CENTER_FRACTION - containerTop,
                ) {
                    if (hasNoSearchResults || hasSearchFailed) {
                        EmptyState(
                            icon = Icons.Outlined.Inbox,
                            title = stringResource(
                                when {
                                    hasSearchFailed -> R.string.addFood_searchFailed
                                    isSearchQueryTooShort -> R.string.addFood_searchTooShort
                                    else -> R.string.addFood_noResults
                                },
                            ),
                        )
                    } else {
                        LoaderIndicator()
                    }
                }
            }
        }
    }

    if (isScannerVisible) {
        Dialog(
            onDismissRequest = { viewModel.isScannerVisible.value = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
        ) {
            BarcodeScannerOverlay(
                onScannedCode = { viewModel.lastScannedBarcode.value = it },
                isSearching = isBarcodeSearchLoading,
            ) {
                viewModel.isScannerVisible.value = false
            }
        }
    }

    if (isSubmissionDeleteConfirmationVisible) {
        PromptAlert(
            icon = Icons.Filled.Delete,
            title = stringResource(R.string.addFood_confirm_withdrawSubmission),
            primary = PromptCardAction(stringResource(R.string.common_button_yes), isDestructive = true) {
                viewModel.isSubmissionDeleteConfirmationVisible.value = false
                scope.launch { viewModel.onDeleteSubmissionConfirmed() }
            },
            secondary = PromptCardAction(stringResource(R.string.common_button_no)) {
                viewModel.isSubmissionDeleteConfirmationVisible.value = false
            },
        )
    }

    if (isMealDeleteConfirmationVisible) {
        PromptAlert(
            icon = Icons.Filled.Delete,
            title = stringResource(R.string.myCreatedMeal_confirm_delete),
            primary = PromptCardAction(stringResource(R.string.common_button_yes), isDestructive = true) {
                viewModel.isMealDeleteConfirmationVisible.value = false
                scope.launch { viewModel.onDeleteMealConfirmed() }
            },
            secondary = PromptCardAction(stringResource(R.string.common_button_no)) {
                viewModel.isMealDeleteConfirmationVisible.value = false
            },
        )
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Filled.Close, contentDescription = null)
    }
}

@Composable
private fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModePicker(viewModel: AddFoodSheetViewModel) {
    val mode by viewModel.mode.collectAsState()
    val modes = AddFoodSheetMode.entries
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        modes.forEachIndexed { index, entry ->
            SegmentedButton(
                selected = mode == entry,
                onClick = { viewModel.onModeSelected(entry) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                colors = appSegmentedButtonColors(),
                icon = {},
            ) {
                Text(
                    stringResource(entry.titleRes),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize),
                )
            }
        }
    }
}

@Composable
private fun StatusBelowSearchField(searchFieldBottom: Float, windowCenter: Float, content: @Composable () -> Unit) {
    val minGap = with(LocalDensity.current) { STATUS_MIN_GAP.roundToPx() }
    Layout(content = content, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
        val placeable = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val lowestTop = constraints.maxHeight - placeable.height
        val highestTop = (searchFieldBottom.roundToInt() + minGap).coerceAtMost(lowestTop)
        val freeTop = searchFieldBottom + minGap
        val freeAreaCenter = freeTop + (constraints.maxHeight - freeTop) * STATUS_FREE_AREA_FRACTION
        val preferredTop = minOf(windowCenter, freeAreaCenter).roundToInt() - placeable.height / 2
        val top = preferredTop.coerceIn(highestTop, lowestTop.coerceAtLeast(highestTop))
        layout(constraints.maxWidth, constraints.maxHeight) {
            placeable.place((constraints.maxWidth - placeable.width) / 2, top)
        }
    }
}
