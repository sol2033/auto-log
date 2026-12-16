package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.CostCategory
import com.carlog.domain.model.StatisticsBlock
import com.carlog.domain.model.StatisticsSettings
import com.carlog.presentation.screens.statistics.StatsFixtures.car
import com.carlog.presentation.screens.statistics.StatsFixtures.expense
import com.carlog.presentation.screens.statistics.StatsFixtures.fine
import com.carlog.presentation.screens.statistics.StatsFixtures.refueling
import com.carlog.presentation.screens.statistics.StatsFixtures.source
import com.carlog.presentation.screens.statistics.StatsFixtures.valuation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Вкладка «Владение» (1.5.0, §6.9 бизнес-логики): содержание, амортизация, 1000 км по годам */
class OwnershipCalculatorTest {

    private val purchase = LocalDate.of(2024, 3, 15)

    private fun calculate(
        src: StatisticsSource,
        valuations: List<com.carlog.domain.model.CarValuation> = emptyList(),
        today: LocalDate = LocalDate.of(2025, 9, 15),
        settings: StatisticsSettings = StatisticsSettings()
    ) = OwnershipCalculator.calculate(
        src, valuations, CostLedger.build(src, excludeAccidents = true),
        OwnershipQuery(today, excludeAccidents = true, settings = settings)
    )!!

    // region Содержание

    @Test
    fun `содержание — все расходы на дни владения, месяц — средний`() {
        val upkeep = OwnershipCalculator.upkeep(3_000.0, purchase, purchase.plusDays(100))

        assertEquals(100L, upkeep.days)
        assertEquals(30.0, upkeep.perDay, 1e-9)
        assertEquals(30.0 * 30.4375, upkeep.perMonth, 1e-9)
    }

    @Test
    fun `машина куплена сегодня — делим на один день, а не на ноль`() {
        val upkeep = OwnershipCalculator.upkeep(500.0, purchase, purchase)

        assertEquals(1L, upkeep.days)
        assertEquals(500.0, upkeep.perDay, 1e-9)
    }

    @Test
    fun `без даты покупки владение считается от первой записи или создания машины`() {
        val stats = calculate(
            source(
                car = car(purchaseDate = null, createdAt = LocalDate.of(2025, 1, 1)),
                expenses = listOf(expense(1, LocalDate.of(2024, 12, 1), 1_000.0))
            )
        )
        assertFalse(stats.purchaseDateKnown)
        assertEquals(LocalDate.of(2024, 12, 1), stats.ownershipStart)
    }

    @Test
    fun `содержание — только выбранные категории, а исключённые перечислены`() {
        val src = source(
            refuelings = listOf(refueling(1, LocalDate.of(2024, 5, 1), 3_000.0)),
            expenses = listOf(expense(2, LocalDate.of(2024, 6, 1), 1_000.0)),
            fines = listOf(fine(3, LocalDate.of(2024, 7, 1), 500.0, paid = true))
        )
        val all = calculate(src).upkeep!!
        assertEquals(4_500.0, all.total, 1e-9)
        // По умолчанию убраны только ДТП
        assertEquals(listOf(CostCategory.ACCIDENTS), all.excludedCategories)

        val withoutFuelAndFines = calculate(
            src,
            settings = StatisticsSettings(upkeepExcludedCategories = setOf(CostCategory.FINES, CostCategory.FUEL))
        ).upkeep!!
        assertEquals(1_000.0, withoutFuelAndFines.total, 1e-9)
        assertEquals(all.days, withoutFuelAndFines.days)
        // Порядок — как у категорий, а не как в наборе
        assertEquals(listOf(CostCategory.FUEL, CostCategory.FINES), withoutFuelAndFines.excludedCategories)
    }

    @Test
    fun `ДТП по умолчанию не входят в содержание, даже если быстрый фильтр их не исключает`() {
        val src = source(
            accidents = listOf(StatsFixtures.accident(1, LocalDate.of(2024, 6, 1), 200_000.0)),
            expenses = listOf(expense(2, LocalDate.of(2024, 6, 1), 1_000.0))
        )
        fun upkeep(settings: StatisticsSettings) = OwnershipCalculator.calculate(
            src, emptyList(), CostLedger.build(src, excludeAccidents = false),
            OwnershipQuery(LocalDate.of(2025, 9, 15), excludeAccidents = false, settings = settings)
        )!!.upkeep!!

        assertEquals(1_000.0, upkeep(StatisticsSettings()).total, 1e-9)
        // Человек отметил ДТП в «Настроить» — пустой набор исключений
        val withAccidents = upkeep(StatisticsSettings(upkeepExcludedCategories = emptySet()))
        assertEquals(201_000.0, withAccidents.total, 1e-9)
        assertTrue(withAccidents.excludedCategories.isEmpty())
    }

    @Test
    fun `выбор категорий содержания не меняет долю от цены машины, но меняет содержание + потерю`() {
        val src = source(refuelings = listOf(refueling(1, LocalDate.of(2024, 5, 1), 3_000.0)))
        val valuations = listOf(valuation(1, LocalDate.of(2025, 3, 15), 900_000.0))
        val all = calculate(src, valuations)
        val noFuel = calculate(src, valuations, settings = StatisticsSettings(upkeepExcludedCategories = setOf(CostCategory.FUEL)))

        assertEquals(all.priceShare!!.totalSharePercent, noFuel.priceShare!!.totalSharePercent, 0f)
        assertEquals(0.0, noFuel.upkeep!!.total, 0.0)
        assertEquals(noFuel.market!!.lossPerMonth!!, noFuel.market!!.upkeepPlusLossPerMonth!!, 1e-9)
        assertTrue(all.market!!.upkeepPlusLossPerMonth!! > noFuel.market!!.upkeepPlusLossPerMonth!!)
    }

    // endregion

    // region Амортизация

    @Test
    fun `темп за последний период — потеря между двумя последними оценками в месяц`() {
        val previous = valuation(1, LocalDate.of(2025, 3, 15), 900_000.0)
        val latest = valuation(2, LocalDate.of(2025, 9, 15), 870_000.0)
        val market = OwnershipCalculator.marketValue(latest, 1_000_000.0, purchase, null, previous)

        val months = 184 / 30.4375
        assertEquals(30_000.0 / months, market.recentLossPerMonth!!, 1e-6)
        assertEquals(LocalDate.of(2025, 3, 15), market.recentSince)
        // Средняя с покупки при этом своя: 130 000 за полтора года
        assertEquals(130_000.0 / (549 / 30.4375), market.lossPerMonth!!, 1e-6)
    }

    @Test
    fun `темп — рост, если последняя оценка выше предыдущей, и не нужна цена покупки`() {
        val market = OwnershipCalculator.marketValue(
            valuation(2, LocalDate.of(2025, 9, 15), 950_000.0), null, null, null,
            previous = valuation(1, LocalDate.of(2025, 3, 15), 900_000.0)
        )
        assertTrue(market.recentLossPerMonth!! < 0)
        assertNull(market.loss)
    }

    @Test
    fun `темпа нет при одной оценке или меньше месяца между последними двумя`() {
        val latest = valuation(2, LocalDate.of(2025, 9, 15), 870_000.0)
        assertNull(OwnershipCalculator.marketValue(latest, 1_000_000.0, purchase, null).recentLossPerMonth)

        val close = OwnershipCalculator.marketValue(
            latest, 1_000_000.0, purchase, null, previous = valuation(1, LocalDate.of(2025, 9, 1), 880_000.0)
        )
        assertNull(close.recentLossPerMonth)
        assertNull(close.recentSince)
    }

    @Test
    fun `темп в расчёте вкладки — по двум последним оценкам по дате`() {
        val stats = calculate(
            source(),
            valuations = listOf(
                valuation(5, LocalDate.of(2025, 1, 1), 800_000.0),
                valuation(9, LocalDate.of(2024, 9, 1), 950_000.0),
                valuation(7, LocalDate.of(2025, 6, 1), 850_000.0)
            )
        )
        assertEquals(LocalDate.of(2025, 1, 1), stats.market!!.recentSince)
        assertTrue(stats.market!!.recentLossPerMonth!! < 0)
    }

    @Test
    fun `потеря стоимости — цена покупки минус последняя оценка, и в месяц`() {
        val latest = valuation(1, LocalDate.of(2025, 3, 15), 900_000.0)
        val market = OwnershipCalculator.marketValue(latest, 1_000_000.0, purchase, upkeepPerMonth = 5_000.0)

        val months = 365 / 30.4375
        assertEquals(100_000.0, market.loss!!, 1e-6)
        assertEquals(10.0f, market.lossPercent!!, 1e-4f)
        assertEquals(100_000.0 / months, market.lossPerMonth!!, 1e-6)
        assertEquals(5_000.0 + 100_000.0 / months, market.upkeepPlusLossPerMonth!!, 1e-6)
    }

    @Test
    fun `оценка выше цены покупки — машина подорожала, потеря отрицательная`() {
        val market = OwnershipCalculator.marketValue(
            valuation(1, LocalDate.of(2025, 3, 15), 1_100_000.0), 1_000_000.0, purchase, null
        )
        assertEquals(-100_000.0, market.loss!!, 1e-6)
        assertTrue(market.lossPerMonth!! < 0)
        assertNull(market.upkeepPlusLossPerMonth)
    }

    @Test
    fun `меньше месяца между покупкой и оценкой — потери в месяц нет`() {
        val market = OwnershipCalculator.marketValue(
            valuation(1, purchase.plusDays(20), 950_000.0), 1_000_000.0, purchase, 1_000.0
        )
        assertEquals(50_000.0, market.loss!!, 1e-6)
        assertNull(market.lossPerMonth)
    }

    @Test
    fun `без цены покупки оценка показывается, а потеря — нет`() {
        val market = OwnershipCalculator.marketValue(valuation(1, purchase.plusYears(1), 900_000.0), null, purchase, null)

        assertEquals(900_000.0, market.latest.ownEstimate, 0.0)
        assertNull(market.loss)
        assertNull(market.lossPercent)
        assertNull(market.lossPerMonth)
    }

    @Test
    fun `последняя оценка — по дате, а история — от старых к новым`() {
        val stats = calculate(
            source(),
            valuations = listOf(
                valuation(5, LocalDate.of(2025, 1, 1), 800_000.0),
                valuation(9, LocalDate.of(2024, 9, 1), 950_000.0),
                valuation(7, LocalDate.of(2025, 6, 1), 850_000.0)
            )
        )
        assertEquals(7L, stats.market!!.latest.id)
        assertEquals(listOf(9L, 5L, 7L), stats.valueHistory.map { it.id })
    }

    @Test
    fun `скрытые блоки не считаются`() {
        val stats = calculate(
            source(),
            valuations = listOf(valuation(1, LocalDate.of(2025, 1, 1), 800_000.0)),
            settings = StatisticsSettings(
                hiddenBlocks = setOf(
                    StatisticsBlock.MARKET_VALUE, StatisticsBlock.VALUE_HISTORY,
                    StatisticsBlock.UPKEEP, StatisticsBlock.COST_PER_1000_KM, StatisticsBlock.REPAIRS_CUMULATIVE
                )
            )
        )
        assertNull(stats.market)
        assertNull(stats.upkeep)
        assertTrue(stats.valueHistory.isEmpty())
        assertTrue(stats.costPer1000Km.isEmpty())
        assertTrue(stats.repairsEntries.isEmpty())
    }

    // endregion

    // region 1000 км по годам владения

    @Test
    fun `стоимость 1000 км — по годам владения, без штрафов, последний год неполный`() {
        val stats = calculate(
            source(
                car = car(purchaseDate = purchase, purchaseMileage = 50_000, currentMileage = 70_000),
                refuelings = listOf(refueling(1, LocalDate.of(2024, 6, 1), 2_000.0, mileage = 55_000)),
                expenses = listOf(expense(1, LocalDate.of(2025, 3, 15), 1_000.0, mileage = 60_000)),
                fines = listOf(fine(1, LocalDate.of(2024, 7, 1), 500.0, paid = true))
            )
        )
        val years = stats.costPer1000Km

        assertEquals(2, years.size)
        assertEquals(LocalDate.of(2025, 3, 14), years[0].end)
        assertFalse(years[0].isPartial)
        assertEquals(10_000, years[0].km)
        assertEquals(2_000.0, years[0].runningCost, 0.01)
        assertEquals(200.0, years[0].costPer1000Km!!, 0.01)

        assertTrue(years[1].isPartial)
        assertEquals(10_000, years[1].km)
        assertEquals(100.0, years[1].costPer1000Km!!, 0.01)
    }

    @Test
    fun `пробег на границе года — линейно между записями`() {
        val stats = calculate(
            source(
                car = car(purchaseDate = purchase, purchaseMileage = 50_000, currentMileage = 70_000),
                refuelings = listOf(refueling(1, LocalDate.of(2024, 9, 15), 100.0, mileage = 54_000))
            ),
            today = LocalDate.of(2025, 9, 15)
        )
        // Граница 15.03.2025 — ровно посередине между 15.09.2024 (54 000) и 15.09.2025 (70 000)
        val expectedBoundary = 54_000 + (16_000 * 181 / 365)
        assertEquals(expectedBoundary - 50_000, stats.costPer1000Km[0].km)
    }

    @Test
    fun `меньше 500 км за год — стоимость 1000 км не показывается`() {
        val years = OwnershipCalculator.ownershipYears(
            purchase, purchase.plusMonths(6),
            listOf(CostEntry(purchase.plusDays(1), CostCategory.FUEL, 1_000.0)),
            listOf(purchase to 10_000, purchase.plusMonths(6) to 10_499)
        )
        assertEquals(499, years.single().km)
        assertNull(years.single().costPer1000Km)
    }

    // endregion
}
