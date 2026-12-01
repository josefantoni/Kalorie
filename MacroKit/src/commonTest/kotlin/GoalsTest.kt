import antoni.kalorie.macrokit.ActivityLevel
import antoni.kalorie.macrokit.basalMetabolicRate
import antoni.kalorie.macrokit.goalPercentChanges
import antoni.kalorie.macrokit.goalVariants
import antoni.kalorie.macrokit.gramsKcalDiffersFromGoal
import antoni.kalorie.macrokit.isLosingGoal
import antoni.kalorie.macrokit.referenceKcal
import antoni.kalorie.macrokit.roundedToHundred
import antoni.kalorie.macrokit.suggestedSplit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GoalsTest {
    @Test
    fun activityFactorsAreTheHarrisBenedictMultipliers() {
        assertEquals(
            listOf(1.2, 1.375, 1.55, 1.725, 1.9),
            ActivityLevel.entries.map { it.factor },
        )
    }

    @Test
    fun variantsAreTenFivePercentStepsAroundTheExpenditure() {
        val variants = goalVariants(basalRate = 1500.0, expenditure = 2000.0)
        assertEquals(goalPercentChanges, variants.map { it.percentChange })
        assertEquals(listOf(1800, 1900, 2000, 2100, 2200), variants.map { it.kcal })
        assertTrue(variants.none { it.isRaisedToBasalRate })
    }

    @Test
    fun variantBelowTheBasalRateIsRaisedToIt() {
        val variants = goalVariants(basalRate = 1950.0, expenditure = 2000.0)
        assertEquals(listOf(1950, 1950, 2000, 2100, 2200), variants.map { it.kcal })
        assertEquals(listOf(true, true, false, false, false), variants.map { it.isRaisedToBasalRate })
    }

    @Test
    fun referenceKcalIsTheLightActivityBmrOfTheReferencePersonRoundedToHundreds() {
        assertEquals(1767.5, basalMetabolicRate(true, 80.0, 178.0, 30), 1e-9)
        assertEquals(1370.25, basalMetabolicRate(false, 65.0, 165.0, 30), 1e-9)
        assertEquals(2400, referenceKcal(true))
        assertEquals(1900, referenceKcal(false))
    }

    @Test
    fun roundedToHundredSumsToExactlyOneHundred() {
        assertEquals(listOf(20.0, 50.0, 30.0), roundedToHundred(listOf(20.0, 50.0, 30.0)))
        val rounded = roundedToHundred(listOf(33.34, 33.33, 33.33))
        assertEquals(100.0, rounded.sum(), 0.0)
        assertEquals(listOf(34.0, 33.0, 33.0), rounded)
    }

    @Test
    fun roundedToHundredGivesTheMissingUnitsToTheLargestRemainders() {
        assertEquals(listOf(11.0, 59.0, 30.0), roundedToHundred(listOf(10.9, 58.8, 30.3)))
    }

    @Test
    fun proteinPerKilogramFollowsTheActivityTheMuscleFocusAndLosing() {
        fun column(isMuscleFocused: Boolean, isLosing: Boolean) =
            ActivityLevel.entries.map { it.proteinGramsPerKg(isMuscleFocused, isLosing) }

        assertEquals(listOf(1.2, 1.4, 1.6, 1.8, 1.8), column(isMuscleFocused = false, isLosing = false))
        assertEquals(listOf(1.6, 1.8, 2.0, 2.2, 2.2), column(isMuscleFocused = true, isLosing = false))
        assertEquals(listOf(2.0, 2.2, 2.4, 2.4, 2.4), column(isMuscleFocused = true, isLosing = true))
    }

    @Test
    fun losingOnlyMattersWithTheMuscleFocusOn() {
        assertEquals(
            ActivityLevel.entries.map { it.proteinGramsPerKg(isMuscleFocused = false, isLosing = false) },
            ActivityLevel.entries.map { it.proteinGramsPerKg(isMuscleFocused = false, isLosing = true) },
        )
        assertEquals(
            split(90.0, 180.0, ActivityLevel.MODERATE, kcal = 2400.0),
            split(90.0, 180.0, ActivityLevel.MODERATE, isLosing = true, kcal = 2400.0),
        )
    }

    @Test
    fun aGoalAtOrBelowTheFivePercentDeficitIsLosing() {
        val variants = goalVariants(basalRate = 1500.0, expenditure = 2000.0)
        assertTrue(isLosingGoal(1800.0, variants))
        assertTrue(isLosingGoal(1900.0, variants))
    }

    @Test
    fun aGoalBetweenTheFivePercentDeficitAndMaintainingIsNotLosing() {
        val variants = goalVariants(basalRate = 1500.0, expenditure = 2000.0)
        assertFalse(isLosingGoal(1901.0, variants))
        assertFalse(isLosingGoal(2000.0, variants))
    }

    @Test
    fun theBasalRateFloorRaisesTheLosingBoundary() {
        val variants = goalVariants(basalRate = 1950.0, expenditure = 2000.0)
        assertTrue(isLosingGoal(1950.0, variants))
        assertFalse(isLosingGoal(1951.0, variants))
    }

    @Test
    fun suggestedSplitGivesProteinByWeightFatThirtyPercentAndCarbsTheRest() {
        assertEquals(listOf(21.0, 49.0, 30.0), split(90.0, 180.0, ActivityLevel.SEDENTARY, kcal = 1976.0))
        assertEquals(listOf(19.0, 51.0, 30.0), split(90.0, 180.0, ActivityLevel.LIGHT, kcal = 2516.0))
        assertEquals(listOf(17.0, 53.0, 30.0), split(60.0, 180.0, ActivityLevel.VERY_HIGH, kcal = 2508.0))
    }

    @Test
    fun suggestedSplitCountsProteinFromAtMostTheWeightAtTheReferenceBmi() {
        assertEquals(
            listOf(20.0, 50.0, 30.0),
            split(130.0, 175.0, ActivityLevel.SEDENTARY, isLosing = true, kcal = 2000.0),
        )
    }

    @Test
    fun suggestedSplitFollowsTheMuscleFocusAndLosing() {
        assertEquals(
            listOf(25.0, 45.0, 30.0),
            split(92.0, 188.0, ActivityLevel.MODERATE, isMuscleFocused = true, kcal = 2984.0),
        )
        assertEquals(
            listOf(33.0, 37.0, 30.0),
            split(92.0, 188.0, ActivityLevel.MODERATE, isMuscleFocused = true, isLosing = true, kcal = 2686.0),
        )
        assertEquals(
            listOf(29.0, 41.0, 30.0),
            split(90.0, 180.0, ActivityLevel.MODERATE, isMuscleFocused = true, kcal = 2400.0),
        )
    }

    @Test
    fun suggestedSplitCapsProteinSoCarbsKeepAtLeastThirtyFivePercent() {
        assertEquals(listOf(35.0, 35.0, 30.0), split(90.0, 180.0, ActivityLevel.SEDENTARY, kcal = 1200.0))
        assertEquals(listOf(35.0, 35.0, 30.0), split(200.0, 180.0, ActivityLevel.VERY_HIGH, kcal = 1500.0))
        assertEquals(
            listOf(35.0, 35.0, 30.0),
            split(90.0, 180.0, ActivityLevel.MODERATE, isMuscleFocused = true, isLosing = true, kcal = 2400.0),
        )
    }

    @Test
    fun gramsKcalWithinTheWholeGramRoundingIsNotADifference() {
        assertFalse(gramsKcalDiffersFromGoal(gramsKcal = 2003.0, goalKcal = 2000.0))
        assertFalse(gramsKcalDiffersFromGoal(gramsKcal = 1990.0, goalKcal = 2000.0))
        assertFalse(gramsKcalDiffersFromGoal(gramsKcal = 2010.0, goalKcal = 2000.0))
    }

    @Test
    fun gramsKcalBeyondTenKcalIsADifference() {
        assertTrue(gramsKcalDiffersFromGoal(gramsKcal = 2011.0, goalKcal = 2000.0))
        assertTrue(gramsKcalDiffersFromGoal(gramsKcal = 1989.0, goalKcal = 2000.0))
    }

    private fun split(
        weightKg: Double,
        heightCm: Double,
        activityLevel: ActivityLevel,
        isMuscleFocused: Boolean = false,
        isLosing: Boolean = false,
        kcal: Double,
    ): List<Double> = suggestedSplit(weightKg, heightCm, activityLevel, isMuscleFocused, isLosing, kcal)
}
