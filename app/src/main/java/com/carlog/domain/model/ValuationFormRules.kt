package com.carlog.domain.model

import com.carlog.util.toDecimalOrNull
import java.time.LocalDate

/**
 * Правила формы оценки рыночной стоимости (1.5.0). Чистые функции без IO (правило 9).
 *
 * Обязательны дата и оценка владельца. Диапазон рынка необязателен, но если начат —
 * нужны обе границы, и «от» не больше «до». Оценка владельца может быть вне диапазона:
 * машина в отличном состоянии стоит дороже рынка, и это не ошибка.
 */
object ValuationFormRules {

    fun estimateError(raw: String): String? {
        if (raw.isBlank()) return "Обязательное поле"
        return positiveError(raw)
    }

    fun marketMinError(minRaw: String, maxRaw: String): String? = when {
        minRaw.isBlank() && maxRaw.isBlank() -> null
        minRaw.isBlank() -> "Укажите обе границы рынка"
        else -> positiveError(minRaw)
    }

    fun marketMaxError(minRaw: String, maxRaw: String): String? {
        if (minRaw.isBlank() && maxRaw.isBlank()) return null
        if (maxRaw.isBlank()) return "Укажите обе границы рынка"
        positiveError(maxRaw)?.let { return it }
        val min = minRaw.toDecimalOrNull() ?: return null
        val max = maxRaw.toDecimalOrNull() ?: return null
        return if (min > max) "Меньше нижней границы" else null
    }

    fun dateError(date: LocalDate?, today: LocalDate): String? = when {
        date == null -> "Обязательное поле"
        date.isAfter(today) -> "Дата в будущем"
        else -> null
    }

    private fun positiveError(raw: String): String? {
        val value = raw.toDecimalOrNull()
        return if (value == null || value <= 0) "Введите сумму числом больше нуля" else null
    }
}
