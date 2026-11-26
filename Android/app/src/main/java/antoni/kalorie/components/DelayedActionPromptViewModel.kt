package antoni.kalorie.components

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class DelayedActionPromptViewModel(private val sleep: suspend (Long) -> Unit = { delay(it) }) {

    // MARK: - Properties

    private val _areButtonsEnabled = MutableStateFlow(false)
    val areButtonsEnabled: StateFlow<Boolean> = _areButtonsEnabled

    // MARK: - Functions

    suspend fun onAppear() {
        sleep(BUTTON_DELAY_MILLIS)
        _areButtonsEnabled.value = true
    }

    companion object {
        const val BUTTON_DELAY_MILLIS = 3000L
    }
}
