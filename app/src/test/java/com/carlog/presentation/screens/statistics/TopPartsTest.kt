package com.carlog.presentation.screens.statistics

import com.carlog.presentation.screens.statistics.StatsFixtures.part
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Самые дорогие запчасти по названию (1.5.0, §6.5 бизнес-логики) */
class TopPartsTest {

    @Test
    fun `одна запчасть под разным регистром и пробелами — одна строка, сумма и число установок`() {
        val top = StatisticsCalculator.topParts(
            listOf(
                part(1, LocalDate.of(2024, 1, 1), 3_000.0, name = "Сцепление"),
                part(2, LocalDate.of(2025, 6, 1), 4_000.0, name = "  сцепление "),
                part(3, LocalDate.of(2025, 1, 1), 5_000.0, name = "Генератор")
            )
        )
        assertEquals(listOf("сцепление", "Генератор"), top.map { it.name })
        assertEquals(7_000.0, top[0].totalPrice, 0.0)
        assertEquals(2, top[0].count)
        assertEquals(LocalDate.of(2025, 6, 1), top[0].lastInstallDate)
    }

    @Test
    fun `бесплатные запчасти не в топе, а длина топа ограничена`() {
        val parts = (1..15).map { part(it.toLong(), LocalDate.of(2025, 1, 1), it * 100.0, name = "Деталь $it") } +
            part(99, LocalDate.of(2025, 1, 1), 0.0, name = "Подарок")

        val top = StatisticsCalculator.topParts(parts)

        assertEquals(10, top.size)
        assertEquals("Деталь 15", top.first().name)
        assertEquals(false, top.any { it.name == "Подарок" })
    }
}
