package antoni.kalorie.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptCardInputTests {
    // MARK: - Functions

    @Test
    fun test_isSubmittable_isFalseForBlankText() {
        assertFalse(makeSUT(" \n ").isSubmittable)
    }

    @Test
    fun test_isSubmittable_allowsTextAtTheLimitWithSurroundingWhitespace() {
        assertTrue(makeSUT("  abc\n", maxLength = 3).isSubmittable)
    }

    @Test
    fun test_isSubmittable_countsTheLimitInUtf16Units() {
        val sut = makeSUT("ab😀", maxLength = 3)

        assertEquals(4, sut.length)
        assertTrue(sut.isOverLimit)
        assertFalse(sut.isSubmittable)
    }

    @Test
    fun test_isSubmittable_hasNoLimitWithoutMaxLength() {
        assertTrue(makeSUT("a".repeat(10_000)).isSubmittable)
    }

    private fun makeSUT(text: String, maxLength: Int? = null) = PromptCardInput(placeholder = "", text = text, onTextChange = {}, maxLength = maxLength)
}
