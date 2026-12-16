package com.carlog.presentation.screens.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
                SeasonalityNotEnoughCard(comparison.completedMonths)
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
            StatTitle(stringResource(R.string.stats_period_comparison_title), R.string.stats_help_period_comparison)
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
        StackedBar(period.byCategory.map { it.category to it.amount }, maxTotal)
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

/** Полоса по категориям: длина — доля от самого большого значения в блоке */
@Composable
private fun StackedBar(parts: List<Pair<CostCategory, Double>>, maxTotal: Double) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
    ) {
        drawRoundRect(track, size = size, cornerRadius = CornerRadius(5f, 5f))
        var x = 0f
        parts.forEach { (category, amount) ->
            val width = (size.width * (amount / maxTotal)).toFloat()
            drawRect(categoryColor(category), topLeft = Offset(x, 0f), size = Size(width, size.height))
            x += width
        }
    }
}

/** Легенда переносится на новые строки: видна целиком, листать её не нужно */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryLegend(categories: List<Pair<CostCategory, String>>) {
    if (categories.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        categories.sortedBy { it.first.ordinal }.forEach { (category, label) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Canvas(modifier = Modifier.size(10.dp)) { drawCircle(categoryColor(category)) }
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/**
 * Сезонность: четыре строки — сезон, средние траты за него, отклонение от среднего по году
 * и полоса по категориям. По нажатию — суммы категорий.
 */
@Composable
private fun SeasonalityCard(seasonality: Seasonality) {
    val labels = StatisticsLabels(java.util.Locale.getDefault())
    val maxAverage = seasonality.seasons.maxOf { it.average }.takeIf { it > 0 } ?: 1.0

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                StatTitle(stringResource(R.string.stats_seasonality_title), R.string.stats_help_seasonality)
                Text(
                    text = stringResource(R.string.stats_seasonality_subtitle, seasonality.monthsCounted),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (seasonality.seasons.all { it.average == 0.0 }) {
                Text(
                    text = stringResource(R.string.stats_seasonality_no_costs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                CategoryLegend(
                    seasonality.seasons.flatMap { it.averageByCategory }.map { it.first }.distinct()
                        .map { it to it.label(labels) }
                )
                seasonality.seasons.forEach { SeasonRow(it, maxAverage, labels) }
            }
        }
    }
}

@Composable
private fun SeasonRow(item: SeasonCost, maxAverage: Double, labels: StatisticsLabels) {
    var expanded by rememberSaveable(item.season) { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded },
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(item.season.titleRes),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            item.deviationPercent?.let {
                Text(
                    text = stringResource(R.string.stats_seasonality_vs_average, (if (it > 0) "+" else "") + formatPercent(it)),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (it > 0) MaterialTheme.colorScheme.error else Color(0xFF2E7D32)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(formatCurrency(item.average), style = MaterialTheme.typography.titleSmall)
        }
        StackedBar(item.averageByCategory, maxAverage)
        val top = item.averageByCategory.firstOrNull()
        if (top != null && item.average > 0) {
            Text(
                text = stringResource(
                    R.string.stats_seasonality_top_category,
                    top.first.label(labels),
                    formatPercent((top.second / item.average * 100).toFloat())
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (expanded) {
            item.averageByCategory.forEach { (category, amount) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Canvas(modifier = Modifier.size(10.dp)) { drawCircle(categoryColor(category)) }
                    Text(category.label(labels), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(formatCurrency(amount), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** Данных меньше года — карточка остаётся на месте и объясняет, почему пусто и когда появится */
@Composable
private fun SeasonalityNotEnoughCard(completedMonths: Int) {
    val needed = ComparisonCalculator.MIN_MONTHS_FOR_SEASONALITY
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatTitle(stringResource(R.string.stats_seasonality_title), R.string.stats_help_seasonality)
            Text(
                text = stringResource(R.string.stats_seasonality_not_enough, needed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LinearProgressIndicator(
                progress = { (completedMonths.toFloat() / needed).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = stringResource(R.string.stats_seasonality_progress, completedMonths.coerceAtMost(needed), needed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val Season.titleRes: Int
    get() = when (this) {
        Season.WINTER -> R.string.season_winter
        Season.SPRING -> R.string.season_spring
        Season.SUMMER -> R.string.season_summer
        Season.AUTUMN -> R.string.season_autumn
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
