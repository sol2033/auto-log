package com.carlog.presentation.screens.statistics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.carlog.R
import com.carlog.domain.model.MileageFilter
import com.carlog.domain.model.StatisticsBlock
import com.carlog.domain.model.StatisticsPeriod
import com.carlog.domain.model.StatisticsTab
import kotlinx.coroutines.launch
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun StatisticsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToBreakdowns: () -> Unit,
    onNavigateToConsumables: () -> Unit,
    onNavigateToReport: () -> Unit,
    viewModel: StatisticsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val visibleTabs = uiState.settings.visibleTabs()
    // Вкладки листаются свайпом (1.5.0); выбранная хранится как вкладка, а не индекс:
    // скрыли блок — набор вкладок сдвинулся, а открытой осталась та же
    val pagerState = rememberPagerState(pageCount = { visibleTabs.size })
    val coroutineScope = rememberCoroutineScope()
    val currentTab = visibleTabs.getOrElse(pagerState.currentPage) { StatisticsTab.GENERAL }
    var showSettings by remember { mutableStateOf(false) }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.statistics_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.stats_customize))
                    }
                    // Подпись, а не одна иконка: значок PDF не говорил, что за ним отчёт,
                    // да и формат теперь не только PDF
                    TextButton(onClick = onNavigateToReport) {
                        Icon(
                            Icons.Outlined.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.statistics_report_button))
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Период и пробег не действуют на «Владение» и «Сравнение» — там они скрыты
            AnimatedVisibility(visible = !currentTab.ignoresPeriodFilters) {
                Column {
                    PeriodFilterRow(
                        selectedPeriod = uiState.selectedPeriod,
                        specificMonth = uiState.specificMonth,
                        onPeriodSelected = viewModel::setPeriod,
                        onSpecificMonthSelected = viewModel::setSpecificMonth,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )

                    MileageFilterRow(
                        selectedMileageFilter = uiState.selectedMileageFilter,
                        onMileageFilterSelected = viewModel::setMileageFilter,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
            
            // Exclude accidents checkbox (visible on all tabs)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = uiState.excludeAccidents,
                    onCheckedChange = { viewModel.toggleExcludeAccidents() }
                )
                Text(
                    text = stringResource(R.string.statistics_exclude_accidents),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            
            // Вкладки: полоса листается вбок, каждое название — в одну строку (1.5.0)
            ScrollableTabRow(
                selectedTabIndex = pagerState.currentPage.coerceIn(0, (visibleTabs.size - 1).coerceAtLeast(0)),
                edgePadding = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                visibleTabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        onClick = { coroutineScope.launch { pagerState.animateScrollToPage(index) } },
                        text = {
                            Text(
                                text = stringResource(tab.titleRes),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val tab = visibleTabs.getOrElse(page) { StatisticsTab.GENERAL }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    when {
                        uiState.isLoading -> {
                            CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        uiState.error != null -> {
                            ErrorContent(
                                error = uiState.error!!,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        // «Владение» и «Сравнение» считают всё время: пустой выбранный период им не помеха
                        uiState.statistics.isEmpty && !tab.ignoresPeriodFilters -> {
                            EmptyStatisticsContent(
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                        else -> StatisticsTabContent(
                            tab = tab,
                            uiState = uiState,
                            viewModel = viewModel,
                            onNavigateToBreakdowns = onNavigateToBreakdowns,
                            onNavigateToConsumables = onNavigateToConsumables
                        )
                    }
                }
            }
        }
    }

    if (showSettings) {
        StatisticsSettingsSheet(
            settings = uiState.settings,
            onBlockVisibleChange = viewModel::setBlockVisible,
            onRepairsUnitChange = viewModel::setRepairsUnit,
            onRepairsAccumulationChange = viewModel::setRepairsAccumulation,
            onRepairsScopeChange = viewModel::setRepairsScope,
            onUpkeepCategoryChange = viewModel::setUpkeepCategoryIncluded,
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun StatisticsTabContent(
    tab: StatisticsTab,
    uiState: StatisticsUiState,
    viewModel: StatisticsViewModel,
    onNavigateToBreakdowns: () -> Unit,
    onNavigateToConsumables: () -> Unit
) {
    val settings = uiState.settings
    val modifier = Modifier.fillMaxSize()
    when (tab) {
        StatisticsTab.GENERAL -> GeneralStatisticsTab(
            statistics = uiState.statistics.general,
            selectedPeriod = uiState.selectedPeriod,
            specificMonth = uiState.specificMonth,
            modifier = modifier
        )
        StatisticsTab.OWNERSHIP -> OwnershipStatisticsTab(
            ownership = uiState.ownership,
            settings = settings,
            repairsChart = uiState.repairsChart,
            onRepairsChartModeChange = viewModel::setRepairsChartMode,
            onRepairsChartYearChange = viewModel::setRepairsChartYear,
            modifier = modifier
        )
        StatisticsTab.COMPARISON -> ComparisonStatisticsTab(
            comparison = uiState.comparison,
            settings = settings,
            modifier = modifier
        )
        StatisticsTab.FUEL -> FuelStatisticsTab(
            statistics = uiState.statistics.fuel,
            selectedPeriod = uiState.selectedPeriod,
            specificMonth = uiState.specificMonth,
            fuelResetPending = uiState.fuelResetPending,
            onRequestFuelReset = viewModel::requestFuelConsumptionReset,
            onCancelFuelReset = viewModel::cancelFuelConsumptionReset,
            onClearFuelReset = viewModel::clearFuelConsumptionReset,
            modifier = modifier
        )
        StatisticsTab.REPAIRS -> RepairsStatisticsTab(
            statistics = uiState.statistics.repairs,
            selectedPeriod = uiState.selectedPeriod,
            specificMonth = uiState.specificMonth,
            onNavigateToBreakdowns = onNavigateToBreakdowns,
            modifier = modifier,
            showOverview = settings.isVisible(StatisticsBlock.REPAIRS_OVERVIEW),
            showTopParts = settings.isVisible(StatisticsBlock.TOP_PARTS)
        )
        StatisticsTab.EXPENSES -> ExpensesStatisticsTab(
            statistics = uiState.statistics.expenses,
            modifier = modifier
        )
        StatisticsTab.CONSUMABLES -> ConsumablesStatisticsTab(
            statistics = uiState.statistics.consumables,
            oil = uiState.statistics.oil,
            onNavigateToConsumables = onNavigateToConsumables,
            modifier = modifier
        )
    }
}

private val StatisticsTab.titleRes: Int
    get() = when (this) {
        StatisticsTab.GENERAL -> R.string.tab_general
        StatisticsTab.OWNERSHIP -> R.string.tab_ownership
        StatisticsTab.COMPARISON -> R.string.tab_comparison
        StatisticsTab.FUEL -> R.string.tab_fuel
        StatisticsTab.REPAIRS -> R.string.tab_repairs_stats
        StatisticsTab.EXPENSES -> R.string.tab_other_expenses
        StatisticsTab.CONSUMABLES -> R.string.tab_consumables
    }

@Composable
private fun PeriodFilterRow(
    selectedPeriod: StatisticsPeriod,
    specificMonth: YearMonth?,
    onPeriodSelected: (StatisticsPeriod) -> Unit,
    onSpecificMonthSelected: (YearMonth) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var showMonthPicker by remember { mutableStateOf(false) }
    
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.stats_period_label),
            style = MaterialTheme.typography.bodyMedium
        )
        
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (specificMonth != null) {
                        getMonthYearText(specificMonth)
                    } else {
                        getPeriodText(selectedPeriod)
                    }
                )
            }
            
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                StatisticsPeriod.entries.forEach { period ->
                    DropdownMenuItem(
                        text = { Text(getPeriodText(period)) },
                        onClick = {
                            onPeriodSelected(period)
                            expanded = false
                        }
                    )
                }
                
                HorizontalDivider()
                
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.select_month)) },
                    onClick = {
                        expanded = false
                        showMonthPicker = true
                    }
                )
            }
        }
    }
    
    if (showMonthPicker) {
        MonthYearPickerDialog(
            initialYearMonth = specificMonth ?: YearMonth.now(),
            onDismiss = { showMonthPicker = false },
            onConfirm = { yearMonth ->
                onSpecificMonthSelected(yearMonth)
                showMonthPicker = false
            }
        )
    }
}

@Composable
private fun getPeriodText(period: StatisticsPeriod): String {
    return when (period) {
        StatisticsPeriod.WEEK -> stringResource(R.string.stats_period_week)
        StatisticsPeriod.TWO_WEEKS -> stringResource(R.string.stats_period_two_weeks)
        StatisticsPeriod.MONTH -> stringResource(R.string.stats_period_month)
        StatisticsPeriod.THREE_MONTHS -> stringResource(R.string.stats_period_three_months)
        StatisticsPeriod.SIX_MONTHS -> stringResource(R.string.stats_period_six_months)
        StatisticsPeriod.YEAR -> stringResource(R.string.stats_period_year)
        StatisticsPeriod.ALL_TIME -> stringResource(R.string.stats_period_all_time)
    }
}

@Composable
private fun getMonthYearText(yearMonth: YearMonth): String {
    val monthName = StatisticsLabels(java.util.Locale.getDefault()).monthFull(yearMonth.month).replaceFirstChar(Char::uppercaseChar)
    return "$monthName ${yearMonth.year}"
}

@Composable
private fun MileageFilterRow(
    selectedMileageFilter: MileageFilter,
    onMileageFilterSelected: (MileageFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    var showCustomRangeDialog by remember { mutableStateOf(false) }
    
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.stats_mileage_label),
            style = MaterialTheme.typography.bodyMedium
        )
        
        Box {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedMileageFilter.getDisplayName())
            }
            
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.stats_mileage_all)) },
                    onClick = {
                        onMileageFilterSelected(MileageFilter.AllMileage)
                        expanded = false
                    }
                )
                
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.stats_mileage_last_10k)) },
                    onClick = {
                        onMileageFilterSelected(MileageFilter.Last10k)
                        expanded = false
                    }
                )
                
                HorizontalDivider()
                
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.stats_mileage_range_menu)) },
                    onClick = {
                        expanded = false
                        showCustomRangeDialog = true
                    }
                )
            }
        }
    }
    
    if (showCustomRangeDialog) {
        MileageRangeDialog(
            initialFilter = selectedMileageFilter as? MileageFilter.CustomRange,
            onDismiss = { showCustomRangeDialog = false },
            onConfirm = { fromMileage, toMileage ->
                onMileageFilterSelected(MileageFilter.CustomRange(fromMileage, toMileage))
                showCustomRangeDialog = false
            }
        )
    }
}

@Composable
private fun MileageRangeDialog(
    initialFilter: MileageFilter.CustomRange?,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    var fromMileage by remember { mutableStateOf(initialFilter?.fromMileage?.toString() ?: "") }
    var toMileage by remember { mutableStateOf(initialFilter?.toMileage?.toString() ?: "") }
    var fromError by remember { mutableStateOf(false) }
    var toError by remember { mutableStateOf(false) }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.stats_mileage_range_title)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = fromMileage,
                    onValueChange = { 
                        fromMileage = it.filter { char -> char.isDigit() }
                        fromError = false
                    },
                    label = { Text(stringResource(R.string.stats_mileage_from)) },
                    isError = fromError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                
                OutlinedTextField(
                    value = toMileage,
                    onValueChange = { 
                        toMileage = it.filter { char -> char.isDigit() }
                        toError = false
                    },
                    label = { Text(stringResource(R.string.stats_mileage_to)) },
                    isError = toError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                
                if (fromError || toError) {
                    Text(
                        text = stringResource(R.string.stats_mileage_range_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val from = fromMileage.toIntOrNull()
                    val to = toMileage.toIntOrNull()
                    
                    when {
                        from == null || from < 0 -> fromError = true
                        to == null || to < 0 -> toError = true
                        from >= to -> {
                            fromError = true
                            toError = true
                        }
                        else -> onConfirm(from, to)
                    }
                }
            ) {
                Text(stringResource(R.string.stats_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

@Composable
private fun EmptyStatisticsContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.stats_cannot_build),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.stats_no_data_added),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ErrorContent(error: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.stats_error),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = error,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
