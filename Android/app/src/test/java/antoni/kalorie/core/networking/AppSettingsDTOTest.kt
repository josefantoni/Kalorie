package antoni.kalorie.core.networking

import antoni.kalorie.core.models.AppSettingsDomain
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.HeightUnit
import kotlinx.serialization.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AppSettingsDTOTest {

    // MARK: - Tests

    @Test
    fun domainWithoutAnOnboardingState_doesNotEncodeTheField_soTheMergeKeepsTheStoredOne() {
        val encoded = FirestoreDataMapper.encode(makeSUT(), serializer<AppSettingsDTO>())

        assertFalse(encoded.containsKey("onboarding_state"))
    }

    @Test
    fun anUnknownOnboardingState_survivesTheRoundTripUnchanged_soSavingSettingsDoesNotRewriteIt() {
        val stored = FirestoreDataMapper.decode(mapOf("onboarding_state" to "partial"), serializer<AppSettingsDTO>())

        val encoded = FirestoreDataMapper.encode(makeSUT(stored.asDomain()), serializer<AppSettingsDTO>())

        assertEquals("partial", encoded["onboarding_state"])
    }

    @Test
    fun missingHeightUnit_followsThePoundsUnit_soExistingPoundUsersKeepFeetAndInches() {
        assertEquals(HeightUnit.FT, AppSettingsDTO(bodyWeightUnit = "lb").asDomain().heightUnit)
    }

    @Test
    fun missingHeightUnit_followsTheKilogramsUnitAsCentimetres() {
        assertEquals(HeightUnit.CM, AppSettingsDTO(bodyWeightUnit = "kg").asDomain().heightUnit)
        assertEquals(HeightUnit.CM, AppSettingsDTO().asDomain().heightUnit)
    }

    @Test
    fun unknownHeightUnit_isReadLikeAMissingOne() {
        assertEquals(HeightUnit.FT, AppSettingsDTO(bodyWeightUnit = "lb", heightUnit = "yard").asDomain().heightUnit)
        assertEquals(HeightUnit.CM, AppSettingsDTO(bodyWeightUnit = "kg", heightUnit = "yard").asDomain().heightUnit)
    }

    @Test
    fun storedHeightUnit_winsOverTheWeightUnit() {
        assertEquals(HeightUnit.CM, AppSettingsDTO(bodyWeightUnit = "lb", heightUnit = "cm").asDomain().heightUnit)
        assertEquals(HeightUnit.FT, AppSettingsDTO(bodyWeightUnit = "kg", heightUnit = "ft").asDomain().heightUnit)
    }

    @Test
    fun heightUnitOnlyDto_encodesNothingElse_soTheMergeKeepsTheOtherSettings() {
        val encoded = FirestoreDataMapper.encode(AppSettingsDTO(heightUnit = "ft"), serializer<AppSettingsDTO>())

        assertEquals(mapOf<String, Any?>("height_unit" to "ft"), encoded)
    }

    @Test
    fun bodyWeightUnitOnlyDto_encodesNothingElse_soTheMergeKeepsTheOtherSettings() {
        val encoded = FirestoreDataMapper.encode(AppSettingsDTO(bodyWeightUnit = "lb"), serializer<AppSettingsDTO>())

        assertEquals(mapOf<String, Any?>("body_weight_unit" to "lb"), encoded)
    }

    @Test
    fun domainRoundTrip_keepsBothUnitsIndependent() {
        val settings = AppSettingsDomain(showBodyWeight = true, bodyWeightUnit = BodyWeightUnit.KG, heightUnit = HeightUnit.FT)

        assertEquals(settings, AppSettingsDTO(settings).asDomain())
    }

    // MARK: - Helpers

    private fun makeSUT(settings: AppSettingsDomain = AppSettingsDomain.defaults) = AppSettingsDTO(settings)
}
