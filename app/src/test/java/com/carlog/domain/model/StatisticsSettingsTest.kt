package com.carlog.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Выбор блоков статистики кнопкой «Настроить» (1.5.0) */
class StatisticsSettingsTest {

    @Test
    fun `по умолчанию видны все вкладки`() {
        assertEquals(StatisticsTab.entries, StatisticsSettings().visibleTabs())
    }

    @Test
    fun `вкладка пропадает, только когда скрыты все её блоки`() {
        val oneHidden = StatisticsSettings(hiddenBlocks = setOf(StatisticsBlock.TOP_PARTS))
        assertTrue(StatisticsTab.REPAIRS in oneHidden.visibleTabs())

        val allHidden = StatisticsSettings(hiddenBlocks = setOf(StatisticsBlock.TOP_PARTS, StatisticsBlock.REPAIRS_OVERVIEW))
        assertTrue(StatisticsTab.REPAIRS !in allHidden.visibleTabs())
    }

    @Test
    fun `«Общее» и «Топливо» не скрываются, даже если скрыто всё`() {
        val everything = StatisticsSettings(hiddenBlocks = StatisticsBlock.entries.toSet())
        assertEquals(listOf(StatisticsTab.GENERAL, StatisticsTab.FUEL), everything.visibleTabs())
    }

    @Test
    fun `неизвестное имя блока из другой версии пропускается`() {
        assertEquals(
            setOf(StatisticsBlock.SEASONALITY),
            StatisticsBlock.fromStored(setOf("SEASONALITY", "BLOCK_FROM_FUTURE"))
        )
    }

    @Test
    fun `фильтры периода скрыты только на «Владении» и «Сравнении»`() {
        assertEquals(
            setOf(StatisticsTab.OWNERSHIP, StatisticsTab.COMPARISON),
            StatisticsTab.entries.filter { it.ignoresPeriodFilters }.toSet()
        )
    }
}
