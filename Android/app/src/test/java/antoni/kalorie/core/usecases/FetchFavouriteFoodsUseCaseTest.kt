package antoni.kalorie.core.usecases

import antoni.kalorie.core.auth.AuthError
import antoni.kalorie.core.auth.AuthProviderFake
import antoni.kalorie.core.models.FavouriteFoodsDomain
import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.models.FoodMeasure
import antoni.kalorie.core.networking.FavouriteFoodDTO
import antoni.kalorie.core.networking.FavouritesDocumentDTO
import antoni.kalorie.core.networking.FirestoreDataMapper
import antoni.kalorie.core.networking.FirestoreDataProviderFake
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant

class FetchFavouriteFoodsUseCaseTest {

    // MARK: - Tests

    @Test
    fun fetchFavouriteFoods_whenNotAuthenticated_throwsAuthError() = runTest {
        val (sut, _) = makeSUT(userId = null)

        try {
            sut()
            fail("Expected notAuthenticated error")
        } catch (_: AuthError.NotAuthenticated) {
        }
    }

    @Test
    fun fetchFavouriteFoods_readsTheUsersFavouritesDocument() = runTest {
        val (sut, dataProvider) = makeSUT(userId = "user-123")

        sut()

        assertEquals("users/user-123/stats", dataProvider.lastQueriedCollection)
        assertEquals("favourites", dataProvider.lastQueriedId)
    }

    @Test
    fun fetchFavouriteFoods_whenDocumentMissing_returnsNothing() = runTest {
        val (sut, _) = makeSUT()

        assertEquals(FavouriteFoodsDomain(favourites = emptyList(), recommended = emptyList()), sut())
    }

    @Test
    fun fetchFavouriteFoods_ordersFavouritesByFavouritedAtDescending() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedDocument = makeDocument(
            makeDTO(id = "old", czName = "Tvaroh", favouritedAt = Instant.ofEpochSecond(100)),
            makeDTO(id = "new", czName = "Jogurt", favouritedAt = Instant.ofEpochSecond(200)),
        )

        val result = sut()

        assertEquals(listOf("new", "old"), result.favourites.map { it.id })
        assertEquals(listOf("Jogurt", "Tvaroh"), result.favourites.map { it.czName })
    }

    @Test
    fun fetchFavouriteFoods_ordersRecommendationsByTheirOrderAndKeepsFavouritedOnesAmongThem() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedDocument = makeDocument(
            makeDTO(id = "oats", czName = "Ovesné vločky", recommendedOrder = 2),
            makeDTO(id = "egg", czName = "Vejce", favouritedAt = Instant.ofEpochSecond(100), recommendedOrder = 0),
            makeDTO(id = "chicken", czName = "Kuřecí prsa", recommendedOrder = 1),
        )

        val result = sut()

        assertEquals("a favourited recommendation is a favourite", listOf("egg"), result.favourites.map { it.id })
        assertEquals(
            "it stays in the recommended list so that removing the heart brings it back among the recommendations",
            listOf("egg", "chicken", "oats"),
            result.recommended.map { it.id },
        )
    }

    @Test
    fun fetchFavouriteFoods_whenFatSaturatedAndFiberMissingFromStoredDocument_stayNilInsteadOfZero() = runTest {
        val (sut, dataProvider) = makeSUT()
        val json = encoded(makeDTO(id = "12345", czName = "Tvaroh", favouritedAt = Instant.now())).toMutableMap().apply {
            remove("fat_saturated")
            remove("fiber")
        }
        dataProvider.stubbedDocument = FavouritesDocumentDTO(entries = mapOf("12345" to toJson(json)))

        val result = sut()

        assertNull(result.favourites.first().fatSaturated)
        assertNull(result.favourites.first().fiber)
    }

    @Test
    fun fetchFavouriteFoods_roundTripsMillilitreMeasure() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedDocument = makeDocument(makeDTO(id = "12345", czName = "Mléko", favouritedAt = Instant.now(), measure = FoodMeasure.MILLILITRES))

        val result = sut()

        assertEquals(FoodMeasure.MILLILITRES, result.favourites.first().measure)
    }

    @Test
    fun fetchFavouriteFoods_skipsAnUndecodableEntryAndKeepsTheRest() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedDocument = FavouritesDocumentDTO(
            entries = mapOf(
                "broken" to buildJsonObject { put("id", "broken") },
                "12345" to toJson(encoded(makeDTO(id = "12345", czName = "Tvaroh", favouritedAt = Instant.now()))),
            ),
        )

        val result = sut()

        assertEquals(listOf("12345"), result.favourites.map { it.id })
    }

    // MARK: - Helpers

    private fun makeSUT(userId: String? = "test-user"): Pair<FetchFavouriteFoodsUseCase, FirestoreDataProviderFake> {
        val dataProvider = FirestoreDataProviderFake()
        return FetchFavouriteFoodsUseCase(dataProvider, AuthProviderFake(userId = userId)) to dataProvider
    }

    private fun encoded(dto: FavouriteFoodDTO): Map<String, Any?> = FirestoreDataMapper.encode(dto, FavouriteFoodDTO.serializer())

    private fun toJson(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is String -> JsonPrimitive(value)
        is Map<*, *> -> JsonObject(value.entries.associate { (key, item) -> key.toString() to toJson(item) })
        is List<*> -> JsonArray(value.map(::toJson))
        else -> error("Unsupported value")
    }

    private fun makeDocument(vararg dtos: FavouriteFoodDTO): FavouritesDocumentDTO = FavouritesDocumentDTO(entries = dtos.associate { it.id to toJson(encoded(it)) })

    private fun makeDTO(
        id: String,
        czName: String,
        favouritedAt: Instant? = null,
        recommendedOrder: Int? = null,
        measure: FoodMeasure = FoodMeasure.GRAMS,
    ): FavouriteFoodDTO = FavouriteFoodDTO(
        item = FoodItemDomain(
            id = id,
            kind = FoodItemKind.CATALOGUE,
            czName = czName,
            skName = czName,
            engName = "",
            weight = 100.0,
            date = Instant.now(),
            energyKJ = 0.0,
            caloriesPerHundredGrams = 100.0,
            fat = 0.0,
            fatSaturated = 0.0,
            fatUnsaturatedFattyAcids = 0.0,
            carbohydrate = 0.0,
            carbohydratePureSugar = 0.0,
            fiber = 0.0,
            protein = 0.0,
            salt = 0.0,
            measure = measure,
        ),
        favouritedAt = favouritedAt,
        recommendedOrder = recommendedOrder,
    )
}
