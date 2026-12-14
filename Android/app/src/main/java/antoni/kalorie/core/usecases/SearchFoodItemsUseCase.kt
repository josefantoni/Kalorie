package antoni.kalorie.core.usecases

import antoni.kalorie.core.models.FoodItemDomain
import antoni.kalorie.core.models.currentLanguageCode
import antoni.kalorie.core.models.displayName
import antoni.kalorie.core.networking.FirestoreDataProviderProtocol
import antoni.kalorie.core.networking.FoodItemDTO
import antoni.kalorie.core.networking.loadArrayContainsAsync
import antoni.kalorie.core.networking.loadHasPrefixAsync
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.textkit.matchesSearchQuery
import antoni.kalorie.textkit.nameLanguage
import antoni.kalorie.textkit.searchQuery
import antoni.kalorie.textkit.similarNameQuery
import antoni.kalorie.textkit.startsWithSearchQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.text.BreakIterator

enum class FoodSearchMode { TYPED, SIMILAR_NAME }

interface SearchFoodItemsUseCaseProtocol {
    suspend operator fun invoke(query: String, languageCode: String? = null, mode: FoodSearchMode = FoodSearchMode.TYPED): List<FoodItemDomain>
}

class SearchFoodItemsUseCase(
    private val dataProvider: FirestoreDataProviderProtocol,
    private val languageCode: () -> String = { currentLanguageCode },
) : SearchFoodItemsUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(query: String, languageCode: String?, mode: FoodSearchMode): List<FoodItemDomain> = coroutineScope {
        if (graphemeCount(query.trim()) < Constants.Search.MINIMUM_QUERY_LENGTH) return@coroutineScope emptyList()
        val searchQuery = when (mode) {
            FoodSearchMode.TYPED -> searchQuery(query)
            FoodSearchMode.SIMILAR_NAME -> similarNameQuery(query)
        }
        val foldedQuery = searchQuery.folded
        val lookupWord = searchQuery.lookupWord
        val tokenLimit = if (searchQuery.words.size > 1) MULTI_WORD_TOKEN_RESULT_LIMIT else RESULT_LIMIT
        val language = languageCode ?: this@SearchFoodItemsUseCase.languageCode()
        val (prefixFields, tokenFields) = searchFields(language)
        val byPrefix = prefixFields.map { field -> async { loadByPrefix(field, foldedQuery) } }
        val byToken = tokenFields.map { field -> async { loadByToken(field, lookupWord, tokenLimit) } }
        val seen = mutableSetOf<String>()
        val (startingWithQuery, others) = (byPrefix + byToken)
            .flatMap { it.await() }
            .filter { seen.add(it.id) }
            .map { it.asDomain() }
            .filter { matchesSearchQuery(it.displayName(language), searchQuery) }
            .partition { startsWithSearchQuery(it.displayName(language), searchQuery) }
        startingWithQuery + others
    }

    // MARK: - Private

    private fun searchFields(language: String): Pair<List<String>, List<String>> = when (nameLanguage(language)) {
        "cs" -> listOf(Constants.Firestore.Field.CZ_NAME_FOLDED) to listOf(Constants.Firestore.Field.CZ_NAME_SEARCH_TERMS)
        "sk" -> listOf(Constants.Firestore.Field.SK_NAME_FOLDED) to listOf(Constants.Firestore.Field.SK_NAME_SEARCH_TERMS)
        else -> listOf(Constants.Firestore.Field.ENG_NAME_FOLDED) to listOf(Constants.Firestore.Field.ENG_NAME_SEARCH_TERMS)
    }

    private suspend fun loadByPrefix(field: String, prefix: String): List<FoodItemDTO> = dataProvider.loadHasPrefixAsync(from = Constants.Firestore.FOOD_ITEMS, field = field, hasPrefix = prefix, limit = RESULT_LIMIT)

    private suspend fun loadByToken(field: String, token: String, limit: Int): List<FoodItemDTO> = dataProvider.loadArrayContainsAsync(from = Constants.Firestore.FOOD_ITEMS, field = field, arrayContains = token, limit = limit)

    private fun graphemeCount(text: String): Int {
        val iterator = BreakIterator.getCharacterInstance()
        iterator.setText(text)
        var count = 0
        while (iterator.next() != BreakIterator.DONE) count++
        return count
    }

    private companion object {
        const val RESULT_LIMIT = 10
        const val MULTI_WORD_TOKEN_RESULT_LIMIT = 50
    }
}
