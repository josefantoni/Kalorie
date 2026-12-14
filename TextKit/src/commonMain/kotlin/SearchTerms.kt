package antoni.kalorie.textkit

private const val EDGE_PUNCTUATION = "()[]{},;:.!?\"'„“”‚‘’«»"
private val WHITESPACE_RUN = Regex("\\s+")

internal fun searchWords(folded: String): List<String> =
    folded.split(" ").map { it.trim { char -> char in EDGE_PUNCTUATION } }.filter { it.isNotEmpty() }

fun searchTerms(input: String): List<String> =
    searchWords(foldDiacritics(input.lowercase()))
        .flatMap { word -> (1..word.length).map { length -> word.take(length) } }
        .distinct()

data class SearchQuery(val lowercased: String, val folded: String, val words: List<String>) {
    val lookupWord: String
        get() = words.maxBy { it.length }
}

fun searchQuery(query: String): SearchQuery {
    val lowercased = query.lowercase()
    val folded = foldDiacritics(lowercased)
    val words = searchWords(folded)
    if (words.isEmpty()) return SearchQuery(lowercased = lowercased, folded = folded, words = listOf(folded))
    return SearchQuery(lowercased = lowercased, folded = folded.trimStart().replace(WHITESPACE_RUN, " "), words = words)
}

fun similarNameQuery(name: String): SearchQuery {
    val query = searchQuery(name)
    return query.copy(words = query.words.takeLast(1))
}

fun startsWithSearchQuery(name: String, query: SearchQuery): Boolean {
    val prefix = query.folded.trim()
    if (prefix.isEmpty()) return query.folded.isEmpty()
    return foldDiacritics(name.lowercase()).startsWith(prefix)
}

fun matchesSearchQuery(name: String, query: SearchQuery): Boolean {
    if (startsWithSearchQuery(name, query)) return true
    val nameWords = searchWords(foldDiacritics(name.lowercase()))
    return query.words.all { word -> word.isNotEmpty() && nameWords.any { it.startsWith(word) } }
}
