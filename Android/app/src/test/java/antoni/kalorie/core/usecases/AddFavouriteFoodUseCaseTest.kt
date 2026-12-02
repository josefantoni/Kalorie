package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthError
import antoni.kalorie.core.auth.AuthProviderFake
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.models.FoodMeasure
import antoni.kalorie.core.networking.FavouriteFoodDTO
import antoni.kalorie.core.networking.FavouritesDocumentDataProviderFake
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

class AddFavouriteFoodUseCaseTest {

    // MARK: - Tests

    @Test
    fun addFavouriteFood_whenNotAuthenticated_throwsAuthError() = runTest {
        val (sut, _) = makeSUT(userId = null)

        try {
            sut(makeItem())
            fail("Expected notAuthenticated error")
        } catch (_: AuthError.NotAuthenticated) {
        }
    }

    @Test
    fun addFavouriteFood_writesTheEntryIntoTheUsersFavouritesDocument() = runTest {
        val (sut, dataProvider) = makeSUT(userId = "user-123")

        sut(makeItem(id = "12345"))

        assertEquals("users/user-123/stats", dataProvider.writtenCollection)
        assertEquals("favourites", dataProvider.writtenDocumentId)
        assertEquals(listOf("12345"), dataProvider.writtenEntries.map { it.id })
        assertNotNull(dataProvider.writtenEntries.first().favouritedAt)
    }

    @Test
    fun addFavouriteFood_storesTheItemsKindAsFoodItemKind() = runTest {
        val (sut, dataProvider) = makeSUT()

        sut(makeItem(kind = FoodItemKind.EXTERNAL))

        assertEquals(FoodItemKind.EXTERNAL, dataProvider.writtenEntries.first().foodItemKind)
    }

    @Test
    fun addFavouriteFood_storesTheItemsMeasure() = runTest {
        val (sut, dataProvider) = makeSUT()

        sut(makeItem(measure = FoodMeasure.MILLILITRES))

        assertEquals("millilitres", dataProvider.writtenEntries.first().measureUnit)
    }

    @Test
    fun addFavouriteFood_whenTheFoodIsRecommended_keepsItsRecommendedOrder() = runTest {
        val recommendation = FavouriteFoodDTO(makeItem(), favouritedAt = null, recommendedOrder = 3)
        val (sut, dataProvider) = makeSUT(entries = listOf(recommendation))

        sut(makeItem())

        assertEquals("without the order, removing the heart later would not bring the food back among the recommendations", 3, dataProvider.writtenEntries.first().recommendedOrder)
        assertNotNull(dataProvider.writtenEntries.first().favouritedAt)
    }

    @Test
    fun addFavouriteFood_whenTheFoodIsNotRecommended_writesNoRecommendedOrder() = runTest {
        val (sut, dataProvider) = makeSUT(entries = emptyList())

        sut(makeItem())

        assertNull(dataProvider.writtenEntries.first().recommendedOrder)
    }

    // MARK: - Helpers

    private fun makeSUT(
        userId: String? = "test-user",
        entries: List<FavouriteFoodDTO>? = null,
    ): Pair<AddFavouriteFoodUseCase, FavouritesDocumentDataProviderFake> {
        val dataProvider = FavouritesDocumentDataProviderFake(entries = entries)
        return AddFavouriteFoodUseCase(dataProvider, AuthProviderFake(userId = userId)) to dataProvider
    }

    private fun makeItem(
        id: String = "12345",
        kind: FoodItemKind = FoodItemKind.CATALOGUE,
        measure: FoodMeasure = FoodMeasure.GRAMS,
    ): FoodItemDomain = FoodItemDomain(
        id = id,
        kind = kind,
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
        measure = measure,
    )
}
