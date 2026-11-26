package antoni.kalorie.components

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DelayedActionPromptViewModelTest {

    // MARK: - Tests

    @Test
    fun buttonsStayDisabledForTheWholeThreeSeconds_thenEnable() = runTest {
        val requested = mutableListOf<Long>()
        val enabledDuringTheWait = mutableListOf<Boolean>()
        lateinit var sut: DelayedActionPromptViewModel
        sut = DelayedActionPromptViewModel { millis ->
            requested += millis
            enabledDuringTheWait += sut.areButtonsEnabled.value
        }

        sut.onAppear()

        assertEquals(listOf(3000L), requested)
        assertEquals(listOf(false), enabledDuringTheWait)
        assertTrue(sut.areButtonsEnabled.value)
    }

    @Test
    fun whenTheAlertGoesAwayDuringTheDelay_theButtonsNeverEnable() = runTest {
        val sut = DelayedActionPromptViewModel { throw CancellationException() }

        runCatching { sut.onAppear() }

        assertFalse(sut.areButtonsEnabled.value)
    }
}
