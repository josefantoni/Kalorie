package antoni.kalorie.textkit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchQueryTest {

    @Test
    fun words_isTheLastFoldedWord() {
        assertEquals("ml", searchQuery("Polotučné ml").words.last())
    }

    @Test
    fun words_ignoresTrailingSpace() {
        assertEquals("mleko", searchQuery("mléko ").words.last())
    }

    @Test
    fun words_withOnlySpaces_fallsBackToTheWholeFoldedQuery() {
        assertEquals("   ", searchQuery("   ").words.last())
    }

    @Test
    fun query_isLowercasedAndFolded() {
        val query = searchQuery("ROHLÍK")
        assertEquals("rohlík", query.lowercased)
        assertEquals("rohlik", query.folded)
        assertEquals("rohlik", query.words.last())
    }

    @Test
    fun matches_foldedQueryFindsAccentedName() {
        assertTrue(matchesSearchQuery("Rohlík", searchQuery("rohlik")))
    }

    @Test
    fun matches_accentedQueryFindsPlainName() {
        assertTrue(matchesSearchQuery("Rohlik", searchQuery("rohlík")))
    }

    @Test
    fun matches_nonFirstWordThroughTheTokens() {
        assertTrue(matchesSearchQuery("Polotučné mléko", searchQuery("mlék")))
    }

    @Test
    fun matches_fullNamePrefixWithMultiWordQuery() {
        assertTrue(matchesSearchQuery("Polotučné mléko", searchQuery("polotučné ml")))
    }

    @Test
    fun matches_isPrefixPerWordNotSubstring() {
        assertFalse(matchesSearchQuery("Polotučné mléko", searchQuery("léko")))
    }

    @Test
    fun matches_emptyQueryMatchesEverything() {
        assertTrue(matchesSearchQuery("Rohlík", searchQuery("")))
    }

    @Test
    fun matches_wordWrappedInParentheses() {
        assertTrue(matchesSearchQuery("Jahodová marmeláda (džem)", searchQuery("džem")))
    }

    @Test
    fun words_ignoresWrappingPunctuation() {
        assertEquals("dzem", searchQuery("(džem)").words.last())
    }

    @Test
    fun words_withOnlyPunctuation_fallsBackToTheWholeFoldedQuery() {
        assertEquals("(", searchQuery("(").words.last())
    }

    @Test
    fun matches_punctuationOnlyQueryMatchesNothing() {
        assertFalse(matchesSearchQuery("Jahodová marmeláda (džem)", searchQuery(")")))
    }

    @Test
    fun matches_everyTypedWordMustMatch() {
        assertFalse(matchesSearchQuery("Choco Mini Stars Milka", searchQuery("Kuřecí st")))
    }

    @Test
    fun matches_wordsInAnyOrder() {
        assertTrue(matchesSearchQuery("Kuřecí stehno syrové", searchQuery("stehno kuř")))
    }

    @Test
    fun matches_multiWordQueryRejectsANameWithOnlyTheLastWord() {
        assertFalse(matchesSearchQuery("Goat Cheese", searchQuery("Sýr che")))
        assertTrue(matchesSearchQuery("Sýr cheddar", searchQuery("Sýr che")))
    }

    @Test
    fun startsWith_ignoresTrailingSpace() {
        assertTrue(startsWithSearchQuery("Mléko polotučné", searchQuery("mléko ")))
    }

    @Test
    fun startsWith_isFalseForANameThatOnlyContainsTheWord() {
        val query = searchQuery("mléko")

        assertFalse(startsWithSearchQuery("Polotučné mléko", query))
        assertTrue(matchesSearchQuery("Polotučné mléko", query))
    }

    @Test
    fun matches_spacesOnlyQueryMatchesNothing() {
        assertFalse(matchesSearchQuery("Rohlík", searchQuery("   ")))
    }

    @Test
    fun similarName_matchesByTheLastWordOnly() {
        assertTrue(matchesSearchQuery("Bílý jogurt", similarNameQuery("Olma jogurt bílý")))
        assertFalse(matchesSearchQuery("Bílý jogurt", searchQuery("Olma jogurt bílý")))
    }

    @Test
    fun lookupWord_onATieIsTheFirstWord() {
        assertEquals("syr", searchQuery("sýr che").lookupWord)
        assertEquals("che", searchQuery("che sýr").lookupWord)
    }

    @Test
    fun folded_dropsLeadingSpacesAndCollapsesInnerSpaces() {
        assertEquals("mleko polotucne", searchQuery("  Mléko   polotučné").folded)
    }

    @Test
    fun folded_keepsASingleTrailingSpace() {
        assertEquals("mleko ", searchQuery("mléko  ").folded)
    }

    @Test
    fun startsWith_ignoresDoubleSpaceBetweenTypedWords() {
        assertTrue(startsWithSearchQuery("Kuřecí stehno", searchQuery("kuřecí  stehno")))
    }

    @Test
    fun lookupWord_isTheLongestWord() {
        assertEquals("stehno", searchQuery("stehno kuř").lookupWord)
        assertEquals("mleko", searchQuery("mléko p").lookupWord)
    }
}
