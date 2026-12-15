package com.carlog.presentation.screens.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.carlog.R
import com.carlog.domain.model.*
import com.carlog.presentation.screens.statistics.charts.BarChartData
import com.carlog.presentation.screens.statistics.charts.VicoBarChart

/**
 * Вкладка «Сравнение» (1.5.0, §6.10 бизнес-логики): календарные годы и месяцы владения,
 * сезонность. Считается по всем записям, фильтры периода и пробега на вкладке скрыты.
 */
@Composable
fun ComparisonStatisticsTab(
    comparison: ComparisonStatistics?,
    settings: StatisticsSettings,
    modifier: Modifier = Modifier
) {
    if (comparison == null) {
        EmptyTabContent(message = stringResource(R.string.stats_general_empty), modifier = modifier)
        return
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (settings.isVisible(StatisticsBlock.PERIOD_COMPARISON) && comparison.years.isNotEmpty()) {
            PeriodComparisonCard(comparison)
        }
        if (settings.isVisible(StatisticsBlock.SEASONALITY)) {
            val seasonality = comparison.seasonality
            if (seasonality != null) {
                SeasonalityCard(seasonality)
            } else {
                Text(
                    text = stringResource(R.string.stats_seasonality_not_enough, ComparisonCalculator.MIN_MONTHS_FOR_SEASONALITY),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }
        }
    }
}

private const val MONTHS_PAGE = 12

@Composable
private fun PeriodComparisonCard(comparison: ComparisonStatistics) {
    var byMonths by rememberSaveable { mutableStateOf(false) }
    var monthsShown by rememberSaveable { mutableIntStateOf(MONTHS_PAGE) }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.stats_period_comparison_title), style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !byMonths, onClick = { byMonths = false }, label = { Text(stringResource(R.string.stats_mode_years)) })
                FilterChip(selected = byMonths, onClick = { byMonths = true }, label = { Text(stringResource(R.string.stats_mode_months)) })
            }

            val periods = if (byMonths) comparison.months.asReversed().take(monthsShown) else comparison.years.asReversed()
            val maxTotal = periods.maxOfOrNull { it.total }?.takeIf { it > 0 } ?: 1.0

            if (byMonths) {
                comparison.monthVsLastYear?.let { MonthVsLastYearRow(it) }
            }

            CategoryLegend(periods.flatMap { it.byCategory }.map { it.category to it.label }.distinct())

            periods.forEach { period -> PeriodRow(period, maxTotal) }

            if (byMonths && monthsShown < comparison.months.size) {
                TextButton(onClick = { monthsShown += MONTHS_PAGE }) {
                    Text(stringResource(R.string.stats_show_more))
                }
            }
        }
    }
}

@Composable
private fun MonthVsLastYearRow(item: MonthVsLastYear) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.stats_month_vs_last_year), style = MaterialTheme.typography.titleSmall)
            MetricRow(
                item.current.label + " " + stringResource(R.string.stats_partial_mark),
                formatCurrency(item.current.total)
            )
            MetricRow(item.lastYear.label, formatCurrency(item.lastYear.total))
            item.changePercent?.let { ChangeBadge(it) }
        }
    }
}

@Composable
private fun PeriodRow(period: PeriodCost, maxTotal: Double) {
    var expanded by remember(period.label) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = period.label + if (period.isPartial) " " + stringResource(R.string.stats_partial_mark) else "",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            period.changePercent?.let {
                ChangeBadge(it)
                Spacer(Modifier.width(8.dp))
            }
            Text(formatCurrency(period.total), style = MaterialTheme.typography.titleSmall)
        }
        StackedBar(period, maxTotal)
        if (expanded) {
            period.byCategory.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Canvas(modifier = Modifier.size(10.dp)) { drawCircle(categoryColor(item.category)) }
                    Text(item.label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(formatCurrency(item.amount), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** Рост трат — красным, снижение — зелёным: для расходов меньше значит лучше */
@Composable
private fun ChangeBadge(percent: Float) {
    val color = if (percent > 0) MaterialTheme.colorScheme.error else Color(0xFF2E7D32)
    val sign = if (percent > 0) "+" else ""
    Text(
        text = sign + formatPercent(percent),
        style = MaterialTheme.typography.labelMedium,
        color = color
    )
}

@Composable
private fun StackedBar(period: PeriodCost, maxTotal: Double) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        drawRoundRect(track, size = size, cornerRadius = CornerRadius(5f, 5f))
        var x = 0f
        period.byCategory.forEach { item ->
            val width = (size.width * (item.amount / maxTotal)).toFloat()
            drawRect(categoryColor(item.category), topLeft = Offset(x, 0f), size = Size(width, size.height))
            x += width
        }
    }
}

@Composable
private fun CategoryLegend(categories: List<Pair<CostCategory, String>>) {
    if (categories.isEmpty()) return
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        categories.sortedBy { it.first.ordinal }.forEach { (category, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Canvas(modifier = Modifier.size(10.dp)) { drawCircle(categoryColor(category)) }
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun SeasonalityCard(seasonality: Seasonality) {
    // null — все расходы; иначе одна категория
    var category by rememberSaveable { mutableStateOf<CostCategory?>(null) }
    val categories = seasonality.months
        .flatMap { it.averageByCategory.entries }
        .groupBy({ it.key }, { it.value })
        .mapValues { (_, values) -> values.sum() }
        .entries.sortedByDescending { it.value }
        .map { it.key }
    val values = seasonality.months.map { month ->
        month to (if (category == null) month.average else month.averageByCategory[category] ?: 0.0)
    }
    val labels = StatisticsLabels(java.util.Locale.getDefault())

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(stringResource(R.string.stats_seasonality_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(R.string.stats_seasonality_subtitle, seasonality.monthsCounted),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = category == null,
                    onClick = { category = null },
                    label = { Text(stringResource(R.string.stats_all_costs)) }
                )
                categories.forEach { item ->
                    FilterChip(
                        selected = category == item,
                        onClick = { category = item },
                        label = { Text(item.label(labels)) }
                    )
                }
            }
            if (values.all { it.second == 0.0 }) {
                Text(
                    text = stringResource(R.string.stats_seasonality_no_costs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                VicoBarChart(
                    data = values.map { (month, value) -> BarChartData(month.label, value.toFloat()) },
                    modifier = Modifier.fillMaxWidth()
                )
                val max = values.maxBy { it.second }
                val min = values.minBy { it.second }
                MetricRow(
                    stringResource(R.string.stats_seasonality_max),
                    "${labels.monthFull(max.first.month)} · ${formatCurrency(max.second)}"
                )
                MetricRow(
                    stringResource(R.string.stats_seasonality_min),
                    "${labels.monthFull(min.first.month)} · ${formatCurrency(min.second)}"
                )
            }
        }
    }
}

/** Цвет категории един для всех графиков сравнения */
internal fun categoryColor(category: CostCategory): Color = when (category) {
    CostCategory.MAINTENANCE -> Color(0xFF2196F3)
    CostCategory.REPAIRS -> Color(0xFF4CAF50)
    CostCategory.MODIFICATIONS -> Color(0xFFFFC107)
    CostCategory.SERVICES -> Color(0xFFFF5722)
    CostCategory.FUEL -> Color(0xFF9C27B0)
    CostCategory.OTHER -> Color(0xFF00BCD4)
    CostCategory.DOCUMENTS -> Color(0xFFFF9800)
    CostCategory.FINES -> Color(0xFF795548)
    CostCategory.TOLLS -> Color(0xFF607D8B)
    CostCategory.ACCIDENTS -> Color(0xFFE91E63)
}
