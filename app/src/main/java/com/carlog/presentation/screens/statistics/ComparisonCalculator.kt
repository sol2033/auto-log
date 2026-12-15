package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.*
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.util.Locale

data class CategoryAmount(
    val category: CostCategory,
    val label: String,
    val amount: Double
)

/** Расходы одного года или месяца для сравнения */
data class PeriodCost(
    val label: String,
    val total: Double,
    /** По категориям, от большей суммы к меньшей */
    val byCategory: List<CategoryAmount>,
    /** Изменение к предыдущему периоду, %; null — в предыдущем трат не было (или его нет) */
    val changePercent: Float?,
    /** Период захвачен не целиком: первый (владение началось посреди него) или текущий */
    val isPartial: Boolean
)

/** Текущий месяц против того же месяца прошлого года */
data class MonthVsLastYear(
    val current: PeriodCost,
    val lastYear: PeriodCost,
    val changePercent: Float?
)

data class SeasonMonth(
    val month: Month,
    val label: String,
    /** Средние расходы в этом календарном месяце */
    val average: Double,
    val averageByCategory: Map<CostCategory, Double>
)

data class Seasonality(
    /** По скольким завершённым месяцам посчитано */
    val monthsCounted: Int,
    val months: List<SeasonMonth>
)

data class ComparisonStatistics(
    /** От старых к новым */
    val years: List<PeriodCost>,
    /** От старых к новым */
    val months: List<PeriodCost>,
    val monthVsLastYear: MonthVsLastYear?,
    /** null — блок скрыт или владение короче [ComparisonCalculator.MIN_MONTHS_FOR_SEASONALITY] месяцев */
    val seasonality: Seasonality?
)

/**
 * Вкладка «Сравнение» (1.5.0, §6.10 бизнес-логики): календарные годы и месяцы, сезонность.
 * Считается по всем записям ([CostLedger]); фильтры периода и пробега на вкладке скрыты.
 */
object ComparisonCalculator {

    const val MIN_MONTHS_FOR_SEASONALITY = 12

    fun calculate(
        ledger: List<CostEntry>,
        ownershipStart: LocalDate?,
        today: LocalDate,
        settings: StatisticsSettings,
        locale: Locale = Locale("ru")
    ): ComparisonStatistics? {
        val entries = ledger.filter { !it.date.isAfter(today) }
        val firstEntry = entries.minOfOrNull { it.date } ?: return null
        val rangeStart = listOfNotNull(firstEntry, ownershipStart?.takeIf { !it.isAfter(today) }).min()
        val labels = StatisticsLabels(locale)

        val showPeriods = settings.isVisible(StatisticsBlock.PERIOD_COMPARISON)

        val years = if (showPeriods) {
            val byYear = entries.groupBy { it.date.year }
            withChanges((rangeStart.year..today.year).map { year ->
                periodCost(
                    label = year.toString(),
                    entries = byYear[year].orEmpty(),
                    isPartial = year == today.year || (year == rangeStart.year && rangeStart.dayOfYear != 1),
                    labels = labels
                )
            })
        } else emptyList()

        val byMonth = entries.groupBy { YearMonth.from(it.date) }
        val firstMonth = YearMonth.from(rangeStart)
        val currentMonth = YearMonth.from(today)
        fun monthLabel(month: YearMonth) =
            "${labels.monthFull(month.month).replaceFirstChar(Char::uppercaseChar)} ${month.year}"
        fun monthCost(month: YearMonth) = periodCost(
            label = monthLabel(month),
            entries = byMonth[month].orEmpty(),
            isPartial = month == currentMonth || (month == firstMonth && rangeStart.dayOfMonth != 1),
            labels = labels
        )

        val months = if (showPeriods) {
            withChanges(generateSequence(firstMonth) { it.plusMonths(1) }.takeWhile { !it.isAfter(currentMonth) }
                .map(::monthCost).toList())
        } else emptyList()

        val lastYearMonth = currentMonth.minusYears(1)
        val monthVsLastYear = if (showPeriods && !lastYearMonth.isBefore(firstMonth)) {
            val current = monthCost(currentMonth)
            val previous = monthCost(lastYearMonth)
            MonthVsLastYear(current, previous, change(current.total, previous.total))
        } else null

        val seasonality = if (settings.isVisible(StatisticsBlock.SEASONALITY)) {
            seasonality(entries, firstMonth, currentMonth, labels)
        } else null

        return ComparisonStatistics(years, months, monthVsLastYear, seasonality)
    }

    /**
     * Средние расходы по календарным месяцам. Только завершённые месяцы — текущий, ещё идущий,
     * тянул бы своё среднее вниз. Делим на число таких месяцев во владении, а не на число
     * месяцев с записями: месяц без трат — тоже данные, он честно снижает среднее.
     */
    internal fun seasonality(
        entries: List<CostEntry>,
        firstMonth: YearMonth,
        currentMonth: YearMonth,
        labels: StatisticsLabels
    ): Seasonality? {
        val completed = generateSequence(firstMonth) { it.plusMonths(1) }
            .takeWhile { it.isBefore(currentMonth) }
            .toList()
        if (completed.size < MIN_MONTHS_FOR_SEASONALITY) return null
        val completedSet = completed.toSet()
        val counted = entries.filter { YearMonth.from(it.date) in completedSet }
        return Seasonality(
            monthsCounted = completed.size,
            months = Month.entries.map { month ->
                val occurrences = completed.count { it.month == month }.coerceAtLeast(1)
                val inMonth = counted.filter { it.date.month == month }
                SeasonMonth(
                    month = month,
                    label = labels.monthShort(month),
                    average = inMonth.sumOf { it.amount } / occurrences,
                    averageByCategory = inMonth.groupBy { it.category }
                        .mapValues { (_, list) -> list.sumOf { it.amount } / occurrences }
                )
            }
        )
    }

    private fun periodCost(label: String, entries: List<CostEntry>, isPartial: Boolean, labels: StatisticsLabels) =
        PeriodCost(
            label = label,
            total = entries.sumOf { it.amount },
            byCategory = entries.groupBy { it.category }
                .map { (category, list) -> CategoryAmount(category, category.label(labels), list.sumOf { it.amount }) }
                .sortedByDescending { it.amount },
            changePercent = null,
            isPartial = isPartial
        )

    private fun withChanges(periods: List<PeriodCost>): List<PeriodCost> =
        periods.mapIndexed { index, period ->
            if (index == 0) period else period.copy(changePercent = change(period.total, periods[index - 1].total))
        }

    /** Изменение в процентах; к нулю — не определено */
    fun change(current: Double, previous: Double): Float? =
        if (previous > 0.0) ((current - previous) / previous * 100).toFloat() else null
}
