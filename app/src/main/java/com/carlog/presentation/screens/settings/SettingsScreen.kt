package com.carlog.presentation.screens.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.carlog.R
import com.carlog.data.preferences.Currency
import com.carlog.data.preferences.ThemeMode
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToDataCheck: () -> Unit = {},
    onNavigateToDiagnostics: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val themeMode by viewModel.themeMode.collectAsState()
    val currency by viewModel.currency.collectAsState()
    val language by viewModel.language.collectAsState()
    val oilConsumptionEnabled by viewModel.oilConsumptionEnabled.collectAsState()
    val oilVolumeUnit by viewModel.oilVolumeUnit.collectAsState()
    val remindersEnabled by viewModel.remindersEnabled.collectAsState()
    val context = LocalContext.current
    // Разрешены ли уведомления — перепроверяем при возврате на экран (могли включить в системе)
    var notificationsAllowed by remember { mutableStateOf(notificationsAllowed(context)) }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                notificationsAllowed = notificationsAllowed(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> notificationsAllowed = granted && notificationsAllowed(context) }
    val onRemindersToggle: (Boolean) -> Unit = { enabled ->
        viewModel.setRemindersEnabled(enabled)
        if (enabled && !notificationsAllowed &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
        ) {
            permissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
        ) {
            // === Тема ===
            SettingsSection(title = "Внешний вид")

            ThemeSettingItem(
                selectedTheme = themeMode,
                onThemeSelected = { viewModel.setThemeMode(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // === Язык ===
            SettingsSection(title = "Язык")

            LanguageSettingItem(
                selectedLanguage = language,
                onLanguageSelected = { newLanguage ->
                    scope.launch {
                        viewModel.setLanguageAndWait(newLanguage)
                        (context as? Activity)?.recreate()
                    }
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // === Валюта ===
            SettingsSection(title = "Валюта")

            CurrencySettingItem(
                selectedCurrency = currency,
                onCurrencySelected = { viewModel.setCurrency(it) }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // === Функции ===
            SettingsSection(title = stringResource(R.string.settings_features_section))

            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_oil_consumption)) },
                supportingContent = { Text(stringResource(R.string.settings_oil_consumption_subtitle)) },
                trailingContent = {
                    Switch(
                        checked = oilConsumptionEnabled,
                        onCheckedChange = viewModel::setOilConsumptionEnabled
                    )
                },
                modifier = Modifier.clickable {
                    viewModel.setOilConsumptionEnabled(!oilConsumptionEnabled)
                }
            )

            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_reminders)) },
                supportingContent = {
                    Column {
                        Text(stringResource(R.string.settings_reminders_subtitle))
                        // Переключатель включён, а система уведомления не пропускает —
                        // иначе человек ждал бы напоминаний, которые не придут
                        if (remindersEnabled && !notificationsAllowed) {
                            Text(
                                text = stringResource(R.string.settings_reminders_blocked),
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.clickable { openNotificationSettings(context) }
                            )
                        }
                    }
                },
                trailingContent = {
                    Switch(checked = remindersEnabled, onCheckedChange = onRemindersToggle)
                },
                modifier = Modifier.clickable { onRemindersToggle(!remindersEnabled) }
            )

            // Единица — только когда учёт включён: без него объёмов масла нигде не видно
            if (oilConsumptionEnabled) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.settings_oil_unit)) },
                    supportingContent = {
                        Column {
                            Text(stringResource(R.string.settings_oil_unit_subtitle))
                            Spacer(Modifier.height(8.dp))
                            val units = com.carlog.domain.model.OilVolumeUnit.entries
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                units.forEachIndexed { index, unit ->
                                    SegmentedButton(
                                        selected = oilVolumeUnit == unit,
                                        onClick = { viewModel.setOilVolumeUnit(unit) },
                                        shape = SegmentedButtonDefaults.itemShape(index, units.size)
                                    ) {
                                        Text(
                                            stringResource(
                                                if (unit == com.carlog.domain.model.OilVolumeUnit.LITERS) R.string.oil_unit_liters_option
                                                else R.string.oil_unit_milliliters_option
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // === Данные ===
            SettingsSection(title = stringResource(R.string.settings_data_section))

            ListItem(
                headlineContent = { Text(stringResource(R.string.data_check_title)) },
                supportingContent = { Text(stringResource(R.string.data_check_subtitle)) },
                modifier = Modifier.clickable { onNavigateToDataCheck() }
            )

            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_diagnostics)) },
                supportingContent = { Text(stringResource(R.string.settings_diagnostics_subtitle)) },
                modifier = Modifier.clickable { onNavigateToDiagnostics() }
            )

            // === Ладога (раздел скрыт, если её нет и доступ не выдавался) ===
            LadogaAccessSection()

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // === О приложении ===
            SettingsSection(title = "О приложении")

            InfoItem(
                label = stringResource(R.string.settings_version),
                value = com.carlog.BuildConfig.VERSION_NAME
            )
            InfoItem(label = stringResource(R.string.settings_developer), value = stringResource(R.string.developer_name))
            
            LinkItem(
                label = stringResource(R.string.settings_drive2),
                url = "https://www.drive2.ru/users/sol2033/",
                icon = Icons.Default.DirectionsCar
            )
            
            LinkItem(
                label = stringResource(R.string.settings_repository),
                url = "https://github.com/sol2033/car-log",
                icon = Icons.Default.Code
            )
        }
    }
}

@Composable
fun SettingsSection(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(16.dp)
    )
}

@Composable
fun ThemeSettingItem(
    selectedTheme: ThemeMode,
    onThemeSelected: (ThemeMode) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_theme)) },
        supportingContent = { 
            Text(when (selectedTheme) {
                ThemeMode.LIGHT -> stringResource(R.string.theme_light)
                ThemeMode.DARK -> stringResource(R.string.theme_dark)
                ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
            })
        },
        modifier = Modifier.clickable { expanded = true }
    )

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false }
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.theme_light)) },
            onClick = {
                onThemeSelected(ThemeMode.LIGHT)
                expanded = false
            },
            trailingIcon = {
                if (selectedTheme == ThemeMode.LIGHT) {
                    RadioButton(selected = true, onClick = null)
                }
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.theme_dark)) },
            onClick = {
                onThemeSelected(ThemeMode.DARK)
                expanded = false
            },
            trailingIcon = {
                if (selectedTheme == ThemeMode.DARK) {
                    RadioButton(selected = true, onClick = null)
                }
            }
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.theme_system)) },
            onClick = {
                onThemeSelected(ThemeMode.SYSTEM)
                expanded = false
            },
            trailingIcon = {
                if (selectedTheme == ThemeMode.SYSTEM) {
                    RadioButton(selected = true, onClick = null)
                }
            }
        )
    }
}

@Composable
fun CurrencySettingItem(
    selectedCurrency: Currency,
    onCurrencySelected: (Currency) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_currency)) },
        supportingContent = { Text("${selectedCurrency.symbol} - ${selectedCurrency.displayName}") },
        modifier = Modifier.clickable { expanded = true }
    )

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false }
    ) {
        Currency.values().forEach { currency ->
            DropdownMenuItem(
                text = { Text("${currency.symbol} - ${currency.displayName}") },
                onClick = {
                    onCurrencySelected(currency)
                    expanded = false
                },
                trailingIcon = {
                    if (selectedCurrency == currency) {
                        RadioButton(selected = true, onClick = null)
                    }
                }
            )
        }
    }
}

@Composable
fun LanguageSettingItem(
    selectedLanguage: String,
    onLanguageSelected: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_language_title)) },
        supportingContent = { 
            Text(when (selectedLanguage) {
                "ru" -> "🇷🇺 Русский"
                "en" -> "🇬🇧 English"
                else -> "🇷🇺 Русский"
            })
        },
        modifier = Modifier.clickable { expanded = true }
    )

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false }
    ) {
        DropdownMenuItem(
            text = { 
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🇷🇺", fontSize = MaterialTheme.typography.titleLarge.fontSize)
                    Text(stringResource(R.string.language_russian))
                }
            },
            onClick = {
                onLanguageSelected("ru")
                expanded = false
            },
            trailingIcon = {
                if (selectedLanguage == "ru") {
                    RadioButton(selected = true, onClick = null)
                }
            }
        )
        DropdownMenuItem(
            text = { 
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🇬🇧", fontSize = MaterialTheme.typography.titleLarge.fontSize)
                    Text("English")
                }
            },
            onClick = {
                onLanguageSelected("en")
                expanded = false
            },
            trailingIcon = {
                if (selectedLanguage == "en") {
                    RadioButton(selected = true, onClick = null)
                }
            }
        )
    }
}

@Composable
fun InfoItem(label: String, value: String) {
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = { Text(value) }
    )
}

@Composable
fun LinkItem(
    label: String,
    url: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    val context = LocalContext.current
    
    ListItem(
        headlineContent = { Text(label) },
        supportingContent = { 
            Text(
                text = url,
                color = MaterialTheme.colorScheme.primary
            )
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        modifier = Modifier.clickable {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(intent)
            } catch (e: Exception) {
                Toast.makeText(context, "Cannot open link", Toast.LENGTH_SHORT).show()
            }
        }
    )
}

private fun notificationsAllowed(context: android.content.Context): Boolean =
    androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()

/** Системный экран уведомлений приложения: после отказа спросить из приложения уже нельзя */
private fun openNotificationSettings(context: android.content.Context) {
    val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
