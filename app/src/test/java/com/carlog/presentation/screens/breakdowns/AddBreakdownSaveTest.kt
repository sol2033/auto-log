package com.carlog.presentation.screens.breakdowns

import androidx.lifecycle.SavedStateHandle
import com.carlog.data.backup.DataChangeNotifier
import com.carlog.data.preferences.AppPreferences
import com.carlog.data.preferences.ConsumablePreferences
import com.carlog.data.repository.BreakdownRepository
import com.carlog.data.repository.CarRepository
import com.carlog.data.repository.ConsumableRepository
import com.carlog.data.repository.NameSuggestionRepository
import com.carlog.data.repository.PartRepository
import com.carlog.domain.model.Breakdown
import com.carlog.domain.model.Car
import com.carlog.domain.model.Consumable
import com.carlog.domain.model.MaintenanceType
import com.carlog.domain.model.OilConsumptionCalculator
import com.carlog.domain.model.OilLevelDropInput
import io.mockk.coEvery
import io.mockk.coVerify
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Сохранение формы ТО/ремонта/тюнинга (Z2 карты проверки) — то, что не видно без устройства.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddBreakdownSaveTest {

    private val dispatcher = StandardTestDispatcher()
    private val breakdownRepository = mockk<BreakdownRepository>(relaxed = true)
    private val carRepository = mockk<CarRepository>(relaxed = true)
    private val partRepository = mockk<PartRepository>(relaxed = true)
    private val consumableRepository = mockk<ConsumableRepository>(relaxed = true)
    private val consumablePreferences = mockk<ConsumablePreferences>(relaxed = true)
    private val appPreferences = mockk<AppPreferences>(relaxed = true)
    private val nameSuggestionRepository = mockk<NameSuggestionRepository>(relaxed = true)

    private val car = Car(
        id = 1, brand = "Lada", model = "Vesta", year = null, color = null,
        licensePlate = null, vin = null, engineModel = null, engineVolume = null,
        transmissionType = null, driveType = null, bodyType = null, fuelType = "Бензин",
        currentMileage = 60_000, purchaseMileage = null, purchaseDate = null,
        mainPhotoPath = null, photosPaths = null, notes = null, createdAt = 0, updatedAt = 0
    )

    private val day = 1_700_000_000_000L

    private fun oil(id: Long, active: Boolean, replaced: Boolean, linkedTo: Long?) = Consumable(
        id = id, carId = 1, category = OilConsumptionCalculator.ENGINE_OIL, manufacturer = null,
        articleNumber = null, installationMileage = if (replaced) 40_000 else 50_000,
        installationDate = if (replaced) day - 100 else day, linkedMaintenanceId = linkedTo,
        replacementMileage = if (active) null else 50_000, replacementDate = if (active) null else day,
        cost = 3_000.0, isInstalledAtService = false, serviceCost = null, volume = 4.0,
        replacementIntervalMileage = 10_000, replacementIntervalDays = null, isActive = active,
        notes = null, createdAt = 0, updatedAt = 0
    )

    /** Прошлое масло: его уже заменило масло этого ТО */
    private val previousOil = oil(id = 9, active = false, replaced = true, linkedTo = null)

    /** Масло, поставленное в ТО №5 */
    private val eventOil = oil(id = 10, active = true, replaced = false, linkedTo = 5)

    private val maintenance = Breakdown(
        id = 5, carId = 1, title = "ТО", description = "Замена масла", breakdownDate = day,
        breakdownMileage = 50_000, linkedConsumableIds = listOf(10), partsCost = 3_000.0,
        totalCost = 3_000.0
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { carRepository.getCarById(1) } returns flowOf(car)
        coEvery { carRepository.getCarByIdOnce(1) } returns car
        every { consumablePreferences.selectedCategories } returns flowOf(emptySet())
        every { nameSuggestionRepository.serviceNameSuggestions(any()) } returns flowOf(emptyList())
        every { appPreferences.oilConsumptionEnabled } returns flowOf(true)
        every { breakdownRepository.getBreakdownById(5) } returns flowOf(maintenance)
        every { consumableRepository.getConsumableById(10) } returns flowOf(eventOil)
        every { consumableRepository.getConsumablesByCategory(1, any()) } returns
            flowOf(listOf(previousOil, eventOil))
        // Второй снимок — уже после записи позиций: новое масло (id 11) в нём есть
        val newOil = eventOil.copy(id = 11, linkedMaintenanceId = 5)
        every { consumableRepository.getConsumablesByCarId(1) } returnsMany listOf(
            flowOf(listOf(previousOil, eventOil)),
            flowOf(listOf(previousOil, eventOil, newOil))
        )
        coEvery { consumableRepository.insertConsumable(any()) } returns 11
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(breakdownId: Long? = null) = AddBreakdownViewModel(
        breakdownRepository, carRepository, partRepository, consumableRepository,
        consumablePreferences, appPreferences, mockk<DataChangeNotifier>(relaxed = true),
        nameSuggestionRepository,
        com.carlog.data.repository.ImmediateTransaction,
        SavedStateHandle(buildMap {
            put("carId", 1L)
            breakdownId?.let { put("breakdownId", it) }
        })
    )

    /** Второе нажатие, пока кнопка ещё не погасла, вставляло второе событие */
    @Test
    fun `двойное нажатие «Сохранить» создаёт одно событие`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.updateMaintenanceType(MaintenanceType.REPAIR)
        vm.updateTitle("Ремонт")
        vm.updateDescription("Стучит подвеска")

        vm.saveBreakdown()
        vm.saveBreakdown()
        advanceUntilIdle()
        // И нажатие уже после сохранения, пока экран закрывается
        vm.saveBreakdown()
        advanceUntilIdle()

        assertTrue(vm.state.value.isSaved)
        coVerify(exactly = 1) { breakdownRepository.insertBreakdown(any()) }
    }

    /**
     * Масло этого ТО убрали и добавили другое: закрывать нечего — прошлое масло закрыто
     * ещё при первом сохранении ТО. Раньше форма спрашивала уровень у удаляемой записи
     * (ответ пропадал вместе с ней), а сохранение не проходило до ответа.
     */
    @Test
    fun `замена масла внутри ТО не спрашивает уровень у удаляемой позиции`() = runTest(dispatcher) {
        val vm = viewModel(breakdownId = 5)
        advanceUntilIdle()
        assertEquals(1, vm.state.value.temporaryConsumables.size)

        vm.removeTemporaryConsumable(0)
        assertTrue(
            vm.addTemporaryConsumable(
                TemporaryConsumable(
                    category = OilConsumptionCalculator.ENGINE_OIL, manufacturer = "Mobil",
                    articleNumber = null, cost = 3_500.0, isInstalledAtService = false,
                    serviceCost = null, volume = 4.0, replacementIntervalMileage = 10_000,
                    replacementIntervalDays = null, notes = null
                )
            )
        )
        vm.saveBreakdown()
        advanceUntilIdle()

        assertNull("вопроса об уровне нет", vm.state.value.oilLevelQuestion)
        assertTrue(vm.state.value.isSaved)
        coVerify { consumableRepository.deleteConsumable(match<Consumable> { it.id == 10L }) }
        coVerify {
            consumableRepository.insertConsumable(match {
                it.isActive && it.manufacturer == "Mobil" && it.linkedMaintenanceId == 5L
            })
        }
        // Прошлое масло остаётся заменённым на пробеге этого ТО — с новым маслом цепочка цела
        coVerify(exactly = 0) { consumableRepository.updateConsumable(match { it.id == 9L }) }
    }

    /**
     * Обычная замена: новое ТО с маслом закрывает текущее масло — уровень у него спрашивается
     * (масло могло уйти без доливов: залили полный щуп, при сливе — половина, §4.4.1).
     * Ответ записывается закрытому маслу вместе с заменой.
     */
    @Test
    fun `новое ТО с маслом спрашивает уровень у заменяемого масла`() = runTest(dispatcher) {
        val current = eventOil.copy(id = 10, linkedMaintenanceId = null)
        every { consumableRepository.getConsumablesByCategory(1, any()) } returns flowOf(listOf(current))
        every { consumableRepository.getConsumablesByCarId(1) } returns flowOf(listOf(current))
        val vm = viewModel()
        advanceUntilIdle()
        vm.updateTitle("ТО")
        vm.updateDescription("Замена масла")
        vm.updateBreakdownMileage("60000")
        vm.addTemporaryConsumable(
            TemporaryConsumable(
                category = OilConsumptionCalculator.ENGINE_OIL, manufacturer = "Mobil",
                articleNumber = null, cost = 3_500.0, isInstalledAtService = false,
                serviceCost = null, volume = 4.0, replacementIntervalMileage = 10_000,
                replacementIntervalDays = null, notes = null
            )
        )

        vm.saveBreakdown()
        advanceUntilIdle()

        val question = vm.state.value.oilLevelQuestion
        assertEquals("вопрос — про текущее масло", 10L, question?.oldOil?.id)
        coVerify(exactly = 0) { breakdownRepository.insertBreakdown(any()) }

        // «Ушло полщупа» — сохраняется у закрытого масла, ТО записывается
        vm.answerOilLevel(OilLevelDropInput(ml = null, fraction = 0.5), dipstickVolume = null)
        advanceUntilIdle()

        assertTrue(vm.state.value.isSaved)
        coVerify {
            consumableRepository.updateConsumable(match {
                it.id == 10L && !it.isActive && it.oilLevelDropFraction == 0.5
            })
        }
    }

    @Test
    fun `удаление позиции по устаревшему индексу не роняет форму`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.removeTemporaryConsumable(0)
        assertTrue(vm.state.value.temporaryConsumables.isEmpty())
    }

    @Test
    fun `сумма из базы — в поле ввода без хвостов и экспоненты`() {
        assertEquals("3800.3", moneyInputText(5_000.5 - 1_200.2))
        assertEquals("12000000", moneyInputText(1.2e7))
        assertEquals("1500", moneyInputText(1_500.0))
        assertEquals("0.5", moneyInputText(0.5))
    }

    /** Цену расходника подняли на его экране — «-500» в поле не давало сохранить событие */
    @Test
    fun `отрицательный или нулевой остаток стоимости запчастей — пустое поле`() {
        assertEquals("", formatResidualPartsCost(-500.0))
        assertEquals("", formatResidualPartsCost(0.001))
        assertEquals("700", formatResidualPartsCost(700.0))
    }
}
