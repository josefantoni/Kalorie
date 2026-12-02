package antoni.kalorie.features.dailygoals

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import antoni.kalorie.R
import antoni.kalorie.core.models.BodyWeightDayKey
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.DailyGoalDomain
import antoni.kalorie.core.models.DailyGoalHistory
import antoni.kalorie.core.models.GoalActivityLevel
import antoni.kalorie.core.models.GoalEstimate
import antoni.kalorie.core.models.GoalLimits
import antoni.kalorie.core.models.GoalMacroGrams
import antoni.kalorie.core.models.GoalMacroMode
import antoni.kalorie.core.models.GoalSex
import antoni.kalorie.core.models.GoalVariant
import antoni.kalorie.core.models.HeightUnit
import antoni.kalorie.core.usecases.FetchBodyWeightsUseCaseProtocol
import antoni.kalorie.core.usecases.SaveBodyWeightUnitUseCaseProtocol
import antoni.kalorie.core.usecases.SaveBodyWeightUseCaseProtocol
import antoni.kalorie.core.usecases.SaveDailyGoalUseCase
import antoni.kalorie.core.usecases.SaveDailyGoalUseCaseProtocol
import antoni.kalorie.core.usecases.SaveHeightUnitUseCaseProtocol
import antoni.kalorie.core.utils.AlertItem
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.Log
import antoni.kalorie.macrokit.energyShares
import antoni.kalorie.macrokit.gramsFromKcal
import antoni.kalorie.macrokit.gramsKcalDiffersFromGoal
import antoni.kalorie.macrokit.isLosingGoal
import antoni.kalorie.macrokit.referenceKcal
import antoni.kalorie.macrokit.roundedToHundred
import antoni.kalorie.macrokit.suggestedSplit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

enum class GoalMacro {
    PROTEIN,
    CARBS,
    FAT,
}

class DailyGoalsViewModel(
    history: DailyGoalHistory,
    unit: BodyWeightUnit,
    heightUnit: HeightUnit,
    private val fetchBodyWeights: FetchBodyWeightsUseCaseProtocol,
    private val saveDailyGoal: SaveDailyGoalUseCaseProtocol,
    private val saveBodyWeight: SaveBodyWeightUseCaseProtocol,
    private val saveBodyWeightUnit: SaveBodyWeightUnitUseCaseProtocol,
    private val saveHeightUnit: SaveHeightUnitUseCaseProtocol,
    private val alwaysLogsWeight: Boolean = false,
    highlightsMuscleFocus: Boolean = false,
    private val now: () -> Instant = { Instant.now() },
    private val onUnitChanged: (BodyWeightUnit) -> Unit = {},
    private val onHeightUnitChanged: (HeightUnit) -> Unit = {},
    private val onChanged: (DailyGoalHistory) -> Unit,
) : ViewModel() {

    // MARK: - Properties

    private val _unit = MutableStateFlow(unit)
    val unit: StateFlow<BodyWeightUnit> = _unit
    private val _heightUnit = MutableStateFlow(heightUnit)
    val heightUnit: StateFlow<HeightUnit> = _heightUnit
    private val _kcalText = MutableStateFlow("")
    val kcalText: StateFlow<String> = _kcalText
    private val _macroMode = MutableStateFlow(GoalMacroMode.PERCENT)
    val macroMode: StateFlow<GoalMacroMode> = _macroMode
    private val _proteinText = MutableStateFlow("")
    val proteinText: StateFlow<String> = _proteinText
    private val _carbsText = MutableStateFlow("")
    val carbsText: StateFlow<String> = _carbsText
    private val _fatText = MutableStateFlow("")
    val fatText: StateFlow<String> = _fatText
    private val _sex = MutableStateFlow<GoalSex?>(null)
    val sex: StateFlow<GoalSex?> = _sex
    private val _birthYear = MutableStateFlow<Int?>(null)
    val birthYear: StateFlow<Int?> = _birthYear
    private val _heightCm = MutableStateFlow<Int?>(null)
    val heightCm: StateFlow<Int?> = _heightCm
    private val _weightKilograms = MutableStateFlow<Double?>(null)
    val weightKilograms: StateFlow<Double?> = _weightKilograms
    private val _activityLevel = MutableStateFlow<GoalActivityLevel?>(null)
    val activityLevel: StateFlow<GoalActivityLevel?> = _activityLevel
    private val _isMuscleFocused = MutableStateFlow(false)
    val isMuscleFocused: StateFlow<Boolean> = _isMuscleFocused
    private val _selectedVariantIndex = MutableStateFlow(GoalEstimate.percentChanges.indexOf(0).coerceAtLeast(0).toDouble())
    val selectedVariantIndex: StateFlow<Double> = _selectedVariantIndex
    private val _estimate = MutableStateFlow<GoalEstimate?>(null)
    val estimate: StateFlow<GoalEstimate?> = _estimate
    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving
    private val _isKcalOutsideRangeAccepted = MutableStateFlow(false)
    val isKcalOutsideRangeAccepted: StateFlow<Boolean> = _isKcalOutsideRangeAccepted
    private val _didFinish = MutableStateFlow(false)
    val didFinish: StateFlow<Boolean> = _didFinish
    private val _rejectedMacroMode = MutableStateFlow<GoalMacroMode?>(null)
    val rejectedMacroMode: StateFlow<GoalMacroMode?> = _rejectedMacroMode
    private val _kcalFocusRequestCount = MutableStateFlow(0)
    val kcalFocusRequestCount: StateFlow<Int> = _kcalFocusRequestCount
    private val _isBodyDataCollapsed = MutableStateFlow(false)
    val isBodyDataCollapsed: StateFlow<Boolean> = _isBodyDataCollapsed
    private val _isActivityCollapsed = MutableStateFlow(false)
    val isActivityCollapsed: StateFlow<Boolean> = _isActivityCollapsed
    private val _isMuscleFocusSpotlightVisible = MutableStateFlow(highlightsMuscleFocus)
    val isMuscleFocusSpotlightVisible: StateFlow<Boolean> = _isMuscleFocusSpotlightVisible
    val isWeightPickerVisible = MutableStateFlow(false)
    val isBirthYearPickerVisible = MutableStateFlow(false)
    val isHeightPickerVisible = MutableStateFlow(false)
    val isSaveConfirmationVisible = MutableStateFlow(false)
    val isEndConfirmationVisible = MutableStateFlow(false)
    val alertItem = MutableStateFlow<AlertItem?>(null)

    val hasActiveGoal: Boolean
    val isBodyDataRemembered: Boolean
    val isActivityRemembered: Boolean

    private var rejectedMacroModeBlock: MacroModeSwitchBlock? = null
    private var gramsSplitAnchor: List<Double>? = null
    private var initialInputs: Inputs? = null
    private var isConvertingMacros = false
    private var hasPendingKcalRescale = false
    private var suggestedPercentSplit: List<Double>? = null
    private var isPercentSplitRescaled = false
    private var hasSwitchedToGrams = false
    private var isWeightDefaulted = false

    // MARK: - Init

    init {
        val dayKey = BodyWeightDayKey.make(now())
        val latest = history.latestEntry(dayKey)
        val profile = history.latestProfileEntry(dayKey) ?: latest
        val active = latest?.takeIf { it.isActive }
        hasActiveGoal = active != null
        _kcalText.value = active?.kcalGoal?.let(::format).orEmpty()
        _macroMode.value = active?.macroMode ?: GoalMacroMode.PERCENT
        if (active != null && active.macroMode == GoalMacroMode.GRAMS) {
            _proteinText.value = active.proteinGrams?.let(::format).orEmpty()
            _carbsText.value = active.carbsGrams?.let(::format).orEmpty()
            _fatText.value = active.fatGrams?.let(::format).orEmpty()
        } else if (active != null) {
            _proteinText.value = active.proteinPercent?.let(::format).orEmpty()
            _carbsText.value = active.carbsPercent?.let(::format).orEmpty()
            _fatText.value = active.fatPercent?.let(::format).orEmpty()
        } else {
            _proteinText.value = DEFAULT_PROTEIN_PERCENT
            _carbsText.value = DEFAULT_CARBS_PERCENT
            _fatText.value = DEFAULT_FAT_PERCENT
        }
        _sex.value = profile?.sex ?: GoalSex.MALE
        _birthYear.value = profile?.birthYear
        _heightCm.value = profile?.heightCm?.roundToInt()
        _weightKilograms.value = profile?.weightKg
        _activityLevel.value = profile?.activityLevel ?: GoalActivityLevel.LIGHT
        _isMuscleFocused.value = profile?.isMuscleFocused ?: false
        isBodyDataRemembered = profile?.sex != null && profile.birthYear != null && profile.heightCm != null && profile.weightKg != null
        isActivityRemembered = profile?.activityLevel != null
        _isBodyDataCollapsed.value = isBodyDataRemembered
        _isActivityCollapsed.value = isActivityRemembered && !highlightsMuscleFocus
        if (active == null) {
            _kcalText.value = referenceKcalText(isMale = (profile?.sex ?: GoalSex.MALE) == GoalSex.MALE)
        }
        updateEstimate()
        syncSelectedVariant()
        initialInputs = inputs
    }

    // MARK: - Types

    private data class Inputs(
        val kcalText: String,
        val macroMode: GoalMacroMode,
        val proteinText: String,
        val carbsText: String,
        val fatText: String,
        val sex: GoalSex?,
        val birthYear: Int?,
        val heightCm: Int?,
        val weightKilograms: Double?,
        val activityLevel: GoalActivityLevel?,
        val isMuscleFocused: Boolean,
    )

    private enum class MacroModeSwitchBlock {
        INCOMPLETE_MACROS,
        MISSING_KCAL,
    }

    // MARK: - Computed

    private val inputs: Inputs
        get() = Inputs(
            kcalText = _kcalText.value,
            macroMode = _macroMode.value,
            proteinText = _proteinText.value,
            carbsText = _carbsText.value,
            fatText = _fatText.value,
            sex = _sex.value,
            birthYear = _birthYear.value,
            heightCm = _heightCm.value,
            weightKilograms = _weightKilograms.value,
            activityLevel = _activityLevel.value,
            isMuscleFocused = _isMuscleFocused.value,
        )

    private val inputsAfterPendingRescale: Inputs
        get() {
            val current = inputs
            if (!hasPendingKcalRescale || _macroMode.value != GoalMacroMode.GRAMS) return current
            val kcal = kcal ?: return current
            val shares = gramsSplitAnchor ?: currentGramsShares() ?: return current
            val (protein, carbs, fat) = gramsTexts(kcal, shares)
            return current.copy(proteinText = protein, carbsText = carbs, fatText = fat)
        }

    val kcal: Double? get() = parse(_kcalText.value)

    val protein: Double? get() = parse(_proteinText.value)

    val carbs: Double? get() = parse(_carbsText.value)

    val fat: Double? get() = parse(_fatText.value)

    val currentYear: Int get() = BodyWeightDayKey.year(now())

    val birthYears: List<Int>
        get() = ((currentYear - GoalLimits.MAX_AGE)..(currentYear - GoalLimits.MIN_AGE)).toList().reversed()

    val percentSum: Double?
        get() {
            val protein = protein ?: return null
            val carbs = carbs ?: return null
            val fat = fat ?: return null
            return protein + carbs + fat
        }

    val isPercentSumInvalid: Boolean
        get() {
            if (_macroMode.value != GoalMacroMode.PERCENT) return false
            val sum = percentSum ?: return true
            return abs(sum - PERCENT_TOTAL) > PERCENT_TOLERANCE
        }

    val gramsInPercentMode: GoalMacroGrams?
        get() {
            if (_macroMode.value != GoalMacroMode.PERCENT) return null
            val goal = DailyGoalDomain(
                validFrom = "",
                kcalGoal = kcal ?: return null,
                macroMode = GoalMacroMode.PERCENT,
                proteinPercent = protein ?: return null,
                carbsPercent = carbs ?: return null,
                fatPercent = fat ?: return null,
            )
            return goal.macroGrams
        }

    val kcalOfEnteredGrams: Double?
        get() {
            if (_macroMode.value != GoalMacroMode.GRAMS) return null
            return GoalMacroGrams(protein = protein ?: return null, carbs = carbs ?: return null, fat = fat ?: return null).kcal
        }

    val kcalOfEnteredGramsDifferingFromGoal: Double?
        get() {
            val grams = kcalOfEnteredGrams ?: return null
            val goal = kcal ?: return null
            return grams.takeIf { gramsKcalDiffersFromGoal(it, goal) }
        }

    val matchingVariantIndex: Int?
        get() = _estimate.value?.variants?.indexOfFirst { it.kcal.toDouble() == kcal }?.takeIf { it >= 0 }

    val selectedVariant: GoalVariant?
        get() = matchingVariantIndex?.let { _estimate.value?.variants?.get(it) }

    val variantSliderPosition: Double
        get() {
            val kcals = _estimate.value?.variants?.map { it.kcal.toDouble() } ?: return _selectedVariantIndex.value
            val goal = kcal ?: return _selectedVariantIndex.value
            matchingVariantIndex?.let { return it.toDouble() }
            val upper = kcals.indexOfFirst { it > goal }
            if (upper < 0) return (kcals.size - 1).toDouble()
            if (upper == 0) return 0.0
            return upper - 1 + (goal - kcals[upper - 1]) / (kcals[upper] - kcals[upper - 1])
        }

    val kcalRangeOfVariants: IntRange?
        get() {
            val variants = _estimate.value?.variants ?: return null
            return variants.first().kcal..variants.last().kcal
        }

    val kcalRangeExceededByGoal: IntRange?
        get() {
            val range = kcalRangeOfVariants ?: return null
            val goal = kcal?.takeIf { it in SaveDailyGoalUseCase.KCAL_RANGE } ?: return null
            return range.takeIf { goal < it.first || goal > it.last }
        }

    val kcalPlaceholder: String
        get() = when (_sex.value) {
            GoalSex.MALE -> referenceKcalText(isMale = true)
            GoalSex.FEMALE -> referenceKcalText(isMale = false)
            null -> "${referenceKcalText(isMale = false)}–${referenceKcalText(isMale = true)}"
        }

    val canContinueFromBodyData: Boolean
        get() = _estimate.value != null

    val canSave: Boolean
        get() {
            val macroRange = if (_macroMode.value == GoalMacroMode.PERCENT) {
                SaveDailyGoalUseCase.MACRO_PERCENT_RANGE
            } else {
                SaveDailyGoalUseCase.MACRO_GRAMS_RANGE
            }
            if (_isSaving.value) return false
            val kcal = kcal ?: return false
            val pending = inputsAfterPendingRescale
            val protein = parse(pending.proteinText) ?: return false
            val carbs = parse(pending.carbsText) ?: return false
            val fat = parse(pending.fatText) ?: return false
            if (kcal !in SaveDailyGoalUseCase.KCAL_RANGE) return false
            if (protein !in macroRange || carbs !in macroRange || fat !in macroRange) return false
            val isKcalAllowed = kcalRangeExceededByGoal == null || _isKcalOutsideRangeAccepted.value
            return !isPercentSumInvalid && isKcalAllowed && pending != initialInputs
        }

    @get:StringRes
    val macroModeHint: Int?
        get() {
            val rejected = _rejectedMacroMode.value ?: return null
            return when (macroModeSwitchBlock(rejected) ?: return null) {
                MacroModeSwitchBlock.INCOMPLETE_MACROS -> R.string.goals_hint_macroModeIncomplete
                MacroModeSwitchBlock.MISSING_KCAL -> R.string.goals_hint_macroModeNeedsKcal
            }
        }

    // MARK: - Functions

    fun heightLabel(cm: Int): String = _heightUnit.value.label(cm)

    val heightWheelOptions: List<Int>
        get() = GoalLimits.heightRangeCm.distinctBy { heightLabel(it) }

    fun heightWheelSelection(cm: Int): Int {
        val label = heightLabel(cm)
        return heightWheelOptions.firstOrNull { heightLabel(it) == label } ?: cm
    }

    fun onUnitSelected(newUnit: BodyWeightUnit) {
        if (newUnit == _unit.value) return
        val previous = _unit.value
        _unit.value = newUnit
        viewModelScope.launch {
            try {
                withContext(NonCancellable) {
                    saveBodyWeightUnit(newUnit, _heightUnit.value)
                    onUnitChanged(newUnit)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.error(error, Constants.LogCategory.DAILY_GOALS)
                _unit.value = previous
                alertItem.value = AlertItem(titleRes = R.string.settings_error_saveFailed)
            }
        }
    }

    fun onHeightUnitSelected(newUnit: HeightUnit) {
        if (newUnit == _heightUnit.value) return
        val previous = _heightUnit.value
        _heightUnit.value = newUnit
        viewModelScope.launch {
            try {
                withContext(NonCancellable) {
                    saveHeightUnit(newUnit)
                    onHeightUnitChanged(newUnit)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.error(error, Constants.LogCategory.DAILY_GOALS)
                _heightUnit.value = previous
                alertItem.value = AlertItem(titleRes = R.string.settings_error_saveFailed)
            }
        }
    }

    suspend fun onAppear() {
        if (!(_weightKilograms.value == null || isWeightDefaulted)) return
        try {
            val latest = fetchBodyWeights.upTo(now()).firstOrNull() ?: return
            if (_weightKilograms.value == null || isWeightDefaulted) {
                val wasUntouched = inputs == initialInputs
                val previousKcalText = _kcalText.value
                val wasSplitUntouched = isPercentSplitUntouched
                val isKcalFollowingDefaultWeight = isWeightDefaulted && matchingVariantIndex != null
                setWeightKilograms(latest.kilograms)
                if (isKcalFollowingDefaultWeight) onVariantSelected(_selectedVariantIndex.value.toInt())
                if (wasUntouched) initialInputs = inputs else adoptWeightPrefill(previousKcalText, wasSplitUntouched)
                isWeightDefaulted = false
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.warning(error, Constants.LogCategory.DAILY_GOALS)
        }
    }

    fun onKcalTextChanged(text: String) = setKcalText(text)

    fun onKcalEditingEnded() {
        if (!hasPendingKcalRescale) return
        hasPendingKcalRescale = false
        if (_macroMode.value != GoalMacroMode.GRAMS) return
        rescaleGrams(kcal ?: return)
    }

    fun onProteinTextChanged(text: String) = setProteinText(text)

    fun onCarbsTextChanged(text: String) = setCarbsText(text)

    fun onFatTextChanged(text: String) = setFatText(text)

    fun onSexChanged(newValue: GoalSex?) {
        val oldValue = _sex.value
        if (newValue != oldValue) syncSelectedVariant()
        _sex.value = newValue
        if (newValue == oldValue) return
        updateEstimate()
        applyEstimateOrReferenceKcal()
    }

    fun onBirthYearChanged(year: Int?) {
        if (year == _birthYear.value) return
        syncSelectedVariant()
        _birthYear.value = year
        updateEstimate()
        onVariantSelected(_selectedVariantIndex.value.toInt())
    }

    fun onHeightChanged(cm: Int?) {
        if (cm == _heightCm.value) return
        syncSelectedVariant()
        _heightCm.value = cm
        updateEstimate()
        onVariantSelected(_selectedVariantIndex.value.toInt())
    }

    fun onActivityLevelChanged(newValue: GoalActivityLevel?) {
        val oldValue = _activityLevel.value
        if (newValue != oldValue) syncSelectedVariant()
        _activityLevel.value = newValue
        if (newValue == oldValue) return
        updateEstimate()
        onVariantSelected(_selectedVariantIndex.value.toInt())
    }

    fun onMuscleFocusChanged(isMuscleFocused: Boolean) {
        if (isMuscleFocused == _isMuscleFocused.value) return
        _isMuscleFocused.value = isMuscleFocused
        if (!hasActiveGoal) adoptMuscleFocusPrefill()
        overwriteWithSuggestedSplit()
    }

    fun onMacroModeChanged(mode: GoalMacroMode) {
        if (mode == _macroMode.value) return
        onKcalEditingEnded()
        val block = macroModeSwitchBlock(mode)
        if (block != null) {
            _rejectedMacroMode.value = mode
            rejectedMacroModeBlock = block
            if (block == MacroModeSwitchBlock.MISSING_KCAL) _kcalFocusRequestCount.value += 1
            return
        }
        _rejectedMacroMode.value = null
        rejectedMacroModeBlock = null
        gramsSplitAnchor = null
        if (mode == GoalMacroMode.GRAMS) hasSwitchedToGrams = true
        val isKcalFollowingGrams = mode == GoalMacroMode.GRAMS && isPercentSumInvalid
        isConvertingMacros = true
        try {
            convertMacros(mode)
            if (isKcalFollowingGrams) followKcalOfConvertedGrams()
        } finally {
            _macroMode.value = mode
            isConvertingMacros = false
        }
    }

    private fun followKcalOfConvertedGrams() {
        val grams = GoalMacroGrams(protein = protein ?: return, carbs = carbs ?: return, fat = fat ?: return)
        val gramsKcal = rounded(grams.kcal)
        if (gramsKcal > 0) setKcalText(format(gramsKcal))
    }

    fun onStep(macro: GoalMacro, direction: Int) {
        onKcalEditingEnded()
        val isPercent = _macroMode.value == GoalMacroMode.PERCENT
        val step = if (isPercent) PERCENT_STEP else GRAMS_STEP
        val upper = if (isPercent) PERCENT_TOTAL else MAX_GRAMS
        fun stepped(text: String): String {
            val value = parse(text) ?: 0.0
            return format((value + step * direction).coerceIn(0.0, upper))
        }
        when (macro) {
            GoalMacro.PROTEIN -> setProteinText(stepped(_proteinText.value))
            GoalMacro.CARBS -> setCarbsText(stepped(_carbsText.value))
            GoalMacro.FAT -> setFatText(stepped(_fatText.value))
        }
    }

    fun onBirthYearTapped() {
        if (_birthYear.value == null) onBirthYearChanged(currentYear - DEFAULT_AGE)
        isBirthYearPickerVisible.value = true
    }

    fun onHeightTapped() {
        if (_heightCm.value == null) onHeightChanged(if (_sex.value == GoalSex.FEMALE) DEFAULT_HEIGHT_FEMALE_CM else DEFAULT_HEIGHT_MALE_CM)
        isHeightPickerVisible.value = true
    }

    fun onWeightTapped() {
        if (_weightKilograms.value == null) {
            isWeightDefaulted = true
            changeWeight(Constants.BodyWeight.DEFAULT_KILOGRAMS)
        }
        isWeightPickerVisible.value = true
    }

    fun onWeightChanged(kilograms: Double) {
        isWeightDefaulted = false
        changeWeight(kilograms)
    }

    fun onBodyDataToggled() {
        _isBodyDataCollapsed.value = !_isBodyDataCollapsed.value
    }

    fun onActivityToggled() {
        _isActivityCollapsed.value = !_isActivityCollapsed.value
    }

    fun onMuscleFocusSpotlightDismissed() {
        _isMuscleFocusSpotlightVisible.value = false
    }

    fun onKcalOutsideRangeAcceptanceToggled() {
        _isKcalOutsideRangeAccepted.value = !_isKcalOutsideRangeAccepted.value
    }

    fun onVariantSliderReleased() {
        if (matchingVariantIndex != null) return
        onVariantSelected(Math.round(variantSliderPosition).toInt())
    }

    fun onVariantStep(direction: Int) {
        val kcals = _estimate.value?.variants?.map { it.kcal.toDouble() } ?: return
        val kcal = kcal ?: return onVariantSliderMoved(_selectedVariantIndex.value.toInt() + direction)
        val index = if (direction > 0) kcals.indexOfFirst { it > kcal } else kcals.indexOfLast { it < kcal }
        if (index >= 0) onVariantSliderMoved(index)
    }

    fun onVariantSliderMoved(index: Int) {
        onVariantSelected(index)
        rebalanceInvalidPercentSplit()
        applySuggestedSplit()
    }

    fun onVariantSelected(index: Int) {
        val variants = _estimate.value?.variants ?: return
        if (index !in variants.indices) return
        _selectedVariantIndex.value = index.toDouble()
        setKcalText(format(variants[index].kcal.toDouble()))
        onKcalEditingEnded()
    }

    suspend fun onSaveTapped() {
        onKcalEditingEnded()
        if (!canSave) return
        val kcal = kcal ?: return
        val protein = protein ?: return
        val carbs = carbs ?: return
        val fat = fat ?: return
        val mode = _macroMode.value
        val goal = DailyGoalDomain(
            validFrom = "",
            kcalGoal = kcal,
            macroMode = mode,
            proteinPercent = protein.takeIf { mode == GoalMacroMode.PERCENT },
            carbsPercent = carbs.takeIf { mode == GoalMacroMode.PERCENT },
            fatPercent = fat.takeIf { mode == GoalMacroMode.PERCENT },
            proteinGrams = protein.takeIf { mode == GoalMacroMode.GRAMS },
            carbsGrams = carbs.takeIf { mode == GoalMacroMode.GRAMS },
            fatGrams = fat.takeIf { mode == GoalMacroMode.GRAMS },
            sex = _sex.value,
            birthYear = _birthYear.value,
            heightCm = _heightCm.value?.toDouble(),
            weightKg = _weightKilograms.value,
            activityLevel = _activityLevel.value,
            isMuscleFocused = _isMuscleFocused.value,
        )
        val weightUnit = _unit.value
        val isWeightEdited = !isWeightDefaulted &&
            goal.weightKg?.let(weightUnit::tenths) != initialInputs?.weightKilograms?.let(weightUnit::tenths)
        val shouldLogWeight = alwaysLogsWeight || isWeightEdited
        save(goal, loggingWeight = if (shouldLogWeight) goal.weightKg else null)
    }

    suspend fun onEndConfirmed() {
        if (_isSaving.value) return
        save(DailyGoalDomain.ended(validFrom = ""), loggingWeight = null)
    }

    // MARK: - Private

    private fun setKcalText(text: String) {
        val oldValue = _kcalText.value
        _kcalText.value = text
        syncSelectedVariant()
        if (text != oldValue) {
            _isKcalOutsideRangeAccepted.value = false
            if (!isConvertingMacros) hasPendingKcalRescale = true
        }
        clearResolvedMacroModeRejection()
        applySuggestedSplit()
    }

    private fun setProteinText(text: String) {
        if (text != _proteinText.value) isPercentSplitRescaled = false
        _proteinText.value = text
        macroTextDidChange()
    }

    private fun setCarbsText(text: String) {
        if (text != _carbsText.value) isPercentSplitRescaled = false
        _carbsText.value = text
        macroTextDidChange()
    }

    private fun setFatText(text: String) {
        if (text != _fatText.value) isPercentSplitRescaled = false
        _fatText.value = text
        macroTextDidChange()
    }

    private fun setWeightKilograms(kilograms: Double?) {
        _weightKilograms.value = kilograms
        updateEstimate()
    }

    private fun changeWeight(kilograms: Double) {
        if (kilograms == _weightKilograms.value) return
        syncSelectedVariant()
        setWeightKilograms(kilograms)
        onVariantSelected(_selectedVariantIndex.value.toInt())
    }

    private fun syncSelectedVariant() {
        if (_estimate.value == null || kcal == null) return
        _selectedVariantIndex.value = Math.round(variantSliderPosition).toDouble()
    }

    private fun updateEstimate() {
        val hadEstimate = _estimate.value != null
        val previousRange = kcalRangeOfVariants
        _estimate.value = makeEstimate(inputs)
        if (kcalRangeOfVariants != previousRange) _isKcalOutsideRangeAccepted.value = false
        if (!hadEstimate && _estimate.value != null && !hasActiveGoal && isKcalUntouchedPrefill) {
            onVariantSelected(_selectedVariantIndex.value.toInt())
        }
        applySuggestedSplit()
    }

    private val isPercentSplitUntouched: Boolean
        get() {
            if (isPercentSplitRescaled) return false
            val entered = listOf(protein, carbs, fat)
            val defaults = listOf(DEFAULT_PROTEIN_PERCENT, DEFAULT_CARBS_PERCENT, DEFAULT_FAT_PERCENT)
            return entered == defaults.map(::parse) || entered == suggestedPercentSplit
        }

    private fun applySuggestedSplit() {
        if (isConvertingMacros || !isPercentSplitUntouched) return
        val split = suggestedPrefillSplit(inputs) ?: return
        suggestedPercentSplit = split
        applyPercentTexts(split)
    }

    private fun suggestedPrefillSplit(inputs: Inputs): List<Double>? {
        if (hasActiveGoal || hasSwitchedToGrams || _macroMode.value != GoalMacroMode.PERCENT) return null
        return suggestedSplit(inputs)
    }

    private fun suggestedSplit(inputs: Inputs): List<Double>? {
        val estimate = makeEstimate(inputs) ?: return null
        val weightKg = inputs.weightKilograms ?: return null
        val heightCm = inputs.heightCm ?: return null
        val activityLevel = inputs.activityLevel ?: return null
        val kcal = parse(inputs.kcalText)?.takeIf { it in SaveDailyGoalUseCase.KCAL_RANGE } ?: return null
        return suggestedSplit(
            weightKg = weightKg,
            heightCm = heightCm.toDouble(),
            activityLevel = activityLevel.shared,
            isMuscleFocused = inputs.isMuscleFocused,
            isLosing = isLosingGoal(kcal, estimate.variants.map { it.shared }),
            kcal = kcal,
        )
    }

    private fun makeEstimate(inputs: Inputs): GoalEstimate? = GoalEstimate.make(
        sex = inputs.sex,
        birthYear = inputs.birthYear,
        heightCm = inputs.heightCm?.toDouble(),
        weightKg = inputs.weightKilograms,
        activityLevel = inputs.activityLevel,
        currentYear = currentYear,
    )

    private fun adopt(split: List<Double>?, initial: Inputs): Inputs {
        if (split == null) return initial
        return initial.copy(proteinText = format(split[0]), carbsText = format(split[1]), fatText = format(split[2]))
    }

    private fun overwriteWithSuggestedSplit() {
        val split = suggestedSplit(inputs) ?: return
        val kcal = kcal ?: return
        onKcalEditingEnded()
        if (_macroMode.value == GoalMacroMode.PERCENT) {
            applyPercentTexts(split)
            if (hasActiveGoal) return
            suggestedPercentSplit = split
            isPercentSplitRescaled = false
            return
        }
        gramsSplitAnchor = null
        isConvertingMacros = true
        try {
            applyGramsTexts(kcal, split)
        } finally {
            isConvertingMacros = false
        }
    }

    private fun adoptMuscleFocusPrefill() {
        var initial = initialInputs ?: return
        initial = initial.copy(isMuscleFocused = _isMuscleFocused.value)
        if (_macroMode.value == GoalMacroMode.PERCENT) initial = adopt(suggestedSplit(initial), initial)
        initialInputs = initial
    }

    private fun adoptWeightPrefill(previousKcalText: String, wasSplitUntouched: Boolean) {
        var initial = initialInputs ?: return
        initial = initial.copy(weightKilograms = _weightKilograms.value)
        if (initial.kcalText == previousKcalText && _kcalText.value != previousKcalText) {
            val variant = makeEstimate(initial)?.variants?.getOrNull(_selectedVariantIndex.value.toInt())
            if (variant != null) initial = initial.copy(kcalText = format(variant.kcal.toDouble()))
        }
        if (wasSplitUntouched) initial = adopt(suggestedPrefillSplit(initial), initial)
        initialInputs = initial
    }

    private val isKcalUntouchedPrefill: Boolean
        get() {
            if (_kcalText.value.isEmpty()) return true
            val sex = _sex.value ?: return false
            return _kcalText.value == referenceKcalText(isMale = sex == GoalSex.MALE)
        }

    private fun macroTextDidChange() {
        if (!isConvertingMacros) gramsSplitAnchor = null
        syncKcalWithGrams()
        clearResolvedMacroModeRejection()
    }

    private fun clearResolvedMacroModeRejection() {
        val rejected = _rejectedMacroMode.value ?: return
        if (macroModeSwitchBlock(rejected) == rejectedMacroModeBlock) return
        _rejectedMacroMode.value = null
        rejectedMacroModeBlock = null
    }

    private fun syncKcalWithGrams() {
        if (_macroMode.value != GoalMacroMode.GRAMS || isConvertingMacros) return
        val grams = kcalOfEnteredGrams ?: return
        isConvertingMacros = true
        try {
            setKcalText(format(rounded(grams)))
        } finally {
            isConvertingMacros = false
        }
    }

    private fun currentGramsShares(): List<Double>? {
        val shares = energyShares(protein ?: return null, carbs ?: return null, fat ?: return null).map { it * PERCENT_TOTAL }
        return shares.takeIf { it.sum() > 0 }
    }

    private fun rescaleGrams(kcal: Double) {
        val shares = gramsSplitAnchor ?: currentGramsShares() ?: return
        gramsSplitAnchor = shares
        isConvertingMacros = true
        try {
            applyGramsTexts(kcal, shares)
        } finally {
            isConvertingMacros = false
        }
    }

    private fun applyGramsTexts(kcal: Double, shares: List<Double>) {
        val (protein, carbs, fat) = gramsTexts(kcal, shares)
        setProteinText(protein)
        setCarbsText(carbs)
        setFatText(fat)
    }

    private fun gramsTexts(kcal: Double, shares: List<Double>): Triple<String, String, String> = Triple(
        format(rounded(gramsFromKcal(kcal, shares[0], isFat = false))),
        format(rounded(gramsFromKcal(kcal, shares[1], isFat = false))),
        format(rounded(gramsFromKcal(kcal, shares[2], isFat = true))),
    )

    private fun rebalanceInvalidPercentSplit() {
        if (!isPercentSumInvalid) return
        val entered = listOfNotNull(protein, carbs, fat).filter { it.isFinite() && it >= 0 }
        val sum = entered.sum()
        if (entered.size != MACRO_COUNT || sum <= 0) {
            setProteinText(DEFAULT_PROTEIN_PERCENT)
            setCarbsText(DEFAULT_CARBS_PERCENT)
            setFatText(DEFAULT_FAT_PERCENT)
            return
        }
        applyRoundedPercentSplit(entered.map { it / sum * PERCENT_TOTAL })
        isPercentSplitRescaled = true
    }

    private fun applyPercentTexts(split: List<Double>) {
        setProteinText(format(split[0]))
        setCarbsText(format(split[1]))
        setFatText(format(split[2]))
    }

    private fun applyRoundedPercentSplit(shares: List<Double>) = applyPercentTexts(roundedToHundred(shares))

    private fun applyEstimateOrReferenceKcal() {
        if (_estimate.value != null) onVariantSelected(_selectedVariantIndex.value.toInt()) else applyReferenceKcal()
    }

    private fun applyReferenceKcal() {
        val sex = _sex.value ?: return
        setKcalText(referenceKcalText(isMale = sex == GoalSex.MALE))
        onKcalEditingEnded()
    }

    private fun convertMacros(mode: GoalMacroMode) {
        val protein = protein ?: return
        val carbs = carbs ?: return
        val fat = fat ?: return
        when (mode) {
            GoalMacroMode.GRAMS -> {
                val kcal = kcal ?: return
                setProteinText(format(rounded(gramsFromKcal(kcal, protein, isFat = false))))
                setCarbsText(format(rounded(gramsFromKcal(kcal, carbs, isFat = false))))
                setFatText(format(rounded(gramsFromKcal(kcal, fat, isFat = true))))
            }
            GoalMacroMode.PERCENT -> {
                val shares = energyShares(protein, carbs, fat).map { it * PERCENT_TOTAL }
                if (shares.sum() <= 0) return
                applyRoundedPercentSplit(shares)
            }
        }
    }

    private suspend fun save(goal: DailyGoalDomain, loggingWeight: Double?) {
        _isSaving.value = true
        try {
            withContext(NonCancellable) {
                val history = saveDailyGoal(goal)
                if (loggingWeight != null) logWeightIfMissing(loggingWeight)
                onChanged(history)
            }
            _didFinish.value = true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.DAILY_GOALS)
            alertItem.value = AlertItem(titleRes = R.string.goals_error_saveFailed)
        } finally {
            _isSaving.value = false
        }
    }

    private suspend fun logWeightIfMissing(kilograms: Double) {
        try {
            val today = now()
            val latest = fetchBodyWeights.upTo(today).firstOrNull()
            if (latest?.dayKey == BodyWeightDayKey.make(today)) return
            saveBodyWeight(kilograms, today)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.warning(error, Constants.LogCategory.DAILY_GOALS)
        }
    }

    private fun macroModeSwitchBlock(mode: GoalMacroMode): MacroModeSwitchBlock? {
        val filledMacros = listOfNotNull(protein, carbs, fat).count { it.isFinite() && it >= 0 }
        if (filledMacros != 0 && filledMacros != MACRO_COUNT) return MacroModeSwitchBlock.INCOMPLETE_MACROS
        if (mode == GoalMacroMode.GRAMS && kcal == null && filledMacros == MACRO_COUNT) return MacroModeSwitchBlock.MISSING_KCAL
        return null
    }

    companion object {
        private const val DEFAULT_PROTEIN_PERCENT = "20"
        private const val DEFAULT_CARBS_PERCENT = "50"
        private const val DEFAULT_FAT_PERCENT = "30"
        private const val PERCENT_TOTAL = 100.0
        private const val PERCENT_TOLERANCE = 0.001
        private const val PERCENT_STEP = 1.0
        private const val GRAMS_STEP = 5.0
        private const val MAX_GRAMS = 1000.0
        private const val MACRO_COUNT = 3
        private const val DEFAULT_AGE = 30
        private const val DEFAULT_HEIGHT_FEMALE_CM = 165
        private const val DEFAULT_HEIGHT_MALE_CM = 178

        private fun referenceKcalText(isMale: Boolean): String = referenceKcal(isMale).toString()

        private fun rounded(value: Double): Double = Math.round(value).toDouble()

        private fun parse(text: String): Double? {
            val normalised = text.trim().replace(',', '.')
            if (normalised.lastOrNull()?.lowercaseChar() in setOf('d', 'f')) return null
            return normalised.toDoubleOrNull()
        }

        private fun format(value: Double): String = NumberFormat.getNumberInstance().apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 6
            isGroupingUsed = false
        }.format(value)
    }
}
