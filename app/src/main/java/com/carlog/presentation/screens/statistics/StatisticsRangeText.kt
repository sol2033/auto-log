package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.StatisticsPeriod
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Подпись диапазона под графиком: какие даты входят в каждую точку.
 *
 * Была скопирована в три вкладки и для месяца всегда перечисляла 4 недели, хотя график
 * с 1.5.0 показывает все календарные недели диапазона (их 5–6). Теперь недели строятся
 * так же, как точки графика в [StatisticsCalculator]: каждый понедельник от недели начала
 * диапазона до недели сегодняшнего дня; последняя неделя заканчивается сегодня.
 */
internal object StatisticsRangeText {

    fun dateRange(
        period: StatisticsPeriod,
        specificMonth: YearMonth?,
        today: LocalDate,
        locale: Locale
    ): String {
        val labels = StatisticsLabels(locale)
        val short = DateTimeFormatter.ofPattern("d MMM", locale)

        if (specificMonth == null && (period == StatisticsPeriod.TWO_WEEKS || period == StatisticsPeriod.MONTH)) {
            val rangeStart = if (period == StatisticsPeriod.TWO_WEEKS) mondayOf(today).minusWeeks(1) else today.minusMonths(1)
            val lastMonday = mondayOf(today)
            return generateSequence(mondayOf(rangeStart)) { it.plusWeeks(1) }
                .takeWhile { !it.isAfter(lastMonday) }
                .mapIndexed { index, monday ->
                    val end = minOf(monday.plusDays(6), today)
                    "${labels.week(index + 1)}: ${monday.format(short)} - ${end.format(short)}"
                }
                .joinToString("\n")
        }

        val (start, end) = when {
            specificMonth != null -> specificMonth.atDay(1) to specificMonth.atEndOfMonth()
            period == StatisticsPeriod.WEEK -> mondayOf(today) to mondayOf(today).plusDays(6)
            else -> return ""
        }
        val full = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
        return "${start.format(full)} - ${end.format(full)}"
    }

    private fun mondayOf(date: LocalDate): LocalDate = date.minusDays(date.dayOfWeek.value.toLong() - 1)
}

/** «по дням / по неделям / …» — шаг точек графика для выбранного периода */
@androidx.compose.runtime.Composable
internal fun statisticsGroupingLabel(period: StatisticsPeriod): String = androidx.compose.ui.res.stringResource(
    when (period) {
        StatisticsPeriod.WEEK -> com.carlog.R.string.stats_by_days
        StatisticsPeriod.TWO_WEEKS, StatisticsPeriod.MONTH -> com.carlog.R.string.stats_by_weeks
        StatisticsPeriod.THREE_MONTHS, StatisticsPeriod.ALL_TIME -> com.carlog.R.string.stats_by_months
        StatisticsPeriod.SIX_MONTHS -> com.carlog.R.string.stats_by_two_months
        StatisticsPeriod.YEAR -> com.carlog.R.string.stats_by_four_months
    }
)
