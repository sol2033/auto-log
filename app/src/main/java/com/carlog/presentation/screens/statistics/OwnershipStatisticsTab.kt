package com.carlog.presentation.screens.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.carlog.R
import com.carlog.domain.model.*
import com.carlog.presentation.screens.statistics.charts.LineChartData
import com.carlog.presentation.screens.statistics.charts.VicoLineChart
import com.carlog.presentation.screens.statistics.charts.formatChartValue
import com.carlog.util.DateUtils
import java.text.DecimalFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/**
 * Вкладка «Владение» (1.5.0, §6.9 бизнес-логики): всё за всё время владения, фильтры
 * периода и пробега на ней скрыты. Блоки выбираются кнопкой «Настроить».
 */
@Composable
fun OwnershipStatisticsTab(
    ownership: OwnershipStatistics?,
    settings: StatisticsSettings,
    repairsChart: CumulativeChart?,
    onRepairsChartModeChange: (RepairsChartMode) -> Unit,
    onRepairsChartYearChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (ownership == null) {
        EmptyTabContent(message = stringResource(R.string.stats_general_empty), modifier = modifier)
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (!ownership.purchaseDateKnown) {
            Hint(stringResource(R.string.stats_ownership_no_purchase_date))
        }

        if (settings.isVisible(StatisticsBlock.PRICE_SHARE)) {
            val share = ownership.priceShare
            if (share != null) PurchasePriceShareCard(share) else Hint(stringResource(R.string.stats_no_purchase_price))
        }

        if (settings.isVisible(StatisticsBlock.UPKEEP)) {
            ownership.upkeep?.let { UpkeepCard(it) }
        }

        if (settings.isVisible(StatisticsBlock.MARKET_VALUE)) {
            val market = ownership.market
            if (market != null) {
                MarketValueCard(market, ownership.purchasePrice, ownership.upkeep)
            } else {
                Hint(stringResource(R.string.stats_market_empty))
            }
        }

        if (settings.isVisible(StatisticsBlock.VALUE_HISTORY) && ownership.valueHistory.isNotEmpty()) {
            ValueHistoryCard(
                valuations = ownership.valueHistory,
                purchasePrice = ownership.purchasePrice,
                purchaseDate = ownership.ownershipStart.takeIf { ownership.purchaseDateKnown }
            )
        }

        if (settings.isVisible(StatisticsBlock.REPAIRS_CUMULATIVE) && repairsChart != null) {
            RepairsCumulativeCard(repairsChart, settings, onRepairsChartModeChange, onRepairsChartYearChange)
        }

        if (settings.isVisible(StatisticsBlock.COST_PER_1000_KM) && ownership.costPer1000Km.isNotEmpty()) {
            CostPer1000KmCard(ownership.costPer1000Km)
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun BlockCard(
    title: String,
    @androidx.annotation.StringRes help: Int,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                StatTitle(title = title, help = help)
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun PurchasePriceShareCard(share: PurchasePriceShare) {
    BlockCard(title = stringResource(R.string.stats_price_share_title), help = R.string.stats_help_price_share) {
        MetricRow(stringResource(R.string.car_purchase_price), formatCurrency(share.purchasePrice))
        MetricRow(stringResource(R.string.stats_price_share_total), formatPercent(share.totalSharePercent))
        MetricRow(stringResource(R.string.stats_ownership_cost), formatCurrency(share.ownershipCost))
        if (share.categories.isNotEmpty()) {
            HorizontalDivider()
            Text(
                text = stringResource(R.string.stats_price_share_by_category),
                style = MaterialTheme.typography.titleSmall
            )
            share.categories.forEach { item ->
                DistributionItem(category = item.category, amount = item.amount, percentage = item.percentOfPrice)
            }
        }
    }
}

@Composable
private fun UpkeepCard(upkeep: UpkeepCost) {
    val labels = StatisticsLabels(java.util.Locale.getDefault())
    val subtitle = stringResource(R.string.stats_upkeep_subtitle, upkeep.days) +
        if (upkeep.excludedCategories.isEmpty()) "" else "\n" + stringResource(
            R.string.stats_upkeep_excluded,
            upkeep.excludedCategories.joinToString(", ") { it.label(labels) }
        )
    BlockCard(
        title = stringResource(R.string.stats_upkeep_title),
        help = R.string.stats_help_upkeep,
        subtitle = subtitle
    ) {
        MetricRow(stringResource(R.string.stats_upkeep_per_month), formatCurrency(upkeep.perMonth))
        MetricRow(stringResource(R.string.stats_upkeep_per_day), formatCurrency(upkeep.perDay))
        MetricRow(stringResource(R.string.stats_upkeep_total), formatCurrency(upkeep.total))
    }
}

@Composable
private fun MarketValueCard(market: MarketValue, purchasePrice: Double?, upkeep: UpkeepCost?) {
    val latest = market.latest
    BlockCard(
        title = stringResource(R.string.stats_market_title),
        help = R.string.stats_help_market,
        subtitle = stringResource(R.string.stats_market_as_of, formatDate(DateUtils.toLocalDate(latest.date)))
    ) {
        MetricRow(stringResource(R.string.valuation_own_estimate), formatCurrency(latest.ownEstimate))
        if (latest.marketMin != null && latest.marketMax != null) {
            MetricRow(
                stringResource(R.string.valuation_market_range),
                "${formatCurrency(latest.marketMin)} – ${formatCurrency(latest.marketMax)}"
            )
        }
        val loss = market.loss
        if (loss == null || purchasePrice == null) {
            Text(
                text = stringResource(R.string.stats_market_need_price),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            HorizontalDivider()
            val percent = market.lossPercent?.let { " (${formatPercent(abs(it))})" }.orEmpty()
            if (loss >= 0) {
                MetricRow(stringResource(R.string.stats_market_loss), formatCurrency(loss) + percent)
            } else {
                MetricRow(stringResource(R.string.stats_market_gain), formatCurrency(-loss) + percent)
            }
            market.lossPerMonth?.let {
                MetricRow(
                    stringResource(if (it >= 0) R.string.stats_market_loss_per_month else R.string.stats_market_gain_per_month),
                    formatCurrency(abs(it))
                )
            }
            if (market.upkeepPlusLossPerMonth != null && upkeep != null) {
                MetricRow(stringResource(R.string.stats_market_total_per_month), formatCurrency(market.upkeepPlusLossPerMonth))
            }
        }
        val recent = market.recentLossPerMonth
        if (recent != null && market.recentSince != null) {
            MetricRow(
                stringResource(
                    if (recent >= 0) R.string.stats_market_recent_loss else R.string.stats_market_recent_gain,
                    formatDate(market.recentSince)
                ),
                formatCurrency(abs(recent))
            )
        }
    }
}

/**
 * История стоимости: рынок — вертикальная полоса «от–до» на дату оценки, оценка владельца —
 * линия поверх, цена покупки — отдельная точка в начале. Ось X — реальное время, а не
 * порядковый номер: оценки вносятся неравномерно.
 */
@Composable
private fun ValueHistoryCard(valuations: List<CarValuation>, purchasePrice: Double?, purchaseDate: LocalDate?) {
    val marketColor = MaterialTheme.colorScheme.tertiary
    val estimateColor = MaterialTheme.colorScheme.primary
    val purchaseColor = MaterialTheme.colorScheme.secondary
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = axisColor)

    BlockCard(title = stringResource(R.string.stats_value_history_title), help = R.string.stats_help_value_history) {
        val purchasePoint = if (purchasePrice != null && purchaseDate != null) purchaseDate to purchasePrice else null
        val days = valuations.map { DateUtils.toLocalDate(it.date).toEpochDay() } +
            listOfNotNull(purchasePoint?.first?.toEpochDay())
        val values = valuations.flatMap { listOfNotNull(it.ownEstimate, it.marketMin, it.marketMax) } +
            listOfNotNull(purchasePoint?.second)
        val minDay = days.min()
        val maxDay = days.max()
        val minValue = values.min()
        val maxValue = values.max()

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
        ) {
            val left = 44.dp.toPx()
            val right = size.width - 12.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = size.height - 20.dp.toPx()
            val valueSpan = (maxValue - minValue).takeIf { it > 0 } ?: (maxValue * 0.1).coerceAtLeast(1.0)
            val low = if (maxValue == minValue) minValue - valueSpan / 2 else minValue
            val high = low + if (maxValue == minValue) valueSpan else maxValue - minValue
            fun x(day: Long) = if (maxDay == minDay) (left + right) / 2 else
                left + (right - left) * (day - minDay).toFloat() / (maxDay - minDay).toFloat()
            fun y(value: Double) = bottom - (bottom - top) * ((value - low) / (high - low)).toFloat()

            drawLine(axisColor, Offset(left, top), Offset(left, bottom), strokeWidth = 1f)
            drawLine(axisColor, Offset(left, bottom), Offset(right, bottom), strokeWidth = 1f)
            listOf(high, low).forEach { value ->
                val layout = textMeasurer.measure(formatChartValue(value.toFloat()), labelStyle)
                drawText(layout, topLeft = Offset(0f, y(value) - layout.size.height / 2f))
            }
            listOf(minDay, maxDay).distinct().forEach { day ->
                val layout = textMeasurer.measure(formatDate(LocalDate.ofEpochDay(day)), labelStyle)
                val lx = (x(day) - layout.size.width / 2f).coerceIn(left, size.width - layout.size.width)
                drawText(layout, topLeft = Offset(lx, bottom + 4f))
            }

            valuations.forEach { valuation ->
                if (valuation.marketMin != null && valuation.marketMax != null) {
                    val vx = x(DateUtils.toLocalDate(valuation.date).toEpochDay())
                    drawLine(marketColor, Offset(vx, y(valuation.marketMin)), Offset(vx, y(valuation.marketMax)), strokeWidth = 10f, alpha = 0.45f)
                }
            }
            if (purchasePoint != null && valuations.isNotEmpty()) {
                val first = valuations.first()
                drawLine(
                    purchaseColor,
                    Offset(x(purchasePoint.first.toEpochDay()), y(purchasePoint.second)),
                    Offset(x(DateUtils.toLocalDate(first.date).toEpochDay()), y(first.ownEstimate)),
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                )
            }
            val path = Path()
            valuations.forEachIndexed { index, valuation ->
                val point = Offset(x(DateUtils.toLocalDate(valuation.date).toEpochDay()), y(valuation.ownEstimate))
                if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            drawPath(path, estimateColor, style = Stroke(width = 4f))
            valuations.forEach { valuation ->
                drawCircle(estimateColor, radius = 7f, center = Offset(x(DateUtils.toLocalDate(valuation.date).toEpochDay()), y(valuation.ownEstimate)))
            }
            if (purchasePoint != null) {
                drawCircle(purchaseColor, radius = 8f, center = Offset(x(purchasePoint.first.toEpochDay()), y(purchasePoint.second)))
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            LegendDot(estimateColor, stringResource(R.string.valuation_own_estimate))
            LegendDot(marketColor, stringResource(R.string.valuation_market_short))
            if (purchasePoint != null) LegendDot(purchaseColor, stringResource(R.string.car_purchase_price))
        }

        HorizontalDivider()
        valuations.asReversed().forEach { valuation ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(formatDate(DateUtils.toLocalDate(valuation.date)), style = MaterialTheme.typography.bodyMedium)
                    if (valuation.marketMin != null && valuation.marketMax != null) {
                        Text(
                            text = stringResource(
                                R.string.valuation_market_range_value,
                                formatCurrency(valuation.marketMin),
                                formatCurrency(valuation.marketMax)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(formatCurrency(valuation.ownEstimate), style = MaterialTheme.typography.titleSmall, color = estimateColor)
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(modifier = Modifier.size(10.dp)) { drawCircle(color) }
        Text(label, style = MaterialTheme.typography.labelSmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RepairsCumulativeCard(
    chart: CumulativeChart,
    settings: StatisticsSettings,
    onModeChange: (RepairsChartMode) -> Unit,
    onYearChange: (Int) -> Unit
) {
    val scope = stringResource(
        if (settings.repairsScope == RepairsScope.REPAIRS) R.string.stats_repairs_scope_repairs
        else R.string.stats_repairs_scope_with_maintenance
    )
    val accumulation = stringResource(
        if (settings.repairsAccumulation == RepairsAccumulation.SINCE_PURCHASE) R.string.stats_repairs_accumulation_since_purchase
        else R.string.stats_repairs_accumulation_reset
    )
    BlockCard(
        title = stringResource(R.string.stats_repairs_cumulative_title),
        help = R.string.stats_help_repairs_cumulative,
        subtitle = "$scope · $accumulation"
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = chart.mode == RepairsChartMode.YEARS,
                onClick = { onModeChange(RepairsChartMode.YEARS) },
                label = { Text(stringResource(R.string.stats_mode_years)) }
            )
            FilterChip(
                selected = chart.mode == RepairsChartMode.MONTHS,
                onClick = { onModeChange(RepairsChartMode.MONTHS) },
                label = { Text(stringResource(R.string.stats_mode_months)) }
            )
        }
        if (chart.mode == RepairsChartMode.MONTHS && chart.availableYears.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                chart.availableYears.asReversed().forEach { year ->
                    FilterChip(
                        selected = chart.selectedYear == year,
                        onClick = { onYearChange(year) },
                        label = { Text(year.toString()) }
                    )
                }
            }
        }
        if (chart.percentUnavailable) {
            Text(
                text = stringResource(R.string.stats_repairs_percent_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
        if (chart.points.isEmpty() || chart.points.all { it.amount == 0.0 }) {
            Text(
                text = stringResource(R.string.stats_repairs_cumulative_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            VicoLineChart(
                data = chart.points.map { LineChartData(it.label, it.value.toFloat()) },
                modifier = Modifier.fillMaxWidth()
            )
            val last = chart.points.last()
            MetricRow(
                stringResource(R.string.stats_repairs_cumulative_last, last.label),
                if (chart.unit == RepairsChartUnit.PERCENT_OF_PRICE) {
                    "${formatPercent(last.value.toFloat())} · ${formatCurrency(last.amount)}"
                } else formatCurrency(last.amount)
            )
        }
    }
}

@Composable
private fun CostPer1000KmCard(years: List<OwnershipYearCost>) {
    BlockCard(
        title = stringResource(R.string.stats_cost_per_1000_title),
        help = R.string.stats_help_cost_per_1000,
        subtitle = stringResource(R.string.stats_cost_per_1000_subtitle)
    ) {
        years.forEach { year ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.stats_ownership_year, year.number) +
                            if (year.isPartial) " " + stringResource(R.string.stats_partial_mark) else "",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "${formatDate(year.start)} – ${formatDate(year.end)} · " +
                            stringResource(R.string.stats_km_value, formatNumber(year.km.toDouble())),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = year.costPer1000Km?.let { formatCurrency(it) }
                        ?: stringResource(R.string.stats_cost_per_1000_little_mileage),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (year.costPer1000Km != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

internal fun formatPercent(value: Float): String = "${DecimalFormat("#,##0.#").format(value)}%"

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

internal fun formatDate(date: LocalDate): String = date.format(dateFormatter)
