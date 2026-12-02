package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthError
import antoni.kalorie.core.auth.AuthProviderFake
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.networking.FavouriteFoodDTO
import antoni.kalorie.core.networking.FavouritesDocumentDataProviderFake
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

class RemoveFavouriteFoodUseCaseTest {

    // MARK: - Tests

    @Test
    fun removeFavouriteFood_whenNotAuthenticated_throwsAuthError() = runTest {
        val (sut, _) = makeSUT(userId = null)

        try {
            sut("12345")
            fail("Expected notAuthenticated error")
        } catch (_: AuthError.NotAuthenticated) {
        }
    }

    @Test
    fun removeFavouriteFood_whenTheFoodIsNotRecommended_deletesItsEntry() = runTest {
        val (sut, dataProvider) = makeSUT(userId = "user-123", entries = listOf(makeEntry(favouritedAt = Instant.now(), recommendedOrder = null)))

        sut("12345")

        assertEquals(listOf("12345"), dataProvider.deletedEntryIds)
        assertEquals("users/user-123/stats", dataProvider.writtenCollection)
        assertEquals("favourites", dataProvider.writtenDocumentId)
        assertEquals(0, dataProvider.writtenEntries.size)
    }

    @Test
    fun removeFavouriteFood_whenTheFoodIsRecommended_keepsItAsARecommendation() = runTest {
        val (sut, dataProvider) = makeSUT(entries = listOf(makeEntry(favouritedAt = Instant.now(), recommendedOrder = 2)))

        sut("12345")

        assertEquals(emptyList<String>(), dataProvider.deletedEntryIds)
        assertNull(dataProvider.writtenEntries.first().favouritedAt)
        assertEquals(2, dataProvider.writtenEntries.first().recommendedOrder)
    }

    @Test
    fun removeFavouriteFood_whenTheEntryIsMissing_writesNothing() = runTest {
        val (sut, dataProvider) = makeSUT(entries = emptyList())

        sut("12345")

        assertEquals(emptyList<String>(), dataProvider.deletedEntryIds)
        assertEquals(0, dataProvider.writtenEntries.size)
    }

    // MARK: - Helpers

    private fun makeSUT(
        userId: String? = "test-user",
        entries: List<FavouriteFoodDTO>? = null,
    ): Pair<RemoveFavouriteFoodUseCase, FavouritesDocumentDataProviderFake> {
        val dataProvider = FavouritesDocumentDataProviderFake(entries = entries)
        return RemoveFavouriteFoodUseCase(dataProvider, AuthProviderFake(userId = userId)) to dataProvider
    }

    private fun makeEntry(favouritedAt: Instant?, recommendedOrder: Int?): FavouriteFoodDTO = FavouriteFoodDTO(
        item = FoodItemDomain(
            id = "12345",
            kind = FoodItemKind.CATALOGUE,
            czName = "Vejce",
            skName = "Vejce",
            engName = "Egg",
            weight = 100.0,
            date = Instant.now(),
            energyKJ = 648.0,
            caloriesPerHundredGrams = 155.0,
            fat = 10.0,
            fatSaturated = 3.0,
            fatUnsaturatedFattyAcids = 3.0,
            carbohydrate = 1.0,
            carbohydratePureSugar = 0.0,
            fiber = 0.0,
            protein = 13.0,
            salt = 0.3,
        ),
        favouritedAt = favouritedAt,
        recommendedOrder = recommendedOrder,
    )
}
