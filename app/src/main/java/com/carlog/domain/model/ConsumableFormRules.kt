package com.carlog.domain.model

import com.carlog.util.DateUtils
import com.carlog.util.toMileageOrNull
import com.carlog.util.toDecimalOrNull

/**
 * Правила формы расходника: что именно спрашивать у пользователя для конкретной категории.
 *
 * Чистые функции без IO — так их проверяют тесты, а обе формы (отдельный расходник и диалог
 * внутри ТО) не расходятся в поведении: раньше диалог ТО требовал объём даже у фильтров.
 */
object ConsumableFormRules {

    /** Объём спрашиваем только у жидкостей: у фильтра или колодок литров не бывает */
    fun requiresVolume(category: String): Boolean =
        ConsumableCategories.FLUID_CATEGORIES.contains(category)

    /**
     * Количество штук спрашиваем у всего, что считается штуками (четыре свечи, две щётки),
     * но не у жидкостей: у них есть объём, и «2 масла» читалось бы как два масла в двигателе.
     */
    fun supportsQuantity(category: String): Boolean =
        category.isNotBlank() && !requiresVolume(category)

    /** У позиции «Другое» вместо категории показывается введённое пользователем название */
    fun requiresCustomName(category: String): Boolean =
        category == ConsumableCategories.OTHER

    /**
     * Напоминания о замене (интервалы по пробегу и сроку) есть у всего, кроме «Другого»:
     * разовая мелочь вроде герметика не заменяется по расписанию.
     */
    fun supportsReminders(category: String): Boolean =
        category != ConsumableCategories.OTHER

    /**
     * Категория уже занята другой позицией этого ТО: два масла в одном ТО — ошибка ввода.
     *
     * На «Другое» правило не распространяется: это не категория, а разовые позиции,
     * которых в одном ТО может быть сколько угодно (герметик, хомуты, промывка).
     */
    fun isDuplicateCategory(existingCategories: List<String>, category: String): Boolean =
        supportsReminders(category) && existingCategories.contains(category)

    /**
     * Можно ли добавить позицию в ТО по введённым в диалоге строкам.
     *
     * Интервал достаточно указать один: напоминание срабатывает по любому из них
     * (аккумулятор — только срок, колодки — только пробег, так же и в `DEFAULT_INTERVALS`).
     */
    fun canAdd(
        category: String,
        customName: String,
        cost: String,
        volume: String,
        intervalMileage: String,
        intervalDays: String
    ): Boolean {
        if (category.isBlank()) return false
        if (requiresCustomName(category) && customName.isBlank()) return false
        if (cost.toDecimalOrNull() == null) return false
        if (requiresVolume(category) && volume.toDecimalOrNull() == null) return false
        if (supportsReminders(category) &&
            parseInterval(intervalMileage) == null &&
            parseInterval(intervalDays) == null
        ) return false
        return true
    }

    /**
     * Интервал замены (км или дни): пробелы-разделители допустимы («10 000»), ноль — нет.
     * Раньше разбор шёл через `toIntOrNull`, и «10 000» или «10.000» молча превращались
     * в «интервала нет» — напоминание о замене пропадало без единого слова.
     */
    fun parseInterval(raw: String): Int? = raw.toMileageOrNull()?.takeIf { it > 0 }

    /** Ошибка необязательного поля интервала: пусто — можно, иначе целое число больше нуля */
    fun intervalError(raw: String): String? =
        if (raw.isBlank() || parseInterval(raw) != null) null else "Введите целое число больше нуля"

    /**
     * Объём, который подставить в новую карточку жидкости: из последней карточки той же
     * категории этой машины, а если её нет — из настроек категории. Пользователь всё равно
     * может его поправить. null — подставлять нечего (или категория не жидкость).
     */
    fun defaultVolume(
        category: String,
        sameCategoryHistory: List<Consumable>,
        settingsVolume: Double?
    ): Double? {
        if (!requiresVolume(category)) return null
        val previous = sameCategoryHistory
            .filter { it.category == category && (it.volume ?: 0.0) > 0 }
            .maxWithOrNull(compareBy({ it.installationMileage }, { it.installationDate }, { it.id }))
        return previous?.volume ?: settingsVolume
    }

    /**
     * Проверка даты и пробега замены. Замену часто вносят задним числом (ТО прошли неделю
     * назад, записали сегодня), поэтому оба значения вводятся, но не могут быть раньше
     * установки: иначе у интервала отрицательная длина, и расход масла/ресурс считаются
     * с минусом. Дата сравнивается по календарным дням — правило 2.
     */
    fun replacementProblem(
        installationMileage: Int,
        installationDate: Long,
        mileageRaw: String,
        replacementDate: Long
    ): ReplacementProblem? {
        val mileage = mileageRaw.toMileageOrNull() ?: return ReplacementProblem.MILEAGE_INVALID
        if (mileage < installationMileage) return ReplacementProblem.MILEAGE_BEFORE_INSTALL
        if (DateUtils.toLocalDate(replacementDate) < DateUtils.toLocalDate(installationDate)) {
            return ReplacementProblem.DATE_BEFORE_INSTALL
        }
        return null
    }
}

/** Почему дату или пробег замены нельзя принять — подпись выбирает экран (обе локали) */
enum class ReplacementProblem { MILEAGE_INVALID, MILEAGE_BEFORE_INSTALL, DATE_BEFORE_INSTALL }
