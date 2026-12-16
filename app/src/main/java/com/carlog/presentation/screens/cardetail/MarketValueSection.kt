package com.carlog.presentation.screens.cardetail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.carlog.R
import com.carlog.domain.model.CarValuation
import com.carlog.util.DateUtils
import com.carlog.util.PickerDates
import com.carlog.util.formatCurrency
import java.time.format.DateTimeFormatter
import com.carlog.presentation.components.MoneyVisualTransformation

private val valuationDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")

private fun formatValuationDate(millis: Long): String = DateUtils.toLocalDate(millis).format(valuationDateFormat)

/**
 * Рыночная стоимость в карточке машины (1.5.0): последняя оценка, кнопка «Обновить оценку»
 * и вся история с правкой и удалением. По ней статистика считает амортизацию.
 */
@Composable
fun MarketValueSection(
    valuations: List<CarValuation>,
    onAdd: () -> Unit,
    onEdit: (CarValuation) -> Unit,
    onDelete: (CarValuation) -> Unit
) {
    var showHistory by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<CarValuation?>(null) }
    val latest = valuations.firstOrNull()

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.valuation_section_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            if (latest == null) {
                Text(
                    text = stringResource(R.string.valuation_section_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                InfoRow(label = stringResource(R.string.valuation_own_estimate), value = formatCurrency(latest.ownEstimate))
                if (latest.marketMin != null && latest.marketMax != null) {
                    InfoRow(
                        label = stringResource(R.string.valuation_market_range),
                        value = "${formatCurrency(latest.marketMin)} – ${formatCurrency(latest.marketMax)}"
                    )
                }
                InfoRow(label = stringResource(R.string.valuation_date), value = formatValuationDate(latest.date))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAdd) {
                    Text(stringResource(if (latest == null) R.string.valuation_add else R.string.valuation_update))
                }
                if (valuations.isNotEmpty()) {
                    OutlinedButton(onClick = { showHistory = !showHistory }) {
                        Text(stringResource(R.string.valuation_history, valuations.size))
                    }
                }
            }
            if (showHistory) {
                HorizontalDivider()
                valuations.forEach { valuation ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEdit(valuation) },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${formatValuationDate(valuation.date)} · ${formatCurrency(valuation.ownEstimate)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (valuation.marketMin != null && valuation.marketMax != null) {
                                Text(
                                    text = stringResource(
                                        R.string.valuation_market_range_value,
                                        formatCurrency(valuation.marketMin),
                                        formatCurrency(valuation.marketMax)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            valuation.notes?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = { onEdit(valuation) }) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit))
                        }
                        IconButton(onClick = { pendingDelete = valuation }) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { valuation ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.valuation_delete_title)) },
            text = {
                Text(stringResource(R.string.valuation_delete_text, formatValuationDate(valuation.date), formatCurrency(valuation.ownEstimate)))
            },
            confirmButton = {
                TextButton(onClick = {
                    onDelete(valuation)
                    pendingDelete = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

/** Форма оценки: дата, диапазон рынка (необязателен), своя оценка (обязательна), заметка */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ValuationFormDialog(
    state: ValuationFormState,
    onChange: ((ValuationFormState) -> ValuationFormState) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        // Тап мимо окна не должен молча выбрасывать набранные суммы — только «Отмена»
        properties = DialogProperties(dismissOnClickOutside = false),
        title = {
            Text(stringResource(if (state.original == null) R.string.valuation_form_title_new else R.string.valuation_form_title_edit))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = formatValuationDate(state.dateMillis),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.valuation_date)) },
                    isError = state.dateError != null,
                    supportingText = state.dateError?.let { { Text(it) } },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Default.CalendarToday, contentDescription = stringResource(R.string.select_date))
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = stringResource(R.string.valuation_market_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MoneyField(
                        value = state.marketMin,
                        label = stringResource(R.string.valuation_market_from),
                        error = state.marketMinError,
                        onValueChange = { v -> onChange { it.copy(marketMin = v, marketMinError = null, marketMaxError = null) } },
                        modifier = Modifier.weight(1f)
                    )
                    MoneyField(
                        value = state.marketMax,
                        label = stringResource(R.string.valuation_market_to),
                        error = state.marketMaxError,
                        onValueChange = { v -> onChange { it.copy(marketMax = v, marketMinError = null, marketMaxError = null) } },
                        modifier = Modifier.weight(1f)
                    )
                }
                MoneyField(
                    value = state.ownEstimate,
                    label = stringResource(R.string.valuation_own_estimate_required),
                    error = state.estimateError,
                    supporting = stringResource(R.string.valuation_own_estimate_hint),
                    onValueChange = { v -> onChange { it.copy(ownEstimate = v, estimateError = null) } },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.notes,
                    onValueChange = { v -> onChange { it.copy(notes = v) } },
                    label = { Text(stringResource(R.string.notes)) },
                    modifier = Modifier.fillMaxWidth()
                )
                state.saveError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !state.isSaving) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = PickerDates.toPicker(state.dateMillis))
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { picked ->
                        onChange { it.copy(dateMillis = PickerDates.fromPicker(picked, it.dateMillis), dateError = null) }
                    }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text(stringResource(R.string.cancel)) }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun MoneyField(
    value: String,
    label: String,
    error: String?,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = (error ?: supporting)?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        visualTransformation = MoneyVisualTransformation,
        singleLine = true,
        modifier = modifier
    )
}
