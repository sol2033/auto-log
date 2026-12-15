package com.carlog.data.repository

import com.carlog.data.local.dao.FineDao
import com.carlog.data.local.dao.AccidentDao
import com.carlog.data.local.dao.BreakdownDao
import com.carlog.data.local.dao.CarDao
import com.carlog.data.local.dao.CarDocumentDao
import com.carlog.data.local.dao.ConsumableDao
import com.carlog.data.local.dao.ExpenseDao
import com.carlog.data.local.dao.OilTopUpDao
import com.carlog.data.local.dao.PartDao
import com.carlog.data.local.dao.RefuelingDao
import com.carlog.domain.model.Car
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * Пробег машины — максимум по всем записям (§3.2), доливы масла в нём участвуют.
 * Регрессия: пересчёт после удаления и синхронизация при запуске доливы не видели,
 * и пробег машины мог упасть ниже пробега последнего долива.
 */
class CarRepositoryMileageTest {

    private val carDao = mockk<CarDao>(relaxed = true)
    private val refuelingDao = mockk<RefuelingDao>(relaxed = true)
    private val oilTopUpDao = mockk<OilTopUpDao>(relaxed = true)

    private val repository = CarRepository(
        carDao,
        mockk<BreakdownDao>(relaxed = true),
        refuelingDao,
        mockk<ConsumableDao>(relaxed = true),
        mockk<PartDao>(relaxed = true),
        mockk<AccidentDao>(relaxed = true),
        mockk<ExpenseDao>(relaxed = true),
        mockk<CarDocumentDao>(relaxed = true),
        oilTopUpDao,
        mockk<FineDao>(relaxed = true)
    )

    private val car = Car(
        id = 1, brand = "Lada", model = "Vesta", year = null, color = null,
        licensePlate = null, vin = null, engineModel = null, engineVolume = null,
        transmissionType = null, driveType = null, bodyType = null, fuelType = "Бензин",
        currentMileage = 100_000, purchaseMileage = null, purchaseDate = null,
        mainPhotoPath = null, photosPaths = null, notes = null, createdAt = 0, updatedAt = 0
    )

    @Test
    fun `после удаления пробег не опускается ниже долива`() = runTest {
        coEvery { carDao.getCarByIdOnce(1) } returns car
        coEvery { refuelingDao.getMaxMileage(1) } returns 95_000
        coEvery { oilTopUpDao.getMaxMileage(1) } returns 98_000

        // Удалили заправку на 100 000 — новый максимум 98 000 (долив), а не 95 000
        repository.updateCarMileageAfterDelete(1, 100_000)

        coVerify { carDao.updateMileage(1, 98_000, any()) }
    }

    /** Исправили опечатку в пробеге записи: 150 000 → 15 000. Раньше машина оставалась на 150 000 */
    @Test
    fun `уменьшение пробега записи пересчитывает пробег машины`() = runTest {
        coEvery { carDao.getCarByIdOnce(1) } returns car.copy(currentMileage = 150_000)
        // После сохранения правки максимум по записям — 98 000 (сама запись теперь 15 000)
        coEvery { refuelingDao.getMaxMileage(1) } returns 98_000

        repository.updateCarMileageAfterEdit(1, oldMileage = 150_000, newMileage = 15_000)

        coVerify { carDao.updateMileage(1, 98_000, any()) }
    }

    @Test
    fun `правка записи с ростом пробега только поднимает пробег`() = runTest {
        coEvery { carDao.getCarByIdOnce(1) } returns car

        repository.updateCarMileageAfterEdit(1, oldMileage = 99_000, newMileage = 101_000)

        coVerify(exactly = 1) { carDao.updateMileage(1, 101_000, any()) }
        coVerify(exactly = 0) { refuelingDao.getMaxMileage(any()) }
    }

    @Test
    fun `уменьшение пробега не максимальной записи пробег машины не трогает`() = runTest {
        coEvery { carDao.getCarByIdOnce(1) } returns car

        repository.updateCarMileageAfterEdit(1, oldMileage = 80_000, newMileage = 70_000)

        coVerify(exactly = 0) { carDao.updateMileage(any(), any(), any()) }
    }

    @Test
    fun `синхронизация при запуске поднимает пробег до долива`() = runTest {
        coEvery { carDao.getAllCarsOnce() } returns listOf(car.copy(currentMileage = 90_000))
        coEvery { oilTopUpDao.getMaxMileage(1) } returns 98_000

        repository.syncAllCarsMileage()

        coVerify { carDao.updateMileage(1, 98_000, any()) }
    }

    /** Машину завели с пробегом 120 000, добавили и удалили одну заправку — было «0 км» */
    @Test
    fun `удаление последней записи не обнуляет пробег`() = runTest {
        val bare = CarRepository(
            carDao, nullDaos.breakdown, nullDaos.refueling, nullDaos.consumable, nullDaos.part,
            nullDaos.accident, nullDaos.expense, mockk(relaxed = true), nullDaos.oil, mockk(relaxed = true)
        )
        coEvery { carDao.getCarByIdOnce(1) } returns car.copy(currentMileage = 120_000)

        bare.updateCarMileageAfterDelete(1, 120_000)

        coVerify(exactly = 0) { carDao.updateMileage(any(), any(), any()) }
    }

    @Test
    fun `после удаления пробег не опускается ниже пробега покупки`() = runTest {
        coEvery { carDao.getCarByIdOnce(1) } returns car.copy(purchaseMileage = 97_000)
        coEvery { refuelingDao.getMaxMileage(1) } returns 90_000
        coEvery { oilTopUpDao.getMaxMileage(1) } returns null

        repository.updateCarMileageAfterDelete(1, 100_000)

        coVerify { carDao.updateMileage(1, 97_000, any()) }
    }

    /** DAO, у которых записей нет: каждый максимум — null */
    private val nullDaos = object {
        val breakdown = mockk<BreakdownDao> { coEvery { getMaxMileage(any()) } returns null }
        val refueling = mockk<RefuelingDao> { coEvery { getMaxMileage(any()) } returns null }
        val consumable = mockk<ConsumableDao> {
            coEvery { getMaxInstallationMileage(any()) } returns null
            coEvery { getMaxReplacementMileage(any()) } returns null
        }
        val part = mockk<PartDao> {
            coEvery { getMaxMileage(any()) } returns null
            coEvery { getMaxBreakdownMileage(any()) } returns null
        }
        val accident = mockk<AccidentDao> { coEvery { getMaxMileage(any()) } returns null }
        val expense = mockk<ExpenseDao> { coEvery { getMaxMileage(any()) } returns null }
        val oil = mockk<OilTopUpDao> { coEvery { getMaxMileage(any()) } returns null }
    }
}
