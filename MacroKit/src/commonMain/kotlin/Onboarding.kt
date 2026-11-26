package antoni.kalorie.macrokit

enum class OnboardingStart {
    NONE,
    GOAL,
    RESOLVE_SILENTLY,
}

enum class OnboardingOutcome(val wireValue: String) {
    COMPLETED("completed"),
    SKIPPED("skipped"),
}

fun onboardingStart(state: String?, hasGoal: Boolean): OnboardingStart =
    when {
        state != null -> OnboardingStart.NONE
        !hasGoal -> OnboardingStart.GOAL
        else -> OnboardingStart.RESOLVE_SILENTLY
    }

fun onboardingOutcome(anyStepSkipped: Boolean): OnboardingOutcome =
    if (anyStepSkipped) OnboardingOutcome.SKIPPED else OnboardingOutcome.COMPLETED
