package com.carlog.domain.model

import com.carlog.util.toDecimalOrNull
import com.carlog.util.toMileageOrNull

/**
 * Правила формы автомобиля. Чистые функции без IO (правило 9).
 */
object CarFormRules {

    /**
     * Ошибка поля объёма (бак, баллон, батарея).
     *
     * Обязательно только при добавлении машины: у машин, заведённых до 1.4.0, объёма нет,
     * и требовать его при любой правке карточки (сменили цвет — введи бак) незачем —
     * статистика сама попросит его указать.
     */
    fun volumeError(raw: String, required: Boolean): String? {
        if (raw.isBlank()) return if (required) "Обязательное поле" else null
        val value = raw.toDecimalOrNull()
        return if (value == null || value <= 0) "Введите положительное число" else null
    }

    /**
     * Пробег при покупке не может быть больше текущего: иначе «пробег с покупки» отрицательный,
     * и средний пробег в день в статистике уходил в минус. Разбор ввода — на совести
     * `BreakdownFormRules.mileageError`, здесь только сравнение разобранных значений.
     */
    fun purchaseMileageError(purchaseRaw: String, currentRaw: String): String? {
        val purchase = purchaseRaw.toMileageOrNull() ?: return null
        val current = currentRaw.toMileageOrNull() ?: return null
        return if (purchase > current) "Больше текущего пробега" else null
    }

    /**
     * Цена покупки необязательна, но если указана — положительное число: на неё делятся
     * расходы в статистике («топливо — 5% стоимости машины»), и ноль дал бы деление на ноль.
     * Разбор — тот же, что у денежных полей (`toDecimalOrNull`: запятая, «1 500 000»).
     */
    fun purchasePriceError(raw: String): String? {
        if (raw.isBlank()) return null
        val value = raw.toDecimalOrNull()
        return if (value == null || value <= 0) "Введите сумму числом больше нуля" else null
    }
}
