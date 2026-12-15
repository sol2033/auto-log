package com.carlog.data.repository

import com.carlog.data.local.DbTransaction
import com.carlog.data.local.dao.AccidentDao
import com.carlog.data.local.dao.BreakdownDao
import com.carlog.data.local.dao.PartDao
import com.carlog.domain.model.Accident
import com.carlog.domain.model.Breakdown
import com.carlog.domain.model.Part
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Удаление запчасти обязано убрать ссылку на неё из событий: внешнего ключа у
 * `installedPartIds` нет, и повисшая ссылка отравляла форму обслуживания — список
 * запчастей включался по ней, выходил пустым, и запись переставала сохраняться.
 */
class PartRepositoryTest {

    private val partDao = mockk<PartDao>(relaxed = true)
    private val breakdownDao = mockk<BreakdownDao>(relaxed = true)
    private val accidentDao = mockk<AccidentDao>(relaxed = true)

    private val repository = PartRepository(partDao, breakdownDao, accidentDao, ImmediateTransaction)

    private val part = Part(
        id = 7,
        carId = 1,
        name = "Рычаг",
        installDate = 1_000,
        installMileage = 40_000,
        installationType = "Сервис",
        price = 5_000.0,
        photosPaths = null
    )

    private fun breakdown(id: Long, partIds: List<Long>?) = Breakdown(
        id = id,
        carId = 1,
        maintenanceType = "REPAIR",
        title = "Замена рычага",
        description = "стук спереди",
        breakdownDate = 1_000,
        breakdownMileage = 40_000,
        installedPartIds = partIds,
        isServiceMaintenance = true,
        partsCost = 5_000.0,
        totalCost = 5_000.0,
        isWarrantyRepair = false
    )

    private fun accident(id: Long, partIds: List<Long>?) = Accident(
        id = id,
        carId = 1,
        date = 1_000,
        mileage = 40_000,
        location = null,
        damageDescription = "бампер",
        severity = "Незначительная",
        isUserAtFault = false,
        osagoPayout = null,
        kaskoPayout = null,
        culpritPayout = null,
        installedPartIds = partIds,
        repairCost = 12_000.0,
        photosPaths = null,
        documentPath = null,
        notes = null
    )

    @Test
    fun `удаление запчасти убирает ссылку на неё из обслуживания`() = runTest {
        every { breakdownDao.getBreakdownsByCarId(1) } returns
            flowOf(listOf(breakdown(id = 10, partIds = listOf(7, 8))))
        every { accidentDao.getAccidentsByCarId(1) } returns flowOf(emptyList())

        val saved = slot<Breakdown>()
        repository.deletePart(part)

        coVerify { breakdownDao.updateBreakdown(capture(saved)) }
        assertEquals(listOf(8L), saved.captured.installedPartIds)
    }

    @Test
    fun `событие без оставшихся запчастей переходит на общую сумму`() = runTest {
        every { breakdownDao.getBreakdownsByCarId(1) } returns
            flowOf(listOf(breakdown(id = 10, partIds = listOf(7))))
        every { accidentDao.getAccidentsByCarId(1) } returns flowOf(emptyList())

        val saved = slot<Breakdown>()
        repository.deletePart(part)

        coVerify { breakdownDao.updateBreakdown(capture(saved)) }
        assertNull("пустой список — это режим «общая сумма», а не пустой список позиций",
            saved.captured.installedPartIds)
        assertEquals("деньги события не трогаем", 5_000.0, saved.captured.partsCost, 0.0001)
    }

    @Test
    fun `ссылка убирается и из ДТП`() = runTest {
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(emptyList())
        every { accidentDao.getAccidentsByCarId(1) } returns
            flowOf(listOf(accident(id = 20, partIds = listOf(7, 9))))

        val saved = slot<Accident>()
        repository.deletePart(part)

        coVerify { accidentDao.updateAccident(capture(saved)) }
        assertEquals(listOf(9L), saved.captured.installedPartIds)
    }

    @Test
    fun `чужие события не переписываются`() = runTest {
        every { breakdownDao.getBreakdownsByCarId(1) } returns
            flowOf(listOf(breakdown(id = 10, partIds = listOf(8, 9)), breakdown(id = 11, partIds = null)))
        every { accidentDao.getAccidentsByCarId(1) } returns flowOf(emptyList())

        repository.deletePart(part)

        coVerify(exactly = 0) { breakdownDao.updateBreakdown(any()) }
        coVerify { partDao.deletePart(part) }
    }

    // region Поломка части позиции (1.4.1)

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `удаление с экрана запчасти удаляет и её фото`() = runTest {
        val photo = folder.newFile("IMG_delete.jpg")
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(emptyList())
        every { accidentDao.getAccidentsByCarId(1) } returns flowOf(emptyList())

        repository.deletePart(part.copy(photosPaths = listOf(photo.path)))

        assertTrue("фото удалённой запчасти не должно оставаться в хранилище", !photo.exists())
    }

    @Test
    fun `удаление внутри транзакции формы фото не трогает`() = runTest {
        // Форма события удаляет убранные запчасти в транзакции: при откате запись вернётся,
        // и её фото должны остаться на месте — файлы чистит сама форма после фиксации
        val photo = folder.newFile("IMG_keep.jpg")
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(emptyList())
        every { accidentDao.getAccidentsByCarId(1) } returns flowOf(emptyList())

        repository.deletePart(part.copy(photosPaths = listOf(photo.path)), deleteFiles = false)

        assertTrue(photo.exists())
        coVerify { partDao.deletePart(any()) }
    }

    private val pair = part.copy(price = 3_000.0, quantity = 2)

    @Test
    fun `сломались все штуки — только отметка, без новой записи`() = runTest {
        repository.markBroken(pair, brokenCount = 2, breakdownDate = 5_000, breakdownMileage = 55_000)

        coVerify { partDao.updatePart(match { it.id == 7L && it.isBroken && it.quantity == 2 }) }
        coVerify(exactly = 0) { partDao.insertPart(any()) }
        coVerify(exactly = 0) { breakdownDao.updateBreakdown(any()) }
    }

    /**
     * Остаток обязан встать в привязки события рядом с исходной записью: иначе статистика
     * сочтёт его отдельной покупкой, и его цена войдёт в расходы второй раз.
     */
    @Test
    fun `рабочий остаток встаёт в привязки обслуживания и ДТП`() = runTest {
        every { breakdownDao.getBreakdownsByCarId(1) } returns flowOf(
            listOf(breakdown(id = 10, partIds = listOf(7, 8)), breakdown(id = 11, partIds = listOf(9)))
        )
        every { accidentDao.getAccidentsByCarId(1) } returns
            flowOf(listOf(accident(id = 20, partIds = listOf(7))))
        coEvery { partDao.insertPart(any()) } returns 42

        repository.markBroken(pair, brokenCount = 1, breakdownDate = 5_000, breakdownMileage = 55_000)

        coVerify { partDao.updatePart(match { it.id == 7L && it.isBroken && it.quantity == 1 && it.price == 1_500.0 }) }
        coVerify { partDao.insertPart(match { it.id == 0L && !it.isBroken && it.quantity == 1 && it.price == 1_500.0 }) }

        val saved = slot<Breakdown>()
        coVerify(exactly = 1) { breakdownDao.updateBreakdown(capture(saved)) }
        assertEquals(10L, saved.captured.id)
        assertEquals("сразу за исходной", listOf(7L, 42L, 8L), saved.captured.installedPartIds)
        assertEquals("деньги события те же", 5_000.0, saved.captured.partsCost, 0.0)

        val savedAccident = slot<Accident>()
        coVerify { accidentDao.updateAccident(capture(savedAccident)) }
        assertEquals(listOf(7L, 42L), savedAccident.captured.installedPartIds)
    }

    /** Удаление одной из частей стёрло бы фото у другой, если бы файлы были общими */
    @Test
    fun `у остатка свои копии фото`() = runTest {
        val photo = folder.newFile("IMG_original.jpg").apply { writeText("jpeg") }
        val inserted = slot<Part>()
        coEvery { partDao.insertPart(capture(inserted)) } returns 42

        repository.markBroken(pair.copy(photosPaths = listOf(photo.absolutePath)), 1, 5_000, 55_000)

        val copy = inserted.captured.photosPaths!!.single()
        assertNotEquals(photo.absolutePath, copy)
        assertTrue(File(copy).name.startsWith("IMG_"))
        assertEquals("jpeg", File(copy).readText())
        coVerify { partDao.updatePart(match { it.photosPaths == listOf(photo.absolutePath) }) }
    }

    @Test
    fun `сбой записи — копии фото удаляются, ошибка доходит до экрана`() = runTest {
        val photo = folder.newFile("IMG_original.jpg").apply { writeText("jpeg") }
        val failing = PartRepository(partDao, breakdownDao, accidentDao, object : DbTransaction {
            override suspend fun <R> run(block: suspend () -> R): R = throw IllegalStateException("disk full")
        })

        val error = runCatching {
            failing.markBroken(pair.copy(photosPaths = listOf(photo.absolutePath)), 1, 5_000, 55_000)
        }.exceptionOrNull()

        assertTrue(error is IllegalStateException)
        assertEquals("остался только оригинал", listOf("IMG_original.jpg"), folder.root.list()!!.toList())
    }

    // endregion
}
