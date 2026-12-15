package com.carlog.presentation.screens.cardetail

import com.carlog.data.backup.DataChangeNotifier
import com.carlog.data.repository.CarRepository
import com.carlog.data.repository.CarValuationRepository
import com.carlog.domain.model.CarValuation
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Оценки рыночной стоимости в карточке машины (1.5.0) */
@OptIn(ExperimentalCoroutinesApi::class)
class CarDetailValuationTest {

    private val dispatcher = StandardTestDispatcher()
    private val carRepository = mockk<CarRepository>(relaxed = true)
    private val notifier = mockk<DataChangeNotifier>(relaxed = true)
    private val valuationRepository = mockk<CarValuationRepository>(relaxed = true)
    private val stored = MutableStateFlow<List<CarValuation>>(emptyList())

    private val yesterday = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { valuationRepository.getValuationsByCarId(1) } returns stored
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = CarDetailViewModel(carRepository, notifier, valuationRepository).also { it.loadCar(1) }

    @Test
    fun `новая оценка сохраняется, а авто-бэкап узнаёт об изменении`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.openNewValuation()
        vm.updateValuationForm { it.copy(marketMin = "800 000", marketMax = "950000", ownEstimate = "900000,5") }
        vm.saveValuation(1)
        advanceUntilIdle()

        val saved = slot<CarValuation>()
        coVerify { valuationRepository.insertValuation(capture(saved)) }
        assertEquals(800_000.0, saved.captured.marketMin!!, 0.0)
        assertEquals(900_000.5, saved.captured.ownEstimate, 0.0)
        assertEquals(1L, saved.captured.carId)
        verify { notifier.notifyDataChanged() }
        assertNull(vm.valuationForm.value)
    }

    @Test
    fun `новая форма подставляет последнюю оценку`() = runTest(dispatcher) {
        stored.value = listOf(CarValuation(id = 3, carId = 1, date = yesterday, marketMin = 1.0, marketMax = 2.0, ownEstimate = 1.5))
        val vm = viewModel()
        advanceUntilIdle()
        vm.openNewValuation()

        val form = vm.valuationForm.value!!
        assertNull(form.original)
        assertEquals("1.5", form.ownEstimate.replace(',', '.'))
    }

    @Test
    fun `правка идёт через copy — id и createdAt остаются`() = runTest(dispatcher) {
        val original = CarValuation(
            id = 7, carId = 1, date = yesterday, marketMin = null, marketMax = null,
            ownEstimate = 500_000.0, notes = "старая", createdAt = 42L, updatedAt = 42L
        )
        val vm = viewModel()
        advanceUntilIdle()
        vm.editValuation(original)
        vm.updateValuationForm { it.copy(ownEstimate = "480000") }
        vm.saveValuation(1)
        advanceUntilIdle()

        val saved = slot<CarValuation>()
        coVerify { valuationRepository.updateValuation(capture(saved)) }
        coVerify(exactly = 0) { valuationRepository.insertValuation(any()) }
        assertEquals(7L, saved.captured.id)
        assertEquals(42L, saved.captured.createdAt)
        assertEquals("старая", saved.captured.notes)
        assertEquals(480_000.0, saved.captured.ownEstimate, 0.0)
    }

    @Test
    fun `ошибки формы не дают сохранить`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.openNewValuation()
        vm.updateValuationForm { it.copy(marketMin = "900000", marketMax = "800000", ownEstimate = "") }
        vm.saveValuation(1)
        advanceUntilIdle()

        val form = vm.valuationForm.value!!
        assertNotNull(form.estimateError)
        assertNotNull(form.marketMaxError)
        coVerify(exactly = 0) { valuationRepository.insertValuation(any()) }
    }

    @Test
    fun `удаление оценки`() = runTest(dispatcher) {
        val valuation = CarValuation(id = 1, carId = 1, date = yesterday, ownEstimate = 1.0)
        val vm = viewModel()
        vm.deleteValuation(valuation)
        advanceUntilIdle()

        coVerify { valuationRepository.deleteValuation(valuation) }
        verify { notifier.notifyDataChanged() }
    }
}
