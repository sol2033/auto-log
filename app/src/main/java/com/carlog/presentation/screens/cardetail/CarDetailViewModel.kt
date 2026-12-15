package com.carlog.presentation.screens.cardetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carlog.data.backup.DataChangeNotifier
import com.carlog.data.repository.CarRepository
import com.carlog.data.repository.CarValuationRepository
import com.carlog.domain.model.CarValuation
import com.carlog.domain.model.ValuationFormRules
import com.carlog.util.DateUtils
import com.carlog.util.toDecimalOrNull
import com.carlog.util.toMoneyInput
import java.time.LocalDate
import com.carlog.domain.model.Car
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CarDetailViewModel @Inject constructor(
    private val carRepository: CarRepository,
    private val dataChangeNotifier: DataChangeNotifier,
    private val valuationRepository: CarValuationRepository
) : ViewModel() {

    // === Рыночная стоимость (1.5.0) ===

    /** Оценки машины, свежие первыми */
    private val _valuations = MutableStateFlow<List<CarValuation>>(emptyList())
    val valuations: StateFlow<List<CarValuation>> = _valuations.asStateFlow()

    /** Открытая форма оценки; null — закрыта */
    private val _valuationForm = MutableStateFlow<ValuationFormState?>(null)
    val valuationForm: StateFlow<ValuationFormState?> = _valuationForm.asStateFlow()

    private var valuationsCarId: Long? = null

    private fun observeValuations(carId: Long) {
        if (valuationsCarId == carId) return
        valuationsCarId = carId
        viewModelScope.launch {
            valuationRepository.getValuationsByCarId(carId).collect { _valuations.value = it }
        }
    }

    /**
     * Новая оценка: диапазон и оценка подставляются из последней — чаще всего их лишь
     * слегка поправляют. Дата — сегодня.
     */
    fun openNewValuation() {
        val latest = _valuations.value.firstOrNull()
        _valuationForm.value = ValuationFormState(
            dateMillis = System.currentTimeMillis(),
            marketMin = latest?.marketMin?.toMoneyInput() ?: "",
            marketMax = latest?.marketMax?.toMoneyInput() ?: "",
            ownEstimate = latest?.ownEstimate?.toMoneyInput() ?: ""
        )
    }

    fun editValuation(valuation: CarValuation) {
        _valuationForm.value = ValuationFormState(
            original = valuation,
            dateMillis = valuation.date,
            marketMin = valuation.marketMin?.toMoneyInput() ?: "",
            marketMax = valuation.marketMax?.toMoneyInput() ?: "",
            ownEstimate = valuation.ownEstimate.toMoneyInput(),
            notes = valuation.notes ?: ""
        )
    }

    fun dismissValuationForm() {
        _valuationForm.value = null
    }

    fun updateValuationForm(transform: (ValuationFormState) -> ValuationFormState) {
        _valuationForm.value = _valuationForm.value?.let(transform)
    }

    fun saveValuation(carId: Long) {
        val form = _valuationForm.value ?: return
        if (form.isSaving) return
        val today = LocalDate.now()
        val checked = form.copy(
            dateError = ValuationFormRules.dateError(DateUtils.toLocalDate(form.dateMillis), today),
            marketMinError = ValuationFormRules.marketMinError(form.marketMin, form.marketMax),
            marketMaxError = ValuationFormRules.marketMaxError(form.marketMin, form.marketMax),
            estimateError = ValuationFormRules.estimateError(form.ownEstimate)
        )
        if (checked.hasErrors) {
            _valuationForm.value = checked
            return
        }
        _valuationForm.value = checked.copy(isSaving = true)
        viewModelScope.launch {
            try {
                val now = System.currentTimeMillis()
                val original = checked.original
                if (original != null) {
                    // copy, а не новая запись: createdAt и id должны уцелеть (правило 1)
                    valuationRepository.updateValuation(
                        original.copy(
                            date = checked.dateMillis,
                            marketMin = checked.marketMin.toDecimalOrNull(),
                            marketMax = checked.marketMax.toDecimalOrNull(),
                            ownEstimate = checked.ownEstimate.toDecimalOrNull()!!,
                            notes = checked.notes.ifBlank { null },
                            updatedAt = now
                        )
                    )
                } else {
                    valuationRepository.insertValuation(
                        CarValuation(
                            carId = carId,
                            date = checked.dateMillis,
                            marketMin = checked.marketMin.toDecimalOrNull(),
                            marketMax = checked.marketMax.toDecimalOrNull(),
                            ownEstimate = checked.ownEstimate.toDecimalOrNull()!!,
                            notes = checked.notes.ifBlank { null },
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
                dataChangeNotifier.notifyDataChanged()
                _valuationForm.value = null
            } catch (e: Exception) {
                _valuationForm.value = checked.copy(isSaving = false, saveError = e.message)
            }
        }
    }

    fun deleteValuation(valuation: CarValuation) {
        viewModelScope.launch {
            valuationRepository.deleteValuation(valuation)
            dataChangeNotifier.notifyDataChanged()
        }
    }

    private val _uiState = MutableStateFlow<CarDetailUiState>(CarDetailUiState.Loading)
    val uiState: StateFlow<CarDetailUiState> = _uiState.asStateFlow()

    private val _showDeleteDialog = MutableStateFlow(false)
    val showDeleteDialog: StateFlow<Boolean> = _showDeleteDialog.asStateFlow()
    
    private val _showUpdateMileageDialog = MutableStateFlow(false)
    val showUpdateMileageDialog: StateFlow<Boolean> = _showUpdateMileageDialog.asStateFlow()
    
    private val _showMileageInputDialog = MutableStateFlow(false)
    val showMileageInputDialog: StateFlow<Boolean> = _showMileageInputDialog.asStateFlow()

    // Введённый пробег меньше текущего: ждём подтверждения пользователя (null — подтверждение не нужно)
    private val _lowerMileageConfirmation = MutableStateFlow<LowerMileageConfirmation?>(null)
    val lowerMileageConfirmation: StateFlow<LowerMileageConfirmation?> =
        _lowerMileageConfirmation.asStateFlow()

    fun loadCar(carId: Long) {
        observeValuations(carId)
        viewModelScope.launch {
            try {
                carRepository.getCarById(carId).collect { car ->
                    if (car != null) {
                        _uiState.value = CarDetailUiState.Success(car)
                    } else {
                        _uiState.value = CarDetailUiState.Error("Автомобиль не найден")
                    }
                }
            } catch (e: Exception) {
                _uiState.value = CarDetailUiState.Error(e.message ?: "Неизвестная ошибка")
            }
        }
    }

    fun showDeleteConfirmation() {
        _showDeleteDialog.value = true
    }

    fun dismissDeleteDialog() {
        _showDeleteDialog.value = false
    }
    
    fun showUpdateMileageDialog() {
        _showUpdateMileageDialog.value = true
    }
    
    fun dismissUpdateMileageDialog() {
        _showUpdateMileageDialog.value = false
    }
    
    fun showMileageInputDialog() {
        _showMileageInputDialog.value = true
    }
    
    fun dismissMileageInputDialog() {
        _showMileageInputDialog.value = false
        _lowerMileageConfirmation.value = null
    }

    /**
     * Сохранение пробега из диалога ручного обновления.
     * Пробег больше или равный текущему сохраняется сразу; меньший — только после подтверждения
     * (диалог-предупреждение, см. [confirmLowerMileage]).
     */
    fun submitMileage(car: Car, newMileage: Int) {
        if (newMileage >= car.currentMileage) {
            updateMileage(car.id, newMileage)
            dismissMileageInputDialog()
            return
        }

        viewModelScope.launch {
            try {
                _lowerMileageConfirmation.value = LowerMileageConfirmation(
                    carId = car.id,
                    newMileage = newMileage,
                    currentMileage = car.currentMileage,
                    maxRecordedMileage = carRepository.getMaxRecordedMileage(car.id),
                    affectedRecordsCount = carRepository.getRecordsCountAboveMileage(car.id, newMileage)
                )
            } catch (e: Exception) {
                _uiState.value = CarDetailUiState.Error(e.message ?: "Ошибка при обновлении пробега")
            }
        }
    }

    fun dismissLowerMileageConfirmation() {
        _lowerMileageConfirmation.value = null
    }

    // Пользователь подтвердил уменьшение: пробег записей прижимается к новому значению
    fun confirmLowerMileage() {
        val confirmation = _lowerMileageConfirmation.value ?: return
        viewModelScope.launch {
            try {
                carRepository.lowerMileageWithRecords(confirmation.carId, confirmation.newMileage)
                // Уведомляем об изменении данных для авто-бэкапа
                dataChangeNotifier.notifyDataChanged()
                _lowerMileageConfirmation.value = null
                _showMileageInputDialog.value = false
            } catch (e: Exception) {
                _uiState.value = CarDetailUiState.Error(e.message ?: "Ошибка при обновлении пробега")
            }
        }
    }

    fun deleteCar(car: Car, onDeleted: () -> Unit) {
        viewModelScope.launch {
            try {
                carRepository.deleteCar(car)
                // Уведомляем об изменении данных для авто-бэкапа
                dataChangeNotifier.notifyDataChanged()
                _showDeleteDialog.value = false
                onDeleted()
            } catch (e: Exception) {
                _uiState.value = CarDetailUiState.Error(e.message ?: "Ошибка при удалении")
            }
        }
    }

    fun updateMileage(carId: Long, newMileage: Int) {
        viewModelScope.launch {
            try {
                carRepository.updateMileage(carId, newMileage)
                // Уведомляем об изменении данных для авто-бэкапа
                dataChangeNotifier.notifyDataChanged()
            } catch (e: Exception) {
                _uiState.value = CarDetailUiState.Error(e.message ?: "Ошибка при обновлении пробега")
            }
        }
    }
}

/**
 * Данные для предупреждения об уменьшении пробега.
 * @property affectedRecordsCount сколько записей машины имеют пробег больше нового значения —
 * их пробег будет уменьшен до него.
 */
data class LowerMileageConfirmation(
    val carId: Long,
    val newMileage: Int,
    val currentMileage: Int,
    val maxRecordedMileage: Int,
    val affectedRecordsCount: Int
)

sealed class CarDetailUiState {
    object Loading : CarDetailUiState()
    data class Success(val car: Car) : CarDetailUiState()
    data class Error(val message: String) : CarDetailUiState()
}

/** Форма оценки рыночной стоимости (1.5.0) */
data class ValuationFormState(
    /** Редактируемая оценка; null — новая */
    val original: CarValuation? = null,
    val dateMillis: Long = System.currentTimeMillis(),
    val marketMin: String = "",
    val marketMax: String = "",
    val ownEstimate: String = "",
    val notes: String = "",
    val dateError: String? = null,
    val marketMinError: String? = null,
    val marketMaxError: String? = null,
    val estimateError: String? = null,
    val saveError: String? = null,
    val isSaving: Boolean = false
) {
    val hasErrors: Boolean
        get() = dateError != null || marketMinError != null || marketMaxError != null || estimateError != null
}
