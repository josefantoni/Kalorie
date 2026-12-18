package antoni.kalorie.textkit

private const val EDGE_PUNCTUATION = "()[]{},;:.!?\"'„“”‚‘’«»"

private fun collapseWhitespace(text: String): String = buildString {
    var previousWasWhitespace = false
    for (char in text) {
        val isWhitespace = char.isWhitespace()
        if (!isWhitespace) append(char) else if (!previousWasWhitespace) append(' ')
        previousWasWhitespace = isWhitespace
    }
}

internal fun searchWords(folded: String): List<String> =
    collapseWhitespace(folded).split(" ").map { it.trim { char -> char in EDGE_PUNCTUATION } }.filter { it.isNotEmpty() }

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
    val collapsed = collapseWhitespace(folded)
    if (words.isEmpty()) return SearchQuery(lowercased = lowercased, folded = collapsed, words = listOf(collapsed))
    return SearchQuery(lowercased = lowercased, folded = collapsed.trimStart(), words = words)
}

fun similarNameQuery(name: String): SearchQuery {
    val query = searchQuery(name)
    return query.copy(words = query.words.takeLast(1))
}

fun startsWithSearchQuery(name: String, query: SearchQuery): Boolean {
    val prefix = query.folded.trim()
    if (prefix.isEmpty()) return query.folded.isEmpty()
    return collapseWhitespace(foldDiacritics(name.lowercase())).startsWith(prefix)
}

fun matchesSearchQuery(name: String, query: SearchQuery): Boolean {
    if (startsWithSearchQuery(name, query)) return true
    val unusedNameWords = searchWords(foldDiacritics(name.lowercase())).toMutableList()
    return query.words.sortedByDescending { it.length }.all { word ->
        word.isNotEmpty() && unusedNameWords.remove(unusedNameWords.firstOrNull { it.startsWith(word) })
    }
}
