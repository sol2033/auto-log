package com.carlog.presentation.screens.statistics

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.carlog.R
import com.carlog.domain.model.*

/**
 * «Настроить» (1.5.0): какие блоки статистики показывать для этой машины и как строить
 * график ремонтов нарастающим итогом. «Общая» и «Топливо» — основа, их не выключить.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsSettingsSheet(
    settings: StatisticsSettings,
    onBlockVisibleChange: (StatisticsBlock, Boolean) -> Unit,
    onRepairsUnitChange: (RepairsChartUnit) -> Unit,
    onRepairsAccumulationChange: (RepairsAccumulation) -> Unit,
    onRepairsScopeChange: (RepairsScope) -> Unit,
    onUpkeepCategoryChange: (CostCategory, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = stringResource(R.string.stats_customize_title),
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = stringResource(R.string.stats_customize_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            StatisticsTab.entries
                .filter { tab -> StatisticsBlock.entries.any { it.tab == tab } }
                .forEach { tab ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(tab.sectionTitleRes),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    StatisticsBlock.entries.filter { it.tab == tab }.forEach { block ->
                        BlockRow(
                            title = stringResource(block.titleRes),
                            checked = settings.isVisible(block),
                            onCheckedChange = { onBlockVisibleChange(block, it) }
                        )
                        if (block == StatisticsBlock.UPKEEP && settings.isVisible(block)) {
                            UpkeepCategoryOptions(settings = settings, onChange = onUpkeepCategoryChange)
                        }
                        if (block == StatisticsBlock.REPAIRS_CUMULATIVE && settings.isVisible(block)) {
                            RepairsChartOptions(
                                settings = settings,
                                onUnitChange = onRepairsUnitChange,
                                onAccumulationChange = onRepairsAccumulationChange,
                                onScopeChange = onRepairsScopeChange
                            )
                        }
                    }
                }
        }
    }
}

@Composable
private fun BlockRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Checkbox) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(text = title, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Что входит в «Содержание машины»: категории с галочками, по умолчанию все */
@Composable
private fun UpkeepCategoryOptions(
    settings: StatisticsSettings,
    onChange: (CostCategory, Boolean) -> Unit
) {
    val labels = StatisticsLabels(java.util.Locale.getDefault())
    Column(modifier = Modifier.padding(start = 48.dp)) {
        Text(
            text = stringResource(R.string.stats_upkeep_option_categories),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        CostCategory.entries.forEach { category ->
            val checked = settings.includesInUpkeep(category)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Checkbox) { onChange(category, !checked) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = checked, onCheckedChange = { onChange(category, it) })
                Text(text = category.label(labels), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RepairsChartOptions(
    settings: StatisticsSettings,
    onUnitChange: (RepairsChartUnit) -> Unit,
    onAccumulationChange: (RepairsAccumulation) -> Unit,
    onScopeChange: (RepairsScope) -> Unit
) {
    Column(modifier = Modifier.padding(start = 48.dp)) {
        OptionGroup(
            title = stringResource(R.string.stats_repairs_option_scope),
            options = listOf(
                RepairsScope.REPAIRS to R.string.stats_repairs_scope_repairs,
                RepairsScope.REPAIRS_AND_MAINTENANCE to R.string.stats_repairs_scope_with_maintenance
            ),
            selected = settings.repairsScope,
            onSelect = onScopeChange
        )
        OptionGroup(
            title = stringResource(R.string.stats_repairs_option_unit),
            options = listOf(
                RepairsChartUnit.MONEY to R.string.stats_repairs_unit_money,
                RepairsChartUnit.PERCENT_OF_PRICE to R.string.stats_repairs_unit_percent
            ),
            selected = settings.repairsUnit,
            onSelect = onUnitChange
        )
        OptionGroup(
            title = stringResource(R.string.stats_repairs_option_accumulation),
            options = listOf(
                RepairsAccumulation.SINCE_PURCHASE to R.string.stats_repairs_accumulation_since_purchase,
                RepairsAccumulation.RESET_EACH_YEAR to R.string.stats_repairs_accumulation_reset
            ),
            selected = settings.repairsAccumulation,
            onSelect = onAccumulationChange
        )
    }
}

@Composable
private fun <T> OptionGroup(
    title: String,
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp)
    )
    options.forEach { (value, labelRes) ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = value == selected, role = Role.RadioButton) { onSelect(value) },
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = value == selected, onClick = { onSelect(value) })
            Text(text = stringResource(labelRes), style = MaterialTheme.typography.bodySmall)
        }
    }
}

private val StatisticsTab.sectionTitleRes: Int
    get() = when (this) {
        StatisticsTab.GENERAL -> R.string.tab_general
        StatisticsTab.OWNERSHIP -> R.string.tab_ownership
        StatisticsTab.COMPARISON -> R.string.tab_comparison
        StatisticsTab.FUEL -> R.string.tab_fuel
        StatisticsTab.REPAIRS -> R.string.tab_repairs_stats
        StatisticsTab.EXPENSES -> R.string.tab_other_expenses
        StatisticsTab.CONSUMABLES -> R.string.tab_consumables
    }

internal val StatisticsBlock.titleRes: Int
    get() = when (this) {
        StatisticsBlock.PRICE_SHARE -> R.string.stats_price_share_title
        StatisticsBlock.UPKEEP -> R.string.stats_upkeep_title
        StatisticsBlock.MARKET_VALUE -> R.string.stats_market_title
        StatisticsBlock.VALUE_HISTORY -> R.string.stats_value_history_title
        StatisticsBlock.REPAIRS_CUMULATIVE -> R.string.stats_repairs_cumulative_title
        StatisticsBlock.COST_PER_1000_KM -> R.string.stats_cost_per_1000_title
        StatisticsBlock.PERIOD_COMPARISON -> R.string.stats_period_comparison_title
        StatisticsBlock.SEASONALITY -> R.string.stats_seasonality_title
        StatisticsBlock.REPAIRS_OVERVIEW -> R.string.stats_block_repairs_overview
        StatisticsBlock.TOP_PARTS -> R.string.stats_top_parts_title
        StatisticsBlock.EXPENSES_OVERVIEW -> R.string.stats_block_expenses_overview
        StatisticsBlock.CONSUMABLES_OVERVIEW -> R.string.stats_block_consumables_overview
    }
