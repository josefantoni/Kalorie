package antoni.kalorie.core.utils

import antoni.kalorie.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlertItemTest {
    // MARK: - Functions

    @Test
    fun test_unknownError_alwaysTellsTheUserToContactUs() {
        assertEquals(R.string.common_error_unknown_message, AlertItem(titleRes = R.string.common_error_unknown).messageRes)
    }

    @Test
    fun test_otherError_hasNoMessageOfItsOwn() {
        assertNull(AlertItem(titleRes = R.string.common_error_offline).messageRes)
    }
}
