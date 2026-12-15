package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.StatisticsPeriod
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Подпись недель под графиком должна совпадать с точками графика.
 * Регрессия: для месяца всегда перечислялись 4 недели, а точек 5–6.
 */
class StatisticsRangeTextTest {

    private val ru = Locale("ru")

    @Test
    fun `месяц — столько строк, сколько недель на графике`() {
        val today = LocalDate.of(2026, 12, 14) // понедельник; диапазон с 14.11 (суббота)
        val lines = StatisticsRangeText.dateRange(StatisticsPeriod.MONTH, null, today, ru).lines()
        assertEquals(6, lines.size)
        assertEquals("неделя 1: 9 нояб. - 15 нояб.", lines.first())
        // Последняя неделя заканчивается сегодня, а не в воскресенье
        assertEquals("неделя 6: 14 дек. - 14 дек.", lines.last())
    }

    @Test
    fun `две недели — прошлая и текущая до сегодня`() {
        val today = LocalDate.of(2026, 12, 16)
        val lines = StatisticsRangeText.dateRange(StatisticsPeriod.TWO_WEEKS, null, today, Locale.ENGLISH).lines()
        assertEquals(listOf("week 1: 7 Dec - 13 Dec", "week 2: 14 Dec - 16 Dec"), lines)
    }

    @Test
    fun `выбранный месяц — его границы, без разбивки на недели`() {
        val text = StatisticsRangeText.dateRange(
            StatisticsPeriod.MONTH, YearMonth.of(2026, 2), LocalDate.of(2026, 12, 14), Locale.ENGLISH
        )
        assertEquals("1 Feb 2026 - 28 Feb 2026", text)
    }

    @Test
    fun `год и всё время — без подписи диапазона`() {
        assertEquals("", StatisticsRangeText.dateRange(StatisticsPeriod.YEAR, null, LocalDate.of(2026, 12, 14), ru))
    }
}
