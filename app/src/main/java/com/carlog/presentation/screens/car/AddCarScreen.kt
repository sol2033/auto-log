package com.carlog.presentation.screens.car

import com.carlog.util.PickerDates
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.carlog.R
import com.carlog.util.Attachments
import com.carlog.presentation.components.AttachmentsPicker
import com.carlog.presentation.components.MoneyVisualTransformation

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddCarScreen(
    onNavigateBack: () -> Unit,
    viewModel: AddCarViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsState()
    
    // Navigate back when saved
    LaunchedEffect(state.isSaved) {
        if (state.isSaved) {
            onNavigateBack()
        }
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        if (state.carId != null) stringResource(R.string.edit_car_title)
                        else stringResource(R.string.add_car)
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.saveCar() },
                        enabled = !state.isSaving
                    ) {
                        Icon(Icons.Default.Check, stringResource(R.string.save))
                    }
                }
            )
        }
    ) { paddingValues ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
                contentAlignment = androidx.compose.ui.Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
            // Required fields section
            Text(
                text = stringResource(R.string.basic_info),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            
            OutlinedTextField(
                value = state.brand,
                onValueChange = viewModel::updateBrand,
                label = { Text(stringResource(R.string.car_brand_required)) },
                isError = state.brandError != null,
                supportingText = state.brandError?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth()
            )
            
            OutlinedTextField(
                value = state.model,
                onValueChange = viewModel::updateModel,
                label = { Text(stringResource(R.string.car_model_required)) },
                isError = state.modelError != null,
                supportingText = state.modelError?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth()
            )
            
            OutlinedTextField(
                value = state.currentMileage,
                onValueChange = viewModel::updateCurrentMileage,
                label = { Text(stringResource(R.string.current_mileage_required)) },
                isError = state.mileageError != null,
                supportingText = state.mileageError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            
            // Purchase Date Picker
            var showDatePicker by remember { mutableStateOf(false) }
            val datePickerState = rememberDatePickerState(
                initialSelectedDateMillis = PickerDates.toPicker(state.purchaseDateMillis ?: System.currentTimeMillis())
            )
            
            OutlinedTextField(
                value = state.purchaseDate,
                onValueChange = {},
                readOnly = true,
                label = { Text(stringResource(R.string.car_purchase_date)) },
                isError = state.purchaseDateError != null,
                supportingText = state.purchaseDateError?.let { { Text(it) } },
                trailingIcon = {
                    IconButton(onClick = { showDatePicker = true }) {
                        Icon(Icons.Default.CalendarToday, contentDescription = stringResource(R.string.select_date))
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDatePicker = true }
            )
            
            if (showDatePicker) {
                DatePickerDialog(
                    onDismissRequest = { showDatePicker = false },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.updatePurchaseDate(
                                    datePickerState.selectedDateMillis?.let {
                                        PickerDates.fromPicker(it, state.purchaseDateMillis ?: System.currentTimeMillis())
                                    }
                                )
                                showDatePicker = false
                            }
                        ) {
                            Text("OK")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDatePicker = false }) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                ) {
                    DatePicker(state = datePickerState)
                }
            }
            
            OutlinedTextField(
                value = state.purchaseMileage,
                onValueChange = viewModel::updatePurchaseMileage,
                label = { Text(stringResource(R.string.car_purchase_mileage_required)) },
                isError = state.purchaseMileageError != null,
                supportingText = state.purchaseMileageError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )

            // Цена покупки — необязательна: по ней статистика считает расходы в % от стоимости машины
            OutlinedTextField(
                value = state.purchasePrice,
                onValueChange = viewModel::updatePurchasePrice,
                label = { Text(stringResource(R.string.car_purchase_price)) },
                isError = state.purchasePriceError != null,
                supportingText = {
                    Text(state.purchasePriceError ?: stringResource(R.string.car_purchase_price_hint))
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                visualTransformation = MoneyVisualTransformation,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            
            // Fuel Type Dropdown
            var fuelTypeExpanded by remember { mutableStateOf(false) }
            val fuelTypes = listOf(
                "Бензин",
                "Дизель",
                "Электро"
            )
            
            ExposedDropdownMenuBox(
                expanded = fuelTypeExpanded,
                onExpandedChange = { fuelTypeExpanded = !fuelTypeExpanded }
            ) {
                OutlinedTextField(
                    value = state.fuelType,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.fuel_type_required)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = fuelTypeExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor()
                )
                
                ExposedDropdownMenu(
                    expanded = fuelTypeExpanded,
                    onDismissRequest = { fuelTypeExpanded = false }
                ) {
                    fuelTypes.forEach { fuelType ->
                        DropdownMenuItem(
                            text = { Text(fuelType) },
                            onClick = {
                                viewModel.updateFuelType(fuelType)
                                fuelTypeExpanded = false
                            }
                        )
                    }
                }
            }
            
            // Gas Equipment (ГБО)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.car_has_gas_equipment),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Switch(
                    checked = state.hasGasEquipment,
                    onCheckedChange = { viewModel.updateHasGasEquipment(it) }
                )
            }
            
            // Gas Type (показывается только если ГБО установлено)
            if (state.hasGasEquipment) {
                var gasTypeExpanded by remember { mutableStateOf(false) }
                val gasTypes = listOf("Метан (CNG)", "Пропан-бутан")
                
                ExposedDropdownMenuBox(
                    expanded = gasTypeExpanded,
                    onExpandedChange = { gasTypeExpanded = !gasTypeExpanded }
                ) {
                    OutlinedTextField(
                        value = state.gasType ?: "",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(R.string.gas_type_required)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = gasTypeExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    
                    ExposedDropdownMenu(
                        expanded = gasTypeExpanded,
                        onDismissRequest = { gasTypeExpanded = false }
                    ) {
                        gasTypes.forEach { gasType ->
                            DropdownMenuItem(
                                text = { Text(gasType) },
                                onClick = {
                                    viewModel.updateGasType(gasType)
                                    gasTypeExpanded = false
                                }
                            )
                        }
                    }
                }
            }
            
            // Объём бака (у электро — ёмкость батареи): по нему считается пробег на баке.
            // Обязателен для новой машины; у заведённых до 1.4.0 его нет, и статистика просит указать
            val requiredMark = if (state.carId == null) " *" else ""
            val isElectricCar = state.fuelType == "Электро"
            OutlinedTextField(
                value = state.tankVolume,
                onValueChange = viewModel::updateTankVolume,
                label = {
                    Text(
                        stringResource(
                            if (isElectricCar) R.string.car_battery_capacity_label else R.string.car_tank_volume_label
                        ) + requiredMark
                    )
                },
                isError = state.tankVolumeError != null,
                supportingText = {
                    Text(state.tankVolumeError ?: stringResource(R.string.car_tank_volume_hint))
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth()
            )

            if (state.hasGasEquipment) {
                // Метан заправляют в м³; пропан заливают только до 80% баллона
                val isMethane = state.gasType?.contains("Метан") == true
                OutlinedTextField(
                    value = state.gasTankVolume,
                    onValueChange = viewModel::updateGasTankVolume,
                    label = {
                        Text(
                            stringResource(
                                if (isMethane) R.string.car_gas_tank_volume_cng_label
                                else R.string.car_gas_tank_volume_lpg_label
                            ) + requiredMark
                        )
                    },
                    isError = state.gasTankVolumeError != null,
                    supportingText = {
                        Text(
                            state.gasTankVolumeError ?: stringResource(
                                if (isMethane) R.string.car_tank_volume_hint
                                else R.string.car_gas_tank_volume_lpg_hint
                            )
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider()
            
            // Optional fields section
            Text(
                text = stringResource(R.string.car_additional_info),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            
            OutlinedTextField(
                value = state.year,
                onValueChange = viewModel::updateYear,
                label = { Text(stringResource(R.string.car_year)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            
            OutlinedTextField(
                value = state.color,
                onValueChange = viewModel::updateColor,
                label = { Text(stringResource(R.string.car_color)) },
                modifier = Modifier.fillMaxWidth()
            )
            
            OutlinedTextField(
                value = state.licensePlate,
                onValueChange = viewModel::updateLicensePlate,
                label = { Text(stringResource(R.string.license_plate)) },
                modifier = Modifier.fillMaxWidth()
            )
            
            OutlinedTextField(
                value = state.vin,
                onValueChange = viewModel::updateVin,
                label = { Text(stringResource(R.string.car_vin)) },
                modifier = Modifier.fillMaxWidth()
            )
            
            // Transmission Type Dropdown
            var transmissionExpanded by remember { mutableStateOf(false) }
            val transmissionTypes = listOf(
                "Автомат",
                "Механика",
                "Робот",
                "Вариатор"
            )
            
            ExposedDropdownMenuBox(
                expanded = transmissionExpanded,
                onExpandedChange = { transmissionExpanded = !transmissionExpanded }
            ) {
                OutlinedTextField(
                    value = state.transmissionType,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.transmission_type_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = transmissionExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    placeholder = { Text(stringResource(R.string.not_selected)) }
                )
                
                ExposedDropdownMenu(
                    expanded = transmissionExpanded,
                    onDismissRequest = { transmissionExpanded = false }
                ) {
                    transmissionTypes.forEach { transmission ->
                        DropdownMenuItem(
                            text = { Text(transmission) },
                            onClick = {
                                viewModel.updateTransmissionType(transmission)
                                transmissionExpanded = false
                            }
                        )
                    }
                }
            }
            
            // Drive Type Dropdown
            var driveTypeExpanded by remember { mutableStateOf(false) }
            val driveTypes = listOf(
                "Передний",
                "Задний",
                "Полный"
            )
            
            ExposedDropdownMenuBox(
                expanded = driveTypeExpanded,
                onExpandedChange = { driveTypeExpanded = !driveTypeExpanded }
            ) {
                OutlinedTextField(
                    value = state.driveType,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.drive_type_label)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = driveTypeExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    placeholder = { Text(stringResource(R.string.not_selected)) }
                )
                
                ExposedDropdownMenu(
                    expanded = driveTypeExpanded,
                    onDismissRequest = { driveTypeExpanded = false }
                ) {
                    driveTypes.forEach { driveType ->
                        DropdownMenuItem(
                            text = { Text(driveType) },
                            onClick = {
                                viewModel.updateDriveType(driveType)
                                driveTypeExpanded = false
                            }
                        )
                    }
                }
            }
            
            // Body Type Dropdown
            var bodyTypeExpanded by remember { mutableStateOf(false) }
            val bodyTypes = listOf(
                "Седан",
                "Хэтчбек",
                "Универсал",
                "Купе",
                "Кабриолет",
                "Родстер",
                "Тарга",
                "Лимузин",
                "Внедорожник",
                "Кроссовер",
                "Пикап",
                "Фургон",
                "Минивэн",
                "Микроавтобус",
                "Компактвэн"
            )
            
            ExposedDropdownMenuBox(
                expanded = bodyTypeExpanded,
                onExpandedChange = { bodyTypeExpanded = !bodyTypeExpanded }
            ) {
                OutlinedTextField(
                    value = state.bodyType,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.body_type)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = bodyTypeExpanded) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(),
                    placeholder = { Text(stringResource(R.string.not_selected)) }
                )
                
                ExposedDropdownMenu(
                    expanded = bodyTypeExpanded,
                    onDismissRequest = { bodyTypeExpanded = false }
                ) {
                    bodyTypes.forEach { bodyType ->
                        DropdownMenuItem(
                            text = { Text(bodyType) },
                            onClick = {
                                viewModel.updateBodyType(bodyType)
                                bodyTypeExpanded = false
                            }
                        )
                    }
                }
            }
            
            OutlinedTextField(
                value = state.engineModel,
                onValueChange = viewModel::updateEngineModel,
                label = { Text(stringResource(R.string.engine_model_label)) },
                modifier = Modifier.fillMaxWidth()
            )
            
            OutlinedTextField(
                value = state.engineVolume,
                onValueChange = viewModel::updateEngineVolume,
                label = { Text(stringResource(R.string.engine_volume_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = state.engineVolumeError != null,
                supportingText = state.engineVolumeError?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth()
            )

            // Объём между MIN и MAX щупа — для расхода масла, указанного «долей щупа».
            // Не обязателен: спросим при первом таком ответе, исправить можно в любой момент
            if (state.oilConsumptionEnabled && state.fuelType != "Электро") {
                OutlinedTextField(
                    value = if (state.oilDipstickVolumeUnknown) "" else state.oilDipstickVolume,
                    onValueChange = viewModel::updateOilDipstickVolume,
                    enabled = !state.oilDipstickVolumeUnknown,
                    label = { Text(stringResource(R.string.oil_dipstick_volume_label)) },
                    isError = state.oilDipstickVolumeError != null,
                    supportingText = {
                        Text(state.oilDipstickVolumeError ?: stringResource(R.string.oil_dipstick_volume_hint))
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.updateOilDipstickVolumeUnknown(!state.oilDipstickVolumeUnknown) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = state.oilDipstickVolumeUnknown,
                        onCheckedChange = viewModel::updateOilDipstickVolumeUnknown
                    )
                    Text(stringResource(R.string.oil_dipstick_unknown))
                }
                if (state.oilDipstickVolumeUnknown) {
                    Text(
                        text = stringResource(R.string.oil_dipstick_guess_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            
            AttachmentsPicker(
                attachments = state.photosPaths,
                onAdd = viewModel::addPhoto,
                onRemove = viewModel::removePhoto,
                title = stringResource(R.string.attachments_title),
                tileSize = 120.dp,
                mainAttachment = state.mainPhotoPath,
                onImageClick = viewModel::setMainPhoto
            )
            
            if (Attachments.images(state.photosPaths).isNotEmpty()) {
                Text(
                    text = stringResource(R.string.car_main_photo_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            
            HorizontalDivider(modifier = Modifier.padding(vertical = 16.dp))
            
            OutlinedTextField(
                value = state.notes,
                onValueChange = viewModel::updateNotes,
                label = { Text(stringResource(R.string.car_notes)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            
            // Error message
            if (state.error != null) {
                Text(
                    text = state.error!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            
            // Save button
            Button(
                onClick = { viewModel.saveCar() },
                enabled = !state.isSaving,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(
                        if (state.carId != null) stringResource(R.string.save_changes)
                        else stringResource(R.string.save)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }

    // Пробег в карточке уменьшили — то же предупреждение, что при ручном обновлении пробега
    state.lowerMileageConfirmation?.let { confirmation ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissLowerMileageConfirmation() },
            title = { Text(stringResource(R.string.lower_mileage_dialog_title)) },
            text = {
                Text(
                    if (confirmation.affectedRecordsCount > 0) {
                        stringResource(
                            R.string.lower_mileage_dialog_message_records,
                            confirmation.newMileage,
                            confirmation.currentMileage,
                            confirmation.maxRecordedMileage,
                            confirmation.affectedRecordsCount
                        )
                    } else {
                        stringResource(
                            R.string.lower_mileage_dialog_message,
                            confirmation.newMileage,
                            confirmation.currentMileage
                        )
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmLowerMileage() }) {
                    Text(stringResource(R.string.lower_mileage_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissLowerMileageConfirmation() }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
