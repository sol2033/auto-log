package com.carlog.presentation.screens.statistics

import com.carlog.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.carlog.domain.model.GeneralStatistics
import com.carlog.domain.model.StatisticsPeriod
import com.carlog.presentation.screens.statistics.charts.*
import java.text.DecimalFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun GeneralStatisticsTab(
    statistics: GeneralStatistics?,
    selectedPeriod: StatisticsPeriod,
    specificMonth: YearMonth?,
    modifier: Modifier = Modifier
) {
    if (statistics == null) {
        EmptyTabContent(
            message = stringResource(R.string.stats_general_empty),
            modifier = modifier
        )
        return
    }
    
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Cost Distribution Pie Chart
        if (statistics.costDistribution.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.stats_cost_distribution),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    SimplePieChart(
                        data = statistics.costDistribution.mapIndexed { index, item ->
                            PieChartData(
                                label = item.category,
                                value = item.amount.toFloat(),
                                color = getColorForCategory(index)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        
        // Cost Trend Line Chart (скрываем для ALL_TIME)
        if (statistics.costTrend.isNotEmpty() && selectedPeriod != StatisticsPeriod.ALL_TIME) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.stats_cost_trend),
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    val dateRange = StatisticsRangeText.dateRange(selectedPeriod, specificMonth, LocalDate.now(), Locale.getDefault())
                    if (dateRange.isNotEmpty()) {
                        Text(
                            text = dateRange,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    VicoLineChart(
                        data = statistics.costTrend.map { item ->
                            LineChartData(
                                label = item.label,
                                value = item.amount.toFloat()
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        
        // Key Metrics
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.stats_key_metrics),
                    style = MaterialTheme.typography.titleMedium
                )
                
                MetricRow(
                    label = stringResource(R.string.stats_total_costs),
                    value = formatCurrency(statistics.totalCost)
                )
                
                MetricRow(
                    label = stringResource(R.string.stats_cost_per_km),
                    value = formatCurrency(statistics.costPerKm) + stringResource(R.string.stats_per_km_suffix)
                )
                
                // Show mileage metrics only if appropriate
                if (statistics.shouldHideKmPerDay) {
                    // При фильтре по конкретному диапазону пробега метрика км/день не имеет смысла
                    Text(
                        text = stringResource(R.string.stats_avg_daily_not_for_mileage),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else if (statistics.needsPurchaseDateInfo) {
                    MetricRow(
                        label = stringResource(R.string.stats_avg_mileage),
                        value = stringResource(R.string.stats_no_purchase_date),
                        isWarning = true
                    )
                } else {
                    MetricRow(
                        label = stringResource(R.string.stats_avg_km_per_day),
                        value = stringResource(R.string.stats_km_value, formatNumber(statistics.averageKmPerDay))
                    )
                    
                    MetricRow(
                        label = stringResource(R.string.stats_avg_km_per_month),
                        value = stringResource(R.string.stats_km_value, formatNumber(statistics.averageKmPerMonth))
                    )
                }
                
                if (statistics.mostExpensiveMonth != null) {
                    MetricRow(
                        label = stringResource(R.string.stats_most_expensive_month),
                        value = statistics.mostExpensiveMonth
                    )
                }
            }
        }

    }
}


@Composable
internal fun DistributionItem(
    category: String,
    amount: Double,
    percentage: Float
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = category,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = formatCurrency(amount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        
        Text(
            text = "${DecimalFormat("#.#").format(percentage)}%",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
internal fun MetricRow(label: String, value: String, isWarning: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.4f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = if (isWarning) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(0.6f),
            textAlign = if (isWarning) TextAlign.End else TextAlign.End
        )
    }
}

@Composable
fun EmptyTabContent(
    message: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

fun formatCurrency(value: Double): String {
    return DecimalFormat("#,##0.00").format(value) + " ₽"
}

fun formatNumber(value: Double): String {
    return DecimalFormat("#,##0.#").format(value)
}

@Composable
private fun getColorForCategory(index: Int): Color {
    val colors = listOf(
        Color(0xFF2196F3), // Blue
        Color(0xFF4CAF50), // Green
        Color(0xFFFFC107), // Amber
        Color(0xFFFF5722), // Deep Orange
        Color(0xFF9C27B0), // Purple
        Color(0xFF00BCD4), // Cyan
        Color(0xFFFF9800), // Orange
        // Категорий стало девять (добавились «Штрафы»), и без этих двух цветов
        // последние доли повторяли бы цвет первых — на круге их не различить.
        // Десятая категория — «Платные дороги» (1.4.0), ей свой цвет по той же причине
        Color(0xFF795548), // Brown
        Color(0xFF607D8B), // Blue Grey
        Color(0xFFE91E63)  // Pink
    )
    return colors[index % colors.size]
}
