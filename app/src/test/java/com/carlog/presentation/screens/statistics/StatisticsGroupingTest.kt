package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.Breakdown
import com.carlog.domain.model.Car
import com.carlog.domain.model.Consumable
import com.carlog.domain.model.Expense
import com.carlog.domain.model.MileageFilter
import com.carlog.domain.model.Part
import com.carlog.util.DateUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/**
 * Точки графиков и раскладка денег по типам — исправления 1.5.0.
 *
 * Год считался блоками назад от текущего месяца, а дата попадала в «ближайший» блок:
 * апрель уходил в «май-авг». Месяц давал 4 недели на 5 календарных. Отчётная диаграмма
 * типов брала тип события целиком, и ТО с расходниками числилось ремонтом.
 */
class StatisticsGroupingTest {

    private fun at(date: LocalDate) = DateUtils.startOfDayMillis(date) + 12 * 3_600_000L

    private val car = Car(
        id = 1, brand = "Lada", model = "Vesta", year = 2020, color = null, licensePlate = null,
        vin = null, engineModel = null, engineVolume = null, transmissionType = null, driveType = null,
        bodyType = null, fuelType = "Бензин", currentMileage = 100_000, purchaseMileage = 50_000,
        purchaseDate = at(LocalDate.of(2024, 1, 1)), mainPhotoPath = null, photosPaths = null,
        notes = null, createdAt = 0, updatedAt = 0
    )

    private fun source(
        expenses: List<Expense> = emptyList(),
        breakdowns: List<Breakdown> = emptyList(),
        consumables: List<Consumable> = emptyList(),
        parts: List<Part> = emptyList()
    ) = StatisticsSource(
        car = car, accidents = emptyList(), breakdowns = breakdowns, consumables = consumables,
        parts = parts, refuelings = emptyList(), expenses = expenses, documents = emptyList(),
        fines = emptyList(), tollPayments = emptyList(), oilTopUps = emptyList(), oilEnabled = false
    )

    private fun query(
        from: LocalDate,
        to: LocalDate,
        grouping: StatisticsGrouping,
        locale: Locale = Locale("ru")
    ) = StatisticsQuery(
        startDate = DateUtils.startOfDayMillis(from),
        endDate = DateUtils.endOfDayMillis(to),
        grouping = grouping,
        mileageFilter = MileageFilter.AllMileage,
        locale = locale
    )

    private fun expense(id: Long, date: LocalDate, cost: Double) = Expense(
        id = id, carId = 1, date = at(date), mileage = 90_000, category = "Мойка", cost = cost
    )

    private fun trend(src: StatisticsSource, q: StatisticsQuery) =
        StatisticsCalculator.calculate(src, q).general!!.costTrend

    // --- Год: блоки по 4 месяца от 1 января ---

    @Test
    fun `год в марте — блоки текущего года, траты в первом`() {
        val today = LocalDate.of(2027, 3, 14)
        val result = trend(
            source(expenses = listOf(expense(1, LocalDate.of(2027, 2, 10), 1_000.0))),
            query(LocalDate.of(2027, 1, 1), today, StatisticsGrouping.BY_FOUR_MONTHS)
        )
        // До правки точки были «апр-июл», «авг-ноя», «дек-мар» прошлого года
        assertEquals(listOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 5, 1), LocalDate.of(2027, 9, 1)),
            result.map { it.date })
        assertEquals(listOf(1_000.0, 0.0, 0.0), result.map { it.amount })
    }

    @Test
    fun `апрель — в блоке янв-апр, август — в май-авг`() {
        val result = trend(
            source(expenses = listOf(
                expense(1, LocalDate.of(2026, 4, 20), 100.0),
                expense(2, LocalDate.of(2026, 8, 20), 10.0),
                expense(3, LocalDate.of(2026, 9, 1), 1.0)
            )),
            query(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 14), StatisticsGrouping.BY_FOUR_MONTHS)
        )
        // До правки «ближайший блок» давал 0 / 110 / 1: апрель уезжал в май, август — в сентябрь
        assertEquals(listOf(100.0, 10.0, 1.0), result.map { it.amount })
    }

    // --- 6 месяцев: блоки по 2 месяца ---

    @Test
    fun `полгода — граничные месяцы блоков на своих местах`() {
        val today = LocalDate.of(2026, 12, 14)
        val result = trend(
            source(expenses = listOf(
                expense(1, LocalDate.of(2026, 8, 5), 100.0),   // июл-авг
                expense(2, LocalDate.of(2026, 10, 5), 10.0),   // сен-окт
                expense(3, LocalDate.of(2026, 12, 5), 1.0),    // ноя-дек
                expense(4, LocalDate.of(2026, 6, 20), 1_000.0) // хвост диапазона — к первому блоку
            )),
            query(today.minusMonths(6), today, StatisticsGrouping.BY_TWO_MONTHS)
        )
        assertEquals(listOf(1_100.0, 10.0, 1.0), result.map { it.amount })
    }

    // --- Недели ---

    @Test
    fun `месяц — все календарные недели, последняя не сливается с четвёртой`() {
        val today = LocalDate.of(2026, 12, 14) // понедельник
        val result = trend(
            source(expenses = listOf(
                expense(1, LocalDate.of(2026, 11, 20), 100.0),
                expense(2, today, 1.0)
            )),
            query(today.minusMonths(1), today, StatisticsGrouping.BY_WEEK_MONTH)
        )
        // 14.11 (сб) … 14.12 (пн): недели с 09.11, 16.11, 23.11, 30.11, 07.12, 14.12
        assertEquals(6, result.size)
        assertEquals(1.0, result.last().amount, 0.001)
        assertEquals(100.0, result[1].amount, 0.001)
        assertEquals("неделя 6", result.last().label)
    }

    @Test
    fun `две недели с первой записью на этой неделе — без пустой будущей недели`() {
        val today = LocalDate.of(2026, 12, 16) // среда
        val previousMonday = LocalDate.of(2026, 12, 7)
        val result = trend(
            source(expenses = listOf(expense(1, today, 50.0))),
            query(previousMonday, today, StatisticsGrouping.BY_WEEK_TWO_WEEKS)
        )
        // До правки первая запись сдвигала начало, и точки были «эта неделя» и «следующая»
        assertEquals(listOf(previousMonday, LocalDate.of(2026, 12, 14)), result.map { it.date })
        assertEquals(listOf(0.0, 50.0), result.map { it.amount })
    }

    // --- Типы обслуживания в отчёте ---

    @Test
    fun `ТО с расходниками в распределении по типам — это ТО, а не ремонт`() {
        val date = LocalDate.of(2026, 5, 10)
        val to = Breakdown(
            id = 7, carId = 1, title = "ТО", description = "", breakdownDate = at(date),
            breakdownMileage = 90_000,
            // Значение по умолчанию: у события с расходниками выбор типа скрыт
            maintenanceType = "REPAIR",
            linkedConsumableIds = listOf(70), partsCost = 3_000.0, totalCost = 3_000.0
        )
        val oil = Consumable(
            id = 70, carId = 1, category = "Масло в двигателе", manufacturer = null, articleNumber = null,
            installationMileage = 90_000, installationDate = at(date), replacementMileage = null,
            replacementDate = null, cost = 3_000.0, isInstalledAtService = false, serviceCost = null,
            volume = null, replacementIntervalMileage = null, replacementIntervalDays = null,
            isActive = true, notes = null, linkedMaintenanceId = 7, createdAt = 0, updatedAt = 0
        )
        val repairs = StatisticsCalculator.calculate(
            source(breakdowns = listOf(to), consumables = listOf(oil)),
            query(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), StatisticsGrouping.BY_MONTH_YEAR)
        ).repairs!!
        assertEquals(listOf("ТО" to 3_000.0), repairs.maintenanceTypeDistribution.map { it.category to it.amount })
    }

    // --- Запчасть события с датой вне периода события ---

    @Test
    fun `запчасть события с уехавшей датой не считается отдельной`() {
        val event = Breakdown(
            id = 5, carId = 1, title = "Ремонт", description = "",
            breakdownDate = at(LocalDate.of(2025, 12, 20)), breakdownMileage = 90_000,
            maintenanceType = "REPAIR", installedPartIds = listOf(50), partsCost = 4_000.0, totalCost = 4_000.0
        )
        // Дату запчасти поправили в модуле «Запчасти» — она уехала в следующий год
        val part = Part(
            id = 50, carId = 1, name = "Рычаг", installDate = at(LocalDate.of(2026, 1, 5)),
            installMileage = 90_000, installationType = "Сервис", price = 4_000.0, maintenanceType = "REPAIR"
        )
        val statistics = StatisticsCalculator.calculate(
            source(breakdowns = listOf(event), parts = listOf(part)),
            query(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), StatisticsGrouping.BY_MONTH_YEAR)
        )
        // До правки 4000 появлялись в 2026 году как «отдельная запчасть», хотя уже учтены в 2025
        assertEquals(null, statistics.general)
    }

    // --- Расходник события с датой или пробегом вне фильтра ---

    private fun maintenanceWithOil(oilDate: LocalDate, oilMileage: Int = 90_000): Pair<Breakdown, Consumable> {
        val event = Breakdown(
            id = 8, carId = 1, title = "ТО", description = "",
            breakdownDate = at(LocalDate.of(2026, 5, 31)), breakdownMileage = 90_000,
            maintenanceType = "REPAIR", linkedConsumableIds = listOf(80), partsCost = 5_000.0, totalCost = 5_000.0
        )
        // Дату или пробег масла поправили на его собственном экране
        val oil = Consumable(
            id = 80, carId = 1, category = "Масло в двигателе", manufacturer = null, articleNumber = null,
            installationMileage = oilMileage, installationDate = at(oilDate), replacementMileage = null,
            replacementDate = null, cost = 5_000.0, isInstalledAtService = false, serviceCost = null,
            volume = null, replacementIntervalMileage = null, replacementIntervalDays = null,
            isActive = true, notes = null, linkedMaintenanceId = 8, createdAt = 0, updatedAt = 0
        )
        return event to oil
    }

    @Test
    fun `расходник события с уехавшей датой остаётся в ТО события`() {
        val (event, oil) = maintenanceWithOil(oilDate = LocalDate.of(2026, 6, 2))
        val src = source(breakdowns = listOf(event), consumables = listOf(oil))

        val may = StatisticsCalculator.calculate(
            src, query(LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 31), StatisticsGrouping.BY_DATE)
        ).general!!
        // До правки за май было «Ремонты 5000»: расходник июня в состав события не попадал
        assertEquals(listOf("ТО" to 5_000.0), may.costDistribution.map { it.category to it.amount })

        // В июне денег нет: привязанный расходник учтён в стоимости майского события
        val june = StatisticsCalculator.calculate(
            src, query(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 30), StatisticsGrouping.BY_DATE)
        ).general!!
        assertEquals(0.0, june.totalCost, 0.001)
    }

    @Test
    fun `расходник события вне фильтра пробега остаётся в ТО события`() {
        val (event, oil) = maintenanceWithOil(oilDate = LocalDate.of(2026, 5, 31), oilMileage = 80_000)
        val statistics = StatisticsCalculator.calculate(
            source(breakdowns = listOf(event), consumables = listOf(oil)),
            query(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), StatisticsGrouping.BY_MONTH_YEAR)
                .copy(mileageFilter = MileageFilter.CustomRange(85_000, 95_000))
        ).general!!
        assertEquals(listOf("ТО" to 5_000.0), statistics.costDistribution.map { it.category to it.amount })
    }

    // --- Язык подписей ---

    @Test
    fun `подписи на английском — категории, недели и месяцы`() {
        val today = LocalDate.of(2026, 12, 14)
        val en = Locale.ENGLISH
        val src = source(expenses = listOf(expense(1, today, 10.0)))

        val general = StatisticsCalculator.calculate(
            src, query(today.minusMonths(1), today, StatisticsGrouping.BY_WEEK_MONTH, en)
        ).general!!
        assertEquals(listOf("Other expenses"), general.costDistribution.map { it.category })
        assertEquals("week 1", general.costTrend.first().label)
        assertEquals("December 2026", general.mostExpensiveMonth)

        val monthly = StatisticsCalculator.calculate(
            src, query(today.minusMonths(3), today, StatisticsGrouping.BY_MONTH, en)
        ).general!!
        assertEquals("Dec", monthly.costTrend.last().label)
    }
}
