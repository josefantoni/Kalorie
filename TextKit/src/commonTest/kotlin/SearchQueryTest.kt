package antoni.kalorie.textkit

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchQueryTest {

    @Test
    fun words_areTheFoldedWordsInTypedOrder() {
        assertEquals(listOf("polotucne", "ml"), searchQuery("Polotučné ml").words)
    }

    @Test
    fun words_ignoresTrailingSpace() {
        assertEquals(listOf("mleko"), searchQuery("mléko ").words)
    }

    @Test
    fun words_withOnlySpaces_fallsBackToTheWholeFoldedQuery() {
        assertEquals(listOf(" "), searchQuery("   ").words)
    }

    @Test
    fun words_splitsOnTabsAndNewlines() {
        assertEquals(listOf("mleko", "polotucne"), searchQuery("mléko\tpolotučné").words)
        assertEquals(listOf("mleko", "polotucne"), searchQuery("mléko\npolotučné").words)
    }

    @Test
    fun words_splitsOnNonBreakingSpace() {
        assertEquals(listOf("mleko", "polotucne"), searchQuery("\u00A0mléko\u00A0polotučné").words)
    }

    @Test
    fun matches_nameSeparatedByNonBreakingSpace() {
        assertTrue(matchesSearchQuery("Polotučné\u00A0mléko", searchQuery("mléko polotučné")))
    }

    @Test
    fun query_collapsesAnyWhitespaceRunAndDropsLeadingWhitespace() {
        assertEquals("mleko polotucne", searchQuery("\u00A0 mléko\t\u00A0polotučné").folded)
    }

    @Test
    fun query_isLowercasedAndFolded() {
        val query = searchQuery("ROHLÍK")
        assertEquals("rohlík", query.lowercased)
        assertEquals("rohlik", query.folded)
        assertEquals(listOf("rohlik"), query.words)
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
        assertEquals(listOf("dzem"), searchQuery("(džem)").words)
    }

    @Test
    fun words_withOnlyPunctuation_fallsBackToTheWholeFoldedQuery() {
        assertEquals(listOf("("), searchQuery("(").words)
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
    fun matches_oneNameWordCannotSatisfyTwoTypedWords() {
        assertFalse(matchesSearchQuery("Kuřecí prsa", searchQuery("kuřecí k")))
        assertFalse(matchesSearchQuery("Sýr eidam", searchQuery("sýr s")))
        assertTrue(matchesSearchQuery("Sýr smetanový", searchQuery("sýr s")))
    }

    @Test
    fun matches_shorterTypedWordDoesNotStealTheWordALongerOneNeeds() {
        assertTrue(matchesSearchQuery("Kuřecí sýr salát", searchQuery("s sýr")))
        assertFalse(matchesSearchQuery("Kuřecí sýr", searchQuery("s sýr")))
    }

    @Test
    fun matches_queryWithTabBetweenWords() {
        assertTrue(matchesSearchQuery("Polotučné mléko", searchQuery("mléko\tpolotučné")))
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
    fun startsWith_ignoresAnyWhitespaceRunInTheName() {
        assertTrue(startsWithSearchQuery("Mléko\u00A0polotučné", searchQuery("mléko polotučné")))
        assertTrue(startsWithSearchQuery("Mléko \t polotučné", searchQuery("mléko polotučné")))
    }

    @Test
    fun words_withOnlyAnyWhitespace_behaveLikeOnlySpaces() {
        assertEquals(searchQuery("   ").words, searchQuery("\t").words)
        assertEquals(searchQuery("   ").words, searchQuery("\u00A0\u00A0").words)
        assertFalse(matchesSearchQuery("Rohlík", searchQuery("\u00A0")))
        assertFalse(matchesSearchQuery("Rohlík", searchQuery("\t")))
    }

    @Test
    fun folded_withOnlyAnyWhitespace_isCollapsedLikeWords() {
        assertEquals(" ", searchQuery("   ").folded)
        assertEquals(" ", searchQuery("\t\t").folded)
        assertEquals(" ", searchQuery("\u00A0\u00A0").folded)
    }

    @Test
    fun whitespace_isTheSameSetOnEveryPlatformAndInTheCatalogueScripts() {
        val expected = (0x0009..0x000D) + (0x001C..0x0020) + 0x00A0 + 0x1680 + (0x2000..0x200A) +
            0x2028 + 0x2029 + 0x202F + 0x205F + 0x3000
        val actual = (0..0xFFFF).filter { it.toChar().isWhitespace() }
        assertEquals(expected, actual)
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
