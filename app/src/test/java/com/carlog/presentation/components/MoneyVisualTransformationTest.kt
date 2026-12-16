package com.carlog.presentation.components

import androidx.compose.ui.text.AnnotatedString
import com.carlog.util.toDecimalOrNull
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyVisualTransformationTest {

    private val nbsp = MoneyVisualTransformation.SEPARATOR

    private fun shown(raw: String) = MoneyVisualTransformation.filter(AnnotatedString(raw)).text.text

    @Test
    fun `группирует целую часть по три цифры`() {
        assertEquals("1${nbsp}800${nbsp}000", shown("1800000"))
        assertEquals("15${nbsp}000", shown("15000"))
        assertEquals("1${nbsp}000", shown("1000"))
    }

    @Test
    fun `до четырёх цифр и пустое поле не меняются`() {
        assertEquals("", shown(""))
        assertEquals("7", shown("7"))
        assertEquals("999", shown("999"))
    }

    @Test
    fun `дробная часть не группируется`() {
        assertEquals("1${nbsp}800${nbsp}000,55", shown("1800000,55"))
        assertEquals("12${nbsp}345.6789", shown("12345.6789"))
        assertEquals("1${nbsp}234,", shown("1234,"))
    }

    @Test
    fun `нестандартный ввод показывается как есть`() {
        assertEquals("15 000", shown("15 000"))
        assertEquals("-1000", shown("-1000"))
        assertEquals("abc", shown("abc"))
    }

    @Test
    fun `курсор соответствует исходному тексту в обе стороны`() {
        val raw = "1800000,5"
        val transformed = MoneyVisualTransformation.filter(AnnotatedString(raw))
        val mapping = transformed.offsetMapping
        val shownText = transformed.text.text
        for (offset in 0..raw.length) {
            val t = mapping.originalToTransformed(offset)
            assertEquals("позиция $offset", offset, mapping.transformedToOriginal(t))
            // Слева от курсора — те же цифры, что и в исходном тексте
            assertEquals(raw.substring(0, offset), shownText.substring(0, t).replace(nbsp.toString(), ""))
        }
        assertEquals(shownText.length, mapping.originalToTransformed(raw.length))
        assertEquals(raw.length, mapping.transformedToOriginal(shownText.length))
        // Курсор на разделителе уходит к ближайшей цифре слева
        assertEquals(1, mapping.transformedToOriginal(2))
    }

    @Test
    fun `то, что видно в поле, разбирается в ту же сумму`() {
        assertEquals(1_800_000.5, shown("1800000,5").toDecimalOrNull()!!, 0.0)
    }
}
