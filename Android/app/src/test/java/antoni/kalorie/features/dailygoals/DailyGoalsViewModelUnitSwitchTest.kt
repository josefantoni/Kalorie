package antoni.kalorie.features.dailygoals

import androidx.lifecycle.viewModelScope
import antoni.kalorie.R
import antoni.kalorie.core.models.BodyWeightUnit
import antoni.kalorie.core.models.DailyGoalHistory
import antoni.kalorie.core.models.GoalLimits
import antoni.kalorie.core.models.HeightUnit
import antoni.kalorie.core.usecases.FetchBodyWeightsUseCaseFake
import antoni.kalorie.core.usecases.SaveBodyWeightUnitUseCaseFake
import antoni.kalorie.core.usecases.SaveBodyWeightUnitUseCaseProtocol
import antoni.kalorie.core.usecases.SaveBodyWeightUseCaseFake
import antoni.kalorie.core.usecases.SaveDailyGoalUseCaseFake
import antoni.kalorie.core.usecases.SaveHeightUnitUseCaseFake
import antoni.kalorie.core.usecases.SaveHeightUnitUseCaseProtocol
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DailyGoalsViewModelUnitSwitchTest {

    // MARK: - Weight unit

    @Test
    fun onUnitSelected_switchesBeforeTheSaveFinishes_soTheSegmentDoesNotFlicker() = runMainTest {
        val save = SuspendedSaveBodyWeightUnit()
        val sut = makeSUT(saveBodyWeightUnit = save)

        sut.onUnitSelected(BodyWeightUnit.LB)

        assertEquals(BodyWeightUnit.LB, sut.unit.value)
        runCurrent()
        assertEquals(BodyWeightUnit.LB, sut.unit.value)
        assertEquals(listOf(BodyWeightUnit.LB), save.units)
    }

    @Test
    fun onUnitSelected_afterTheSave_reportsTheUnitOnce() = runMainTest {
        val reported = mutableListOf<BodyWeightUnit>()
        val sut = makeSUT(onUnitChanged = { reported += it })

        sut.onUnitSelected(BodyWeightUnit.LB)
        runCurrent()

        assertEquals(listOf(BodyWeightUnit.LB), reported)
    }

    @Test
    fun onUnitSelected_doesNotReportBeforeTheSaveFinishes_soTheDashboardNeverHoldsAnUnsavedUnit() = runMainTest {
        val reported = mutableListOf<BodyWeightUnit>()
        val save = SuspendedSaveBodyWeightUnit()
        val sut = makeSUT(saveBodyWeightUnit = save, onUnitChanged = { reported += it })

        sut.onUnitSelected(BodyWeightUnit.LB)
        runCurrent()
        assertEquals(emptyList<BodyWeightUnit>(), reported)

        save.gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(BodyWeightUnit.LB), reported)
    }

    @Test
    fun onUnitSelected_whenTheSaveFails_revertsTheUnitAndShowsTheSaveError() = runMainTest {
        val reported = mutableListOf<BodyWeightUnit>()
        val sut = makeSUT(saveBodyWeightUnit = SaveBodyWeightUnitUseCaseFake(shouldThrow = true), onUnitChanged = { reported += it })

        sut.onUnitSelected(BodyWeightUnit.LB)
        runCurrent()

        assertEquals(BodyWeightUnit.KG, sut.unit.value)
        assertEquals(R.string.settings_error_saveFailed, sut.alertItem.value?.titleRes)
        assertEquals(emptyList<BodyWeightUnit>(), reported)
    }

    @Test
    fun onUnitSelected_theSameUnit_savesNothingAndReportsNothing() = runMainTest {
        val reported = mutableListOf<BodyWeightUnit>()
        val save = SuspendedSaveBodyWeightUnit()
        val sut = makeSUT(saveBodyWeightUnit = save, onUnitChanged = { reported += it })

        sut.onUnitSelected(BodyWeightUnit.KG)
        runCurrent()

        assertEquals(emptyList<BodyWeightUnit>(), save.units)
        assertEquals(emptyList<BodyWeightUnit>(), reported)
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onUnitSelected_savesTheCurrentHeightUnitWithIt_soALegacyPoundsUserDoesNotLoseFeet() = runMainTest {
        val save = SuspendedSaveBodyWeightUnit()
        val sut = makeSUT(unit = BodyWeightUnit.LB, heightUnit = HeightUnit.FT, saveBodyWeightUnit = save)

        sut.onUnitSelected(BodyWeightUnit.KG)
        runCurrent()

        assertEquals(listOf(HeightUnit.FT), save.heightUnits)
    }

    @Test
    fun onUnitSelected_whenTheScreenIsLeftBeforeTheSaveFinishes_stillReportsTheUnit() = runMainTest {
        val reported = mutableListOf<BodyWeightUnit>()
        val save = SuspendedSaveBodyWeightUnit()
        val sut = makeSUT(saveBodyWeightUnit = save, onUnitChanged = { reported += it })

        sut.onUnitSelected(BodyWeightUnit.LB)
        runCurrent()
        sut.viewModelScope.cancel()
        save.gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(BodyWeightUnit.LB), reported)
    }

    @Test
    fun onHeightUnitSelected_whenTheScreenIsLeftBeforeTheSaveFinishes_stillReportsTheUnit() = runMainTest {
        val reported = mutableListOf<HeightUnit>()
        val save = SuspendedSaveHeightUnit()
        val sut = makeSUT(saveHeightUnit = save, onHeightUnitChanged = { reported += it })

        sut.onHeightUnitSelected(HeightUnit.FT)
        runCurrent()
        sut.viewModelScope.cancel()
        save.gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(HeightUnit.FT), reported)
    }

    @Test
    fun onUnitSelected_doesNotChangeTheHeightUnit() = runMainTest {
        val sut = makeSUT()

        sut.onUnitSelected(BodyWeightUnit.LB)
        runCurrent()

        assertEquals(HeightUnit.CM, sut.heightUnit.value)
        assertEquals("180 cm", sut.heightLabel(180))
    }

    // MARK: - Height unit

    @Test
    fun onHeightUnitSelected_switchesBeforeTheSaveFinishes_soTheSegmentDoesNotFlicker() = runMainTest {
        val save = SuspendedSaveHeightUnit()
        val sut = makeSUT(saveHeightUnit = save)

        sut.onHeightUnitSelected(HeightUnit.FT)

        assertEquals(HeightUnit.FT, sut.heightUnit.value)
        runCurrent()
        assertEquals(HeightUnit.FT, sut.heightUnit.value)
        assertEquals(listOf(HeightUnit.FT), save.units)
    }

    @Test
    fun onHeightUnitSelected_afterTheSave_reportsTheUnitOnce() = runMainTest {
        val reported = mutableListOf<HeightUnit>()
        val sut = makeSUT(onHeightUnitChanged = { reported += it })

        sut.onHeightUnitSelected(HeightUnit.FT)
        runCurrent()

        assertEquals(listOf(HeightUnit.FT), reported)
    }

    @Test
    fun onHeightUnitSelected_whenTheSaveFails_revertsTheUnitAndShowsTheSaveError() = runMainTest {
        val reported = mutableListOf<HeightUnit>()
        val sut = makeSUT(saveHeightUnit = SaveHeightUnitUseCaseFake(shouldThrow = true), onHeightUnitChanged = { reported += it })

        sut.onHeightUnitSelected(HeightUnit.FT)
        runCurrent()

        assertEquals(HeightUnit.CM, sut.heightUnit.value)
        assertEquals(R.string.settings_error_saveFailed, sut.alertItem.value?.titleRes)
        assertEquals(emptyList<HeightUnit>(), reported)
    }

    @Test
    fun onHeightUnitSelected_theSameUnit_savesNothingAndReportsNothing() = runMainTest {
        val reported = mutableListOf<HeightUnit>()
        val save = SuspendedSaveHeightUnit()
        val sut = makeSUT(saveHeightUnit = save, onHeightUnitChanged = { reported += it })

        sut.onHeightUnitSelected(HeightUnit.CM)
        runCurrent()

        assertEquals(emptyList<HeightUnit>(), save.units)
        assertEquals(emptyList<HeightUnit>(), reported)
        assertNull(sut.alertItem.value)
    }

    @Test
    fun onHeightUnitSelected_doesNotChangeTheWeightUnit() = runMainTest {
        val sut = makeSUT(unit = BodyWeightUnit.LB)

        sut.onHeightUnitSelected(HeightUnit.CM)
        sut.onHeightUnitSelected(HeightUnit.FT)
        runCurrent()

        assertEquals(BodyWeightUnit.LB, sut.unit.value)
    }

    @Test
    fun failingOneSwitch_leavesTheOtherSwitchedUnitInPlace() = runMainTest {
        val sut = makeSUT(saveHeightUnit = SaveHeightUnitUseCaseFake(shouldThrow = true))

        sut.onUnitSelected(BodyWeightUnit.LB)
        sut.onHeightUnitSelected(HeightUnit.FT)
        runCurrent()

        assertEquals(BodyWeightUnit.LB, sut.unit.value)
        assertEquals(HeightUnit.CM, sut.heightUnit.value)
        assertNotNull(sut.alertItem.value)
    }

    // MARK: - Height label

    @Test
    fun heightLabel_inCentimetres_showsTheValueWithTheUnit() {
        assertEquals("180 cm", makeSUT(heightUnit = HeightUnit.CM).heightLabel(180))
    }

    @Test
    fun heightLabel_inFeet_roundsTheTotalInchesAndSplitsThem() {
        assertEquals("5′ 11″", makeSUT(heightUnit = HeightUnit.FT).heightLabel(180))
        assertEquals("6′ 0″", makeSUT(heightUnit = HeightUnit.FT).heightLabel(183))
    }

    @Test
    fun heightLabel_followsTheHeightUnitNotTheWeightUnit() {
        assertEquals("180 cm", makeSUT(unit = BodyWeightUnit.LB, heightUnit = HeightUnit.CM).heightLabel(180))
        assertEquals("5′ 11″", makeSUT(unit = BodyWeightUnit.KG, heightUnit = HeightUnit.FT).heightLabel(180))
    }

    @Test
    fun heightLabel_followsTheSwitchImmediately() = runMainTest {
        val sut = makeSUT(saveHeightUnit = SuspendedSaveHeightUnit())

        sut.onHeightUnitSelected(HeightUnit.FT)

        assertEquals("5′ 11″", sut.heightLabel(180))
    }

    // MARK: - Height wheel

    @Test
    fun heightWheelOptions_inFeet_offerEachLabelOnce() {
        val sut = makeSUT(heightUnit = HeightUnit.FT)

        val labels = sut.heightWheelOptions.map { sut.heightLabel(it) }

        assertEquals(labels.size, labels.toSet().size)
        assertEquals("3′ 11″", labels.first())
        assertEquals("7′ 7″", labels.last())
    }

    @Test
    fun heightWheelOptions_inCentimetres_offerEveryCentimetre() {
        assertEquals(GoalLimits.heightRangeCm.toList(), makeSUT(heightUnit = HeightUnit.CM).heightWheelOptions)
    }

    @Test
    fun heightWheelSelection_inFeet_landsOnTheOptionWithTheSameLabel() {
        val sut = makeSUT(heightUnit = HeightUnit.FT)

        for (cm in GoalLimits.heightRangeCm) {
            val selection = sut.heightWheelSelection(cm)
            assertTrue("$cm cm has no wheel row", selection in sut.heightWheelOptions)
            assertEquals(sut.heightLabel(cm), sut.heightLabel(selection))
        }
    }

    // MARK: - Helpers

    private fun runMainTest(body: suspend TestScope.() -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            body()
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun makeSUT(
        unit: BodyWeightUnit = BodyWeightUnit.KG,
        heightUnit: HeightUnit = HeightUnit.CM,
        saveBodyWeightUnit: SaveBodyWeightUnitUseCaseProtocol = SaveBodyWeightUnitUseCaseFake(),
        saveHeightUnit: SaveHeightUnitUseCaseProtocol = SaveHeightUnitUseCaseFake(),
        onUnitChanged: (BodyWeightUnit) -> Unit = {},
        onHeightUnitChanged: (HeightUnit) -> Unit = {},
    ) = DailyGoalsViewModel(
        history = DailyGoalHistory.empty,
        unit = unit,
        heightUnit = heightUnit,
        fetchBodyWeights = FetchBodyWeightsUseCaseFake(),
        saveDailyGoal = SaveDailyGoalUseCaseFake(),
        saveBodyWeight = SaveBodyWeightUseCaseFake(),
        saveBodyWeightUnit = saveBodyWeightUnit,
        saveHeightUnit = saveHeightUnit,
        onUnitChanged = onUnitChanged,
        onHeightUnitChanged = onHeightUnitChanged,
        onChanged = {},
    )
}

private class SuspendedSaveBodyWeightUnit : SaveBodyWeightUnitUseCaseProtocol {
    val units = mutableListOf<BodyWeightUnit>()
    val heightUnits = mutableListOf<HeightUnit>()
    val gate = CompletableDeferred<Unit>()

    override suspend fun invoke(unit: BodyWeightUnit, heightUnit: HeightUnit) {
        units += unit
        heightUnits += heightUnit
        gate.await()
    }
}

private class SuspendedSaveHeightUnit : SaveHeightUnitUseCaseProtocol {
    val units = mutableListOf<HeightUnit>()
    val gate = CompletableDeferred<Unit>()

    override suspend fun invoke(unit: HeightUnit) {
        units += unit
        gate.await()
    }
}
