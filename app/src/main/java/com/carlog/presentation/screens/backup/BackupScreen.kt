package com.carlog.presentation.screens.backup

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.carlog.R
import com.carlog.presentation.screens.settings.CloudBackupSection
import com.carlog.presentation.screens.settings.SettingsSection
import com.carlog.presentation.screens.settings.SettingsViewModel
import com.carlog.util.AppRestart
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onNavigateBack: () -> Unit,
    onNavigateToRestoreBackup: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val cloudBackupState by viewModel.cloudBackupState.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Возврат из системного диалога «работа в фоне»: подсказка должна исчезнуть сразу,
    // а не при следующем открытии экрана
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshCloudBackupState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    
    var isExporting by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }

    // Точка отката появляется после восстановления — и после перезапуска её видно здесь
    var rollbackPointTime by remember { mutableStateOf<Long?>(null) }
    var showRollbackDialog by remember { mutableStateOf(false) }
    var isRollingBack by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { rollbackPointTime = viewModel.rollbackPointTime() }
    
    // Лончер для экспорта
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        uri?.let {
            scope.launch {
                isExporting = true
                try {
                    val outputStream = context.contentResolver.openOutputStream(uri)
                    if (outputStream != null) {
                        val result = viewModel.exportDatabase(outputStream)
                        if (result.isSuccess) {
                            Toast.makeText(context, context.getString(R.string.export_success), Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(context, restoreErrorMessage(context, result.exceptionOrNull(), R.string.export_failed), Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, context.getString(R.string.generic_error, e.message ?: ""), Toast.LENGTH_LONG).show()
                } finally {
                    isExporting = false
                }
            }
        }
    }
    
    // Лончер для импорта
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            scope.launch {
                isImporting = true
                try {
                    val inputStream = context.contentResolver.openInputStream(uri)
                    if (inputStream != null) {
                        val result = viewModel.importDatabase(inputStream)
                        if (result.isSuccess) {
                            val photosRestored = result.getOrNull() ?: 0
                            val message = if (photosRestored > 0) {
                                context.getString(R.string.import_success_photos, photosRestored)
                            } else {
                                context.getString(R.string.import_success)
                            }
                            Toast.makeText(
                                context,
                                message,
                                Toast.LENGTH_LONG
                            ).show()
                            // Полный перезапуск процесса — БД была подменена под работающим приложением
                            AppRestart.restart(context)
                        } else {
                            Toast.makeText(context, restoreErrorMessage(context, result.exceptionOrNull(), R.string.import_failed), Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, context.getString(R.string.generic_error, e.message ?: ""), Toast.LENGTH_LONG).show()
                } finally {
                    isImporting = false
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_screen_title)) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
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
            // === Облачное резервное копирование (Яндекс.Диск) ===
            CloudBackupSection(
                cloudBackupState = cloudBackupState,
                onConnectYandex = {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(viewModel.getYandexAuthUrl()))
                    context.startActivity(intent)
                },
                onAutoBackupToggle = { enabled ->
                    viewModel.setAutoBackupEnabled(enabled)
                },
                onAutoDeleteToggle = { enabled ->
                    viewModel.setAutoDeleteOldBackups(enabled)
                },
                onWifiOnlyToggle = { enabled ->
                    viewModel.setWifiOnly(enabled)
                },
                onManualBackup = {
                    viewModel.createManualBackup()
                },
                onRestoreBackup = {
                    onNavigateToRestoreBackup()
                },
                onDismissBatteryHint = {
                    viewModel.dismissBatteryHint()
                },
                backupLog = { viewModel.backupLogEntries() },
                backupLogText = { viewModel.backupLogForSharing() },
                onDisconnect = {
                    viewModel.disconnectCloudBackup()
                }
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            // === Ручное резервное копирование ===
            SettingsSection(title = stringResource(R.string.settings_backup_title))
            
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_export_data)) },
                supportingContent = { Text(stringResource(R.string.settings_export_description)) },
                leadingContent = {
                    Icon(Icons.Default.FileDownload, contentDescription = null)
                },
                modifier = Modifier.clickable(enabled = !isExporting) {
                    exportLauncher.launch(viewModel.generateBackupFileName())
                }
            )
            
            if (isExporting) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
            }
            
            ListItem(
                headlineContent = { Text(stringResource(R.string.settings_import_data)) },
                supportingContent = { Text(stringResource(R.string.settings_import_description)) },
                leadingContent = {
                    Icon(Icons.Default.FileUpload, contentDescription = null)
                },
                modifier = Modifier.clickable(enabled = !isImporting) {
                    importLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                }
            )
            
            if (isImporting) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )
            }

            rollbackPointTime?.let { time ->
                ListItem(
                    headlineContent = { Text(stringResource(R.string.rollback_title)) },
                    supportingContent = {
                        Text(stringResource(R.string.rollback_subtitle, formatRollbackTime(time)))
                    },
                    leadingContent = { Icon(Icons.Default.Restore, contentDescription = null) },
                    modifier = Modifier.clickable(enabled = !isRollingBack) { showRollbackDialog = true }
                )
            }
        }
    }

    val pendingRollback = rollbackPointTime
    if (showRollbackDialog && pendingRollback != null) {
        AlertDialog(
            onDismissRequest = { if (!isRollingBack) showRollbackDialog = false },
            title = { Text(stringResource(R.string.rollback_confirm_title)) },
            text = { Text(stringResource(R.string.rollback_confirm_text, formatRollbackTime(pendingRollback))) },
            confirmButton = {
                TextButton(
                    enabled = !isRollingBack,
                    onClick = {
                        isRollingBack = true
                        scope.launch {
                            val result = viewModel.rollbackRestore()
                            if (result.isSuccess) {
                                Toast.makeText(context, context.getString(R.string.rollback_done), Toast.LENGTH_SHORT).show()
                                // База подменена под работающим приложением — только новый процесс
                                AppRestart.restart(context)
                            } else {
                                isRollingBack = false
                                showRollbackDialog = false
                                Toast.makeText(
                                    context,
                                    restoreErrorMessage(context, result.exceptionOrNull(), R.string.rollback_failed),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text(stringResource(R.string.rollback_confirm_button)) }
            },
            dismissButton = {
                TextButton(enabled = !isRollingBack, onClick = { showRollbackDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

private fun formatRollbackTime(time: Long): String =
    java.text.SimpleDateFormat("dd.MM.yyyy HH:mm", java.util.Locale.getDefault()).format(java.util.Date(time))
