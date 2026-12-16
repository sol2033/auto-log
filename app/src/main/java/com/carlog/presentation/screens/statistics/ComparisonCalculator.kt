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

/** Метеорологические сезоны: зима — декабрь, январь и февраль, и так далее */
enum class Season(val months: Set<Month>) {
    WINTER(setOf(Month.DECEMBER, Month.JANUARY, Month.FEBRUARY)),
    SPRING(setOf(Month.MARCH, Month.APRIL, Month.MAY)),
    SUMMER(setOf(Month.JUNE, Month.JULY, Month.AUGUST)),
    AUTUMN(setOf(Month.SEPTEMBER, Month.OCTOBER, Month.NOVEMBER));

    companion object {
        fun of(month: Month): Season = entries.first { month in it.months }
    }
}

data class SeasonCost(
    val season: Season,
    /** Средние расходы за сезон — за три месяца, усреднённые по всем годам владения */
    val average: Double,
    /** То же по категориям, от больших сумм к меньшим; в сумме — [average] */
    val averageByCategory: List<Pair<CostCategory, Double>>,
    /** Сколько завершённых месяцев этого сезона попало в расчёт */
    val monthsCounted: Int,
    /** Отклонение от среднего по четырём сезонам, %; null — трат нет совсем */
    val deviationPercent: Float?
)

data class Seasonality(
    /** По скольким завершённым месяцам посчитано */
    val monthsCounted: Int,
    /** Зима, весна, лето, осень */
    val seasons: List<SeasonCost>
)

data class ComparisonStatistics(
    /** От старых к новым */
    val years: List<PeriodCost>,
    /** От старых к новым */
    val months: List<PeriodCost>,
    val monthVsLastYear: MonthVsLastYear?,
    /** null — блок скрыт или владение короче [ComparisonCalculator.MIN_MONTHS_FOR_SEASONALITY] месяцев */
    val seasonality: Seasonality?,
    /** Сколько завершённых месяцев уже есть — для пояснения, когда сезонность ещё не показывается */
    val completedMonths: Int = 0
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
            seasonality(entries, firstMonth, currentMonth)
        } else null

        return ComparisonStatistics(
            years, months, monthVsLastYear, seasonality,
            completedMonths = completedMonths(firstMonth, currentMonth).size
        )
    }

    /**
     * Средние расходы по сезонам. Только завершённые месяцы — текущий, ещё идущий, тянул бы
     * среднее вниз. Сумма за сезон делится на число его завершённых месяцев во владении (не на
     * число месяцев с записями: месяц без трат — тоже данные) и умножается на три — так сезон,
     * от которого во владение попали не все месяцы, сравним с остальными.
     */
    internal fun seasonality(
        entries: List<CostEntry>,
        firstMonth: YearMonth,
        currentMonth: YearMonth
    ): Seasonality? {
        val completed = completedMonths(firstMonth, currentMonth)
        if (completed.size < MIN_MONTHS_FOR_SEASONALITY) return null
        val completedSet = completed.toSet()
        val counted = entries.filter { YearMonth.from(it.date) in completedSet }
        val raw = Season.entries.map { season ->
            val months = completed.count { it.month in season.months }.coerceAtLeast(1)
            val factor = MONTHS_IN_SEASON.toDouble() / months
            val inSeason = counted.filter { it.date.month in season.months }
            Triple(season, months, inSeason.groupBy { it.category }
                .map { (category, list) -> category to list.sumOf { it.amount } * factor }
                .sortedByDescending { it.second })
        }
        val mean = raw.sumOf { (_, _, byCategory) -> byCategory.sumOf { it.second } } / Season.entries.size
        return Seasonality(
            monthsCounted = completed.size,
            seasons = raw.map { (season, months, byCategory) ->
                val average = byCategory.sumOf { it.second }
                SeasonCost(
                    season = season,
                    average = average,
                    averageByCategory = byCategory,
                    monthsCounted = months,
                    deviationPercent = if (mean > 0.0) ((average - mean) / mean * 100).toFloat() else null
                )
            }
        )
    }

    private const val MONTHS_IN_SEASON = 3

    private fun completedMonths(firstMonth: YearMonth, currentMonth: YearMonth): List<YearMonth> =
        generateSequence(firstMonth) { it.plusMonths(1) }.takeWhile { it.isBefore(currentMonth) }.toList()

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
