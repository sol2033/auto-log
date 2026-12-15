package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.*
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.util.Locale

data class CumulativePoint(
    val label: String,
    /** Сумма в рублях */
    val amount: Double,
    /** Значение на графике: рубли или % от цены машины — см. [CumulativeChart.unit] */
    val value: Double
)

data class CumulativeChart(
    val mode: RepairsChartMode,
    val points: List<CumulativePoint>,
    /** Фактическая единица: без цены покупки проценты недоступны, показываем рубли */
    val unit: RepairsChartUnit,
    val percentUnavailable: Boolean,
    /** Годы, в которых есть ремонты (для режима «по месяцам»), по возрастанию */
    val availableYears: List<Int>,
    val selectedYear: Int?
)

/**
 * Ремонты нарастающим итогом (1.5.0, §6.9 бизнес-логики).
 *
 * «Ремонты» — запчасти ремонтов и вся работа сервисов (её не делим на ремонт и ТО),
 * при снятой галочке «Исключить ДТП» — ещё и ДТП. С настройкой «ремонты + ТО»
 * добавляется категория ТО. Тюнинг, топливо и прочее сюда не входят.
 *
 * - «По годам» — точка на каждый год владения (от даты покупки).
 * - «По месяцам» — календарный год: в год покупки с месяца покупки, в текущем — по текущий
 *   месяц, в остальных — январь…декабрь.
 * - Накопление: «с покупки» (всё, что было до точки) или «с нуля каждый год».
 */
object RepairsCumulative {

    val RELEVANT_CATEGORIES = setOf(
        CostCategory.REPAIRS, CostCategory.SERVICES, CostCategory.ACCIDENTS, CostCategory.MAINTENANCE
    )

    fun build(
        entries: List<CostEntry>,
        ownershipStart: LocalDate,
        today: LocalDate,
        purchasePrice: Double?,
        settings: StatisticsSettings,
        mode: RepairsChartMode,
        selectedYear: Int?,
        locale: Locale = Locale("ru")
    ): CumulativeChart {
        val english = locale.language == "en"
        val labels = StatisticsLabels(locale)
        val counted = entries.filter {
            countsIn(it.category, settings.repairsScope) && !it.date.isBefore(ownershipStart) && !it.date.isAfter(today)
        }
        val price = purchasePrice?.takeIf { it > 0.0 && it.isFinite() }
        val percentUnavailable = settings.repairsUnit == RepairsChartUnit.PERCENT_OF_PRICE && price == null
        val unit = if (percentUnavailable) RepairsChartUnit.MONEY else settings.repairsUnit
        fun value(amount: Double) = if (unit == RepairsChartUnit.PERCENT_OF_PRICE) amount / price!! * 100 else amount
        val reset = settings.repairsAccumulation == RepairsAccumulation.RESET_EACH_YEAR

        val years = counted.map { it.date.year }.distinct().sorted()

        val points = when (mode) {
            RepairsChartMode.YEARS -> {
                val result = mutableListOf<CumulativePoint>()
                var running = 0.0
                var number = 0
                while (true) {
                    val yearStart = ownershipStart.plusYears(number.toLong())
                    if (yearStart.isAfter(today)) break
                    val nextStart = ownershipStart.plusYears(number + 1L)
                    val sum = counted.filter { !it.date.isBefore(yearStart) && it.date.isBefore(nextStart) }.sumOf { it.amount }
                    running += sum
                    val amount = if (reset) sum else running
                    val label = if (english) "Year ${number + 1}" else "${number + 1}-й год"
                    result += CumulativePoint(label, amount, value(amount))
                    number++
                }
                result
            }
            RepairsChartMode.MONTHS -> {
                val year = selectedYear?.takeIf { it in years } ?: years.lastOrNull()
                if (year == null) emptyList() else {
                    val first = if (year == ownershipStart.year) YearMonth.from(ownershipStart) else YearMonth.of(year, Month.JANUARY)
                    val last = if (year == today.year) YearMonth.from(today) else YearMonth.of(year, Month.DECEMBER)
                    val before = if (reset) 0.0 else counted.filter { YearMonth.from(it.date).isBefore(first) }.sumOf { it.amount }
                    val byMonth = counted.groupBy { YearMonth.from(it.date) }.mapValues { (_, list) -> list.sumOf { it.amount } }
                    var running = before
                    generateSequence(first) { it.plusMonths(1) }.takeWhile { !it.isAfter(last) }.map { month ->
                        running += byMonth[month] ?: 0.0
                        CumulativePoint(labels.monthShort(month.month), running, value(running))
                    }.toList()
                }
            }
        }

        return CumulativeChart(
            mode = mode,
            points = points,
            unit = unit,
            percentUnavailable = percentUnavailable,
            availableYears = years,
            selectedYear = if (mode == RepairsChartMode.MONTHS) (selectedYear?.takeIf { it in years } ?: years.lastOrNull()) else null
        )
    }

    fun countsIn(category: CostCategory, scope: RepairsScope): Boolean = when (category) {
        CostCategory.REPAIRS, CostCategory.SERVICES, CostCategory.ACCIDENTS -> true
        CostCategory.MAINTENANCE -> scope == RepairsScope.REPAIRS_AND_MAINTENANCE
        else -> false
    }
}
