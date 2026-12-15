package com.carlog.domain.model

import java.time.LocalDate
import java.time.YearMonth

/**
 * Период времени для статистики
 */
enum class StatisticsPeriod {
    WEEK,           // Последняя неделя
    TWO_WEEKS,      // Последние 2 недели
    MONTH,          // Последний месяц
    THREE_MONTHS,   // Последние 3 месяца
    SIX_MONTHS,     // Последние 6 месяцев
    YEAR,           // Последний год
    ALL_TIME;       // За всё время
    
    fun getDisplayName(): String = when(this) {
        WEEK -> "Неделя"
        TWO_WEEKS -> "2 недели"
        MONTH -> "Месяц"
        THREE_MONTHS -> "3 месяца"
        SIX_MONTHS -> "6 месяцев"
        YEAR -> "Год"
        ALL_TIME -> "Всё время"
    }
}

/**
 * Конкретный месяц для статистики
 */
data class SpecificMonthPeriod(
    val yearMonth: YearMonth
) {
    fun getDisplayName(): String {
        val monthName = when(yearMonth.monthValue) {
            1 -> "Январь"
            2 -> "Февраль"
            3 -> "Март"
            4 -> "Апрель"
            5 -> "Май"
            6 -> "Июнь"
            7 -> "Июль"
            8 -> "Август"
            9 -> "Сентябрь"
            10 -> "Октябрь"
            11 -> "Ноябрь"
            12 -> "Декабрь"
            else -> ""
        }
        return "$monthName ${yearMonth.year}"
    }
}

/**
 * Фильтр по пробегу для статистики
 */
sealed class MileageFilter {
    object AllMileage : MileageFilter()
    object Last10k : MileageFilter()
    data class CustomRange(val fromMileage: Int, val toMileage: Int) : MileageFilter()
    
    fun getDisplayName(): String = when (this) {
        is AllMileage -> "Весь пробег"
        is Last10k -> "Последние 10 тыс. км"
        is CustomRange -> "$fromMileage - $toMileage км"
    }
}


/**
 * Общая статистика по автомобилю
 */
data class GeneralStatistics(
    val totalCost: Double,                      // Общие расходы
    val costPerKm: Double,                      // Стоимость за км
    val averageKmPerDay: Double,                // Средний пробег в день
    val averageKmPerMonth: Double,              // Средний пробег в месяц
    val mostExpensiveMonth: String?,            // Самый дорогой месяц (формат "январь 2024")
    val needsPurchaseDateInfo: Boolean = false, // Нужно ли указать дату покупки для точного расчёта
    val shouldHideKmPerDay: Boolean = false,    // Скрыть метрику км/день (для фильтра по пробегу)
    val costDistribution: List<CostDistributionItem>, // Распределение расходов по категориям
    val costTrend: List<CostTrendItem>          // Тренд расходов по времени
)

/**
 * Расходы относительно цены покупки машины (1.5.0, вкладка «Владение»): «топливо — 5%
 * стоимости машины, ремонты — 50%». Суммы категорий за всё время делятся не на общие
 * расходы, а на цену покупки. Поэтому доли могут в сумме превышать 100%:
 * машина, которая обошлась дороже своей цены, — нормальный результат, а не ошибка.
 */
data class PurchasePriceShare(
    val purchasePrice: Double,
    val totalSharePercent: Float,               // Все расходы / цена покупки × 100
    val ownershipCost: Double,                  // Цена покупки + все расходы
    val categories: List<PriceShareItem>        // По категориям, от большей доли к меньшей
)

data class PriceShareItem(
    val category: String,
    val amount: Double,
    val percentOfPrice: Float                   // Сумма категории / цена покупки × 100
)

/**
 * Элемент распределения расходов (для круговой диаграммы)
 */
data class CostDistributionItem(
    val category: String,       // Категория (Топливо, Ремонты, Расходы, Расходники, ДТП)
    val amount: Double,         // Сумма
    val percentage: Float       // Процент от общей суммы
)

/**
 * Элемент тренда расходов (для линейного графика)
 */
data class CostTrendItem(
    val date: LocalDate,        // Дата
    val amount: Double,         // Сумма расходов
    val label: String           // Метка для отображения на графике
)

/**
 * Статистика по топливу
 */
data class FuelStatistics(
    val fuelTypes: List<FuelTypeStatistics>,   // Статистика по каждому типу топлива
    val totalFuelCost: Double,                  // Общая стоимость топлива (всех типов)
    val monthlyFuelCosts: List<MonthlyCostItem>, // Расходы на топливо по месяцам (всех типов)
    // Дата точки отсчёта среднего расхода (null — считается по всей истории).
    // Литры и деньги точка отсчёта не ограничивает: она про расход, а не про траты
    val consumptionSince: LocalDate? = null
)

/**
 * Статистика по конкретному типу топлива
 */
data class FuelTypeStatistics(
    val fuelType: String,                       // Тип топлива (Бензин, Газ, Дизель, Электро)
    // Средний расход и пробег на баке — тем же расчётом, что на экране заправок
    val summary: FuelGroupConsumption,
    val totalCost: Double,                      // Стоимость этого типа топлива
    val totalLiters: Double,                    // Общее количество литров/м³/кВт·ч
    val monthlyLiters: List<MonthlyCostItem>    // Объём по периодам
)

/**
 * Элемент месячных расходов (для столбчатой диаграммы)
 */
data class MonthlyCostItem(
    val month: String,          // Месяц (формат "янв 2024")
    val amount: Double          // Сумма
)

/**
 * Статистика по ремонтам
 */
data class RepairsStatistics(
    val totalRepairsCost: Double,               // Общая стоимость ремонтов
    val repairsCount: Int,                      // Количество ремонтов
    val averageRepairCost: Double,              // Средняя стоимость ремонта
    val monthlyRepairCosts: List<MonthlyCostItem>, // Расходы на ремонты по месяцам
    val partsVsLaborDistribution: List<CostDistributionItem>, // Распределение: запчасти vs работа
    val maintenanceTypeDistribution: List<CostDistributionItem> = emptyList(), // Распределение по типам обслуживания (Ремонт/ТО/Тюнинг)
    val topParts: List<TopPartItem> = emptyList() // Самые дорогие запчасти по названию (1.5.0)
)

/** Запчасть в рейтинге самых дорогих: все установки с одним названием */
data class TopPartItem(
    val name: String,
    val totalPrice: Double,
    val count: Int,
    val lastInstallDate: java.time.LocalDate
)

/**
 * Статистика по прочим расходам
 */
data class ExpensesStatistics(
    val totalExpensesCost: Double,              // Общая стоимость расходов
    val categoryDistribution: List<CostDistributionItem>, // Распределение по категориям
    val monthlyExpenses: List<MonthlyCostItem>, // Расходы по месяцам
    val topCategories: List<CategoryTotalItem>  // Топ категорий по сумме
)

/**
 * Элемент суммы по категории
 */
data class CategoryTotalItem(
    val category: String,       // Название категории
    val amount: Double          // Общая сумма
)

/**
 * Статистика по расходникам
 */
data class ConsumablesStatistics(
    val averageMaintenanceCost: Double,         // Средняя стоимость ТО (только запчасти)
    val averageMaintenanceCostWithService: Double, // Средняя стоимость ТО (запчасти + сервис)
    val totalConsumablesCost: Double,           // Общая стоимость расходников
    val categorySpending: List<MonthlyCostItem>, // Расходы по категориям (используем MonthlyCostItem, где month = название категории)
    val categoryDistribution: List<CostDistributionItem>, // Распределение по категориям
    val averagePerCategory: List<CategoryAverageItem> // Средняя стоимость по категориям
)

/**
 * Элемент средней стоимости по категории
 */
data class CategoryAverageItem(
    val category: String,       // Название категории
    val average: Double,        // Средняя стоимость
    val count: Int              // Количество замен
)

/**
 * Общий контейнер для всей статистики
 */
data class CarStatistics(
    val general: GeneralStatistics?,
    val fuel: FuelStatistics?,
    val repairs: RepairsStatistics?,
    val expenses: ExpensesStatistics?,
    val consumables: ConsumablesStatistics?,
    // Расход масла — за всю историю, без фильтров периода: интервал масла длиннее любого
    // периода. null — учёт выключен в настройках или моторного масла в журнале нет
    val oil: OilConsumptionSummary? = null,
    val isEmpty: Boolean = general == null && fuel == null && repairs == null && expenses == null && consumables == null
)
