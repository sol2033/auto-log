package com.carlog.presentation.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Разделение разрядов в денежных полях: набираешь «1800000» — видишь «1 800 000».
 *
 * Меняется только **отображение**: в состоянии формы остаётся то, что набрано, без пробелов,
 * поэтому разбор (`toDecimalOrNull`) и проверки полей не меняются. Группируется лишь целая
 * часть обычного числа («1800000», «1800000,5», «1800000.»); всё остальное (вставленное
 * «15 000», минус, буквы) показывается как есть — поле само подсветит ошибку.
 */
object MoneyVisualTransformation : VisualTransformation {

    /** Неразрывный пробел: число не переносится по разрядам */
    const val SEPARATOR = ' '

    private val plainNumber = Regex("""\d+([.,]\d*)?""")

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (!plainNumber.matches(raw)) return TransformedText(text, OffsetMapping.Identity)
        val intLength = raw.indexOfFirst { it == '.' || it == ',' }.let { if (it < 0) raw.length else it }
        if (intLength <= 3) return TransformedText(text, OffsetMapping.Identity)

        val grouped = buildString {
            raw.forEachIndexed { index, c ->
                if (isSeparatorBefore(index, intLength)) append(SEPARATOR)
                append(c)
            }
        }
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = offset + separatorsBefore(offset, intLength)

            override fun transformedToOriginal(offset: Int): Int {
                // Наибольшая исходная позиция, которая не правее указанной
                var original = 0
                while (original < raw.length && originalToTransformed(original + 1) <= offset) original++
                return original
            }
        }
        return TransformedText(AnnotatedString(grouped), mapping)
    }

    /** Пробел ставится перед цифрой целой части, после которой до конца целой части кратно трём цифр */
    private fun isSeparatorBefore(index: Int, intLength: Int): Boolean =
        index in 1 until intLength && (intLength - index) % 3 == 0

    private fun separatorsBefore(offset: Int, intLength: Int): Int =
        (1 until minOf(offset, intLength)).count { isSeparatorBefore(it, intLength) }
}
