package com.carlog.domain.model

/**
 * Вкладки экрана статистики в порядке показа (1.5.0).
 *
 * «Общая» и «Топливо» — основа экрана, их не выключить: без них статистика пуста.
 * Остальные видны, пока включён хотя бы один их блок (см. [StatisticsSettings.visibleTabs]).
 */
enum class StatisticsTab {
    GENERAL,
    OWNERSHIP,
    COMPARISON,
    FUEL,
    REPAIRS,
    EXPENSES,
    CONSUMABLES;

    /** Не зависит от выбранного периода и фильтра пробега — фильтры на вкладке скрыты */
    val ignoresPeriodFilters: Boolean get() = this == OWNERSHIP || this == COMPARISON
}

/**
 * Блоки статистики, которые пользователь может скрыть кнопкой «Настроить» (1.5.0).
 * Скрытый блок не показывается и, где это возможно, не считается.
 */
enum class StatisticsBlock(val tab: StatisticsTab) {
    PRICE_SHARE(StatisticsTab.OWNERSHIP),
    UPKEEP(StatisticsTab.OWNERSHIP),
    MARKET_VALUE(StatisticsTab.OWNERSHIP),
    VALUE_HISTORY(StatisticsTab.OWNERSHIP),
    REPAIRS_CUMULATIVE(StatisticsTab.OWNERSHIP),
    COST_PER_1000_KM(StatisticsTab.OWNERSHIP),
    PERIOD_COMPARISON(StatisticsTab.COMPARISON),
    SEASONALITY(StatisticsTab.COMPARISON),
    REPAIRS_OVERVIEW(StatisticsTab.REPAIRS),
    TOP_PARTS(StatisticsTab.REPAIRS),
    EXPENSES_OVERVIEW(StatisticsTab.EXPENSES),
    CONSUMABLES_OVERVIEW(StatisticsTab.CONSUMABLES);

    companion object {
        /** Неизвестное имя (блок из будущей версии или убранный) просто пропускается */
        fun fromStored(names: Set<String>): Set<StatisticsBlock> =
            names.mapNotNull { name -> entries.firstOrNull { it.name == name } }.toSet()
    }
}

/** Ремонты нарастающим итогом: в рублях или в % от цены покупки */
enum class RepairsChartUnit { MONEY, PERCENT_OF_PRICE }

/**
 * Как копить сумму на графике ремонтов: с покупки машины или заново с каждого года
 * (в режиме «по годам» — каждый год владения, в режиме «по месяцам» — с начала выбранного года).
 */
enum class RepairsAccumulation { SINCE_PURCHASE, RESET_EACH_YEAR }

/**
 * Что считать «ремонтами» на графике: только ремонты (запчасти ремонтов и вся работа сервиса)
 * или ремонты вместе с ТО.
 */
enum class RepairsScope { REPAIRS, REPAIRS_AND_MAINTENANCE }

/** Режим графика ремонтов нарастающим итогом: точка на год владения или на месяц года */
enum class RepairsChartMode { YEARS, MONTHS }

/**
 * Настройки статистики одной машины (1.5.0). Хранятся в DataStore по `carId`,
 * поэтому, как и остальные настройки, в бэкап базы не входят.
 *
 * Храним **скрытые** блоки, а не включённые: блок, добавленный в следующей версии,
 * тогда сразу появится у всех, а не останется выключенным.
 */
data class StatisticsSettings(
    val hiddenBlocks: Set<StatisticsBlock> = emptySet(),
    val repairsUnit: RepairsChartUnit = RepairsChartUnit.MONEY,
    val repairsAccumulation: RepairsAccumulation = RepairsAccumulation.SINCE_PURCHASE,
    val repairsScope: RepairsScope = RepairsScope.REPAIRS,
    /**
     * Категории, которые убраны из «Содержания машины». Храним исключённые, а не выбранные, —
     * по той же причине, что и блоки: категория из следующей версии сразу войдёт в содержание.
     * По умолчанию убраны только ДТП ([DEFAULT_UPKEEP_EXCLUDED]): авария — разовое событие, и
     * одна дорогая авария делала «в месяц» бессмысленным. Цены машины среди категорий нет: в
     * содержание она не входит никогда.
     */
    val upkeepExcludedCategories: Set<CostCategory> = DEFAULT_UPKEEP_EXCLUDED
) {
    companion object {
        val DEFAULT_UPKEEP_EXCLUDED: Set<CostCategory> = setOf(CostCategory.ACCIDENTS)
    }

    fun isVisible(block: StatisticsBlock): Boolean = block !in hiddenBlocks

    fun includesInUpkeep(category: CostCategory): Boolean = category !in upkeepExcludedCategories

    fun anyVisible(tab: StatisticsTab): Boolean =
        StatisticsBlock.entries.any { it.tab == tab && isVisible(it) }

    /** Вкладки, которые показываются: основа всегда, остальные — пока виден хоть один блок */
    fun visibleTabs(): List<StatisticsTab> = StatisticsTab.entries.filter { tab ->
        tab == StatisticsTab.GENERAL || tab == StatisticsTab.FUEL || anyVisible(tab)
    }
}
