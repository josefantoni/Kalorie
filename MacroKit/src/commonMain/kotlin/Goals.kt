package antoni.kalorie.macrokit

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

private const val GRAMS_KCAL_TOLERANCE = 10.0
private const val MAX_PROTEIN_PERCENT = 35.0
private const val SUGGESTED_FAT_PERCENT = 30.0
private const val PROTEIN_REFERENCE_BMI = 27.0

enum class ActivityLevel(
    val factor: Double,
    private val baseProteinGramsPerKg: Double,
    private val muscleProteinGramsPerKg: Double,
    private val muscleLosingProteinGramsPerKg: Double,
) {
    SEDENTARY(1.2, 1.2, 1.6, 2.0),
    LIGHT(1.375, 1.4, 1.8, 2.2),
    MODERATE(1.55, 1.6, 2.0, 2.4),
    HIGH(1.725, 1.8, 2.2, 2.4),
    VERY_HIGH(1.9, 1.8, 2.2, 2.4);

    fun proteinGramsPerKg(isMuscleFocused: Boolean, isLosing: Boolean): Double =
        when {
            !isMuscleFocused -> baseProteinGramsPerKg
            isLosing -> muscleLosingProteinGramsPerKg
            else -> muscleProteinGramsPerKg
        }
}

val goalPercentChanges: List<Int> = listOf(-10, -5, 0, 5, 10)

data class GoalVariantKcal(val percentChange: Int, val kcal: Int, val isRaisedToBasalRate: Boolean)

fun goalVariants(basalRate: Double, expenditure: Double): List<GoalVariantKcal> =
    goalPercentChanges.map { change ->
        val raw = expenditure * (1 + change / 100.0)
        val isRaised = raw < basalRate
        GoalVariantKcal(change, (if (isRaised) basalRate else raw).roundToInt(), isRaised)
    }

fun referenceKcal(isMale: Boolean): Int {
    val bmr = if (isMale) basalMetabolicRate(true, 80.0, 178.0, 30) else basalMetabolicRate(false, 65.0, 165.0, 30)
    return (bmr * ActivityLevel.LIGHT.factor / 100).roundToInt() * 100
}

fun roundedToHundred(values: List<Double>): List<Double> {
    val floors = values.map { floor(it) }.toMutableList()
    var missing = (100 - floors.sum()).toInt()
    val byRemainder = values.indices.sortedByDescending { values[it] - floors[it] }
    for (index in byRemainder) {
        if (missing <= 0) break
        floors[index] += 1.0
        missing -= 1
    }
    return floors
}

fun isLosingGoal(kcal: Double, variants: List<GoalVariantKcal>): Boolean =
    variants.any { it.percentChange == -5 && kcal <= it.kcal }

fun suggestedSplit(
    weightKg: Double,
    heightCm: Double,
    activityLevel: ActivityLevel,
    isMuscleFocused: Boolean,
    isLosing: Boolean,
    kcal: Double,
): List<Double> {
    val heightMeters = heightCm / 100
    val referenceWeightKg = min(weightKg, PROTEIN_REFERENCE_BMI * heightMeters * heightMeters)
    val gramsPerKg = activityLevel.proteinGramsPerKg(isMuscleFocused, isLosing)
    val proteinKcal = kcalFromGrams(gramsPerKg * referenceWeightKg, 0.0, 0.0)
    val protein = min(proteinKcal / kcal * 100, MAX_PROTEIN_PERCENT)
    val carbs = 100 - protein - SUGGESTED_FAT_PERCENT
    return roundedToHundred(listOf(protein, carbs, SUGGESTED_FAT_PERCENT))
}

fun gramsKcalDiffersFromGoal(gramsKcal: Double, goalKcal: Double): Boolean =
    abs(gramsKcal - goalKcal) > GRAMS_KCAL_TOLERANCE
