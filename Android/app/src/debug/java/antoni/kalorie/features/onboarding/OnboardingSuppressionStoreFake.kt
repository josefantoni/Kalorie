package antoni.kalorie.features.onboarding

class OnboardingSuppressionStoreFake(
    override var isSuppressedForAnonymousUser: Boolean = false,
) : OnboardingSuppressionStoreProtocol
