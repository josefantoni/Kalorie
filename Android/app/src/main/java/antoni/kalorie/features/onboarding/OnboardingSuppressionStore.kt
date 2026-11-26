package antoni.kalorie.features.onboarding

import android.content.Context
import androidx.core.content.edit
import antoni.kalorie.core.utils.Constants

interface OnboardingSuppressionStoreProtocol {
    var isSuppressedForAnonymousUser: Boolean
}

class OnboardingSuppressionStore(context: Context) : OnboardingSuppressionStoreProtocol {

    // MARK: - Properties

    private val preferences = context.getSharedPreferences(Constants.OnboardingSuppression.PREFERENCES, Context.MODE_PRIVATE)

    override var isSuppressedForAnonymousUser: Boolean
        get() = preferences.getBoolean(Constants.OnboardingSuppression.IS_SUPPRESSED_FOR_ANONYMOUS_USER_KEY, false)
        set(value) {
            preferences.edit { putBoolean(Constants.OnboardingSuppression.IS_SUPPRESSED_FOR_ANONYMOUS_USER_KEY, value) }
        }
}
