package com.carlog.presentation.screens.statistics

import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/**
 * Подписи, которые калькулятор статистики вшивает в результат: категории расходов, «неделя N»,
 * названия месяцев. Калькулятор — чистая функция без Context, поэтому язык приходит в запросе
 * ([StatisticsQuery.locale]), а не из ресурсов.
 *
 * До 1.5.0 подписи были только русскими (и месяцы — через `Locale("ru")`), и в английском
 * интерфейсе графики оставались на русском.
 */
internal class StatisticsLabels(locale: Locale) {
    private val english = locale.language == "en"
    private val monthLocale = if (english) Locale.ENGLISH else Locale("ru")

    val maintenance = if (english) "Maintenance" else "ТО"
    val repairs = if (english) "Repairs" else "Ремонты"
    val modifications = if (english) "Tuning" else "Тюнинг"
    val services = if (english) "Service work" else "Услуги сервисов"
    val fuel = if (english) "Fuel" else "Топливо"
    val otherExpenses = if (english) "Other expenses" else "Прочие расходы"
    val documents = if (english) "Insurance and taxes" else "Страховка и налоги"
    val fines = if (english) "Fines" else "Штрафы"
    val tolls = if (english) "Toll roads" else "Платные дороги"
    val accidents = if (english) "Accidents" else "ДТП"
    val parts = if (english) "Parts" else "Запчасти"
    val labor = if (english) "Labor" else "Работа"
    val repair = if (english) "Repair" else "Ремонт"

    fun week(number: Int): String = if (english) "week $number" else "неделя $number"

    fun monthShort(month: Month): String = month.getDisplayName(TextStyle.SHORT, monthLocale)

    // У английского нет отдельной «standalone»-формы: JDK отдаёт на неё номер месяца
    fun monthFull(month: Month): String =
        month.getDisplayName(if (english) TextStyle.FULL else TextStyle.FULL_STANDALONE, monthLocale)
}
