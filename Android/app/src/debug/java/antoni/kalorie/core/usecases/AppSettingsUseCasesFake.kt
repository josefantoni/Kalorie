package antoni.kalorie.core.usecases

import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.HeightUnit

data class FetchAppSettingsUseCaseFake(
    val stubbedSettings: AppSettingsDomain = AppSettingsDomain.defaults,
    val shouldThrow: Boolean = false,
) : FetchAppSettingsUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(): AppSettingsDomain {
        if (shouldThrow) throw RuntimeException("unknown")
        return stubbedSettings
    }
}

data class SaveAppSettingsUseCaseFake(
    val shouldThrow: Boolean = false,
) : SaveAppSettingsUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(settings: AppSettingsDomain) {
        if (shouldThrow) throw RuntimeException("unknown")
    }
}

data class SaveBodyWeightUnitUseCaseFake(
    val shouldThrow: Boolean = false,
) : SaveBodyWeightUnitUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(unit: BodyWeightUnit, heightUnit: HeightUnit) {
        if (shouldThrow) throw RuntimeException("unknown")
    }
}

data class SaveHeightUnitUseCaseFake(
    val shouldThrow: Boolean = false,
) : SaveHeightUnitUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(unit: HeightUnit) {
        if (shouldThrow) throw RuntimeException("unknown")
    }
}

class SaveOnboardingStateUseCaseFake : SaveOnboardingStateUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(state: String) = Unit
}
