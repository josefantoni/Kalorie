import antoni.kalorie.macrokit.OnboardingOutcome
import antoni.kalorie.macrokit.OnboardingStart
import antoni.kalorie.macrokit.onboardingOutcome
import antoni.kalorie.macrokit.onboardingStart
import kotlin.test.Test
import kotlin.test.assertEquals

class OnboardingTest {
    private val inputs = listOf(false, true)

    @Test
    fun anyPresentStateIsResolvedWhateverTheAccountContains() {
        for (state in listOf("completed", "skipped", "partial", "")) {
            for (hasGoal in inputs) {
                assertEquals(OnboardingStart.NONE, onboardingStart(state, hasGoal))
            }
        }
    }

    @Test
    fun missingGoalStartsWithTheGoalStep() {
        assertEquals(OnboardingStart.GOAL, onboardingStart(null, hasGoal = false))
    }

    @Test
    fun anAccountWithAGoalNeverGetsTheOnboarding() {
        assertEquals(OnboardingStart.RESOLVE_SILENTLY, onboardingStart(null, hasGoal = true))
    }

    @Test
    fun outcomeCarriesTheWireStringsStoredInSettings() {
        assertEquals(OnboardingOutcome.SKIPPED, onboardingOutcome(anyStepSkipped = true))
        assertEquals(OnboardingOutcome.COMPLETED, onboardingOutcome(anyStepSkipped = false))
        assertEquals("completed", OnboardingOutcome.COMPLETED.wireValue)
        assertEquals("skipped", OnboardingOutcome.SKIPPED.wireValue)
    }
}
