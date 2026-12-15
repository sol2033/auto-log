package com.carlog.presentation.screens.accidents

import androidx.lifecycle.SavedStateHandle
import com.carlog.data.backup.DataChangeNotifier
import com.carlog.data.repository.AccidentRepository
import com.carlog.data.repository.CarRepository
import com.carlog.data.repository.ImmediateTransaction
import com.carlog.data.repository.PartRepository
import com.carlog.domain.model.Accident
import com.carlog.domain.model.Part
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Суммы сохранённого ДТП в полях формы. Раньше они печатались через `Double.toString()`:
 * крупная выплата превращалась в «1.2E7», а стоимость работ, выделенная вычитанием
 * из стоимости ремонта, — в «2800.2000000000003».
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddAccidentLoadTest {

    private val dispatcher = StandardTestDispatcher()
    private val accidentRepository = mockk<AccidentRepository>(relaxed = true)
    private val partRepository = mockk<PartRepository>(relaxed = true)

    private val bumper = Part(
        id = 50, carId = 1, name = "Бампер", installDate = 1_000, installMileage = 60_000,
        installationType = "ДТП", price = 1_000.1
    )

    private fun accident(
        installedPartIds: List<Long>? = null,
        repairCost: Double? = null,
        kaskoPayout: Double? = null,
        compensationPaid: Double? = null
    ) = Accident(
        id = 7, carId = 1, date = 1_000, mileage = 60_000, location = null,
        damageDescription = "Бампер", severity = "Средняя", isUserAtFault = true,
        osagoPayout = null, kaskoPayout = kaskoPayout, culpritPayout = null,
        compensationPaid = compensationPaid, installedPartIds = installedPartIds,
        repairCost = repairCost, photosPaths = null, documentPath = null, notes = null
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { partRepository.getPartById(50) } returns flowOf(bumper)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun load(accident: Accident): AddAccidentState {
        every { accidentRepository.getAccidentById(7) } returns flowOf(accident)
        val viewModel = AddAccidentViewModel(
            accidentRepository, partRepository, mockk<CarRepository>(relaxed = true),
            mockk<DataChangeNotifier>(relaxed = true), ImmediateTransaction,
            SavedStateHandle(mapOf("carId" to 1L, "accidentId" to 7L))
        )
        dispatcher.scheduler.advanceUntilIdle()
        return viewModel.state.value
    }

    @Test
    fun `крупные суммы без экспоненты`() = runTest(dispatcher) {
        val state = load(accident(repairCost = 12_000_000.0, kaskoPayout = 15_000_000.0, compensationPaid = 250_000.5))

        assertEquals("12000000", state.totalRepairCost)
        assertEquals("15000000", state.kaskoPayout)
        assertEquals("250000.5", state.compensationPaid)
    }

    @Test
    fun `стоимость работ, выделенная вычитанием, без хвоста арифметики`() = runTest(dispatcher) {
        // 3800.3 − 1000.1 в Double — 2800.2000000000003
        val state = load(accident(installedPartIds = listOf(50), repairCost = 3_800.3))

        assertEquals("2800.2", state.serviceCost)
    }

    @Test
    fun `ремонт ровно из запчастей — поле работ пустое`() = runTest(dispatcher) {
        // Остаток меньше копейки — не работы, а погрешность сложения
        val state = load(accident(installedPartIds = listOf(50), repairCost = 1_000.1 + 1e-9))

        assertEquals("", state.serviceCost)
    }
}
