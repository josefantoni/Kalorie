package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthError
import antoni.kalorie.core.auth.AuthProviderProtocol
import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.HeightUnit
import antoni.kalorie.core.networking.AppSettingsDTO
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import antoni.kalorie.core.networking.loadAsync
import antoni.kalorie.core.networking.mergeAsync
import antoni.kalorie.core.utils.Constants

interface FetchAppSettingsUseCaseProtocol {
    suspend operator fun invoke(): AppSettingsDomain
}

class FetchAppSettingsUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) : FetchAppSettingsUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(): AppSettingsDomain {
        val userId = authProvider.userId ?: throw AuthError.NotAuthenticated
        val dto: AppSettingsDTO? = dataProvider.loadAsync(
            id = Constants.Firestore.APP_SETTINGS_DOCUMENT_ID,
            from = Constants.Firestore.settings(userId),
        )
        return dto?.asDomain() ?: AppSettingsDomain.defaults
    }
}

interface SaveAppSettingsUseCaseProtocol {
    suspend operator fun invoke(settings: AppSettingsDomain)
}

class SaveAppSettingsUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) : SaveAppSettingsUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(settings: AppSettingsDomain) {
        val userId = authProvider.userId ?: throw AuthError.NotAuthenticated
        dataProvider.mergeAsync(
            AppSettingsDTO(settings),
            id = Constants.Firestore.APP_SETTINGS_DOCUMENT_ID,
            inCollection = Constants.Firestore.settings(userId),
        )
    }
}

interface SaveBodyWeightUnitUseCaseProtocol {
    suspend operator fun invoke(unit: BodyWeightUnit, heightUnit: HeightUnit)
}

class SaveBodyWeightUnitUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) : SaveBodyWeightUnitUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(unit: BodyWeightUnit, heightUnit: HeightUnit) {
        val userId = authProvider.userId ?: throw AuthError.NotAuthenticated
        dataProvider.mergeAsync(
            AppSettingsDTO(bodyWeightUnit = unit.rawValue, heightUnit = heightUnit.rawValue),
            id = Constants.Firestore.APP_SETTINGS_DOCUMENT_ID,
            inCollection = Constants.Firestore.settings(userId),
        )
    }
}

interface SaveHeightUnitUseCaseProtocol {
    suspend operator fun invoke(unit: HeightUnit)
}

class SaveHeightUnitUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) : SaveHeightUnitUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(unit: HeightUnit) {
        val userId = authProvider.userId ?: throw AuthError.NotAuthenticated
        dataProvider.mergeAsync(
            AppSettingsDTO(heightUnit = unit.rawValue),
            id = Constants.Firestore.APP_SETTINGS_DOCUMENT_ID,
            inCollection = Constants.Firestore.settings(userId),
        )
    }
}

interface SaveOnboardingStateUseCaseProtocol {
    suspend operator fun invoke(state: String)
}

class SaveOnboardingStateUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val authProvider: AuthProviderProtocol,
) : SaveOnboardingStateUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(state: String) {
        val userId = authProvider.userId ?: throw AuthError.NotAuthenticated
        dataProvider.mergeAsync(
            AppSettingsDTO(onboardingState = state),
            id = Constants.Firestore.APP_SETTINGS_DOCUMENT_ID,
            inCollection = Constants.Firestore.settings(userId),
        )
    }
}
