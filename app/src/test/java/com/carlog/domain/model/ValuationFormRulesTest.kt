package com.carlog.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** Форма оценки рыночной стоимости (1.5.0, §9 бизнес-логики) */
class ValuationFormRulesTest {

    @Test
    fun `своя оценка обязательна и больше нуля`() {
        assertEquals("Обязательное поле", ValuationFormRules.estimateError(" "))
        assertEquals("Введите сумму числом больше нуля", ValuationFormRules.estimateError("0"))
        assertEquals("Введите сумму числом больше нуля", ValuationFormRules.estimateError("abc"))
        assertNull(ValuationFormRules.estimateError("1 250 000,50"))
    }

    @Test
    fun `диапазон рынка необязателен, но начатый — с обеими границами`() {
        assertNull(ValuationFormRules.marketMinError("", ""))
        assertNull(ValuationFormRules.marketMaxError("", ""))
        assertEquals("Укажите обе границы рынка", ValuationFormRules.marketMaxError("800000", ""))
        assertEquals("Укажите обе границы рынка", ValuationFormRules.marketMinError("", "900000"))
    }

    @Test
    fun `нижняя граница не больше верхней, равные — можно`() {
        assertEquals("Меньше нижней границы", ValuationFormRules.marketMaxError("900000", "800000"))
        assertNull(ValuationFormRules.marketMaxError("800000", "800000"))
        assertEquals("Введите сумму числом больше нуля", ValuationFormRules.marketMinError("-1", "5"))
    }

    @Test
    fun `дата оценки — не в будущем`() {
        val today = LocalDate.of(2026, 5, 1)
        assertNull(ValuationFormRules.dateError(today, today))
        assertEquals("Дата в будущем", ValuationFormRules.dateError(today.plusDays(1), today))
        assertEquals("Обязательное поле", ValuationFormRules.dateError(null, today))
    }
}
