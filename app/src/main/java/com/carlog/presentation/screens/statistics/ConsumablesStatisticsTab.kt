package com.carlog.presentation.screens.statistics

import com.carlog.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.carlog.domain.model.ConsumablesStatistics
import com.carlog.domain.model.OilConsumptionSummary
import com.carlog.presentation.screens.statistics.charts.*

@Composable
fun ConsumablesStatisticsTab(
    statistics: ConsumablesStatistics?,
    oil: OilConsumptionSummary?,
    onNavigateToConsumables: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (statistics == null && oil == null) {
        EmptyTabContent(
            message = stringResource(R.string.stats_consumables_empty),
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
        // Расход масла — за всю историю: интервал масла длиннее любого периода статистики
        oil?.let { OilConsumptionStatisticsCard(it) }

        if (statistics == null) return@Column

        // Category Spending Bar Chart
        if (statistics.categorySpending.isNotEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigateToConsumables() }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.stats_costs_by_category),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    CategoryBarChart(
                        data = statistics.categorySpending.take(8).mapIndexed { index, item ->
                            CategoryBarData(
                                label = item.month, // Using month field for category name
                                value = item.amount.toFloat(),
                                color = getConsumableColor(index)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        
        // Category Distribution Pie Chart
        if (statistics.categoryDistribution.isNotEmpty()) {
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
                        data = statistics.categoryDistribution.take(7).mapIndexed { index, item ->
                            PieChartData(
                                label = item.category,
                                value = item.amount.toFloat(),
                                color = getConsumableColor(index)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        
        // Average per Category
        if (statistics.averagePerCategory.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.stats_avg_cost_by_category),
                        style = MaterialTheme.typography.titleMedium
                    )
                    
                    statistics.averagePerCategory.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.category,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = stringResource(R.string.stats_replacements_count, item.count),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatCurrency(item.average),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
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
                    label = stringResource(R.string.stats_avg_service_parts),
                    value = formatCurrency(statistics.averageMaintenanceCost)
                )
                
                MetricRow(
                    label = stringResource(R.string.stats_avg_service_total),
                    value = formatCurrency(statistics.averageMaintenanceCostWithService)
                )
                
                MetricRow(
                    label = stringResource(R.string.stats_consumables_total),
                    value = formatCurrency(statistics.totalConsumablesCost)
                )
            }
        }
    }
}

@Composable
private fun getConsumableColor(index: Int): Color {
    val colors = listOf(
        Color(0xFF00BCD4), // Cyan
        Color(0xFF2196F3), // Blue
        Color(0xFF3F51B5), // Indigo
        Color(0xFF009688), // Teal
        Color(0xFF4CAF50), // Green
        Color(0xFFFF9800), // Orange
        Color(0xFFFF5722)  // Deep Orange
    )
    return colors[index % colors.size]
}
