package antoni.kalorie.features.dailygoals

import android.view.ContextThemeWrapper
import android.widget.NumberPicker
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.viewModelScope
import antoni.kalorie.R
import antoni.kalorie.components.AppColors
import antoni.kalorie.components.BadgeButton
import antoni.kalorie.components.LazySectionStack
import antoni.kalorie.components.NumericRowTextField
import antoni.kalorie.components.PrimaryButton
import antoni.kalorie.components.PrimaryButtonStyle
import antoni.kalorie.components.PromptAlert
import antoni.kalorie.components.PromptCardAction
import antoni.kalorie.components.SectionCard
import antoni.kalorie.components.SectionCardDivider
import antoni.kalorie.components.SectionGroup
import antoni.kalorie.components.SectionRowMinHeight
import antoni.kalorie.components.SpotlightCutoutShape
import antoni.kalorie.components.SpotlightView
import antoni.kalorie.components.SwitchRow
import antoni.kalorie.components.appSegmentedButtonColors
import antoni.kalorie.components.bottomBarInsetsPadding
import antoni.kalorie.components.bottomOnly
import antoni.kalorie.components.excludingBottom
import antoni.kalorie.core.extensions.KeyboardDoneContainer
import antoni.kalorie.core.extensions.formattedGrams
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.GoalActivityLevel
import antoni.kalorie.core.models.GoalLimits
import antoni.kalorie.core.models.GoalMacroMode
import antoni.kalorie.core.models.GoalSex
import antoni.kalorie.core.models.GoalVariant
import antoni.kalorie.core.models.HeightUnit
import antoni.kalorie.features.dashboard.WeightPickerView
import antoni.kalorie.features.onboarding.OnboardingSkipButton
import antoni.kalorie.features.onboarding.OnboardingStepTitle
import antoni.kalorie.textkit.sanitizeDecimalInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat
import kotlin.math.roundToInt

private const val KCAL_SCROLL_DELAY_MILLIS = 350L
private const val MUSCLE_FOCUS_SCROLL_DELAY_MILLIS = 600L
private const val MUSCLE_FOCUS_CENTER_DELAY_MILLIS = 300L
private const val MUSCLE_FOCUS_SPOTLIGHT_DELAY_MILLIS = 500L
private const val MUSCLE_FOCUS_SPOTLIGHT_AUTO_DISMISS_MILLIS = 15_000L
private const val SPOTLIGHT_FADE_MILLIS = 250
private val MUSCLE_FOCUS_CUTOUT_CORNER_RADIUS = 12.dp
private const val COLLAPSED_CHEVRON_ROTATION = 90f
private const val MACRO_STEP_BUTTON_SIZE = 28
private val SLIDER_THUMB_INSET = 14.dp
private val WHEEL_HEIGHT = 160.dp
private const val DEFAULT_PICKER_AGE = 30
private const val DEFAULT_PICKER_HEIGHT_CM = 178
private const val ONBOARDING_STEP_COUNT = 2

sealed interface DailyGoalsPresentation {
    data class Pushed(val onBack: () -> Unit) : DailyGoalsPresentation
    data class OnboardingBodyData(val onContinue: () -> Unit, val onSkip: () -> Unit, val onBack: () -> Unit) : DailyGoalsPresentation
    data class OnboardingGoal(val onSkip: () -> Unit, val onBack: () -> Unit) : DailyGoalsPresentation
}

private val DailyGoalsPresentation.onNavigateBack: () -> Unit
    get() = when (this) {
        is DailyGoalsPresentation.Pushed -> onBack
        is DailyGoalsPresentation.OnboardingBodyData -> onBack
        is DailyGoalsPresentation.OnboardingGoal -> onBack
    }

private val DailyGoalsPresentation.onSkip: (() -> Unit)?
    get() = when (this) {
        is DailyGoalsPresentation.Pushed -> null
        is DailyGoalsPresentation.OnboardingBodyData -> onSkip
        is DailyGoalsPresentation.OnboardingGoal -> onSkip
    }

private val DailyGoalsPresentation.titleRes: Int
    @StringRes get() = when (this) {
        is DailyGoalsPresentation.OnboardingBodyData -> R.string.onboarding_bodyData_navigationTitle
        is DailyGoalsPresentation.Pushed, is DailyGoalsPresentation.OnboardingGoal -> R.string.goals_navigationTitle
    }

private val DailyGoalsPresentation.step: Int?
    get() = when (this) {
        is DailyGoalsPresentation.Pushed -> null
        is DailyGoalsPresentation.OnboardingBodyData -> 1
        is DailyGoalsPresentation.OnboardingGoal -> 2
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyGoalsView(viewModel: DailyGoalsViewModel, presentation: DailyGoalsPresentation) {
    // MARK: - Properties

    val scope = rememberCoroutineScope()
    val didFinish by viewModel.didFinish.collectAsState()
    val alertItem by viewModel.alertItem.collectAsState()
    val isSaveConfirmationVisible by viewModel.isSaveConfirmationVisible.collectAsState()
    val isEndConfirmationVisible by viewModel.isEndConfirmationVisible.collectAsState()
    viewModel.kcalText.collectAsState().value
    viewModel.estimate.collectAsState().value
    val exceededKcalRange = viewModel.kcalRangeExceededByGoal
    val isSaving by viewModel.isSaving.collectAsState()
    val kcalFocusRequestCount by viewModel.kcalFocusRequestCount.collectAsState()
    val kcalFocusRequester = remember { FocusRequester() }
    val kcalBringIntoView = remember { BringIntoViewRequester() }
    val isMuscleFocusSpotlightVisible by viewModel.isMuscleFocusSpotlightVisible.collectAsState()
    val muscleFocusBringIntoView = remember { BringIntoViewRequester() }
    var muscleFocusBounds by remember { mutableStateOf(Rect.Zero) }
    var isMuscleFocusSpotlightReady by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val windowHeightPx = LocalWindowInfo.current.containerSize.height

    LaunchedEffect(Unit) {
        if (!isMuscleFocusSpotlightVisible) return@LaunchedEffect
        delay(MUSCLE_FOCUS_SCROLL_DELAY_MILLIS)
        muscleFocusBringIntoView.bringIntoView()
        delay(MUSCLE_FOCUS_CENTER_DELAY_MILLIS)
        val screenCenterY = windowHeightPx / 2f
        listState.animateScrollBy(muscleFocusBounds.center.y - screenCenterY)
        delay(MUSCLE_FOCUS_SPOTLIGHT_DELAY_MILLIS)
        isMuscleFocusSpotlightReady = true
    }

    LaunchedEffect(Unit) {
        when (presentation) {
            is DailyGoalsPresentation.Pushed -> viewModel.onAppear()
            // Outlives the step: Continue must not cancel the weight prefill.
            is DailyGoalsPresentation.OnboardingBodyData -> viewModel.viewModelScope.launch { viewModel.onAppear() }
            is DailyGoalsPresentation.OnboardingGoal -> Unit
        }
    }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(didFinish) {
        if (didFinish && presentation is DailyGoalsPresentation.Pushed) presentation.onBack()
    }
    var handledKcalFocusRequestCount by rememberSaveable { mutableIntStateOf(kcalFocusRequestCount) }
    LaunchedEffect(kcalFocusRequestCount) {
        if (kcalFocusRequestCount == handledKcalFocusRequestCount) return@LaunchedEffect
        handledKcalFocusRequestCount = kcalFocusRequestCount
        kcalFocusRequester.requestFocus()
        delay(KCAL_SCROLL_DELAY_MILLIS)
        kcalBringIntoView.bringIntoView()
    }

    val pinnedButtonModifier = Modifier.fillMaxWidth().bottomBarInsetsPadding().padding(16.dp)

    // MARK: - Body

    Box {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        val step = presentation.step
                        if (step == null) {
                            Text(stringResource(presentation.titleRes))
                        } else {
                            OnboardingStepTitle(stringResource(presentation.titleRes), step, ONBOARDING_STEP_COUNT)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = presentation.onNavigateBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                        }
                    },
                    actions = {
                        presentation.onSkip?.let { onSkip ->
                            OnboardingSkipButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    onSkip()
                                },
                                enabled = !isSaving,
                            )
                        }
                    },
                )
            },
            bottomBar = {
                when (presentation) {
                    is DailyGoalsPresentation.Pushed -> Unit
                    is DailyGoalsPresentation.OnboardingBodyData -> BodyDataContinueButton(viewModel, presentation.onContinue, pinnedButtonModifier)
                    is DailyGoalsPresentation.OnboardingGoal -> SaveGoalButton(viewModel, pinnedButtonModifier) { scope.launch { viewModel.onSaveTapped() } }
                }
            },
        ) { padding ->
            val isPushed = presentation is DailyGoalsPresentation.Pushed
            val containerPadding = if (isPushed) padding.excludingBottom() else padding
            KeyboardDoneContainer(modifier = Modifier.fillMaxSize().padding(containerPadding).consumeWindowInsets(containerPadding).imePadding()) {
                LazySectionStack(state = listState, contentPadding = if (isPushed) padding.bottomOnly() else PaddingValues()) {
                    if (presentation !is DailyGoalsPresentation.OnboardingGoal) {
                        val isCollapsible = isPushed
                        item { BodyDataSection(viewModel, isCollapsible) }
                        item {
                            ActivitySection(
                                viewModel = viewModel,
                                isCollapsible = isCollapsible,
                                muscleFocusBringIntoView = muscleFocusBringIntoView,
                                onMuscleFocusBoundsChanged = { muscleFocusBounds = it },
                            )
                        }
                    }
                    if (presentation !is DailyGoalsPresentation.OnboardingBodyData) {
                        item { CurrentGoalSection(viewModel, kcalFocusRequester, kcalBringIntoView) }
                        if (exceededKcalRange != null) {
                            item { KcalOutsideRangeSection(viewModel, exceededKcalRange) }
                        }
                    }
                    if (isPushed) {
                        item {
                            SaveGoalButton(viewModel, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                                viewModel.onKcalEditingEnded()
                                viewModel.isSaveConfirmationVisible.value = true
                            }
                        }
                    }
                    if (isPushed && viewModel.hasActiveGoal) {
                        item {
                            PrimaryButton(
                                text = stringResource(R.string.goals_button_end),
                                onClick = { viewModel.isEndConfirmationVisible.value = true },
                                style = PrimaryButtonStyle.DESTRUCTIVE,
                                enabled = !isSaving,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = isMuscleFocusSpotlightVisible && isMuscleFocusSpotlightReady,
            enter = fadeIn(tween(SPOTLIGHT_FADE_MILLIS)),
            exit = fadeOut(tween(SPOTLIGHT_FADE_MILLIS)),
        ) {
            SpotlightView(
                targetBounds = muscleFocusBounds,
                title = stringResource(R.string.goals_muscleFocusSpotlight_title),
                message = stringResource(R.string.goals_muscleFocusSpotlight_message),
                onDismiss = viewModel::onMuscleFocusSpotlightDismissed,
                cutoutShape = SpotlightCutoutShape.RoundedRectangle(MUSCLE_FOCUS_CUTOUT_CORNER_RADIUS),
                autoDismissMillis = MUSCLE_FOCUS_SPOTLIGHT_AUTO_DISMISS_MILLIS,
            )
        }
    }

    alertItem?.let { item ->
        PromptAlert(item = item) { viewModel.alertItem.value = null }
    }

    if (isSaveConfirmationVisible) {
        PromptAlert(
            icon = Icons.Filled.TrackChanges,
            title = stringResource(R.string.goals_save_title),
            message = stringResource(R.string.goals_save_message),
            primary = PromptCardAction(stringResource(R.string.goals_button_save)) {
                viewModel.isSaveConfirmationVisible.value = false
                scope.launch { viewModel.onSaveTapped() }
            },
            onCancel = {
                viewModel.isSaveConfirmationVisible.value = false
            },
        )
    }

    if (isEndConfirmationVisible) {
        PromptAlert(
            icon = Icons.Filled.TrackChanges,
            title = stringResource(R.string.goals_end_title),
            message = stringResource(R.string.goals_end_message),
            primary = PromptCardAction(stringResource(R.string.goals_button_end), isDestructiveSecondary = true) {
                viewModel.isEndConfirmationVisible.value = false
                scope.launch { viewModel.onEndConfirmed() }
            },
            onCancel = {
                viewModel.isEndConfirmationVisible.value = false
            },
        )
    }
}

// MARK: - Sections

@Composable
private fun BodyDataContinueButton(viewModel: DailyGoalsViewModel, onContinue: () -> Unit, modifier: Modifier) {
    viewModel.estimate.collectAsState().value
    PrimaryButton(
        text = stringResource(R.string.onboarding_button_continue),
        onClick = onContinue,
        enabled = viewModel.canContinueFromBodyData,
        modifier = modifier,
    )
}

@Composable
private fun SaveGoalButton(viewModel: DailyGoalsViewModel, modifier: Modifier, onClick: () -> Unit) {
    viewModel.kcalText.collectAsState().value
    viewModel.macroMode.collectAsState().value
    viewModel.proteinText.collectAsState().value
    viewModel.carbsText.collectAsState().value
    viewModel.fatText.collectAsState().value
    viewModel.sex.collectAsState().value
    viewModel.birthYear.collectAsState().value
    viewModel.heightCm.collectAsState().value
    viewModel.weightKilograms.collectAsState().value
    viewModel.activityLevel.collectAsState().value
    viewModel.isMuscleFocused.collectAsState().value
    viewModel.isSaving.collectAsState().value
    viewModel.isKcalOutsideRangeAccepted.collectAsState().value

    PrimaryButton(
        text = stringResource(R.string.goals_button_save),
        onClick = onClick,
        enabled = viewModel.canSave,
        modifier = modifier,
    )
}

@Composable
private fun CurrentGoalSection(viewModel: DailyGoalsViewModel, kcalFocusRequester: FocusRequester, kcalBringIntoView: BringIntoViewRequester) {
    val estimate by viewModel.estimate.collectAsState()
    val macroMode by viewModel.macroMode.collectAsState()
    viewModel.proteinText.collectAsState().value
    viewModel.carbsText.collectAsState().value
    viewModel.fatText.collectAsState().value
    viewModel.kcalText.collectAsState().value
    viewModel.rejectedMacroMode.collectAsState().value
    viewModel.selectedVariantIndex.collectAsState().value
    viewModel.sex.collectAsState().value
    val gramsInPercentMode = viewModel.gramsInPercentMode
    val gramsKcal = viewModel.kcalOfEnteredGramsDifferingFromGoal

    SectionGroup(title = stringResource(R.string.goals_section_current)) {
        SectionCard {
            Block { InfoText(stringResource(R.string.goals_footer_current)) }
            SectionCardDivider()
            val currentEstimate = estimate
            if (currentEstimate != null) {
                Block(verticalSpacing = 12.dp) {
                    ValueRow(stringResource(R.string.goals_estimate_expenditure), kcalString(currentEstimate.expenditure))
                    ValueRow(stringResource(R.string.goals_estimate_bmr), kcalString(currentEstimate.basalRate))
                    BulletCaption(AnnotatedString(stringResource(R.string.goals_estimate_disclaimer)))
                }
                SectionCardDivider()
                Block(verticalSpacing = 10.dp) {
                    VariantSlider(viewModel, currentEstimate.variants)
                    KcalRow(viewModel, kcalFocusRequester, kcalBringIntoView)
                }
                if (viewModel.selectedVariant?.isRaisedToBasalRate == true) {
                    SectionCardDivider()
                    Block { Caption(stringResource(R.string.goals_variant_raised)) }
                }
            } else {
                Block(verticalSpacing = 8.dp) {
                    InfoText(stringResource(R.string.goals_estimate_hint))
                    KcalRow(viewModel, kcalFocusRequester, kcalBringIntoView)
                }
            }
            SectionCardDivider()
            Block(verticalSpacing = 12.dp) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    GoalMacroMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = macroMode == mode,
                            onClick = { viewModel.onMacroModeChanged(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = GoalMacroMode.entries.size),
                            colors = appSegmentedButtonColors(),
                            icon = {},
                        ) {
                            Text(stringResource(if (mode == GoalMacroMode.PERCENT) R.string.goals_macroMode_percent else R.string.goals_macroMode_grams))
                        }
                    }
                }
                MacroRow(
                    title = stringResource(R.string.foodQuantity_macro_protein),
                    text = viewModel.proteinText.collectAsState().value,
                    grams = gramsInPercentMode?.protein,
                    macroMode = macroMode,
                    onTextChange = viewModel::onProteinTextChanged,
                    onStep = { viewModel.onStep(GoalMacro.PROTEIN, it) },
                )
                MacroRow(
                    title = stringResource(R.string.foodQuantity_macro_carbs),
                    text = viewModel.carbsText.collectAsState().value,
                    grams = gramsInPercentMode?.carbs,
                    macroMode = macroMode,
                    onTextChange = viewModel::onCarbsTextChanged,
                    onStep = { viewModel.onStep(GoalMacro.CARBS, it) },
                )
                MacroRow(
                    title = stringResource(R.string.foodQuantity_macro_fat),
                    text = viewModel.fatText.collectAsState().value,
                    grams = gramsInPercentMode?.fat,
                    macroMode = macroMode,
                    onTextChange = viewModel::onFatTextChanged,
                    onStep = { viewModel.onStep(GoalMacro.FAT, it) },
                )
                BulletCaption(
                    editableHintText(stringResource(R.string.goals_editableHint), MaterialTheme.colorScheme.primary),
                    modifier = Modifier.clearAndSetSemantics {},
                )
                if (viewModel.isPercentSumInvalid) {
                    Text(boldMarkedText(stringResource(R.string.goals_error_percentSum)), style = MaterialTheme.typography.bodySmall, color = AppColors.error)
                }
                if (gramsKcal != null) {
                    BulletCaption(
                        AnnotatedString(stringResource(R.string.goals_gramsKcal, NumberFormat.getIntegerInstance().format(gramsKcal.roundToInt()))),
                    )
                }
            }
        }
    }
}

private fun boldMarkedText(text: String): AnnotatedString = buildAnnotatedString {
    text.split("**").forEachIndexed { index, part ->
        if (index % 2 == 1) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) }
        } else {
            append(part)
        }
    }
}

private fun editableHintText(text: String, markerColor: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val marker = text.indexOf('*')
    if (marker >= 0) addStyle(SpanStyle(color = markerColor), marker, marker + 1)
}

@Composable
private fun BodyDataSection(viewModel: DailyGoalsViewModel, isCollapsible: Boolean) {
    val isStoredCollapsed by viewModel.isBodyDataCollapsed.collectAsState()
    val isCollapsed = isCollapsible && isStoredCollapsed
    val sex by viewModel.sex.collectAsState()
    val birthYear by viewModel.birthYear.collectAsState()
    val heightCm by viewModel.heightCm.collectAsState()
    val weightKilograms by viewModel.weightKilograms.collectAsState()
    val unit by viewModel.unit.collectAsState()
    val heightUnit by viewModel.heightUnit.collectAsState()
    val isBirthYearPickerVisible by viewModel.isBirthYearPickerVisible.collectAsState()
    val isHeightPickerVisible by viewModel.isHeightPickerVisible.collectAsState()
    val isWeightPickerVisible by viewModel.isWeightPickerVisible.collectAsState()
    val sexMale = stringResource(R.string.goals_sex_male)
    val sexFemale = stringResource(R.string.goals_sex_female)

    SectionGroup(
        title = stringResource(R.string.goals_section_body),
        trailing = if (isCollapsible && viewModel.isBodyDataRemembered) {
            { CollapseChevron(isCollapsed = isCollapsed, onToggle = viewModel::onBodyDataToggled) }
        } else {
            null
        },
    ) {
        SectionCard {
            if (isCollapsed) {
                val summary = listOfNotNull(
                    sex?.let { if (it == GoalSex.MALE) sexMale else sexFemale },
                    birthYear?.toString(),
                    heightCm?.let { viewModel.heightLabel(it) },
                    weightKilograms?.let { unit.formatted(it) },
                ).joinToString(" · ")
                SummaryRow(summary, onClick = viewModel::onBodyDataToggled)
            } else {
                Block(verticalSpacing = 12.dp) {
                    InfoText(stringResource(R.string.goals_footer_body))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        GoalSex.entries.forEachIndexed { index, value ->
                            SegmentedButton(
                                selected = sex == value,
                                onClick = { viewModel.onSexChanged(value) },
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = GoalSex.entries.size),
                                colors = appSegmentedButtonColors(),
                                icon = {},
                            ) {
                                Text(if (value == GoalSex.MALE) sexMale else sexFemale)
                            }
                        }
                    }
                }
                SectionCardDivider()
                WheelRow(
                    title = stringResource(R.string.goals_field_birthYear),
                    value = birthYear?.toString(),
                    isVisible = isBirthYearPickerVisible,
                    onTap = viewModel::onBirthYearTapped,
                    onDismiss = { viewModel.isBirthYearPickerVisible.value = false },
                ) {
                    val years = remember(viewModel.currentYear) { viewModel.birthYears }
                    WheelPicker(
                        options = years,
                        selection = birthYear ?: (viewModel.currentYear - DEFAULT_PICKER_AGE),
                        label = { it.toString() },
                        onSelect = viewModel::onBirthYearChanged,
                    )
                }
                SectionCardDivider()
                RowWithUnitSwitch(
                    units = HeightUnit.entries,
                    selected = heightUnit,
                    symbol = HeightUnit::symbol,
                    switchLabel = stringResource(R.string.settings_height_unit),
                    onSelect = viewModel::onHeightUnitSelected,
                ) {
                    WheelRow(
                        title = stringResource(R.string.goals_field_height),
                        value = heightCm?.let { heightUnit.label(it) },
                        isVisible = isHeightPickerVisible,
                        onTap = viewModel::onHeightTapped,
                        onDismiss = { viewModel.isHeightPickerVisible.value = false },
                    ) {
                        val heights = remember(heightUnit) { viewModel.heightWheelOptions }
                        WheelPicker(
                            options = heights,
                            selection = viewModel.heightWheelSelection(heightCm ?: DEFAULT_PICKER_HEIGHT_CM),
                            label = { heightUnit.label(it) },
                            onSelect = viewModel::onHeightChanged,
                        )
                    }
                }
                SectionCardDivider()
                RowWithUnitSwitch(
                    units = BodyWeightUnit.entries,
                    selected = unit,
                    symbol = BodyWeightUnit::symbol,
                    switchLabel = stringResource(R.string.settings_bodyWeight_unit),
                    onSelect = viewModel::onUnitSelected,
                ) {
                    WheelRow(
                        title = stringResource(R.string.goals_field_weight),
                        value = weightKilograms?.let { unit.formatted(it) },
                        isVisible = isWeightPickerVisible,
                        onTap = viewModel::onWeightTapped,
                        onDismiss = { viewModel.isWeightPickerVisible.value = false },
                    ) {
                        WeightPickerView(
                            kilograms = weightKilograms ?: antoni.kalorie.core.utils.Constants.BodyWeight.DEFAULT_KILOGRAMS,
                            unit = unit,
                            onKilogramsChange = viewModel::onWeightChanged,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActivitySection(
    viewModel: DailyGoalsViewModel,
    isCollapsible: Boolean,
    muscleFocusBringIntoView: BringIntoViewRequester,
    onMuscleFocusBoundsChanged: (Rect) -> Unit,
) {
    val isStoredCollapsed by viewModel.isActivityCollapsed.collectAsState()
    val isCollapsed = isCollapsible && isStoredCollapsed
    val activityLevel by viewModel.activityLevel.collectAsState()
    val isMuscleFocused by viewModel.isMuscleFocused.collectAsState()
    val levels = GoalActivityLevel.entries

    SectionGroup(
        title = stringResource(R.string.goals_section_activity),
        trailing = if (isCollapsible && viewModel.isActivityRemembered) {
            { CollapseChevron(isCollapsed = isCollapsed, onToggle = viewModel::onActivityToggled) }
        } else {
            null
        },
    ) {
        SectionCard {
            if (isCollapsed) {
                SummaryRow(activityLevel?.let { stringResource(it.titleRes) } ?: "—", onClick = viewModel::onActivityToggled)
            } else {
                Block(verticalSpacing = 4.dp) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Caption(stringResource(R.string.goals_activity_scaleLow))
                        Caption(stringResource(R.string.goals_activity_scaleHigh))
                    }
                    Slider(
                        value = levels.indexOf(activityLevel ?: GoalActivityLevel.LIGHT).coerceAtLeast(0).toFloat(),
                        onValueChange = { value -> levels.getOrNull(value.roundToInt())?.let(viewModel::onActivityLevelChanged) },
                        valueRange = 0f..(levels.size - 1).toFloat(),
                        steps = levels.size - 2,
                    )
                    activityLevel?.let { level ->
                        Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(level.titleRes), style = MaterialTheme.typography.titleMedium)
                            Caption(stringResource(level.detailRes))
                        }
                    }
                }
                SwitchRow(
                    title = stringResource(R.string.goals_muscleFocus),
                    isChecked = isMuscleFocused,
                    titleStyle = MaterialTheme.typography.bodySmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                    onCheckedChange = viewModel::onMuscleFocusChanged,
                    modifier = Modifier
                        .bringIntoViewRequester(muscleFocusBringIntoView)
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                        .onGloballyPositioned { onMuscleFocusBoundsChanged(it.boundsInWindow()) },
                )
            }
        }
    }
}

// MARK: - Rows

@Composable
private fun VariantSlider(viewModel: DailyGoalsViewModel, variants: List<GoalVariant>) {
    viewModel.selectedVariantIndex.collectAsState().value
    viewModel.kcalText.collectAsState().value
    viewModel.estimate.collectAsState().value
    val matchingIndex = viewModel.matchingVariantIndex
    val maintainTitle = stringResource(R.string.goals_variant_maintain)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SliderLabels(inset = SLIDER_THUMB_INSET) {
            variants.forEachIndexed { index, variant ->
                Text(
                    text = variant.shortTitle(maintainTitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (matchingIndex == index) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val position = viewModel.variantSliderPosition.toFloat()
        Slider(
            value = position,
            onValueChange = { viewModel.onVariantSliderMoved(it.roundToInt()) },
            modifier = Modifier.semantics {
                setProgress { target ->
                    viewModel.onVariantStep(if (target > position) 1 else -1)
                    true
                }
            },
            onValueChangeFinished = viewModel::onVariantSliderReleased,
            valueRange = 0f..(variants.size - 1).toFloat(),
        )
    }
}

@Composable
private fun KcalRow(viewModel: DailyGoalsViewModel, focusRequester: FocusRequester, bringIntoView: BringIntoViewRequester) {
    val kcalText by viewModel.kcalText.collectAsState()
    viewModel.rejectedMacroMode.collectAsState().value
    val hint = viewModel.macroModeHint

    Column(modifier = Modifier.bringIntoViewRequester(bringIntoView), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.goals_field_newKcal), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            NumericRowTextField(
                value = kcalText,
                onValueChange = { viewModel.onKcalTextChanged(sanitizeDecimalInput(it)) },
                placeholder = viewModel.kcalPlaceholder,
                modifier = Modifier
                    .width(120.dp)
                    .focusRequester(focusRequester)
                    .onFocusChanged { if (!it.isFocused) viewModel.onKcalEditingEnded() },
                isMarkedEditable = true,
                suffix = {
                    Text(stringResource(R.string.common_unit_kcal), color = MaterialTheme.colorScheme.onSurfaceVariant)
                },
            )
        }
        if (hint != null) {
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = AppColors.error)
        }
    }
}

@Composable
private fun KcalOutsideRangeSection(viewModel: DailyGoalsViewModel, range: IntRange) {
    val isAccepted by viewModel.isKcalOutsideRangeAccepted.collectAsState()
    val numbers = NumberFormat.getIntegerInstance()

    SectionCard(color = AppColors.warning) {
        CompositionLocalProvider(LocalContentColor provides Color.Black) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.goals_error_kcalOutsideVariants, numbers.format(range.first), numbers.format(range.last)),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(stringResource(R.string.goals_kcalOutsideVariants_advice), style = MaterialTheme.typography.bodySmall)
                HorizontalDivider(color = Color.Black.copy(alpha = 0.2f))
                SwitchRow(
                    title = stringResource(R.string.goals_kcalOutsideVariants_accept),
                    isChecked = isAccepted,
                    titleStyle = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    onCheckedChange = { viewModel.onKcalOutsideRangeAcceptanceToggled() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color.Black,
                        checkedBorderColor = Color.Black,
                        uncheckedThumbColor = Color.Black,
                        uncheckedTrackColor = Color.Transparent,
                        uncheckedBorderColor = Color.Black,
                    ),
                )
            }
        }
    }
}

@Composable
private fun MacroRow(
    title: String,
    text: String,
    grams: Double?,
    macroMode: GoalMacroMode,
    onTextChange: (String) -> Unit,
    onStep: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (grams != null) {
            Text(grams.formattedGrams(fractionDigits = 0), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BadgeButton(
            icon = Icons.Filled.Remove,
            onClick = { onStep(-1) },
            contentDescription = null,
            size = MACRO_STEP_BUTTON_SIZE.dp,
        )
        NumericRowTextField(
            value = text,
            onValueChange = { onTextChange(sanitizeDecimalInput(it)) },
            modifier = Modifier.width(64.dp),
            textAlign = TextAlign.Center,
            isMarkedEditable = true,
        )
        BadgeButton(
            icon = Icons.Filled.Add,
            onClick = { onStep(1) },
            contentDescription = null,
            size = MACRO_STEP_BUTTON_SIZE.dp,
        )
        Text(
            text = if (macroMode == GoalMacroMode.PERCENT) "%" else stringResource(R.string.common_unit_grams),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(18.dp),
        )
    }
}

@Composable
private fun <T> RowWithUnitSwitch(
    units: List<T>,
    selected: T,
    symbol: (T) -> String,
    switchLabel: String,
    onSelect: (T) -> Unit,
    row: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        row()
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).semantics { contentDescription = switchLabel },
        ) {
            units.forEachIndexed { index, unit ->
                SegmentedButton(
                    selected = selected == unit,
                    onClick = { onSelect(unit) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = units.size),
                    colors = appSegmentedButtonColors(),
                    icon = {},
                ) {
                    Text(symbol(unit))
                }
            }
        }
    }
}

@Composable
private fun WheelRow(
    title: String,
    value: String?,
    isVisible: Boolean,
    onTap: () -> Unit,
    onDismiss: () -> Unit,
    picker: @Composable () -> Unit,
) {
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onTap)
                .padding(horizontal = 16.dp)
                .height(SectionRowMinHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(value ?: "—", color = MaterialTheme.colorScheme.primary)
            Icon(
                Icons.Filled.UnfoldMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 4.dp).size(18.dp),
            )
        }
        DropdownMenu(expanded = isVisible, onDismissRequest = onDismiss, shape = RoundedCornerShape(12.dp)) {
            Box(modifier = Modifier.width(280.dp).padding(16.dp), contentAlignment = Alignment.Center) { picker() }
        }
    }
}

@Composable
private fun WheelPicker(options: List<Int>, selection: Int, label: (Int) -> String, onSelect: (Int) -> Unit) {
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val isDark = isSystemInDarkTheme()
    val labels = remember(options) { options.map(label).toTypedArray() }
    val currentOnSelect by androidx.compose.runtime.rememberUpdatedState(onSelect)
    key(isDark) {
        AndroidView(
            modifier = Modifier.width(120.dp).height(WHEEL_HEIGHT),
            factory = { context ->
                NumberPicker(ContextThemeWrapper(context, R.style.WeightPickerTheme)).apply {
                    minValue = 0
                    maxValue = options.lastIndex
                    displayedValues = labels
                    wrapSelectorWheel = false
                    setOnValueChangedListener { _, _, newIndex -> options.getOrNull(newIndex)?.let(currentOnSelect) }
                }
            },
            update = { picker ->
                picker.value = options.indexOf(selection).coerceAtLeast(0)
                picker.textColor = textColor
            },
        )
    }
}

// MARK: - Building blocks

@Composable
private fun CollapseChevron(isCollapsed: Boolean, onToggle: () -> Unit) {
    val rotation by animateFloatAsState(targetValue = if (isCollapsed) COLLAPSED_CHEVRON_ROTATION else 0f, label = "goalsChevron")
    BadgeButton(
        icon = Icons.Filled.KeyboardArrowDown,
        onClick = onToggle,
        contentDescription = null,
        modifier = Modifier.rotate(rotation),
        size = MACRO_STEP_BUTTON_SIZE.dp,
    )
}

@Composable
private fun SummaryRow(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
    )
}

@Composable
private fun Block(verticalSpacing: androidx.compose.ui.unit.Dp = 0.dp, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(verticalSpacing)) {
        content()
    }
}

@Composable
private fun InfoText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun BulletCaption(text: AnnotatedString, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        Box(modifier = Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ValueRow(title: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
    }
}

@Composable
private fun SliderLabels(inset: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val height = placeables.maxOfOrNull { it.height } ?: 0
        val width = constraints.maxWidth
        val insetPx = inset.roundToPx()
        val lastIndex = maxOf(placeables.size - 1, 1)
        val travel = width - 2 * insetPx
        layout(width, height) {
            placeables.forEachIndexed { index, placeable ->
                val thumbCenter = insetPx + index * travel / lastIndex
                val x = (thumbCenter - placeable.width / 2).coerceIn(0, maxOf(width - placeable.width, 0))
                placeable.place(x, (height - placeable.height) / 2)
            }
        }
    }
}

@Composable
private fun kcalString(kcal: Int): String = "${NumberFormat.getIntegerInstance().format(kcal)} ${stringResource(R.string.common_unit_kcal)}"

private fun GoalVariant.shortTitle(maintainTitle: String): String = when {
    percentChange > 0 -> "+$percentChange %"
    percentChange < 0 -> "$percentChange %"
    else -> maintainTitle
}

private val GoalActivityLevel.titleRes: Int
    @StringRes get() = when (this) {
        GoalActivityLevel.SEDENTARY -> R.string.goals_activity_sedentary
        GoalActivityLevel.LIGHT -> R.string.goals_activity_light
        GoalActivityLevel.MODERATE -> R.string.goals_activity_moderate
        GoalActivityLevel.HIGH -> R.string.goals_activity_high
        GoalActivityLevel.VERY_HIGH -> R.string.goals_activity_veryHigh
    }

private val GoalActivityLevel.detailRes: Int
    @StringRes get() = when (this) {
        GoalActivityLevel.SEDENTARY -> R.string.goals_activity_sedentary_detail
        GoalActivityLevel.LIGHT -> R.string.goals_activity_light_detail
        GoalActivityLevel.MODERATE -> R.string.goals_activity_moderate_detail
        GoalActivityLevel.HIGH -> R.string.goals_activity_high_detail
        GoalActivityLevel.VERY_HIGH -> R.string.goals_activity_veryHigh_detail
    }
