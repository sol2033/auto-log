package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.StatisticsBlock
import com.carlog.domain.model.StatisticsSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.Month
import java.util.Locale

/** Вкладка «Сравнение» (1.5.0, §6.10 бизнес-логики): годы, месяцы, сезонность */
class ComparisonCalculatorTest {

    private val start = LocalDate.of(2024, 3, 15)
    private val today = LocalDate.of(2026, 3, 20)

    private val ledger = listOf(
        CostEntry(LocalDate.of(2024, 3, 20), CostCategory.FUEL, 1_000.0),
        CostEntry(LocalDate.of(2024, 11, 5), CostCategory.REPAIRS, 3_000.0),
        CostEntry(LocalDate.of(2025, 3, 10), CostCategory.FUEL, 2_000.0),
        CostEntry(LocalDate.of(2025, 11, 1), CostCategory.OTHER, 1_000.0),
        CostEntry(LocalDate.of(2026, 3, 5), CostCategory.FUEL, 500.0),
        // Запись из будущего (запланированная) в сравнение не идёт
        CostEntry(LocalDate.of(2026, 5, 1), CostCategory.FUEL, 99_000.0)
    )

    private fun calculate(
        entries: List<CostEntry> = ledger,
        today: LocalDate = this.today,
        settings: StatisticsSettings = StatisticsSettings()
    ) = ComparisonCalculator.calculate(entries, start, today, settings, Locale("ru"))

    @Test
    fun `годы — календарные, с изменением к прошлому году и отметкой неполных`() {
        val years = calculate()!!.years

        assertEquals(listOf("2024", "2025", "2026"), years.map { it.label })
        assertEquals(listOf(4_000.0, 3_000.0, 500.0), years.map { it.total })
        assertNull(years[0].changePercent)
        assertEquals(-25.0f, years[1].changePercent!!, 1e-4f)
        assertEquals(listOf(true, false, true), years.map { it.isPartial })
        assertEquals(CostCategory.REPAIRS, years[0].byCategory.first().category)
    }

    @Test
    fun `месяцы — все месяцы владения, пустые тоже, первый и текущий неполные`() {
        val months = calculate()!!.months

        assertEquals(25, months.size)
        assertEquals("Март 2024", months.first().label)
        assertTrue(months.first().isPartial)
        assertTrue(months.last().isPartial)
        assertFalse(months[1].isPartial)
        assertEquals(0.0, months[1].total, 0.0)
        // К пустому месяцу изменение не определено
        assertNull(months[2].changePercent)
    }

    @Test
    fun `этот месяц против того же месяца год назад`() {
        val vs = calculate()!!.monthVsLastYear!!

        assertEquals(500.0, vs.current.total, 0.0)
        assertEquals(2_000.0, vs.lastYear.total, 0.0)
        assertEquals(-75.0f, vs.changePercent!!, 1e-4f)
    }

    @Test
    fun `владение меньше года — сравнивать месяц с прошлым годом не с чем`() {
        assertNull(calculate(today = LocalDate.of(2025, 2, 1))!!.monthVsLastYear)
    }

    @Test
    fun `сезонность — среднее по завершённым месяцам, пустой месяц снижает среднее`() {
        val seasonality = calculate()!!.seasonality!!

        assertEquals(24, seasonality.monthsCounted)
        val byMonth = seasonality.months.associateBy { it.month }
        // Март 2024 и март 2025; март 2026 ещё идёт
        assertEquals(1_500.0, byMonth.getValue(Month.MARCH).average, 1e-9)
        assertEquals(2_000.0, byMonth.getValue(Month.NOVEMBER).average, 1e-9)
        assertEquals(1_500.0, byMonth.getValue(Month.NOVEMBER).averageByCategory.getValue(CostCategory.REPAIRS), 1e-9)
        assertEquals(0.0, byMonth.getValue(Month.JANUARY).average, 0.0)
    }

    @Test
    fun `сезонность появляется только после 12 завершённых месяцев`() {
        assertNull(calculate(today = LocalDate.of(2025, 2, 28))!!.seasonality)
        assertEquals(12, calculate(today = LocalDate.of(2025, 3, 2))!!.seasonality!!.monthsCounted)
    }

    @Test
    fun `скрытые блоки не считаются, а без записей сравнения нет`() {
        val hidden = calculate(
            settings = StatisticsSettings(hiddenBlocks = setOf(StatisticsBlock.PERIOD_COMPARISON, StatisticsBlock.SEASONALITY))
        )!!
        assertTrue(hidden.years.isEmpty())
        assertTrue(hidden.months.isEmpty())
        assertNull(hidden.monthVsLastYear)
        assertNull(hidden.seasonality)

        assertNull(calculate(entries = emptyList()))
    }

    @Test
    fun `изменение к нулю не определено`() {
        assertNull(ComparisonCalculator.change(100.0, 0.0))
        assertEquals(50.0f, ComparisonCalculator.change(150.0, 100.0)!!, 1e-4f)
        assertEquals(-100.0f, ComparisonCalculator.change(0.0, 100.0)!!, 1e-4f)
    }
}
