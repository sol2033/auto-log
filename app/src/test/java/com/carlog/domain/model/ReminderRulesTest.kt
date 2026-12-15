package com.carlog.domain.model

import com.carlog.data.reminders.ReminderScheduler
import com.carlog.domain.model.ReminderRules.Kind
import com.carlog.domain.model.ReminderRules.Stage
import com.carlog.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/** Push-напоминания по датам (1.5.0): что, когда и сколько раз */
class ReminderRulesTest {

    private val today = LocalDate.of(2026, 12, 14)

    /** Поздний вечер: даты — календарные, время суток в записи не должно сдвигать день */
    private fun at(date: LocalDate) = DateUtils.startOfDayMillis(date) + 23 * 3_600_000L

    private fun document(expiry: LocalDate, isActive: Boolean = true, id: Long = 1) = CarDocument(
        id = id, carId = 1, type = DocumentTypes.OSAGO, expiryDate = at(expiry), isActive = isActive
    )

    private fun consumable(installed: LocalDate, intervalDays: Int?, isActive: Boolean = true) = Consumable(
        id = 5, carId = 1, category = "Антифриз", manufacturer = null, articleNumber = null,
        installationMileage = 50_000, installationDate = at(installed), replacementMileage = null,
        replacementDate = null, cost = 1_000.0, isInstalledAtService = false, serviceCost = null,
        volume = null, replacementIntervalMileage = 60_000, replacementIntervalDays = intervalDays,
        isActive = isActive, notes = null, createdAt = 0, updatedAt = 0
    )

    private fun fine(discountUntil: LocalDate?, isPaid: Boolean = false) = Fine(
        id = 9, carId = 1, date = at(today.minusDays(20)), amount = 500.0,
        violationType = FineViolationTypes.SPEEDING, discountUntil = discountUntil?.let(::at), isPaid = isPaid
    )

    // --- Документы: 30 / 7 / день окончания ---

    @Test
    fun `документ — граничные дни этапов`() {
        assertNull(ReminderRules.forDocument(document(today.plusDays(31)), today))
        assertEquals(Stage.EARLY, ReminderRules.forDocument(document(today.plusDays(30)), today)!!.stage)
        assertEquals(Stage.EARLY, ReminderRules.forDocument(document(today.plusDays(8)), today)!!.stage)
        assertEquals(Stage.SOON, ReminderRules.forDocument(document(today.plusDays(7)), today)!!.stage)
        assertEquals(Stage.SOON, ReminderRules.forDocument(document(today.plusDays(1)), today)!!.stage)
        assertEquals(Stage.DUE, ReminderRules.forDocument(document(today), today)!!.stage)
        assertEquals(-3, ReminderRules.forDocument(document(today.minusDays(3)), today)!!.daysLeft)
    }

    @Test
    fun `документ в истории не напоминает`() {
        assertNull(ReminderRules.forDocument(document(today.plusDays(3), isActive = false), today))
    }

    // --- Расходники: только интервал в днях ---

    @Test
    fun `расходник — за 14 дней и в день замены`() {
        val installed = today.minusDays(365)
        assertNull(ReminderRules.forConsumable(consumable(installed, 365 + 15), today))
        val soon = ReminderRules.forConsumable(consumable(installed, 365 + 14), today)!!
        assertEquals(Stage.SOON, soon.stage)
        assertEquals(14, soon.daysLeft)
        assertEquals(Kind.CONSUMABLE, soon.kind)
        assertEquals(Stage.DUE, ReminderRules.forConsumable(consumable(installed, 365), today)!!.stage)
    }

    @Test
    fun `расходник без интервала в днях не напоминает — пробег не отслеживаем`() {
        assertNull(ReminderRules.forConsumable(consumable(today.minusDays(1000), null), today))
        assertNull(ReminderRules.forConsumable(consumable(today.minusDays(1000), 0), today))
    }

    @Test
    fun `заменённый расходник не напоминает`() {
        assertNull(ReminderRules.forConsumable(consumable(today.minusDays(400), 365, isActive = false), today))
    }

    // --- Штрафы: скидка ---

    @Test
    fun `скидка на штраф — за 7 дней и в последний день, после — тишина`() {
        assertNull(ReminderRules.forFine(fine(today.plusDays(8)), today))
        assertEquals(Stage.SOON, ReminderRules.forFine(fine(today.plusDays(7)), today)!!.stage)
        assertEquals(Stage.DUE, ReminderRules.forFine(fine(today), today)!!.stage)
        assertNull(ReminderRules.forFine(fine(today.minusDays(1)), today))
    }

    @Test
    fun `оплаченный штраф и штраф без льготного срока не напоминают`() {
        assertNull(ReminderRules.forFine(fine(today.plusDays(3), isPaid = true), today))
        assertNull(ReminderRules.forFine(fine(null), today))
    }

    // --- Однократность ---

    @Test
    fun `каждый этап показывается один раз`() {
        val docs = listOf(document(today.plusDays(20)))
        val first = ReminderRules.plan(ReminderRules.collect(docs, emptyList(), emptyList(), today), emptySet())
        assertEquals(1, first.toShow.size)

        val nextDay = today.plusDays(1)
        val second = ReminderRules.plan(ReminderRules.collect(docs, emptyList(), emptyList(), nextDay), first.keysToKeep)
        assertTrue("тот же этап второй раз не показываем", second.toShow.isEmpty())

        val weekBefore = today.plusDays(13)
        val third = ReminderRules.plan(ReminderRules.collect(docs, emptyList(), emptyList(), weekBefore), second.keysToKeep)
        assertEquals("новый этап — новое напоминание", listOf(Stage.SOON), third.toShow.map { it.stage })
    }

    @Test
    fun `продлённый документ напоминает заново, а старые ключи забываются`() {
        val old = ReminderRules.plan(
            ReminderRules.collect(listOf(document(today.plusDays(5))), emptyList(), emptyList(), today), emptySet()
        )
        // Полис продлили: старый ушёл в историю, у нового срок через год
        val renewed = listOf(document(today.plusDays(5), isActive = false), document(today.plusDays(365), id = 2))
        val after = ReminderRules.plan(ReminderRules.collect(renewed, emptyList(), emptyList(), today), old.keysToKeep)

        assertTrue(after.toShow.isEmpty())
        assertTrue("ключи разрешившихся напоминаний не копятся", after.keysToKeep.isEmpty())
    }

    @Test
    fun `сначала самые срочные`() {
        val reminders = ReminderRules.collect(
            documents = listOf(document(today.plusDays(25))),
            consumables = listOf(consumable(today.minusDays(400), 365)),
            fines = listOf(fine(today.plusDays(3))),
            today = today
        )
        assertEquals(listOf(Kind.CONSUMABLE, Kind.FINE_DISCOUNT, Kind.DOCUMENT), reminders.map { it.kind })
    }

    // --- Расписание ---

    @Test
    fun `первая проверка — ближайшие 10 утра`() {
        assertEquals(Duration.ofHours(2), ReminderScheduler.initialDelay(LocalDateTime.of(2026, 12, 14, 8, 0)))
        assertEquals(Duration.ofHours(23), ReminderScheduler.initialDelay(LocalDateTime.of(2026, 12, 14, 11, 0)))
        assertEquals(Duration.ofDays(1), ReminderScheduler.initialDelay(LocalDateTime.of(2026, 12, 14, 10, 0)))
    }
}
