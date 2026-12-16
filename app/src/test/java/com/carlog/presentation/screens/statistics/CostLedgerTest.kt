package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.CostCategory
import com.carlog.domain.model.MaintenanceType
import com.carlog.domain.model.MileageFilter
import com.carlog.presentation.screens.statistics.StatsFixtures.accident
import com.carlog.presentation.screens.statistics.StatsFixtures.breakdown
import com.carlog.presentation.screens.statistics.StatsFixtures.car
import com.carlog.presentation.screens.statistics.StatsFixtures.consumable
import com.carlog.presentation.screens.statistics.StatsFixtures.document
import com.carlog.presentation.screens.statistics.StatsFixtures.expense
import com.carlog.presentation.screens.statistics.StatsFixtures.fine
import com.carlog.presentation.screens.statistics.StatsFixtures.part
import com.carlog.presentation.screens.statistics.StatsFixtures.refueling
import com.carlog.presentation.screens.statistics.StatsFixtures.source
import com.carlog.presentation.screens.statistics.StatsFixtures.toll
import com.carlog.presentation.screens.statistics.StatsFixtures.topUp
import com.carlog.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/**
 * Единый журнал денег для «Владения» и «Сравнения» (1.5.0). Главное — он раскладывает деньги
 * ровно как круговая диаграмма «Общей» (правило 8: ничего не считать дважды).
 */
class CostLedgerTest {

    private val d = LocalDate.of(2025, 5, 10)

    /** Все виды записей, включая связанные: запчасть события, расходник ТО, запчасть ДТП */
    private val rich = source(
        breakdowns = listOf(
            breakdown(1, d, partsCost = 5_000.0, serviceCost = 2_000.0, partIds = listOf(10)),
            breakdown(2, d, partsCost = 1_500.0, serviceCost = 1_000.0, type = MaintenanceType.SCHEDULED_SERVICE),
            breakdown(3, d, partsCost = 2_500.0, type = MaintenanceType.MODIFICATION)
        ),
        parts = listOf(
            part(10, d, 3_000.0),
            part(11, d, 4_000.0, servicePrice = 500.0),
            part(12, d, 7_000.0)
        ),
        consumables = listOf(
            consumable(20, d, 1_500.0, linkedMaintenanceId = 2),
            consumable(21, d, 800.0, serviceCost = 300.0)
        ),
        accidents = listOf(accident(1, d, repairCost = 20_000.0, partIds = listOf(12))),
        refuelings = listOf(refueling(1, d, 3_000.0)),
        expenses = listOf(expense(1, d, 1_000.0)),
        documents = listOf(document(1, d, 5_000.0)),
        fines = listOf(fine(1, d, 500.0, paid = true), fine(2, d, 1_000.0, paid = false)),
        tolls = listOf(toll(1, d, 200.0)),
        topUps = listOf(topUp(1, d, 400.0))
    )

    private fun generalDistribution(excludeAccidents: Boolean): Map<String, Double> =
        StatisticsCalculator.calculate(
            rich,
            StatisticsQuery(
                startDate = DateUtils.startOfDayMillis(LocalDate.of(2020, 1, 1)),
                endDate = DateUtils.endOfDayMillis(LocalDate.of(2030, 1, 1)),
                grouping = StatisticsGrouping.BY_MONTH_YEAR,
                mileageFilter = MileageFilter.AllMileage,
                excludeAccidents = excludeAccidents,
                locale = Locale("ru")
            )
        ).general!!.costDistribution.associate { it.category to it.amount }

    private fun ledgerDistribution(excludeAccidents: Boolean): Map<String, Double> {
        val labels = StatisticsLabels(Locale("ru"))
        return CostLedger.build(rich, excludeAccidents)
            .groupBy { it.category.label(labels) }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
    }

    private fun assertSameMoney(expected: Map<String, Double>, actual: Map<String, Double>) {
        assertEquals(expected.keys, actual.keys)
        expected.forEach { (category, amount) -> assertEquals(category, amount, actual.getValue(category), 0.01) }
    }

    @Test
    fun `журнал совпадает с диаграммой «Общей» за всё время — без ДТП`() {
        assertSameMoney(generalDistribution(excludeAccidents = true), ledgerDistribution(excludeAccidents = true))
    }

    @Test
    fun `журнал совпадает с диаграммой «Общей» за всё время — с ДТП`() {
        assertSameMoney(generalDistribution(excludeAccidents = false), ledgerDistribution(excludeAccidents = false))
    }

    @Test
    fun `запчасть события и запчасть ДТП не считаются второй раз`() {
        val entries = CostLedger.build(rich, excludeAccidents = true)
        val repairs = entries.filter { it.category == CostCategory.REPAIRS }.sumOf { it.amount }
        // Событие 1 — 5 000 (в нём запчасть 10), отдельная запчасть 11 — 4 000; запчасть 12 — в ДТП
        assertEquals(9_000.0, repairs, 0.01)
    }

    @Test
    fun `неоплаченный штраф и нулевые суммы в журнал не попадают`() {
        val entries = CostLedger.build(
            source(fines = listOf(fine(1, d, 1_000.0, paid = false)), expenses = listOf(expense(1, d, 0.0))),
            excludeAccidents = true
        )
        assertEquals(emptyList<CostEntry>(), entries)
    }

    @Test
    fun `пробег на дату — линейно между записями, за краями — крайняя точка`() {
        val points = listOf(LocalDate.of(2025, 1, 1) to 10_000, LocalDate.of(2025, 1, 11) to 11_000)

        assertEquals(10_500, CostLedger.mileageAt(points, LocalDate.of(2025, 1, 6)))
        assertEquals(10_000, CostLedger.mileageAt(points, LocalDate.of(2024, 6, 1)))
        assertEquals(11_000, CostLedger.mileageAt(points, LocalDate.of(2026, 1, 1)))
        assertNull(CostLedger.mileageAt(emptyList(), d))
    }

    @Test
    fun `запись задним числом с меньшим пробегом не откатывает пробег назад`() {
        val points = CostLedger.mileagePoints(
            source(
                car = car(purchaseDate = LocalDate.of(2024, 1, 1), purchaseMileage = 50_000, currentMileage = 70_000),
                refuelings = listOf(
                    refueling(1, LocalDate.of(2024, 6, 1), 1.0, mileage = 60_000),
                    refueling(2, LocalDate.of(2024, 7, 1), 1.0, mileage = 55_000)
                )
            ),
            today = LocalDate.of(2025, 1, 1)
        )
        assertEquals(listOf(50_000, 60_000, 60_000, 70_000), points.map { it.second })
    }
}
