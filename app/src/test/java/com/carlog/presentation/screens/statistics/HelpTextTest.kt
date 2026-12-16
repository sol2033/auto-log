package com.carlog.presentation.screens.statistics

import com.carlog.presentation.screens.statistics.HelpText.Block
import com.carlog.presentation.screens.statistics.HelpText.Span
import org.junit.Assert.assertEquals
import org.junit.Test

/** Разметка текстов справки «?» в статистике */
class HelpTextTest {

    @Test
    fun `абзацы разделяются пустой строкой, строки абзаца склеиваются`() {
        val blocks = HelpText.parse("Первый\nабзац.\n\nВторой.")
        assertEquals(
            listOf(
                Block.Paragraph(listOf(Span("Первый абзац.", false))),
                Block.Paragraph(listOf(Span("Второй.", false)))
            ),
            blocks
        )
    }

    @Test
    fun `подряд идущие пункты — один список, абзац после списка отдельно`() {
        val blocks = HelpText.parse("Вступление.\n\n- раз\n- два\n\nИтог.")
        assertEquals(3, blocks.size)
        assertEquals(Block.Bullets(listOf(listOf(Span("раз", false)), listOf(Span("два", false)))), blocks[1])
        assertEquals(Block.Paragraph(listOf(Span("Итог.", false))), blocks[2])
    }

    @Test
    fun `список сразу после абзаца без пустой строки тоже отделяется`() {
        val blocks = HelpText.parse("По каждой категории:\n- цена")
        assertEquals(Block.Paragraph(listOf(Span("По каждой категории:", false))), blocks[0])
        assertEquals(Block.Bullets(listOf(listOf(Span("цена", false)))), blocks[1])
    }

    @Test
    fun `двойные звёздочки — жирным, непарные остаются как есть`() {
        assertEquals(
            listOf(Span("Потеря", true), Span(" — цена минус ", false), Span("оценка", true)),
            HelpText.spans("**Потеря** — цена минус **оценка**")
        )
        assertEquals(listOf(Span("5 ** 2", false)), HelpText.spans("5 ** 2"))
    }

    @Test
    fun `CRLF и лишние пробелы не ломают разбор`() {
        assertEquals(
            listOf(Block.Paragraph(listOf(Span("Текст", false))), Block.Bullets(listOf(listOf(Span("пункт", false))))),
            HelpText.parse("  Текст  \r\n\r\n  - пункт  ")
        )
    }
}
