package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.CostCategory
import com.carlog.domain.model.RepairsAccumulation
import com.carlog.domain.model.RepairsChartMode
import com.carlog.domain.model.RepairsChartUnit
import com.carlog.domain.model.RepairsScope
import com.carlog.domain.model.StatisticsSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** Ремонты нарастающим итогом (1.5.0, §6.9 бизнес-логики) */
class RepairsCumulativeTest {

    private val start = LocalDate.of(2024, 3, 15)
    private val today = LocalDate.of(2026, 2, 10)

    private val entries = listOf(
        CostEntry(LocalDate.of(2024, 5, 1), CostCategory.REPAIRS, 1_000.0),
        CostEntry(LocalDate.of(2025, 1, 10), CostCategory.SERVICES, 500.0),
        CostEntry(LocalDate.of(2025, 2, 1), CostCategory.MAINTENANCE, 300.0),
        CostEntry(LocalDate.of(2025, 2, 1), CostCategory.FUEL, 9_999.0),
        CostEntry(LocalDate.of(2025, 4, 1), CostCategory.REPAIRS, 2_000.0),
        CostEntry(LocalDate.of(2026, 1, 5), CostCategory.ACCIDENTS, 700.0)
    )

    private fun chart(
        mode: RepairsChartMode,
        settings: StatisticsSettings = StatisticsSettings(),
        year: Int? = null,
        price: Double? = 100_000.0
    ) = RepairsCumulative.build(entries, start, today, price, settings, mode, year, Locale("ru"))

    private fun CumulativeChart.amounts() = points.map { it.amount }

    @Test
    fun `по годам владения — с покупки сумма копится, топливо не входит`() {
        val chart = chart(RepairsChartMode.YEARS)

        assertEquals(listOf("1-й год", "2-й год"), chart.points.map { it.label })
        assertEquals(listOf(1_500.0, 4_200.0), chart.amounts())
    }

    @Test
    fun `по годам с нулём каждый год — сумма только своего года`() {
        val chart = chart(RepairsChartMode.YEARS, StatisticsSettings(repairsAccumulation = RepairsAccumulation.RESET_EACH_YEAR))

        assertEquals(listOf(1_500.0, 2_700.0), chart.amounts())
    }

    @Test
    fun `ремонты и ТО — добавляется категория ТО`() {
        val chart = chart(RepairsChartMode.YEARS, StatisticsSettings(repairsScope = RepairsScope.REPAIRS_AND_MAINTENANCE))

        assertEquals(listOf(1_800.0, 4_500.0), chart.amounts())
    }

    @Test
    fun `в процентах — от цены покупки`() {
        val chart = chart(RepairsChartMode.YEARS, StatisticsSettings(repairsUnit = RepairsChartUnit.PERCENT_OF_PRICE))

        assertEquals(RepairsChartUnit.PERCENT_OF_PRICE, chart.unit)
        assertEquals(1.5, chart.points[0].value, 1e-9)
        assertEquals(4.2, chart.points[1].value, 1e-9)
        assertEquals(listOf(1_500.0, 4_200.0), chart.amounts())
    }

    @Test
    fun `проценты без цены покупки — показываем рубли и предупреждаем`() {
        val chart = chart(
            RepairsChartMode.YEARS,
            StatisticsSettings(repairsUnit = RepairsChartUnit.PERCENT_OF_PRICE),
            price = null
        )
        assertTrue(chart.percentUnavailable)
        assertEquals(RepairsChartUnit.MONEY, chart.unit)
        assertEquals(listOf(1_500.0, 4_200.0), chart.points.map { it.value })
    }

    @Test
    fun `по месяцам в год покупки — с месяца покупки по декабрь`() {
        val chart = chart(RepairsChartMode.MONTHS, year = 2024)

        assertEquals(10, chart.points.size)
        assertEquals("мар", chart.points.first().label.take(3).lowercase())
        assertEquals(listOf(0.0, 0.0, 1_000.0), chart.amounts().take(3))
        assertEquals(1_000.0, chart.amounts().last(), 0.0)
    }

    @Test
    fun `по месяцам в прошлом году — январь…декабрь, накопление с покупки`() {
        val chart = chart(RepairsChartMode.MONTHS, year = 2025)

        assertEquals(12, chart.points.size)
        assertEquals(1_500.0, chart.amounts()[0], 0.0)
        assertEquals(3_500.0, chart.amounts()[3], 0.0)
        assertEquals(3_500.0, chart.amounts().last(), 0.0)
    }

    @Test
    fun `по месяцам с нулём каждый год — год начинается с нуля`() {
        val chart = chart(
            RepairsChartMode.MONTHS,
            StatisticsSettings(repairsAccumulation = RepairsAccumulation.RESET_EACH_YEAR),
            year = 2025
        )
        assertEquals(500.0, chart.amounts()[0], 0.0)
        assertEquals(2_500.0, chart.amounts().last(), 0.0)
    }

    @Test
    fun `по месяцам в текущем году — январь…текущий месяц`() {
        val chart = chart(RepairsChartMode.MONTHS, year = 2026)

        assertEquals(2, chart.points.size)
        assertEquals(listOf(4_200.0, 4_200.0), chart.amounts())
    }

    @Test
    fun `год без ремонтов не выбрать — берётся последний год с записями`() {
        val chart = chart(RepairsChartMode.MONTHS, year = 2023)

        assertEquals(listOf(2024, 2025, 2026), chart.availableYears)
        assertEquals(2026, chart.selectedYear)
    }

    @Test
    fun `ТО считается только с настройкой «ремонты и ТО»`() {
        assertFalse(RepairsCumulative.countsIn(CostCategory.MAINTENANCE, RepairsScope.REPAIRS))
        assertTrue(RepairsCumulative.countsIn(CostCategory.MAINTENANCE, RepairsScope.REPAIRS_AND_MAINTENANCE))
        assertTrue(RepairsCumulative.countsIn(CostCategory.SERVICES, RepairsScope.REPAIRS))
        assertFalse(RepairsCumulative.countsIn(CostCategory.MODIFICATIONS, RepairsScope.REPAIRS_AND_MAINTENANCE))
    }
}
