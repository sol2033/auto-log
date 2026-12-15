package com.carlog.presentation.screens.report

import androidx.annotation.StringRes
import com.carlog.R
import com.carlog.domain.model.MileageFilter
import com.carlog.presentation.screens.statistics.StatisticsCalculator
import com.carlog.presentation.screens.statistics.StatisticsGrouping
import com.carlog.presentation.screens.statistics.StatisticsQuery
import com.carlog.util.DateUtils
import java.time.LocalDate

/**
 * Модули отчёта: каждый — отдельный раздел PDF, который можно включить или выключить.
 *
 * Модульность нужна, потому что у отчёта разные читатели: себе — статистика, покупателю
 * машины — история ТО и ремонтов без цен на бензин, страховой — список ДТП.
 */
enum class ReportSection(val group: ReportSectionGroup) {
    CAR_INFO(ReportSectionGroup.CAR),

    STATS_GENERAL(ReportSectionGroup.STATISTICS),
    STATS_FUEL(ReportSectionGroup.STATISTICS),
    STATS_REPAIRS(ReportSectionGroup.STATISTICS),
    STATS_EXPENSES(ReportSectionGroup.STATISTICS),
    STATS_CONSUMABLES(ReportSectionGroup.STATISTICS),

    LIST_MAINTENANCE(ReportSectionGroup.JOURNALS),
    LIST_REPAIRS(ReportSectionGroup.JOURNALS),
    LIST_ACCIDENTS(ReportSectionGroup.JOURNALS),
    LIST_PARTS(ReportSectionGroup.JOURNALS),
    LIST_CONSUMABLES(ReportSectionGroup.JOURNALS),
    LIST_REFUELINGS(ReportSectionGroup.JOURNALS),
    LIST_EXPENSES(ReportSectionGroup.JOURNALS),
    LIST_DOCUMENTS(ReportSectionGroup.JOURNALS),
    LIST_FINES_TOLLS(ReportSectionGroup.JOURNALS);

    /**
     * У модулей документов, штрафов и платных дорог нет пробега — в отчёт по диапазону
     * пробега они не попадают (то же правило, что в статистике, §6.1 бизнес-логики).
     */
    val hasMileage: Boolean get() = this != LIST_DOCUMENTS && this != LIST_FINES_TOLLS

    companion object {
        /** Что отмечено при первом открытии: сведения о машине, общая статистика и история работ */
        val DEFAULT: Set<ReportSection> = setOf(
            CAR_INFO, STATS_GENERAL, LIST_MAINTENANCE, LIST_REPAIRS, LIST_ACCIDENTS
        )
    }
}

enum class ReportSectionGroup { CAR, STATISTICS, JOURNALS }

/** Название модуля — одно для экрана выбора и для заголовка раздела в PDF */
@get:StringRes
val ReportSection.titleRes: Int
    get() = when (this) {
        ReportSection.CAR_INFO -> R.string.report_section_car
        ReportSection.STATS_GENERAL -> R.string.report_section_stats_general
        ReportSection.STATS_FUEL -> R.string.report_section_stats_fuel
        ReportSection.STATS_REPAIRS -> R.string.report_section_stats_repairs
        ReportSection.STATS_EXPENSES -> R.string.report_section_stats_expenses
        ReportSection.STATS_CONSUMABLES -> R.string.report_section_stats_consumables
        ReportSection.LIST_MAINTENANCE -> R.string.report_section_list_maintenance
        ReportSection.LIST_REPAIRS -> R.string.report_section_list_repairs
        ReportSection.LIST_ACCIDENTS -> R.string.report_section_list_accidents
        ReportSection.LIST_PARTS -> R.string.report_section_list_parts
        ReportSection.LIST_CONSUMABLES -> R.string.report_section_list_consumables
        ReportSection.LIST_REFUELINGS -> R.string.report_section_list_refuelings
        ReportSection.LIST_EXPENSES -> R.string.report_section_list_expenses
        ReportSection.LIST_DOCUMENTS -> R.string.report_section_list_documents
        ReportSection.LIST_FINES_TOLLS -> R.string.report_section_list_fines
    }

/** За что строится отчёт */
sealed class ReportRange {
    object AllTime : ReportRange()

    /** Включительно с обеих сторон, по календарным дням устройства */
    data class Dates(val from: LocalDate, val to: LocalDate) : ReportRange()

    /** Включительно с обеих сторон, км */
    data class Mileage(val from: Int, val to: Int) : ReportRange()

    /** Диапазон осмысленный: начало не позже конца */
    val isValid: Boolean
        get() = when (this) {
            AllTime -> true
            is Dates -> !from.isAfter(to)
            is Mileage -> from in 0..to
        }
}

data class ReportOptions(
    val sections: Set<ReportSection> = ReportSection.DEFAULT,
    val range: ReportRange = ReportRange.AllTime,
    // Как и на экране статистики (с 1.4.1), ДТП по умолчанию в суммы не входят. На список
    // ДТП галочка не влияет: модуль «ДТП» выбирают ровно затем, чтобы аварии увидеть
    val includeAccidentsInStatistics: Boolean = false
)

/**
 * Диапазон отчёта — в запрос калькулятора статистики, тот же, что у экрана.
 *
 * «Всё время» и диапазон пробега берут даты с 2000 года (как «Всё время» на экране,
 * точки графика при этом начинаются с первой записи). Пробег — фильтром поверх дат.
 */
fun ReportRange.toStatisticsQuery(
    today: LocalDate,
    includeAccidents: Boolean,
    locale: java.util.Locale = java.util.Locale("ru")
): StatisticsQuery {
    val (from, to) = when (this) {
        is ReportRange.Dates -> from to to
        else -> ALL_TIME_START to today
    }
    val grouping = when (this) {
        is ReportRange.Dates -> StatisticsCalculator.groupingForRange(from, to)
        else -> StatisticsGrouping.BY_MONTH_YEAR
    }
    val mileageFilter = when (this) {
        is ReportRange.Mileage -> MileageFilter.CustomRange(this.from, this.to)
        else -> MileageFilter.AllMileage
    }
    return StatisticsQuery(
        startDate = DateUtils.startOfDayMillis(from),
        endDate = DateUtils.endOfDayMillis(to),
        grouping = grouping,
        mileageFilter = mileageFilter,
        excludeAccidents = !includeAccidents,
        locale = locale
    )
}

/** Попадает ли запись в диапазон отчёта. `mileage == null` — у записи нет пробега */
fun ReportRange.contains(date: Long, mileage: Int?): Boolean = when (this) {
    ReportRange.AllTime -> true
    is ReportRange.Dates -> DateUtils.toLocalDate(date).let { !it.isBefore(from) && !it.isAfter(to) }
    is ReportRange.Mileage -> mileage != null && mileage in from..to
}

private val ALL_TIME_START: LocalDate = LocalDate.of(2000, 1, 1)
