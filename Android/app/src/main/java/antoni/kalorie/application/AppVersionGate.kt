package antoni.kalorie.application

import androidx.lifecycle.ViewModel
import antoni.kalorie.core.models.AppVersion
import antoni.kalorie.core.usecases.FetchMinimumVersionUseCaseProtocol
import antoni.kalorie.core.utils.Constants
import antoni.kalorie.core.utils.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first

interface VersionGateStatus {
    suspend fun waitUntilAnswered(): Boolean
}

class AppVersionGate(
    private val fetchMinimumVersion: FetchMinimumVersionUseCaseProtocol,
    private val currentVersion: AppVersion?,
) : ViewModel(),
    VersionGateStatus {

    // MARK: - Properties

    private val _isUpdateRequired = MutableStateFlow(false)
    val isUpdateRequired: StateFlow<Boolean> = _isUpdateRequired

    private val _hasAnswered = MutableStateFlow(false)
    val hasAnswered: StateFlow<Boolean> = _hasAnswered

    private var runningCheckCount = 0

    // MARK: - Functions

    override suspend fun waitUntilAnswered(): Boolean {
        _hasAnswered.first { it }
        return _isUpdateRequired.value
    }

    suspend fun check() {
        val current = currentVersion
        if (current == null) {
            _hasAnswered.value = true
            return
        }
        runningCheckCount += 1
        var didRead = false
        try {
            val minimum = fetchMinimumVersion()
            _isUpdateRequired.value = minimum != null && current < minimum
            didRead = true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.error(error, Constants.LogCategory.APP_VERSION)
        } finally {
            runningCheckCount -= 1
        }
        // A failed check must not answer while another one can still require the update.
        if (didRead || runningCheckCount == 0) _hasAnswered.value = true
    }
}
