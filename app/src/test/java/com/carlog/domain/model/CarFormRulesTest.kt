package com.carlog.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CarFormRulesTest {

    @Test
    fun `у новой машины объём бака обязателен`() {
        assertEquals("Обязательное поле", CarFormRules.volumeError("", required = true))
    }

    @Test
    fun `у старой машины пустой объём не мешает сохранить правку`() {
        assertNull(CarFormRules.volumeError("", required = false))
    }

    @Test
    fun `запятая из русской раскладки принимается`() {
        assertNull(CarFormRules.volumeError("42,5", required = true))
    }

    @Test
    fun `ноль, отрицательное и мусор отклоняются даже в необязательном поле`() {
        assertNotNull(CarFormRules.volumeError("0", required = false))
        assertNotNull(CarFormRules.volumeError("-5", required = false))
        assertNotNull(CarFormRules.volumeError("много", required = false))
    }

    @Test
    fun `пробег при покупке больше текущего отклоняется`() {
        assertNotNull(CarFormRules.purchaseMileageError("120 000", "100000"))
    }

    @Test
    fun `пробег при покупке равный текущему и меньший допустимы`() {
        assertNull(CarFormRules.purchaseMileageError("100000", "100000"))
        assertNull(CarFormRules.purchaseMileageError("50000", "100000"))
    }

    @Test
    fun `нечисловой ввод сравнением не проверяется — его ловит разбор поля`() {
        assertNull(CarFormRules.purchaseMileageError("много", "100000"))
        assertNull(CarFormRules.purchaseMileageError("", "100000"))
    }

    @Test
    fun `цена покупки необязательна`() {
        assertNull(CarFormRules.purchasePriceError(""))
        assertNull(CarFormRules.purchasePriceError("   "))
    }

    @Test
    fun `цена покупки принимает разряды и запятую`() {
        assertNull(CarFormRules.purchasePriceError("1 500 000"))
        assertNull(CarFormRules.purchasePriceError("850000,50"))
        assertNull(CarFormRules.purchasePriceError("0,01"))
    }

    @Test
    fun `нулевая, отрицательная и нечисловая цена отклоняются — на неё делятся расходы`() {
        assertNotNull(CarFormRules.purchasePriceError("0"))
        assertNotNull(CarFormRules.purchasePriceError("-100"))
        assertNotNull(CarFormRules.purchasePriceError("дорого"))
        assertNotNull(CarFormRules.purchasePriceError("NaN"))
    }
}
