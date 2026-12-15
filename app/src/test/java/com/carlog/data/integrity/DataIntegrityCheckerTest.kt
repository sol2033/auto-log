package com.carlog.data.integrity

import com.carlog.data.local.dao.AccidentDao
import com.carlog.data.local.dao.BreakdownDao
import com.carlog.data.local.dao.CarDao
import com.carlog.data.local.dao.ConsumableDao
import com.carlog.data.local.dao.PartDao
import com.carlog.domain.model.Accident
import com.carlog.domain.model.Breakdown
import com.carlog.domain.model.Car
import com.carlog.domain.model.Consumable
import com.carlog.domain.model.ConsumableCategories
import com.carlog.domain.model.Part
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Скан проверки данных. Ключевое требование: находкой считается только реальное
 * расхождение — законно устроенные записи в список попадать не должны, иначе экран
 * превращается в шум.
 */
class DataIntegrityCheckerTest {

    private val carDao = mockk<CarDao>(relaxed = true)
    private val partDao = mockk<PartDao>(relaxed = true)
    private val breakdownDao = mockk<BreakdownDao>(relaxed = true)
    private val accidentDao = mockk<AccidentDao>(relaxed = true)
    private val consumableDao = mockk<ConsumableDao>(relaxed = true)

    private val checker = DataIntegrityChecker(carDao, partDao, breakdownDao, accidentDao, consumableDao)

    private val car = Car(
        id = 1,
        brand = "Lada",
        model = "Vesta",
        year = null,
        color = null,
        licensePlate = null,
        vin = null,
        engineModel = null,
        engineVolume = null,
        transmissionType = null,
        driveType = null,
        bodyType = null,
        fuelType = "Бензин",
        hasGasEquipment = false,
        gasType = null,
        currentMileage = 100_000,
        purchaseMileage = 0,
        purchaseDate = 1_000,
        mainPhotoPath = null,
        photosPaths = null,
        notes = null,
        createdAt = 0,
        updatedAt = 0
    )

    private fun part(
        id: Long,
        price: Double = 5_000.0,
        installationType: String = "Сервис",
        date: Long = 1_000,
        mileage: Int = 80_000
    ) = Part(
        id = id,
        carId = 1,
        name = "Деталь $id",
        installDate = date,
        installMileage = mileage,
        installationType = installationType,
        price = price
    )

    private fun breakdown(
        id: Long,
        partsCost: Double = 5_000.0,
        installedPartIds: List<Long>? = null,
        date: Long = 1_000,
        mileage: Int = 80_000,
        linkedConsumableIds: List<Long>? = null
    ) = Breakdown(
        id = id,
        carId = 1,
        title = "Ремонт",
        description = "описание",
        breakdownDate = date,
        breakdownMileage = mileage,
        maintenanceType = "REPAIR",
        installedPartIds = installedPartIds,
        linkedConsumableIds = linkedConsumableIds,
        partsCost = partsCost,
        totalCost = partsCost
    )

    private fun accident(
        id: Long,
        installedPartIds: List<Long>? = null,
        repairCost: Double? = null,
        date: Long = 1_000,
        mileage: Int = 80_000
    ) = Accident(
        id = id,
        carId = 1,
        date = date,
        mileage = mileage,
        location = null,
        damageDescription = "Бампер",
        severity = "Средняя",
        isUserAtFault = false,
        osagoPayout = null,
        kaskoPayout = null,
        culpritPayout = null,
        installedPartIds = installedPartIds,
        repairCost = repairCost,
        photosPaths = null,
        documentPath = null,
        notes = null
    )

    private fun consumable(
        id: Long,
        category: String,
        isActive: Boolean,
        mileage: Int = 80_000,
        installationDate: Long = 1_000,
        replacementMileage: Int? = null,
        replacementDate: Long? = null,
        linkedMaintenanceId: Long? = null,
        cost: Double = 1_000.0
    ) = Consumable(
        id = id,
        carId = 1,
        category = category,
        manufacturer = null,
        articleNumber = null,
        installationMileage = mileage,
        installationDate = installationDate,
        linkedMaintenanceId = linkedMaintenanceId,
        replacementMileage = replacementMileage,
        replacementDate = replacementDate,
        cost = cost,
        isInstalledAtService = false,
        serviceCost = null,
        volume = null,
        replacementIntervalMileage = 10_000,
        replacementIntervalDays = null,
        isActive = isActive,
        notes = null,
        createdAt = 0,
        updatedAt = 0
    )

    @Before
    fun setUp() {
        coEvery { carDao.getAllCarsOnce() } returns listOf(car)
        every { partDao.getPartsByCarId(1) } returns flowOf(emptyList())
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(emptyList())
        every { accidentDao.getAccidentsByCarId(1) } returns flowOf(emptyList())
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(emptyList())
    }

    @Test
    fun `непривязанная запчасть с событием-кандидатом попадает в находки`() = runTest {
        every { partDao.getPartsByCarId(1) } returns flowOf(listOf(part(10)))
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(listOf(breakdown(20)))

        val findings = checker.scan().filterIsInstance<IntegrityFinding.UnlinkedPart>()

        assertEquals(1, findings.size)
        assertEquals(10L, findings.first().part.id)
        assertEquals(EventType.BREAKDOWN, findings.first().candidates.single().type)
    }

    @Test
    fun `привязанная запчасть находкой не считается`() = runTest {
        every { partDao.getPartsByCarId(1) } returns flowOf(listOf(part(10)))
        every { breakdownDao.getBreakdownsByCarId(1) } returns
            flowOf(listOf(breakdown(20, installedPartIds = listOf(10))))

        assertTrue(checker.scan().filterIsInstance<IntegrityFinding.UnlinkedPart>().isEmpty())
    }

    @Test
    fun `отдельная запчасть без подходящего события находкой не считается`() = runTest {
        every { partDao.getPartsByCarId(1) } returns flowOf(listOf(part(10)))
        // Обслуживание в тот же день, но с другим пробегом — не кандидат
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(listOf(breakdown(20, mileage = 90_000)))

        assertTrue(checker.scan().filterIsInstance<IntegrityFinding.UnlinkedPart>().isEmpty())
    }

    @Test
    fun `установленная самостоятельно запчасть не предлагается к привязке`() = runTest {
        every { partDao.getPartsByCarId(1) } returns
            flowOf(listOf(part(10, installationType = "Самостоятельно")))
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(listOf(breakdown(20)))

        assertTrue(checker.scan().filterIsInstance<IntegrityFinding.UnlinkedPart>().isEmpty())
    }

    @Test
    fun `ДТП с запчастями и без стоимости ремонта попадает в находки`() = runTest {
        every { partDao.getPartsByCarId(1) } returns
            flowOf(listOf(part(10, price = 9_000.0, installationType = "ДТП")))
        every { accidentDao.getAccidentsByCarId(1) } returns
            flowOf(listOf(accident(30, installedPartIds = listOf(10), repairCost = 0.0)))

        val findings = checker.scan().filterIsInstance<IntegrityFinding.AccidentWithoutRepairCost>()

        assertEquals(1, findings.size)
        assertEquals(9_000.0, findings.first().linkedPartsSum, 0.01)
    }

    @Test
    fun `ДТП с заполненной стоимостью находкой не считается`() = runTest {
        every { partDao.getPartsByCarId(1) } returns
            flowOf(listOf(part(10, price = 9_000.0, installationType = "ДТП")))
        every { accidentDao.getAccidentsByCarId(1) } returns
            flowOf(listOf(accident(30, installedPartIds = listOf(10), repairCost = 12_000.0)))

        assertTrue(checker.scan().filterIsInstance<IntegrityFinding.AccidentWithoutRepairCost>().isEmpty())
    }

    @Test
    fun `расхождение стоимости запчастей обслуживания попадает в находки`() = runTest {
        every { partDao.getPartsByCarId(1) } returns flowOf(listOf(part(10, price = 5_000.0)))
        every { breakdownDao.getBreakdownsByCarId(1) } returns
            flowOf(listOf(breakdown(20, partsCost = 7_500.0, installedPartIds = listOf(10))))

        val findings = checker.scan().filterIsInstance<IntegrityFinding.BreakdownCostMismatch>()

        assertEquals(1, findings.size)
        assertEquals(5_000.0, findings.first().positionsSum, 0.01)
    }

    @Test
    fun `сошедшаяся стоимость находкой не считается`() = runTest {
        every { partDao.getPartsByCarId(1) } returns flowOf(listOf(part(10, price = 5_000.0)))
        every { breakdownDao.getBreakdownsByCarId(1) } returns
            flowOf(listOf(breakdown(20, partsCost = 5_000.0, installedPartIds = listOf(10))))

        assertTrue(checker.scan().filterIsInstance<IntegrityFinding.BreakdownCostMismatch>().isEmpty())
    }

    // Событие «ТО + ремонт»: partsCost = расходники + запчасти (с 1.2.4)

    private suspend fun mismatches() =
        checker.scan().filterIsInstance<IntegrityFinding.BreakdownCostMismatch>()

    @Test
    fun `ТО с расходниками и запчастями при сошедшейся стоимости не находка`() = runTest {
        every { partDao.getPartsByCarId(1) } returns flowOf(listOf(part(10, price = 5_000.0)))
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(consumable(60, "Масло в двигателе", isActive = true, linkedMaintenanceId = 20, cost = 3_000.0))
        )
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(
            listOf(breakdown(20, partsCost = 8_000.0, installedPartIds = listOf(10), linkedConsumableIds = listOf(60)))
        )

        // До правки сверялись только запчасти: 5 000 против 8 000 — ложная находка,
        // а «привести к 5 000» вычёркивало из события стоимость масла
        assertTrue(mismatches().isEmpty())
    }

    @Test
    fun `цену расходника события подняли на его экране — находка с суммой позиций`() = runTest {
        every { partDao.getPartsByCarId(1) } returns flowOf(listOf(part(10, price = 5_000.0)))
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(consumable(60, "Масло в двигателе", isActive = true, linkedMaintenanceId = 20, cost = 4_000.0))
        )
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(
            listOf(breakdown(20, partsCost = 8_000.0, installedPartIds = listOf(10), linkedConsumableIds = listOf(60)))
        )

        val findings = mismatches()
        assertEquals(1, findings.size)
        assertEquals(9_000.0, findings.first().positionsSum, 0.01)
    }

    @Test
    fun `ТО только с расходниками и ценой выше стоимости события — находка`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(consumable(60, "Масло в двигателе", isActive = true, linkedMaintenanceId = 20, cost = 6_000.0))
        )
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(
            listOf(breakdown(20, partsCost = 5_000.0, linkedConsumableIds = listOf(60)))
        )

        val findings = mismatches()
        assertEquals(1, findings.size)
        assertEquals(6_000.0, findings.first().positionsSum, 0.01)
    }

    @Test
    fun `ТО с расходниками и запчастями одной суммой поверх — не находка`() = runTest {
        // 3 000 масло + 2 000 «одной суммой»: сумма сверх расходников законна, по позициям её не видно
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(consumable(60, "Масло в двигателе", isActive = true, linkedMaintenanceId = 20, cost = 3_000.0))
        )
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(
            listOf(breakdown(20, partsCost = 5_000.0, linkedConsumableIds = listOf(60)))
        )

        assertTrue(mismatches().isEmpty())
    }

    @Test
    fun `привести стоимость — сумма позиций и работы остаются`() = runTest {
        val event = breakdown(20, partsCost = 8_000.0, installedPartIds = listOf(10), linkedConsumableIds = listOf(60))
            .copy(serviceCost = 1_500.0, totalCost = 9_500.0)
        every { breakdownDao.getBreakdownById(20) } returns flowOf(event)

        checker.alignBreakdownPartsCost(20, 9_000.0)

        coVerify {
            breakdownDao.updateBreakdown(match { it.id == 20L && it.partsCost == 9_000.0 && it.totalCost == 10_500.0 })
        }
    }

    @Test
    fun `машина без даты покупки попадает в находки`() = runTest {
        coEvery { carDao.getAllCarsOnce() } returns listOf(car.copy(purchaseDate = null))

        assertEquals(1, checker.scan().filterIsInstance<IntegrityFinding.CarWithoutPurchaseInfo>().size)
    }

    @Test
    fun `заполненная покупка находкой не считается`() = runTest {
        assertTrue(checker.scan().filterIsInstance<IntegrityFinding.CarWithoutPurchaseInfo>().isEmpty())
    }

    @Test
    fun `два активных расходника одной категории попадают в находки`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(
                consumable(1, "Масло в двигателе", isActive = true, mileage = 80_000),
                consumable(2, "Масло в двигателе", isActive = true, mileage = 90_000)
            )
        )

        val findings = checker.scan().filterIsInstance<IntegrityFinding.DuplicateActiveConsumables>()

        assertEquals(1, findings.size)
        // Первым идёт самый свежий — его и предлагается оставить активным
        assertEquals(90_000, findings.first().consumables.first().installationMileage)
    }

    @Test
    fun `несколько позиций «Другое» дубликатами не считаются`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(
                consumable(1, ConsumableCategories.OTHER, isActive = true, mileage = 80_000),
                consumable(2, ConsumableCategories.OTHER, isActive = true, mileage = 80_000)
            )
        )

        assertTrue(
            "герметик и хомуты из одного ТО — не ошибка данных",
            checker.scan().filterIsInstance<IntegrityFinding.DuplicateActiveConsumables>().isEmpty()
        )
    }

    @Test
    fun `активный и заменённый расходники — это норма`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(
                consumable(1, "Масло в двигателе", isActive = false),
                consumable(2, "Масло в двигателе", isActive = true)
            )
        )

        assertTrue(checker.scan().filterIsInstance<IntegrityFinding.DuplicateActiveConsumables>().isEmpty())
    }

    @Test
    fun `у находок стабильные идентификаторы для кнопки «оставить как есть»`() = runTest {
        every { partDao.getPartsByCarId(1) } returns flowOf(listOf(part(10)))
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(listOf(breakdown(20)))

        val first = checker.scan().map { it.id }
        val second = checker.scan().map { it.id }

        assertEquals(first, second)
    }

    @Test
    fun `активный расходник старше заменённого — находка`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(
                consumable(1, "Масло в двигателе", isActive = true, mileage = 6_000),
                consumable(2, "Масло в двигателе", isActive = false, mileage = 75_000)
            )
        )

        val findings = checker.scan().filterIsInstance<IntegrityFinding.StaleActiveConsumable>()

        assertEquals(1, findings.size)
        assertEquals(6_000, findings.first().active.installationMileage)
        assertEquals(75_000, findings.first().newest.installationMileage)
    }

    @Test
    fun `активна самая свежая установка — находки нет`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(
                consumable(1, "Масло в двигателе", isActive = false, mileage = 6_000),
                consumable(2, "Масло в двигателе", isActive = true, mileage = 75_000)
            )
        )

        assertTrue(checker.scan().filterIsInstance<IntegrityFinding.StaleActiveConsumable>().isEmpty())
    }

    @Test
    fun `разовые позиции «Другое» на активность не проверяются`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(
                consumable(1, ConsumableCategories.OTHER, isActive = true, mileage = 6_000),
                consumable(2, ConsumableCategories.OTHER, isActive = false, mileage = 75_000)
            )
        )

        assertTrue(checker.scan().filterIsInstance<IntegrityFinding.StaleActiveConsumable>().isEmpty())
    }

    /** Две находки на одну категорию были бы шумом: несколько активных ловит своё правило */
    @Test
    fun `несколько активных не дают вторую находку про перестановку`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(
                consumable(1, "Масло в двигателе", isActive = true, mileage = 6_000),
                consumable(2, "Масло в двигателе", isActive = true, mileage = 75_000)
            )
        )

        val findings = checker.scan()

        assertEquals(1, findings.filterIsInstance<IntegrityFinding.DuplicateActiveConsumables>().size)
        assertTrue(findings.filterIsInstance<IntegrityFinding.StaleActiveConsumable>().isEmpty())
    }

    // region починка активности: что реально уходит в базу

    /**
     * Данные в том виде, в каком их оставил баг: дозаполнили ТО на 6 000 км, и позиция
     * оттуда объявила себя последней заменой, вытеснив реальную установку на 75 000.
     */
    private val corruptedOil = listOf(
        consumable(
            id = 1,
            category = "Масло в двигателе",
            isActive = false,
            mileage = 75_000,
            installationDate = 8_000,
            replacementMileage = 6_000,
            replacementDate = 1_000,
            linkedMaintenanceId = 40
        ),
        consumable(
            id = 2,
            category = "Масло в двигателе",
            isActive = true,
            mileage = 6_000,
            installationDate = 1_000,
            linkedMaintenanceId = 41,
            cost = 3_500.0
        )
    )

    @Test
    fun `починка возвращает активность свежей установке и закрывает вытеснившую`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(corruptedOil)
        val saved = mutableListOf<Consumable>()
        coEvery { consumableDao.updateConsumable(capture(saved)) } returns Unit

        checker.repairConsumableActivity(carId = 1, category = "Масло в двигателе")

        val real = saved.single { it.id == 1L }
        assertTrue("активна установка на 75 000", real.isActive)
        assertNull(real.replacementMileage)
        assertNull(real.replacementDate)

        val bogus = saved.single { it.id == 2L }
        assertFalse(bogus.isActive)
        assertEquals(75_000, bogus.replacementMileage)
    }

    /** Починка правит только активность: деньги и привязка к ТО обязаны уцелеть */
    @Test
    fun `починка не трогает стоимость и привязку к событию`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(corruptedOil)
        val saved = mutableListOf<Consumable>()
        coEvery { consumableDao.updateConsumable(capture(saved)) } returns Unit

        checker.repairConsumableActivity(carId = 1, category = "Масло в двигателе")

        val bogus = saved.single { it.id == 2L }
        assertEquals("дозаполненная позиция остаётся в истории ТО", 41L, bogus.linkedMaintenanceId)
        assertEquals(3_500.0, bogus.cost!!, 0.01)
        assertEquals(6_000, bogus.installationMileage)
        assertEquals(40L, saved.single { it.id == 1L }.linkedMaintenanceId)
    }

    /** Чужая категория в ту же машину не попадает под раздачу */
    @Test
    fun `починка трогает только свою категорию`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            corruptedOil + consumable(3, "Фильтр масляный", isActive = true, mileage = 70_000)
        )
        val saved = mutableListOf<Consumable>()
        coEvery { consumableDao.updateConsumable(capture(saved)) } returns Unit

        checker.repairConsumableActivity(carId = 1, category = "Масло в двигателе")

        assertEquals(setOf(1L, 2L), saved.map { it.id }.toSet())
    }

    /** Повторное нажатие кнопки ничего не переписывает: цепочка уже здорова */
    @Test
    fun `починка идемпотентна`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(
                consumable(
                    id = 1,
                    category = "Масло в двигателе",
                    isActive = false,
                    mileage = 6_000,
                    installationDate = 1_000,
                    replacementMileage = 75_000,
                    replacementDate = 8_000
                ),
                consumable(
                    id = 2,
                    category = "Масло в двигателе",
                    isActive = true,
                    mileage = 75_000,
                    installationDate = 8_000
                )
            )
        )

        checker.repairConsumableActivity(carId = 1, category = "Масло в двигателе")

        coVerify(exactly = 0) { consumableDao.updateConsumable(any()) }
    }

    /** Разовые позиции «Другое» цепочки не образуют — чинить там нечего */
    @Test
    fun `починка обходит категорию «Другое»`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            corruptedOil.map { it.copy(category = ConsumableCategories.OTHER) }
        )

        checker.repairConsumableActivity(carId = 1, category = ConsumableCategories.OTHER)

        coVerify(exactly = 0) { consumableDao.updateConsumable(any()) }
    }

    /**
     * Категория без активной записи (расходник удалили с его экрана) находкой не считается,
     * и «воскрешать» историю починка не должна — иначе кнопка делала бы не то, что обещает.
     */
    @Test
    fun `категория без активного расходника находкой не считается`() = runTest {
        every { consumableDao.getConsumablesByCarId(1) } returns flowOf(
            listOf(
                consumable(
                    id = 1,
                    category = "Масло в двигателе",
                    isActive = false,
                    mileage = 75_000,
                    replacementMileage = 80_000,
                    replacementDate = 9_000
                )
            )
        )

        assertTrue(checker.scan().filterIsInstance<IntegrityFinding.StaleActiveConsumable>().isEmpty())
    }

    // endregion
}

