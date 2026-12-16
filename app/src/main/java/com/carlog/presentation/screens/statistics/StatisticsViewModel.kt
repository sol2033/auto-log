package com.carlog.presentation.screens.statistics

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carlog.data.local.dao.AccidentDao
import com.carlog.data.local.dao.BreakdownDao
import com.carlog.data.local.dao.CarDocumentDao
import com.carlog.data.local.dao.ConsumableDao
import com.carlog.data.local.dao.CarDao
import com.carlog.data.local.dao.CarValuationDao
import com.carlog.data.local.dao.ExpenseDao
import com.carlog.data.local.dao.FineDao
import com.carlog.data.local.dao.OilTopUpDao
import com.carlog.data.local.dao.PartDao
import com.carlog.data.local.dao.RefuelingDao
import com.carlog.data.local.dao.TollPaymentDao
import com.carlog.data.backup.DataChangeNotifier
import com.carlog.data.preferences.AppPreferences
import com.carlog.data.repository.CarRepository
import com.carlog.data.repository.RefuelingRepository
import com.carlog.domain.model.*
import com.carlog.di.DefaultDispatcher
import com.carlog.util.DateUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class StatisticsUiState(
    val statistics: CarStatistics = CarStatistics(null, null, null, null, null, isEmpty = true),
    val selectedPeriod: StatisticsPeriod = StatisticsPeriod.ALL_TIME,
    val specificMonth: YearMonth? = null, // Конкретный месяц для фильтрации
    val selectedMileageFilter: MileageFilter = MileageFilter.AllMileage,
    // По умолчанию ДТП исключены (1.4.1): авария — разовое происшествие, и одна дорогая
    // авария перекрывала на круге все регулярные траты. Включить их можно галочкой
    val excludeAccidents: Boolean = true,
    // Запрошен новый отсчёт среднего расхода: точкой отсчёта станет следующая заправка
    val fuelResetPending: Boolean = false,
    // Что показывать — настройки этой машины (кнопка «Настроить», 1.5.0)
    val settings: StatisticsSettings = StatisticsSettings(),
    // Вкладки «Владение» и «Сравнение» — за всё время, без фильтров периода и пробега
    val ownership: OwnershipStatistics? = null,
    val comparison: ComparisonStatistics? = null,
    val repairsChartMode: RepairsChartMode = RepairsChartMode.YEARS,
    val repairsChartYear: Int? = null,
    val repairsChart: CumulativeChart? = null,
    val isLoading: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val accidentDao: AccidentDao,
    private val breakdownDao: BreakdownDao,
    private val consumableDao: ConsumableDao,
    private val carDao: CarDao,
    private val partDao: PartDao,
    private val refuelingDao: RefuelingDao,
    private val expenseDao: ExpenseDao,
    private val carDocumentDao: CarDocumentDao,
    private val fineDao: FineDao,
    private val tollPaymentDao: TollPaymentDao,
    private val oilTopUpDao: OilTopUpDao,
    private val valuationDao: CarValuationDao,
    private val appPreferences: AppPreferences,
    private val carRepository: CarRepository,
    private val refuelingRepository: RefuelingRepository,
    private val dataChangeNotifier: DataChangeNotifier,
    @DefaultDispatcher private val computationDispatcher: CoroutineDispatcher,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    
    private val carId: Long = savedStateHandle.get<Long>("carId") ?: 0L
    
    private val _uiState = MutableStateFlow(StatisticsUiState())
    val uiState: StateFlow<StatisticsUiState> = _uiState.asStateFlow()
    
    // Последние загруженные записи: смена настроек и режима графика пересчитывает
    // производные статистики без повторного чтения базы
    private var lastSource: StatisticsSource? = null
    private var lastValuations: List<CarValuation> = emptyList()

    init {
        loadStatistics()
        observeDataChanges()
        observeSettings()
    }

    private fun observeSettings() {
        viewModelScope.launch {
            appPreferences.statisticsSettings(carId).collectLatest { settings ->
                if (settings == _uiState.value.settings) return@collectLatest
                _uiState.value = _uiState.value.copy(settings = settings)
                recalculateDerived()
            }
        }
    }

    fun setBlockVisible(block: StatisticsBlock, visible: Boolean) {
        viewModelScope.launch { appPreferences.setStatisticsBlockVisible(carId, block, visible) }
    }

    fun setRepairsUnit(unit: RepairsChartUnit) {
        viewModelScope.launch { appPreferences.setRepairsChartUnit(carId, unit) }
    }

    fun setRepairsAccumulation(accumulation: RepairsAccumulation) {
        viewModelScope.launch { appPreferences.setRepairsAccumulation(carId, accumulation) }
    }

    fun setRepairsScope(scope: RepairsScope) {
        viewModelScope.launch { appPreferences.setRepairsScope(carId, scope) }
    }

    fun setUpkeepCategoryIncluded(category: CostCategory, included: Boolean) {
        viewModelScope.launch { appPreferences.setUpkeepCategoryIncluded(carId, category, included) }
    }

    fun setRepairsChartMode(mode: RepairsChartMode) {
        _uiState.value = _uiState.value.copy(repairsChartMode = mode)
        rebuildRepairsChart()
    }

    fun setRepairsChartYear(year: Int) {
        _uiState.value = _uiState.value.copy(repairsChartYear = year)
        rebuildRepairsChart()
    }

    private fun rebuildRepairsChart() {
        val state = _uiState.value
        _uiState.value = state.copy(repairsChart = repairsChart(state.ownership, state))
    }

    private fun repairsChart(ownership: OwnershipStatistics?, state: StatisticsUiState): CumulativeChart? {
        if (ownership == null || !state.settings.isVisible(StatisticsBlock.REPAIRS_CUMULATIVE)) return null
        return RepairsCumulative.build(
            entries = ownership.repairsEntries,
            ownershipStart = ownership.ownershipStart,
            today = LocalDate.now(),
            purchasePrice = ownership.purchasePrice,
            settings = state.settings,
            mode = state.repairsChartMode,
            selectedYear = state.repairsChartYear,
            locale = java.util.Locale.getDefault()
        )
    }

    /** «Владение» и «Сравнение» по уже загруженным записям */
    private suspend fun recalculateDerived() {
        val source = lastSource ?: return
        val state = _uiState.value
        val (ownership, comparison) = withContext(computationDispatcher) {
            derivedStatistics(source, lastValuations, state.settings, state.excludeAccidents)
        }
        val updated = _uiState.value.copy(ownership = ownership, comparison = comparison)
        _uiState.value = updated.copy(repairsChart = repairsChart(ownership, updated))
    }

    /** Скрытые вкладкой блоки не считаются вовсе */
    private fun derivedStatistics(
        source: StatisticsSource,
        valuations: List<CarValuation>,
        settings: StatisticsSettings,
        excludeAccidents: Boolean
    ): Pair<OwnershipStatistics?, ComparisonStatistics?> {
        val needOwnership = settings.anyVisible(StatisticsTab.OWNERSHIP)
        val needComparison = settings.anyVisible(StatisticsTab.COMPARISON)
        if (!needOwnership && !needComparison) return null to null
        val today = LocalDate.now()
        val locale = java.util.Locale.getDefault()
        val ledger = CostLedger.build(source, excludeAccidents)
        val ownership = if (needOwnership) {
            OwnershipCalculator.calculate(
                source, valuations, ledger, OwnershipQuery(today, excludeAccidents, settings, locale)
            )
        } else null
        val comparison = if (needComparison) {
            val start = source.car?.purchaseDate?.let(DateUtils::toLocalDate)
            ComparisonCalculator.calculate(ledger, start, today, settings, locale)
        } else null
        return ownership to comparison
    }

    /**
     * Пересчёт при изменении данных на других экранах.
     *
     * Со статистики можно уйти вперёд — в «Обслуживание» и «Расходники». ViewModel при этом
     * остаётся в бэкстеке, а данные читаются снимком (`firstOrNull`), поэтому после возврата
     * цифры оставались прежними: человек видел неверные суммы и не понимал, что они устарели.
     *
     * `collectLatest` обрывает предыдущий пересчёт, если изменения идут подряд.
     * Индикатор загрузки не показываем — экран уже с данными, и мигание было бы лишним.
     */
    private fun observeDataChanges() {
        viewModelScope.launch {
            dataChangeNotifier.dataVersion
                .drop(1)
                .collectLatest { reloadStatistics(showLoading = false) }
        }
    }
    
    fun setPeriod(period: StatisticsPeriod) {
        _uiState.value = _uiState.value.copy(selectedPeriod = period, specificMonth = null)
        loadStatistics()
    }
    
    fun setSpecificMonth(yearMonth: YearMonth) {
        _uiState.value = _uiState.value.copy(specificMonth = yearMonth)
        loadStatistics()
    }
    
    fun setMileageFilter(mileageFilter: MileageFilter) {
        _uiState.value = _uiState.value.copy(selectedMileageFilter = mileageFilter)
        loadStatistics()
    }
    
    /**
     * Пропущенная заправка навсегда сбивает средний расход, поэтому пользователь может
     * начать отсчёт заново: точкой отсчёта станет следующая добавленная заправка
     * (§4.5 бизнес-логики). Записи, литры и деньги остаются в статистике.
     */
    fun requestFuelConsumptionReset() {
        viewModelScope.launch {
            carRepository.setFuelResetPending(carId, true)
            dataChangeNotifier.notifyDataChanged()
            _uiState.value = _uiState.value.copy(fuelResetPending = true)
        }
    }

    /** Отменяет запрос: следующая заправка точкой отсчёта не станет */
    fun cancelFuelConsumptionReset() {
        viewModelScope.launch {
            carRepository.setFuelResetPending(carId, false)
            dataChangeNotifier.notifyDataChanged()
            _uiState.value = _uiState.value.copy(fuelResetPending = false)
        }
    }

    /** Снимает уже назначенную точку отсчёта: расход снова считается по всей истории */
    fun clearFuelConsumptionReset() {
        viewModelScope.launch {
            refuelingRepository.clearConsumptionResetPoints(carId)
            carRepository.setFuelResetPending(carId, false)
            dataChangeNotifier.notifyDataChanged()
            loadStatistics()
        }
    }

    fun toggleExcludeAccidents() {
        _uiState.value = _uiState.value.copy(excludeAccidents = !_uiState.value.excludeAccidents)
        loadStatistics()
    }
    
    private fun loadStatistics() {
        viewModelScope.launch { reloadStatistics(showLoading = true) }
    }

    private suspend fun reloadStatistics(showLoading: Boolean) {
        try {
            if (showLoading) _uiState.value = _uiState.value.copy(isLoading = true)
                
            val period = _uiState.value.selectedPeriod
            val specificMonth = _uiState.value.specificMonth
            val mileageFilter = _uiState.value.selectedMileageFilter
            val excludeAccidents = _uiState.value.excludeAccidents
            val (startDate, endDate) = if (specificMonth != null) {
                getSpecificMonthDates(specificMonth)
            } else {
                getPeriodDates(period)
            }
                
            // Load all data
            val car = carDao.getCarById(carId).firstOrNull()
            // Все аварии, а не только периода: калькулятор сам фильтрует по датам, а связи
            // «авария — её запчасти» нужны целиком, чтобы запчасть ДТП не считалась отдельной
            val accidents = accidentDao.getAccidentsByCarId(carId).firstOrNull() ?: emptyList()
            val breakdowns = breakdownDao.getBreakdownsByCarId(carId).firstOrNull() ?: emptyList()
            val consumables = consumableDao.getConsumablesByCarId(carId).firstOrNull() ?: emptyList()
            val parts = partDao.getPartsByCarId(carId).firstOrNull() ?: emptyList()
            val refuelings = refuelingDao.getRefuelingsByCarId(carId).firstOrNull() ?: emptyList()
            val expenses = expenseDao.getExpensesByCarId(carId).firstOrNull() ?: emptyList()
            val documents = carDocumentDao.getDocumentsByCarId(carId).firstOrNull() ?: emptyList()
            val fines = fineDao.getFinesByCarId(carId).firstOrNull() ?: emptyList()
            val tollPayments = tollPaymentDao.getTollPaymentsByCarId(carId).firstOrNull() ?: emptyList()
            val oilTopUps = oilTopUpDao.getTopUpsByCarId(carId).firstOrNull() ?: emptyList()
            val oilEnabled = appPreferences.oilConsumptionEnabled.firstOrNull() ?: true
            val valuations = valuationDao.getValuationsByCarId(carId).firstOrNull() ?: emptyList()
            val settings = _uiState.value.settings
                
            // Фильтрация и агрегация — вне главного потока: списки могут быть большими,
            // а раньше всё считалось прямо в UI-потоке (индикатор загрузки не успевал отрисоваться)
            val source = StatisticsSource(
                car = car,
                accidents = accidents,
                breakdowns = breakdowns,
                consumables = consumables,
                parts = parts,
                refuelings = refuelings,
                expenses = expenses,
                documents = documents,
                fines = fines,
                tollPayments = tollPayments,
                oilTopUps = oilTopUps,
                oilEnabled = oilEnabled
            )
            lastSource = source
            lastValuations = valuations
            val (statistics, derived) = withContext(computationDispatcher) {
                StatisticsCalculator.calculate(
                    source,
                    StatisticsQuery(
                        startDate = startDate,
                        endDate = endDate,
                        grouping = groupingFor(period, specificMonth),
                        mileageFilter = mileageFilter,
                        excludeAccidents = excludeAccidents,
                        // Язык приложения: MainActivity ставит его локалью по умолчанию
                        locale = java.util.Locale.getDefault()
                    )
                ) to derivedStatistics(source, valuations, settings, excludeAccidents)
            }

            val updated = _uiState.value.copy(
                statistics = statistics,
                ownership = derived.first,
                comparison = derived.second,
                fuelResetPending = car?.fuelResetPending == true,
                isLoading = false,
                error = null
            )
            _uiState.value = updated.copy(repairsChart = repairsChart(derived.first, updated))
                
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(
                isLoading = false,
                error = e.message ?: "Ошибка при загрузке статистики"
            )
        }
    }

    private fun getPeriodDates(period: StatisticsPeriod): Pair<Long, Long> {
        val now = LocalDate.now()
        
        val (startDate, endDate) = when (period) {
            StatisticsPeriod.WEEK -> {
                // Текущая неделя: понедельник - воскресенье
                val monday = now.minusDays(now.dayOfWeek.value.toLong() - 1)
                val sunday = monday.plusDays(6)
                monday to sunday
            }
            StatisticsPeriod.TWO_WEEKS -> {
                // 2 недели: предыдущая неделя + текущая неделя (до сегодня)
                val currentMonday = now.minusDays(now.dayOfWeek.value.toLong() - 1)
                val previousMonday = currentMonday.minusWeeks(1)
                previousMonday to now
            }
            StatisticsPeriod.MONTH -> {
                now.minusMonths(1) to now
            }
            StatisticsPeriod.THREE_MONTHS -> {
                now.minusMonths(3) to now
            }
            StatisticsPeriod.SIX_MONTHS -> {
                now.minusMonths(6) to now
            }
            StatisticsPeriod.YEAR -> {
                // Текущий год: с 1 января текущего года по сегодня
                val yearStart = LocalDate.of(now.year, 1, 1)
                yearStart to now
            }
            StatisticsPeriod.ALL_TIME -> {
                LocalDate.of(2000, 1, 1) to now
            }
        }
        
        return Pair(
            DateUtils.startOfDayMillis(startDate),
            DateUtils.endOfDayMillis(endDate)
        )
    }

    private fun getSpecificMonthDates(yearMonth: YearMonth): Pair<Long, Long> {
        val startDate = yearMonth.atDay(1)
        val endDate = yearMonth.atEndOfMonth()

        return Pair(
            DateUtils.startOfDayMillis(startDate),
            DateUtils.endOfDayMillis(endDate)
        )
    }
    
    private fun groupingFor(period: StatisticsPeriod, specificMonth: YearMonth?): StatisticsGrouping {
        return when {
            specificMonth != null -> StatisticsGrouping.BY_DAY
            period == StatisticsPeriod.WEEK -> StatisticsGrouping.BY_DAY
            period == StatisticsPeriod.TWO_WEEKS -> StatisticsGrouping.BY_WEEK_TWO_WEEKS
            period == StatisticsPeriod.MONTH -> StatisticsGrouping.BY_WEEK_MONTH
            period == StatisticsPeriod.THREE_MONTHS -> StatisticsGrouping.BY_MONTH
            period == StatisticsPeriod.SIX_MONTHS -> StatisticsGrouping.BY_TWO_MONTHS
            period == StatisticsPeriod.YEAR -> StatisticsGrouping.BY_FOUR_MONTHS
            else -> StatisticsGrouping.BY_MONTH // ALL_TIME
        }
    }

}
