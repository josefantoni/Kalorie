package antoni.kalorie.core.usecases

import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.FoodItemKind
import antoni.kalorie.core.networking.FirestoreDataMapper
import antoni.kalorie.core.networking.FirestoreDataProviderFake
import antoni.kalorie.core.networking.FoodItemDTO
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class SearchFoodItemsUseCaseTest {

    // MARK: - Tests

    @Test
    fun search_mergesResultsFromThePrefixAndTokenFields() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByPrefixField = mapOf("cz_name_folded" to listOf(makeDTO(id = "1", czName = "Tvaroh")))
        dataProvider.stubbedByArrayContainsField = mapOf("cz_name_search_terms" to listOf(makeDTO(id = "2", czName = "Měkký tvaroh")))

        val result = sut(query = "tv")

        assertEquals(setOf("1", "2"), result.map { it.id }.toSet())
    }

    @Test
    fun search_matchesOnlyTheNameInTheAppLanguage() = runTest {
        val (sut, dataProvider) = makeSUT(languageCode = "en")
        val dto = makeDTO(id = "1", czName = "Hovězí maso", engName = "Beef")
        dataProvider.stubbedByPrefixField = mapOf("cz_name_folded" to listOf(dto), "eng_name_folded" to listOf(dto))

        val byHiddenName = sut(query = "hov")
        val byDisplayedName = sut(query = "bee")

        assertEquals(emptyList<FoodItemDomain>(), byHiddenName)
        assertEquals(listOf("1"), byDisplayedName.map { it.id })
    }

    @Test
    fun search_withSingleCharacter_doesNotQueryFirestore() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByPrefixField = mapOf("cz_name_folded" to listOf(makeDTO(id = "1")))

        val single = sut(query = "m")
        val padded = sut(query = " m ")

        assertEquals(emptyList<FoodItemDomain>(), single)
        assertEquals(emptyList<FoodItemDomain>(), padded)
        assertEquals(emptyList<String>(), dataProvider.queriedSearchFields.toList())
    }

    @Test
    fun search_withSingleGraphemeCluster_doesNotQueryFirestore() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByPrefixField = mapOf("cz_name_folded" to listOf(makeDTO(id = "1")))

        val emoji = sut(query = "\uD83D\uDE00")
        val decomposed = sut(query = "e\u0301")

        assertEquals(emptyList<FoodItemDomain>(), emoji)
        assertEquals(emptyList<FoodItemDomain>(), decomposed)
        assertEquals(emptyList<String>(), dataProvider.queriedSearchFields.toList())
    }

    @Test
    fun search_withTwoCharacters_queriesFirestore() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByPrefixField = mapOf("cz_name_folded" to listOf(makeDTO(id = "1")))

        val result = sut(query = "tv")

        assertEquals(listOf("1"), result.map { it.id })
        assertEquals(setOf("cz_name_folded", "cz_name_search_terms"), dataProvider.queriedSearchFields.toSet())
    }

    @Test
    fun search_whenEnergyKJMissing_computesItFromMacrosInsteadOfZero() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByPrefixField = mapOf(
            "cz_name_folded" to listOf(makeDTOMissingEnergyKJ(fat = 10.0, carbohydrate = 20.0, protein = 5.0)),
        )

        val result = sut(query = "tv")

        // 10g fat + 20g carbohydrate + 5g protein = 370 + 340 + 85 = 795 kJ — a missing source
        // value must not silently read as 0 kJ for a food that clearly has energy.
        assertEquals(795.0, result.first().energyKJ, 0.0)
    }

    @Test
    fun search_withQueryMissingDiacritics_matchesFoldedNameField() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByPrefixField = mapOf("cz_name_folded" to listOf(makeDTO(id = "1", czName = "Rohlík")))

        val result = sut(query = "rohlik")

        assertEquals(listOf("1"), result.map { it.id })
    }

    @Test
    fun search_matchesASecondWordByItsToken() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByArrayContainsField = mapOf(
            "cz_name_search_terms" to listOf(makeDTO(id = "1", czName = "Polotučné mléko")),
        )

        val result = sut(query = "mlék")

        assertEquals(listOf("1"), result.map { it.id })
        assertEquals("mlek", dataProvider.arrayContainsValuesByField["cz_name_search_terms"])
    }

    @Test
    fun search_withMultiWordQuery_matchesTokenFieldByTheLongestWord() = runTest {
        val (sut, dataProvider) = makeSUT()

        sut(query = "polotučné mlék")

        assertEquals("polotucne", dataProvider.arrayContainsValuesByField["cz_name_search_terms"])
    }

    @Test
    fun search_withTwoEquallyLongWords_looksUpTheFirstOne() = runTest {
        val (sut, dataProvider) = makeSUT()

        sut(query = "sýr che")

        assertEquals("syr", dataProvider.arrayContainsValuesByField["cz_name_search_terms"])
    }

    @Test
    fun search_listsAPrefixResultAboveATokenResultThatOnlyContainsTheQuery() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByPrefixField = mapOf("cz_name_folded" to listOf(makeDTO(id = "starts", czName = "Mléko kozí")))
        dataProvider.stubbedByArrayContainsField = mapOf(
            "cz_name_search_terms" to listOf(makeDTO(id = "contains", czName = "Polotučné mléko"), makeDTO(id = "starts", czName = "Mléko kozí")),
        )

        val result = sut(query = "mléko")

        assertEquals(listOf("starts", "contains"), result.map { it.id })
    }

    @Test
    fun search_withTwoWords_readsMoreTokenResultsThanWithOne() = runTest {
        val (sut, dataProvider) = makeSUT()

        sut(query = "mléko")
        val oneWord = dataProvider.arrayContainsLimitsByField["cz_name_search_terms"]
        sut(query = "polotučné mléko")
        val twoWords = dataProvider.arrayContainsLimitsByField["cz_name_search_terms"]

        assertEquals(10, oneWord)
        assertEquals(50, twoWords)
    }

    @Test
    fun search_dropsATokenResultMissingOneOfTheTypedWords() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByArrayContainsField = mapOf(
            "cz_name_search_terms" to listOf(makeDTO(id = "1", czName = "Choco Mini Stars Milka")),
        )

        val result = sut(query = "Kuřecí st")

        assertEquals(emptyList<FoodItemDomain>(), result)
    }

    @Test
    fun search_listsNamesStartingWithTheQueryFirst() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByArrayContainsField = mapOf(
            "cz_name_search_terms" to listOf(makeDTO(id = "contains", czName = "Polotučné mléko"), makeDTO(id = "starts", czName = "Mléko kozí")),
        )

        val result = sut(query = "mléko")

        assertEquals(listOf("starts", "contains"), result.map { it.id })
    }

    @Test
    fun search_inSimilarNameMode_looksUpTheLastWordAndKeepsAReorderedName() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByArrayContainsField = mapOf("cz_name_search_terms" to listOf(makeDTO(id = "1", czName = "Bílý jogurt")))

        val result = sut(query = "Olma jogurt bílý", languageCode = "cs", mode = FoodSearchMode.SIMILAR_NAME)

        assertEquals("bily", dataProvider.arrayContainsValuesByField["cz_name_search_terms"])
        assertEquals(10, dataProvider.arrayContainsLimitsByField["cz_name_search_terms"])
        assertEquals(listOf("1"), result.map { it.id })
    }

    @Test
    fun search_withResultFromBothPrefixAndTokenFields_deduplicatesById() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByPrefixField = mapOf("cz_name_folded" to listOf(makeDTO(id = "1", czName = "Mléko")))
        dataProvider.stubbedByArrayContainsField = mapOf("cz_name_search_terms" to listOf(makeDTO(id = "1", czName = "Mléko")))

        val result = sut(query = "mlék")

        assertEquals(1, result.size)
    }

    @Test
    fun search_mergesPrefixResultsBeforeTokenResults() = runTest {
        val (sut, dataProvider) = makeSUT()
        dataProvider.stubbedByPrefixField = mapOf("cz_name_folded" to listOf(makeDTO(id = "czFolded")))
        dataProvider.stubbedByArrayContainsField = mapOf("cz_name_search_terms" to listOf(makeDTO(id = "czToken")))

        val result = sut(query = "tv")

        assertEquals(
            "the concatenation is the user-visible order — a client that merges in another order shows a different list",
            listOf("czFolded", "czToken"),
            result.map { it.id },
        )
    }

    @Test
    fun search_onSlovakDevice_queriesOnlyTheTwoSlovakFields() = runTest {
        val (sut, dataProvider) = makeSUT(languageCode = "sk")
        dataProvider.stubbedByPrefixField = mapOf("sk_name_folded" to listOf(makeDTO(id = "1", czName = "Mléko", skName = "Mlieko")))

        val result = sut(query = "mlie")

        assertEquals(setOf("sk_name_folded", "sk_name_search_terms"), dataProvider.queriedSearchFields.toSet())
        assertEquals(2, dataProvider.queriedSearchFields.size)
        assertEquals(listOf("1"), result.map { it.id })
    }

    @Test
    fun search_withExplicitLanguage_queriesThatLanguageInsteadOfTheDevices() = runTest {
        val (sut, dataProvider) = makeSUT(languageCode = "cs")
        dataProvider.stubbedByPrefixField = mapOf("sk_name_folded" to listOf(makeDTO(id = "1", czName = "Brambory", skName = "Zemiaky")))

        val result = sut(query = "zemiaky", languageCode = "sk")

        assertEquals(setOf("sk_name_folded", "sk_name_search_terms"), dataProvider.queriedSearchFields.toSet())
        assertEquals("the displayed-name filter must follow the explicit language too, or the Slovak match is dropped on a Czech device", listOf("1"), result.map { it.id })
    }

    @Test
    fun search_onSlovakDevice_doesNotMatchTheCzechSpelling() = runTest {
        val (sut, dataProvider) = makeSUT(languageCode = "sk")
        dataProvider.stubbedByPrefixField = mapOf("sk_name_folded" to listOf(makeDTO(id = "1", czName = "Brambory", skName = "Zemiaky")))

        val result = sut(query = "bram")

        assertEquals(emptyList<FoodItemDomain>(), result)
    }

    @Test
    fun search_onCzechDevice_queriesOnlyTheTwoCzechFields() = runTest {
        val (sut, dataProvider) = makeSUT(languageCode = "cs")
        dataProvider.stubbedByPrefixField = mapOf("cz_name_folded" to listOf(makeDTO(id = "1", czName = "Mléko", skName = "Mlieko")))

        val result = sut(query = "mlé")

        assertEquals(setOf("cz_name_folded", "cz_name_search_terms"), dataProvider.queriedSearchFields.toSet())
        assertEquals(2, dataProvider.queriedSearchFields.size)
        assertEquals(listOf("1"), result.map { it.id })
    }

    @Test
    fun search_onEnglishDevice_queriesOnlyTheTwoEnglishFields() = runTest {
        val (sut, dataProvider) = makeSUT(languageCode = "en")
        dataProvider.stubbedByPrefixField = mapOf("eng_name_folded" to listOf(makeDTO(id = "1", czName = "Mléko", engName = "Milk")))

        val result = sut(query = "mi")

        assertEquals(
            "every catalogue item has a non-empty English name, so the Czech fallback queries are gone",
            setOf("eng_name_folded", "eng_name_search_terms"),
            dataProvider.queriedSearchFields.toSet(),
        )
        assertEquals(2, dataProvider.queriedSearchFields.size)
        assertEquals(listOf("1"), result.map { it.id })
    }

    @Test
    fun search_onOtherLanguageDevice_queriesTheEnglishFields() = runTest {
        val (sut, dataProvider) = makeSUT(languageCode = "de")

        sut(query = "mi")

        assertEquals(setOf("eng_name_folded", "eng_name_search_terms"), dataProvider.queriedSearchFields.toSet())
    }

    // MARK: - Helpers

    private fun makeSUT(languageCode: String = "cs"): Pair<SearchFoodItemsUseCase, FirestoreDataProviderFake> {
        val dataProvider = FirestoreDataProviderFake()
        val sut = SearchFoodItemsUseCase(dataProvider = dataProvider, languageCode = { languageCode })
        return sut to dataProvider
    }

    private fun makeDTO(
        id: String = "8594004428464",
        czName: String = "Tvaroh",
        skName: String = czName,
        engName: String = czName,
        fat: Double = 0.5,
        carbohydrate: Double = 4.0,
        protein: Double = 13.0,
    ): FoodItemDTO = FoodItemDTO(
        FoodItemDomain(
            id = id,
            kind = FoodItemKind.CATALOGUE,
            czName = czName,
            skName = skName,
            engName = engName,
            weight = 100.0,
            date = Instant.now(),
            energyKJ = 335.0,
            caloriesPerHundredGrams = 80.0,
            fat = fat,
            fatSaturated = null,
            fatUnsaturatedFattyAcids = 0.2,
            carbohydrate = carbohydrate,
            carbohydratePureSugar = 3.0,
            fiber = null,
            protein = protein,
            salt = 0.1,
        ),
    )

    private fun makeDTOMissingEnergyKJ(fat: Double, carbohydrate: Double, protein: Double): FoodItemDTO {
        val json = FirestoreDataMapper.encode(makeDTO(fat = fat, carbohydrate = carbohydrate, protein = protein), FoodItemDTO.serializer())
            .toMutableMap()
        json.remove("energy_kj")
        return FirestoreDataMapper.decode(json, FoodItemDTO.serializer())
    }
}
