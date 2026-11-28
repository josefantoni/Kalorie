package antoni.kalorie.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

private const val FULL_HEIGHT = 800
private const val KEYBOARD_HEIGHT = 340
private const val DONE_HEIGHT = 60
private const val DONE_OVERLAP = 6
private const val CARD_HEIGHT = 330

class PromptAlertCardPositionTests {
    // MARK: - Functions

    @Test
    fun test_cardY_whenKeyboardIsHidden_centresTheCard() {
        assertEquals((FULL_HEIGHT - CARD_HEIGHT) / 2, cardY(keyboardHeight = 0))
    }

    @Test
    fun test_cardY_whenKeyboardIsHiddenAndCardIsTall_stillCentresTheCard() {
        assertEquals(10, cardY(keyboardHeight = 0, cardHeight = FULL_HEIGHT - 20))
    }

    @Test
    fun test_cardY_whenKeyboardIsOpen_putsTheCardOnDone() {
        val doneTop = FULL_HEIGHT - KEYBOARD_HEIGHT - DONE_HEIGHT

        assertEquals(doneTop + DONE_OVERLAP, cardY(keyboardHeight = KEYBOARD_HEIGHT) + CARD_HEIGHT)
    }

    @Test
    fun test_cardY_whileKeyboardMoves_neverJumps() {
        val positions = (0..KEYBOARD_HEIGHT).map { cardY(keyboardHeight = it) }

        assertTrue(positions.zipWithNext().all { (previous, next) -> abs(next - previous) <= 1 })
    }

    @Test
    fun test_cardY_whenCardDoesNotFit_keepsItsTopOnScreen() {
        assertEquals(0, cardY(keyboardHeight = KEYBOARD_HEIGHT, cardHeight = FULL_HEIGHT))
    }

    private fun cardY(keyboardHeight: Int, cardHeight: Int = CARD_HEIGHT): Int = promptAlertCardY(
        height = FULL_HEIGHT - keyboardHeight,
        keyboardHeight = keyboardHeight,
        doneHeight = DONE_HEIGHT,
        cardHeight = cardHeight,
        doneOverlap = DONE_OVERLAP,
    )
}
