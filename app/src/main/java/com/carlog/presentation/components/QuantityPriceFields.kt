package com.carlog.presentation.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.carlog.R
import com.carlog.domain.model.PriceMode
import com.carlog.domain.model.QuantityPrice
import com.carlog.domain.model.QuantityPriceInput
import com.carlog.util.formatCurrency

/**
 * Количество и цена позиции: «2 шаровые по 1 500» или «2 шаровые, 3 000 за обе».
 *
 * Пока штука одна, форма выглядит как раньше — одно поле цены. Со второй штуки появляется
 * переключатель «за штуку / за все», а под полем — пересчёт в обратную сторону, чтобы
 * было видно, какая сумма уйдёт в стоимость события. Хранится всегда сумма (см. [PriceMode]).
 *
 * Общий для окна запчасти события, окна расходника ТО и отдельной формы запчасти — та же
 * причина, что у [EventPartDialog]: копии одного блока расходились бы в поведении.
 *
 * @param priceLabel подпись поля цены, когда штука одна («Цена», «Стоимость»).
 * @param priceError текст ошибки под полем цены; null — ошибки нет.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuantityPriceFields(
    value: QuantityPriceInput,
    onValueChange: (QuantityPriceInput) -> Unit,
    priceLabel: String,
    modifier: Modifier = Modifier,
    priceError: String? = null
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        QuantityStepper(
            quantity = value.quantity,
            onQuantityChange = { onValueChange(value.withQuantity(it)) }
        )

        if (value.showsModeToggle) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                PriceMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = value.mode == mode,
                        onClick = { onValueChange(value.withMode(mode)) },
                        shape = SegmentedButtonDefaults.itemShape(index, PriceMode.entries.size)
                    ) {
                        Text(
                            stringResource(
                                when (mode) {
                                    PriceMode.PER_UNIT -> R.string.price_mode_per_unit
                                    PriceMode.TOTAL -> R.string.price_mode_total
                                }
                            )
                        )
                    }
                }
            }
        }

        val label = when {
            !value.showsModeToggle -> priceLabel
            value.mode == PriceMode.PER_UNIT -> stringResource(R.string.price_per_unit_label)
            else -> stringResource(R.string.price_total_label, value.quantity)
        }
        val hint = quantityPriceHint(value)

        OutlinedTextField(
            value = value.price,
            onValueChange = { onValueChange(value.withPrice(it)) },
            label = { Text(label) },
            isError = priceError != null,
            supportingText = when {
                priceError != null -> {
                    { Text(priceError) }
                }
                hint != null -> {
                    { Text(hint) }
                }
                else -> null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            visualTransformation = MoneyVisualTransformation,
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/** Пересчёт под полем цены: «Итого 3 000 ₽» или «По 1 500 ₽ за шт.» */
@Composable
private fun quantityPriceHint(value: QuantityPriceInput): String? {
    if (!value.showsModeToggle) return null
    val total = value.total ?: return null
    return when (value.mode) {
        PriceMode.PER_UNIT -> stringResource(R.string.price_hint_total, formatCurrency(total))
        PriceMode.TOTAL -> stringResource(
            R.string.price_hint_per_unit,
            formatCurrency(QuantityPrice.unitPrice(total, value.quantity))
        )
    }
}

/** Счётчик «−  N  +» с подписью; [max] — верхняя граница (по умолчанию [QuantityPrice.MAX]) */
@Composable
fun QuantityStepper(
    quantity: Int,
    onQuantityChange: (Int) -> Unit,
    label: String = stringResource(R.string.quantity_label),
    max: Int = QuantityPrice.MAX
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        FilledTonalIconButton(
            onClick = { onQuantityChange(quantity - 1) },
            enabled = quantity > QuantityPrice.MIN
        ) {
            Icon(Icons.Default.Remove, contentDescription = stringResource(R.string.quantity_decrease))
        }
        Text(
            text = quantity.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 40.dp)
        )
        FilledTonalIconButton(
            onClick = { onQuantityChange(quantity + 1) },
            enabled = quantity < max
        ) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.quantity_increase))
        }
    }
}

/**
 * Цена позиции для списков и карточек: «3 000 ₽» у одной штуки,
 * «2 × 1 500 ₽ = 3 000 ₽» у нескольких.
 */
@Composable
fun quantityPriceText(total: Double, quantity: Int): String =
    if (quantity > 1) {
        stringResource(
            R.string.quantity_price_line,
            quantity,
            formatCurrency(QuantityPrice.unitPrice(total, quantity)),
            formatCurrency(total)
        )
    } else {
        formatCurrency(total)
    }
