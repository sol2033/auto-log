package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.*
import com.carlog.util.DateUtils
import java.time.LocalDate

/**
 * Категория расхода — те же десять, что на круговой диаграмме вкладки «Общая» (§5 бизнес-логики).
 */
enum class CostCategory {
    MAINTENANCE, REPAIRS, MODIFICATIONS, SERVICES, FUEL, OTHER, DOCUMENTS, FINES, TOLLS, ACCIDENTS;

    /**
     * Входит ли в стоимость эксплуатации — как в «стоимости за км»: без ДТП, штрафов
     * и платных дорог (ни один из них не отражает износ машины пробегом).
     */
    val isRunningCost: Boolean get() = this != ACCIDENTS && this != FINES && this != TOLLS
}

internal fun CostCategory.label(labels: StatisticsLabels): String = when (this) {
    CostCategory.MAINTENANCE -> labels.maintenance
    CostCategory.REPAIRS -> labels.repairs
    CostCategory.MODIFICATIONS -> labels.modifications
    CostCategory.SERVICES -> labels.services
    CostCategory.FUEL -> labels.fuel
    CostCategory.OTHER -> labels.otherExpenses
    CostCategory.DOCUMENTS -> labels.documents
    CostCategory.FINES -> labels.fines
    CostCategory.TOLLS -> labels.tolls
    CostCategory.ACCIDENTS -> labels.accidents
}

/** Одна сумма расходов: когда, в какую категорию и сколько. Пробег — если он у записи есть */
data class CostEntry(
    val date: LocalDate,
    val category: CostCategory,
    val amount: Double,
    val mileage: Int? = null
)

/**
 * Все деньги машины одним списком датированных сумм по категориям (1.5.0).
 *
 * Из него считаются статистики, которым нужны **все** записи, а не выбранный период:
 * вкладки «Владение» и «Сравнение». Правила раскладки — ровно те же, что у общей статистики
 * ([StatisticsCalculator], §5 бизнес-логики): запчасти событий и ДТП не считаются второй раз,
 * расходники ТО живут в стоимости события, неоплаченный штраф — не трата. Совпадение итогов
 * с круговой диаграммой за «Всё время» проверяет `CostLedgerTest`: поменял правило там —
 * поменяй и здесь.
 */
object CostLedger {

    fun build(source: StatisticsSource, excludeAccidents: Boolean): List<CostEntry> = buildList {
        fun add(timestamp: Long, category: CostCategory, amount: Double?, mileage: Int? = null) {
            val value = amount ?: return
            if (value <= 0.0 || !value.isFinite()) return
            add(CostEntry(DateUtils.toLocalDate(timestamp), category, value, mileage))
        }

        // Доливы масла — расходы на ТО, как в общей статистике
        val consumables = source.consumables + source.oilTopUps.map(OilConsumptionCalculator::asCostEntry)
        val countedPartIds = (source.breakdowns.flatMap { it.installedPartIds.orEmpty() } +
            source.accidents.flatMap { it.installedPartIds.orEmpty() }).toSet()
        val partsById = source.parts.associateBy { it.id }
        val consumablesByEvent = consumables
            .filter { it.linkedMaintenanceId != null }
            .groupBy { it.linkedMaintenanceId!! }

        source.breakdowns.forEach { event ->
            val split = EventComposition.split(
                partsCost = event.partsCost,
                fallbackType = MaintenanceType.fromString(event.maintenanceType),
                consumableCosts = consumablesByEvent[event.id].orEmpty().map { it.cost },
                partPrices = event.installedPartIds.orEmpty().mapNotNull { partsById[it] }.map {
                    EventComposition.typeOfPart(it.maintenanceType) to it.price
                }
            )
            add(event.breakdownDate, CostCategory.MAINTENANCE, split.scheduledService, event.breakdownMileage)
            add(event.breakdownDate, CostCategory.REPAIRS, split.repair, event.breakdownMileage)
            add(event.breakdownDate, CostCategory.MODIFICATIONS, split.modification, event.breakdownMileage)
            add(event.breakdownDate, CostCategory.SERVICES, event.serviceCost, event.breakdownMileage)
        }

        source.parts.filter { it.id !in countedPartIds }.forEach { part ->
            add(part.installDate, CostCategory.REPAIRS, part.price, part.installMileage)
            add(part.installDate, CostCategory.SERVICES, part.servicePrice, part.installMileage)
        }

        consumables.filter { it.linkedMaintenanceId == null }.forEach { consumable ->
            add(consumable.installationDate, CostCategory.MAINTENANCE, consumable.cost, consumable.installationMileage)
            add(consumable.installationDate, CostCategory.SERVICES, consumable.serviceCost, consumable.installationMileage)
        }

        if (!excludeAccidents) {
            source.accidents.forEach { accident: Accident ->
                add(accident.date, CostCategory.ACCIDENTS, accident.netCost, accident.mileage)
            }
        }

        source.refuelings.forEach { add(it.date, CostCategory.FUEL, it.totalCost, it.mileage) }
        source.expenses.forEach { add(it.date, CostCategory.OTHER, it.cost, it.mileage) }
        source.documents.forEach { add(it.startDate ?: it.createdAt, CostCategory.DOCUMENTS, it.cost) }
        source.fines.forEach { add(it.date, CostCategory.FINES, it.paidCost) }
        source.tollPayments.forEach { add(it.date, CostCategory.TOLLS, it.amount) }
    }

    /**
     * Точки «дата → пробег» по всем записям с пробегом, отсортированные по дате и без
     * откатов назад (запись, внесённая задним числом с меньшим пробегом, не уводит пробег
     * в минус). Нужны, чтобы узнать пробег на границе года владения.
     */
    fun mileagePoints(source: StatisticsSource, today: LocalDate): List<Pair<LocalDate, Int>> {
        val raw = buildList {
            val car = source.car
            if (car?.purchaseDate != null && car.purchaseMileage != null) {
                add(DateUtils.toLocalDate(car.purchaseDate) to car.purchaseMileage)
            }
            source.breakdowns.forEach { add(DateUtils.toLocalDate(it.breakdownDate) to it.breakdownMileage) }
            source.consumables.forEach { add(DateUtils.toLocalDate(it.installationDate) to it.installationMileage) }
            source.parts.forEach { add(DateUtils.toLocalDate(it.installDate) to it.installMileage) }
            source.refuelings.forEach { add(DateUtils.toLocalDate(it.date) to it.mileage) }
            source.expenses.forEach { add(DateUtils.toLocalDate(it.date) to it.mileage) }
            source.accidents.forEach { add(DateUtils.toLocalDate(it.date) to it.mileage) }
            source.oilTopUps.forEach { add(DateUtils.toLocalDate(it.date) to it.mileage) }
            // Текущий пробег машины — на сегодня: его могли обновить вручную позже всех записей
            if (car != null) add(today to car.currentMileage)
        }
        var runningMax = Int.MIN_VALUE
        return raw.groupBy({ it.first }, { it.second })
            .map { (date, values) -> date to values.max() }
            .sortedBy { it.first }
            .map { (date, mileage) ->
                runningMax = maxOf(runningMax, mileage)
                date to runningMax
            }
    }

    /** Пробег на дату: линейно между соседними точками, за краями — крайняя точка */
    fun mileageAt(points: List<Pair<LocalDate, Int>>, date: LocalDate): Int? {
        if (points.isEmpty()) return null
        if (!date.isAfter(points.first().first)) return points.first().second
        if (!date.isBefore(points.last().first)) return points.last().second
        val nextIndex = points.indexOfFirst { it.first.isAfter(date) }
        val (fromDate, fromMileage) = points[nextIndex - 1]
        val (toDate, toMileage) = points[nextIndex]
        val span = (toDate.toEpochDay() - fromDate.toEpochDay()).toDouble()
        val passed = (date.toEpochDay() - fromDate.toEpochDay()).toDouble()
        return (fromMileage + (toMileage - fromMileage) * passed / span).toInt()
    }
}
