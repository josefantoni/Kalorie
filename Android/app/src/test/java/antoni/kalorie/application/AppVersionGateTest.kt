package antoni.kalorie.application

import antoni.kalorie.core.models.AppVersion
import antoni.kalorie.core.usecases.FetchMinimumVersionUseCaseFake
import antoni.kalorie.core.usecases.FetchMinimumVersionUseCaseProtocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppVersionGateTest {

    // MARK: - Tests

    @Test
    fun check_whenCurrentIsBelowMinimum_requiresUpdate() = runTest {
        val sut = makeSUT(current = "1.0", minimum = "1.0.1")

        sut.check()

        assertTrue(sut.isUpdateRequired.value)
    }

    @Test
    fun check_whenCurrentEqualsMinimum_doesNotRequireUpdate() = runTest {
        val sut = makeSUT(current = "1.0.1", minimum = "1.0.1")

        sut.check()

        assertFalse(sut.isUpdateRequired.value)
    }

    @Test
    fun check_whenNoMinimumIsSet_doesNotRequireUpdate() = runTest {
        val sut = makeSUT(current = "1.0", minimum = null)

        sut.check()

        assertFalse(sut.isUpdateRequired.value)
    }

    @Test
    fun check_whenCurrentVersionDoesNotParse_doesNotRequireUpdate() = runTest {
        val sut = makeSUT(current = null, minimum = "9.0")

        sut.check()

        assertFalse(sut.isUpdateRequired.value)
    }

    @Test
    fun check_whenReadFails_doesNotRequireUpdate() = runTest {
        val sut = makeSUT(current = "1.0", minimum = "9.0", shouldThrow = true)

        sut.check()

        assertFalse(sut.isUpdateRequired.value)
    }

    @Test
    fun check_whenReadFailsAfterBlocking_keepsBlocking() = runTest {
        val fetch = ToggleableFetchMinimumVersionUseCase(minimum = AppVersion.parse("2.0"))
        val sut = AppVersionGate(fetch, AppVersion.parse("1.0"))
        sut.check()

        fetch.shouldThrow = true
        sut.check()

        assertTrue(sut.isUpdateRequired.value)
    }

    @Test
    fun check_whenMinimumIsLoweredAfterBlocking_unblocks() = runTest {
        val fetch = ToggleableFetchMinimumVersionUseCase(minimum = AppVersion.parse("2.0"))
        val sut = AppVersionGate(fetch, AppVersion.parse("1.0"))
        sut.check()

        fetch.minimum = null
        sut.check()

        assertFalse(sut.isUpdateRequired.value)
    }

    @Test
    fun hasAnswered_isFalseBeforeTheFirstCheck() {
        val sut = makeSUT(current = "1.0", minimum = null)

        assertFalse(sut.hasAnswered.value)
    }

    @Test
    fun hasAnswered_afterASuccessfulCheck_reportsWhetherAnUpdateIsRequired() = runTest {
        val sut = makeSUT(current = "1.0", minimum = "9.0")

        sut.check()

        assertTrue(sut.hasAnswered.value)
        assertTrue(sut.waitUntilAnswered())
    }

    @Test
    fun hasAnswered_afterAFailedRead_soTheLaunchNeverWaitsForeverOnTheGate() = runTest {
        val sut = makeSUT(current = "1.0", minimum = "9.0", shouldThrow = true)

        sut.check()

        assertTrue(sut.hasAnswered.value)
    }

    @Test
    fun hasAnswered_whenCurrentVersionDoesNotParse() = runTest {
        val sut = makeSUT(current = null, minimum = "9.0")

        sut.check()

        assertTrue(sut.hasAnswered.value)
    }

    @Test
    fun waitUntilAnswered_calledBeforeTheCheck_returnsTheFirstAnswer() = runTest {
        val sut = makeSUT(current = "1.0", minimum = "9.0")
        val waiting = async { sut.waitUntilAnswered() }
        runCurrent()

        sut.check()

        assertTrue(waiting.await())
    }

    @Test
    fun waitUntilAnswered_whenAnOverlappingCheckFailsFirst_waitsForTheOneThatCanStillBlock() = runTest {
        val fetch = SuspendedFetchMinimumVersionUseCase()
        val sut = AppVersionGate(fetch, AppVersion.parse("1.0"))
        val waiting = async { sut.waitUntilAnswered() }
        launch { sut.check() }
        launch { sut.check() }
        runCurrent()

        fetch.calls[0].completeExceptionally(RuntimeException("unknown"))
        runCurrent()
        assertFalse("an answer now would let an outdated client write the onboarding state", sut.hasAnswered.value)

        fetch.calls[1].complete(AppVersion.parse("9.0"))

        assertTrue(waiting.await())
    }

    @Test
    fun hasAnswered_whenEveryOverlappingCheckFails_soTheLaunchNeverHangs() = runTest {
        val fetch = SuspendedFetchMinimumVersionUseCase()
        val sut = AppVersionGate(fetch, AppVersion.parse("1.0"))
        launch { sut.check() }
        launch { sut.check() }
        runCurrent()

        fetch.calls[1].completeExceptionally(RuntimeException("unknown"))
        runCurrent()
        fetch.calls[0].completeExceptionally(RuntimeException("unknown"))
        runCurrent()

        assertTrue(sut.hasAnswered.value)
    }

    @Test
    fun hasAnswered_asSoonAsOneCheckSucceeds_evenWhileAnotherIsStillRunning() = runTest {
        val fetch = SuspendedFetchMinimumVersionUseCase()
        val sut = AppVersionGate(fetch, AppVersion.parse("1.0"))
        launch { sut.check() }
        launch { sut.check() }
        runCurrent()

        fetch.calls[1].complete(null)
        runCurrent()

        assertTrue(sut.hasAnswered.value)
        fetch.calls[0].complete(null)
    }

    @Test
    fun hasAnswered_afterACancelledCheck_theNextFailedOneStillAnswers() = runTest {
        val fetch = SuspendedFetchMinimumVersionUseCase()
        val sut = AppVersionGate(fetch, AppVersion.parse("1.0"))
        val cancelled = launch { sut.check() }
        runCurrent()
        cancelled.cancel()
        runCurrent()

        launch { sut.check() }
        runCurrent()
        fetch.calls[1].completeExceptionally(RuntimeException("unknown"))
        runCurrent()

        assertTrue("a cancelled check must not stay counted as running", sut.hasAnswered.value)
    }

    // MARK: - Helpers

    private fun makeSUT(current: String?, minimum: String?, shouldThrow: Boolean = false): AppVersionGate {
        val fetch = FetchMinimumVersionUseCaseFake(stubbedMinimum = minimum?.let(AppVersion::parse), shouldThrow = shouldThrow)
        return AppVersionGate(fetch, current?.let(AppVersion::parse))
    }
}

private class ToggleableFetchMinimumVersionUseCase(
    var minimum: AppVersion?,
    var shouldThrow: Boolean = false,
) : FetchMinimumVersionUseCaseProtocol {

    // MARK: - Functions

    override suspend fun invoke(): AppVersion? {
        if (shouldThrow) throw RuntimeException("unknown")
        return minimum
    }
}

private class SuspendedFetchMinimumVersionUseCase : FetchMinimumVersionUseCaseProtocol {
    val calls = mutableListOf<CompletableDeferred<AppVersion?>>()

    // MARK: - Functions

    override suspend fun invoke(): AppVersion? {
        val call = CompletableDeferred<AppVersion?>()
        calls += call
        return call.await()
    }
}
