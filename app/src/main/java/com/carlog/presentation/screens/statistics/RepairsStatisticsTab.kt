package com.carlog.presentation.screens.statistics

import com.carlog.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.carlog.domain.model.RepairsStatistics
import com.carlog.domain.model.StatisticsPeriod
import com.carlog.domain.model.TopPartItem
import com.carlog.presentation.screens.statistics.charts.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun RepairsStatisticsTab(
    statistics: RepairsStatistics?,
    selectedPeriod: StatisticsPeriod,
    specificMonth: YearMonth?,
    onNavigateToBreakdowns: () -> Unit,
    modifier: Modifier = Modifier,
    // Блоки, выбранные кнопкой «Настроить» (1.5.0)
    showOverview: Boolean = true,
    showTopParts: Boolean = true
) {
    if (statistics == null) {
        EmptyTabContent(
            message = stringResource(R.string.stats_repairs_empty),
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
        if (showOverview) {
        // Monthly Repair Costs Bar Chart (скрываем для ALL_TIME)
        if (statistics.monthlyRepairCosts.isNotEmpty() && selectedPeriod != StatisticsPeriod.ALL_TIME) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToBreakdowns() }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.stats_repairs_costs_by, statisticsGroupingLabel(selectedPeriod)),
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
                    
                    VicoBarChart(
                        data = statistics.monthlyRepairCosts.map { item ->
                            BarChartData(
                                label = item.month,
                                value = item.amount.toFloat()
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        
        // Parts vs Labor Pie Chart
        if (statistics.partsVsLaborDistribution.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.stats_parts_and_labor),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    SimplePieChart(
                        data = statistics.partsVsLaborDistribution.mapIndexed { index, item ->
                            PieChartData(
                                label = item.category,
                                value = item.amount.toFloat(),
                                color = if (index == 0) Color(0xFF2196F3) else Color(0xFFFFC107)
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
                    label = stringResource(R.string.stats_repairs_total),
                    value = formatCurrency(statistics.totalRepairsCost)
                )
                
                MetricRow(
                    label = stringResource(R.string.stats_repairs_count),
                    value = statistics.repairsCount.toString()
                )
                
                MetricRow(
                    label = stringResource(R.string.stats_repairs_avg),
                    value = formatCurrency(statistics.averageRepairCost)
                )
            }
        }
        }

        if (showTopParts && statistics.topParts.isNotEmpty()) {
            TopPartsCard(statistics.topParts)
        }
    }
}

/** Самые дорогие запчасти за период — по названию (1.5.0) */
@Composable
private fun TopPartsCard(parts: List<TopPartItem>) {
    val dateFormat = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_top_parts_title),
                style = MaterialTheme.typography.titleMedium
            )
            parts.forEachIndexed { index, part ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${index + 1}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = part.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = stringResource(
                                R.string.stats_top_parts_details,
                                part.count,
                                part.lastInstallDate.format(dateFormat)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = formatCurrency(part.totalPrice),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
