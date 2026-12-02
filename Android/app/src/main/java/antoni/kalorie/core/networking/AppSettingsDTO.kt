package antoni.kalorie.core.networking

import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.HeightUnit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AppSettingsDTO(
    @SerialName("show_body_weight") val showBodyWeight: Boolean? = null,
    @SerialName("body_weight_unit") val bodyWeightUnit: String? = null,
    @SerialName("height_unit") val heightUnit: String? = null,
    @SerialName("show_daily_goal") val showDailyGoal: Boolean? = null,
    @SerialName("show_goal_percent") val showGoalPercent: Boolean? = null,
    @SerialName("show_goal_bars") val showGoalBars: Boolean? = null,
    @SerialName("onboarding_state") val onboardingState: String? = null,
) {

    // MARK: - Init

    constructor(settings: AppSettingsDomain) : this(
        showBodyWeight = settings.showBodyWeight,
        bodyWeightUnit = settings.bodyWeightUnit.rawValue,
        heightUnit = settings.heightUnit.rawValue,
        showDailyGoal = settings.showDailyGoal,
        showGoalPercent = settings.showGoalPercent,
        showGoalBars = settings.showGoalBars,
        onboardingState = settings.onboardingState,
    )

    // MARK: - Functions

    fun asDomain(): AppSettingsDomain {
        val weightUnit = bodyWeightUnit?.let(BodyWeightUnit::fromRawValue) ?: AppSettingsDomain.defaults.bodyWeightUnit
        return AppSettingsDomain(
            showBodyWeight = showBodyWeight ?: AppSettingsDomain.defaults.showBodyWeight,
            bodyWeightUnit = weightUnit,
            heightUnit = heightUnit?.let(HeightUnit::fromRawValue) ?: if (weightUnit == BodyWeightUnit.LB) HeightUnit.FT else HeightUnit.CM,
            showDailyGoal = showDailyGoal ?: AppSettingsDomain.defaults.showDailyGoal,
            showGoalPercent = showGoalPercent ?: AppSettingsDomain.defaults.showGoalPercent,
            showGoalBars = showGoalBars ?: AppSettingsDomain.defaults.showGoalBars,
            onboardingState = onboardingState,
        )
    }
}
