package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.*
import com.carlog.util.DateUtils
import java.time.LocalDate

/** Записи для тестов вкладок «Владение» и «Сравнение» (1.5.0): только нужные расчёту поля */
internal object StatsFixtures {

    /** Полдень местного дня — запись гарантированно в нужной дате */
    fun at(date: LocalDate): Long = DateUtils.startOfDayMillis(date) + 12 * 3_600_000L

    fun car(
        purchasePrice: Double? = 1_000_000.0,
        purchaseDate: LocalDate? = LocalDate.of(2024, 3, 15),
        purchaseMileage: Int? = 50_000,
        currentMileage: Int = 80_000,
        createdAt: LocalDate = LocalDate.of(2024, 3, 20)
    ) = Car(
        id = 1, brand = "Lada", model = "Vesta", year = 2020, color = null, licensePlate = null,
        vin = null, engineModel = null, engineVolume = null, transmissionType = null, driveType = null,
        bodyType = null, fuelType = "Бензин", currentMileage = currentMileage, purchaseMileage = purchaseMileage,
        purchaseDate = purchaseDate?.let(::at), mainPhotoPath = null, photosPaths = null,
        notes = null, createdAt = at(createdAt), updatedAt = 0, purchasePrice = purchasePrice
    )

    fun refueling(id: Long, date: LocalDate, cost: Double, mileage: Int = 60_000) = Refueling(
        id = id, carId = 1, date = at(date), mileage = mileage, liters = 40.0, fuelType = "95", totalCost = cost
    )

    fun expense(id: Long, date: LocalDate, cost: Double, mileage: Int = 60_000) = Expense(
        id = id, carId = 1, date = at(date), mileage = mileage, category = "Мойка", cost = cost
    )

    fun part(
        id: Long,
        date: LocalDate,
        price: Double,
        name: String = "Деталь $id",
        servicePrice: Double? = null,
        mileage: Int = 60_000
    ) = Part(
        id = id, carId = 1, name = name, installDate = at(date), installMileage = mileage,
        installationType = "Сервис", price = price, servicePrice = servicePrice
    )

    fun breakdown(
        id: Long,
        date: LocalDate,
        partsCost: Double,
        serviceCost: Double? = null,
        type: MaintenanceType = MaintenanceType.REPAIR,
        partIds: List<Long>? = null,
        mileage: Int = 60_000
    ) = Breakdown(
        id = id, carId = 1, title = "Событие $id", description = "", breakdownDate = at(date),
        breakdownMileage = mileage, partsCost = partsCost, totalCost = partsCost + (serviceCost ?: 0.0),
        serviceCost = serviceCost, maintenanceType = type.name, installedPartIds = partIds
    )

    fun consumable(
        id: Long,
        date: LocalDate,
        cost: Double?,
        serviceCost: Double? = null,
        linkedMaintenanceId: Long? = null,
        mileage: Int = 60_000
    ) = Consumable(
        id = id, carId = 1, category = "Фильтр масляный", manufacturer = null, articleNumber = null,
        installationMileage = mileage, installationDate = at(date), replacementMileage = null,
        replacementDate = null, cost = cost, isInstalledAtService = serviceCost != null,
        serviceCost = serviceCost, volume = null, replacementIntervalMileage = null,
        replacementIntervalDays = null, isActive = true, notes = null, createdAt = 0, updatedAt = 0,
        linkedMaintenanceId = linkedMaintenanceId
    )

    fun accident(id: Long, date: LocalDate, repairCost: Double, partIds: List<Long>? = null) = Accident(
        id = id, carId = 1, date = at(date), mileage = 60_000, location = null,
        damageDescription = "Бампер", severity = "Средняя", isUserAtFault = false,
        osagoPayout = null, kaskoPayout = null, culpritPayout = null, installedPartIds = partIds,
        repairCost = repairCost, photosPaths = null, documentPath = null, notes = null
    )

    fun document(id: Long, date: LocalDate, cost: Double) = CarDocument(
        id = id, carId = 1, type = "ОСАГО", expiryDate = at(date.plusYears(1)), startDate = at(date), cost = cost
    )

    fun fine(id: Long, date: LocalDate, amount: Double, paid: Boolean) = Fine(
        id = id, carId = 1, date = at(date), amount = amount, violationType = FineViolationTypes.SPEEDING, isPaid = paid
    )

    fun toll(id: Long, date: LocalDate, amount: Double) = TollPayment(id = id, carId = 1, date = at(date), amount = amount)

    fun topUp(id: Long, date: LocalDate, cost: Double) = OilTopUp(
        id = id, carId = 1, date = at(date), mileage = 60_000, volume = 0.5, cost = cost
    )

    fun valuation(id: Long, date: LocalDate, estimate: Double, min: Double? = null, max: Double? = null) =
        CarValuation(id = id, carId = 1, date = at(date), marketMin = min, marketMax = max, ownEstimate = estimate)

    fun source(
        car: Car? = car(),
        accidents: List<Accident> = emptyList(),
        breakdowns: List<Breakdown> = emptyList(),
        consumables: List<Consumable> = emptyList(),
        parts: List<Part> = emptyList(),
        refuelings: List<Refueling> = emptyList(),
        expenses: List<Expense> = emptyList(),
        documents: List<CarDocument> = emptyList(),
        fines: List<Fine> = emptyList(),
        tolls: List<TollPayment> = emptyList(),
        topUps: List<OilTopUp> = emptyList()
    ) = StatisticsSource(
        car = car, accidents = accidents, breakdowns = breakdowns, consumables = consumables, parts = parts,
        refuelings = refuelings, expenses = expenses, documents = documents, fines = fines,
        tollPayments = tolls, oilTopUps = topUps, oilEnabled = true
    )
}
