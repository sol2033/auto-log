package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.Accident
import com.carlog.domain.model.Car
import com.carlog.domain.model.CostDistributionItem
import com.carlog.domain.model.Expense
import com.carlog.domain.model.StatisticsBlock
import com.carlog.domain.model.StatisticsSettings
import com.carlog.domain.model.Refueling
import com.carlog.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/**
 * Расходы в % от цены покупки машины (1.5.0, §6.9 бизнес-логики): вкладка «Владение»,
 * всё время владения, суммы категорий делятся на цену машины.
 */
class PurchasePriceShareTest {

    private fun at(date: LocalDate) = DateUtils.startOfDayMillis(date) + 12 * 3_600_000L

    private fun car(purchasePrice: Double?) = Car(
        id = 1, brand = "Lada", model = "Vesta", year = 2020, color = null, licensePlate = null,
        vin = null, engineModel = null, engineVolume = null, transmissionType = null, driveType = null,
        bodyType = null, fuelType = "Бензин", currentMileage = 100_000, purchaseMileage = 50_000,
        purchaseDate = at(LocalDate.of(2024, 1, 1)), mainPhotoPath = null, photosPaths = null,
        notes = null, createdAt = 0, updatedAt = 0, purchasePrice = purchasePrice
    )

    private fun refueling(id: Long, date: LocalDate, cost: Double) = Refueling(
        id = id, carId = 1, date = at(date), mileage = 90_000, liters = 40.0, fuelType = "95",
        totalCost = cost
    )

    private fun expense(id: Long, date: LocalDate, cost: Double) = Expense(
        id = id, carId = 1, date = at(date), mileage = 90_000, category = "Мойка", cost = cost
    )

    private fun accident(date: LocalDate, repairCost: Double) = Accident(
        id = 1, carId = 1, date = at(date), mileage = 90_000, location = null,
        damageDescription = "Бампер", severity = "Средняя", isUserAtFault = false,
        osagoPayout = null, kaskoPayout = null, culpritPayout = null, installedPartIds = null,
        repairCost = repairCost, photosPaths = null, documentPath = null, notes = null
    )

    private val today = LocalDate.of(2026, 6, 1)

    /** Доля от цены — на вкладке «Владение»: всегда за всё время, фильтры периода её не трогают */
    private fun ownership(
        purchasePrice: Double?,
        refuelings: List<Refueling> = emptyList(),
        expenses: List<Expense> = emptyList(),
        accidents: List<Accident> = emptyList(),
        excludeAccidents: Boolean = true
    ): OwnershipStatistics {
        val source = StatisticsSource(
            car = car(purchasePrice), accidents = accidents, breakdowns = emptyList(),
            consumables = emptyList(), parts = emptyList(), refuelings = refuelings,
            expenses = expenses, documents = emptyList(), fines = emptyList(),
            tollPayments = emptyList(), oilTopUps = emptyList(), oilEnabled = false
        )
        return OwnershipCalculator.calculate(
            source = source,
            valuations = emptyList(),
            ledger = CostLedger.build(source, excludeAccidents),
            query = OwnershipQuery(today, excludeAccidents, StatisticsSettings(), Locale("ru"))
        )!!
    }

    @Test
    fun `доли категорий и общая доля считаются от цены машины`() {
        val stats = ownership(
            purchasePrice = 1_000_000.0,
            refuelings = listOf(refueling(1, LocalDate.of(2025, 3, 1), 30_000.0), refueling(2, LocalDate.of(2025, 4, 1), 20_000.0)),
            expenses = listOf(expense(1, LocalDate.of(2025, 5, 1), 20_000.0))
        )
        val share = stats.priceShare!!

        assertEquals(1_000_000.0, share.purchasePrice, 0.001)
        assertEquals(7.0f, share.totalSharePercent, 0.001f)
        assertEquals(1_070_000.0, share.ownershipCost, 0.001)
        // От большей доли к меньшей: топливо 5%, прочие 2%
        assertEquals(listOf("Топливо", "Прочие расходы"), share.categories.map { it.category })
        assertEquals(5.0f, share.categories[0].percentOfPrice, 0.001f)
        assertEquals(50_000.0, share.categories[0].amount, 0.001)
        assertEquals(2.0f, share.categories[1].percentOfPrice, 0.001f)
    }

    @Test
    fun `без цены покупки блока нет`() {
        val stats = ownership(purchasePrice = null, expenses = listOf(expense(1, LocalDate.of(2025, 5, 1), 1_000.0)))

        assertNull(stats.priceShare)
        assertNull(stats.purchasePrice)
    }

    @Test
    fun `расходы дороже машины дают больше 100 процентов, а не обрезаются`() {
        val share = ownership(
            purchasePrice = 200_000.0,
            expenses = listOf(expense(1, LocalDate.of(2025, 5, 1), 300_000.0))
        ).priceShare!!

        assertEquals(150.0f, share.totalSharePercent, 0.001f)
        assertEquals(500_000.0, share.ownershipCost, 0.001)
    }

    @Test
    fun `в долю идут все расходы владения, а не выбранного периода`() {
        val share = ownership(
            purchasePrice = 1_000_000.0,
            expenses = listOf(
                expense(1, LocalDate.of(2024, 1, 10), 10_000.0),
                expense(2, LocalDate.of(2026, 5, 10), 40_000.0)
            )
        ).priceShare!!

        assertEquals(5.0f, share.totalSharePercent, 0.001f)
    }

    @Test
    fun `расходы позже сегодняшнего дня в долю не входят`() {
        val share = ownership(
            purchasePrice = 1_000_000.0,
            expenses = listOf(expense(1, LocalDate.of(2026, 5, 10), 10_000.0), expense(2, today.plusDays(1), 99_000.0))
        ).priceShare!!

        assertEquals(1.0f, share.totalSharePercent, 0.001f)
    }

    @Test
    fun `ДТП в долю входят только когда их не исключили — как в диаграмме`() {
        val accidents = listOf(accident(LocalDate.of(2025, 2, 1), 100_000.0))
        val expenses = listOf(expense(1, LocalDate.of(2025, 5, 1), 10_000.0))

        val excluded = ownership(1_000_000.0, expenses = expenses, accidents = accidents).priceShare!!
        val included = ownership(1_000_000.0, expenses = expenses, accidents = accidents, excludeAccidents = false)
            .priceShare!!

        assertEquals(1.0f, excluded.totalSharePercent, 0.001f)
        assertTrue(excluded.categories.none { it.category == "ДТП" })
        assertEquals(11.0f, included.totalSharePercent, 0.001f)
        assertEquals(10.0f, included.categories.first { it.category == "ДТП" }.percentOfPrice, 0.001f)
    }

    @Test
    fun `скрытый блок доли не считается`() {
        val source = StatisticsSource(
            car = car(1_000_000.0), accidents = emptyList(), breakdowns = emptyList(),
            consumables = emptyList(), parts = emptyList(), refuelings = emptyList(),
            expenses = listOf(expense(1, LocalDate.of(2025, 5, 1), 10_000.0)), documents = emptyList(), fines = emptyList(),
            tollPayments = emptyList(), oilTopUps = emptyList(), oilEnabled = false
        )
        val stats = OwnershipCalculator.calculate(
            source, emptyList(), CostLedger.build(source, true),
            OwnershipQuery(today, true, StatisticsSettings(hiddenBlocks = setOf(StatisticsBlock.PRICE_SHARE)))
        )!!

        assertNull(stats.priceShare)
    }

    @Test
    fun `нулевая и отрицательная цена из старого бэкапа не делят на ноль`() {
        val distribution = listOf(CostDistributionItem("Топливо", 1_000.0, 100f))

        assertNull(OwnershipCalculator.purchasePriceShare(0.0, 1_000.0, distribution))
        assertNull(OwnershipCalculator.purchasePriceShare(-5.0, 1_000.0, distribution))
        assertNull(OwnershipCalculator.purchasePriceShare(Double.NaN, 1_000.0, distribution))
    }

    @Test
    fun `нет расходов — доля ноль, стоимость владения равна цене`() {
        val share = OwnershipCalculator.purchasePriceShare(800_000.0, 0.0, emptyList())!!

        assertEquals(0.0f, share.totalSharePercent, 0.0f)
        assertEquals(800_000.0, share.ownershipCost, 0.001)
        assertTrue(share.categories.isEmpty())
    }
}
