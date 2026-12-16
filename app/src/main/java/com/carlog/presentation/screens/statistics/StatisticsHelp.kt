package com.carlog.presentation.screens.statistics

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.carlog.R

/**
 * Заголовок блока статистики со значком «?»: по нажатию — коротко и простыми словами, что
 * означают цифры и как их читать. Тексты — `stats_help_*` в строках (ru и en), разметка —
 * [HelpText].
 */
@Composable
fun StatTitle(
    title: String,
    @StringRes help: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleMedium,
    color: Color = Color.Unspecified
) {
    var showHelp by rememberSaveable { mutableStateOf(false) }
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text = title, style = style, color = color, modifier = Modifier.weight(1f))
        IconButton(onClick = { showHelp = true }, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                contentDescription = stringResource(R.string.stats_help_button),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
    if (showHelp) {
        AlertDialog(
            onDismissRequest = { showHelp = false },
            title = { Text(title) },
            text = { HelpBody(HelpText.parse(stringResource(help))) },
            confirmButton = {
                TextButton(onClick = { showHelp = false }) { Text(stringResource(R.string.stats_help_ok)) }
            }
        )
    }
}

@Composable
private fun HelpBody(blocks: List<HelpText.Block>) {
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        blocks.forEach { block ->
            when (block) {
                is HelpText.Block.Paragraph -> Text(
                    text = block.spans.annotated(),
                    style = MaterialTheme.typography.bodyMedium
                )
                is HelpText.Block.Bullets -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    block.items.forEach { item ->
                        Row(modifier = Modifier.padding(start = 4.dp)) {
                            Text("•", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(text = item.annotated(), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

private fun List<HelpText.Span>.annotated(): AnnotatedString = buildAnnotatedString {
    forEach { span ->
        if (span.bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(span.text) }
        else append(span.text)
    }
}

/**
 * Простая разметка текстов справки — строки ресурсов остаются читаемыми:
 * - пустая строка (`\n\n`) разделяет абзацы;
 * - строка, начинающаяся с `- `, — пункт списка (подряд идущие пункты — один список);
 * - `**слово**` — жирным (термин, который объясняется).
 * Чистая функция: проверяется тестом без устройства.
 */
object HelpText {

    data class Span(val text: String, val bold: Boolean)

    sealed interface Block {
        data class Paragraph(val spans: List<Span>) : Block
        data class Bullets(val items: List<List<Span>>) : Block
    }

    fun parse(raw: String): List<Block> {
        val blocks = mutableListOf<Block>()
        raw.replace("\r\n", "\n").split(Regex("\n\\s*\n")).forEach { chunk ->
            val paragraph = StringBuilder()
            val bullets = mutableListOf<List<Span>>()
            fun flushParagraph() {
                if (paragraph.isNotBlank()) blocks += Block.Paragraph(spans(paragraph.toString().trim()))
                paragraph.clear()
            }
            fun flushBullets() {
                if (bullets.isNotEmpty()) blocks += Block.Bullets(bullets.toList())
                bullets.clear()
            }
            chunk.lines().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
                if (line.startsWith("- ")) {
                    flushParagraph()
                    bullets += spans(line.removePrefix("- ").trim())
                } else {
                    flushBullets()
                    if (paragraph.isNotEmpty()) paragraph.append(' ')
                    paragraph.append(line)
                }
            }
            flushParagraph()
            flushBullets()
        }
        return blocks
    }

    /** `**…**` — жирным; непарная звёздочка остаётся как есть */
    fun spans(text: String): List<Span> {
        val result = mutableListOf<Span>()
        var rest = text
        while (true) {
            val open = rest.indexOf("**")
            val close = if (open >= 0) rest.indexOf("**", open + 2) else -1
            if (open < 0 || close < 0) {
                if (rest.isNotEmpty()) result += Span(rest, bold = false)
                return result
            }
            if (open > 0) result += Span(rest.substring(0, open), bold = false)
            result += Span(rest.substring(open + 2, close), bold = true)
            rest = rest.substring(close + 2)
        }
    }
}
