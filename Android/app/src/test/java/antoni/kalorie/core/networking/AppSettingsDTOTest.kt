package antoni.kalorie.core.networking

import antoni.kalorie.core.models.AppSettingsDomain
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

    // MARK: - Helpers

    private fun makeSUT(settings: AppSettingsDomain = AppSettingsDomain.defaults) = AppSettingsDTO(settings)
}
