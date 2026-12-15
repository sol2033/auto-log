package com.carlog

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.carlog.data.reminders.ReminderScheduler
import kotlinx.coroutines.flow.first
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.carlog.data.backup.BackupScheduler
import com.carlog.data.backup.YandexAuthManager
import com.carlog.data.preferences.AppPreferences
import com.carlog.data.preferences.ThemeMode
import com.carlog.data.repository.CarRepository
import com.carlog.presentation.components.WhatsNewDialog
import com.carlog.presentation.components.shouldShowWhatsNew
import com.carlog.presentation.navigation.NavGraph
import com.carlog.presentation.theme.CarLogTheme
import com.carlog.presentation.util.LocalCurrency
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var carRepository: CarRepository

    @Inject
    lateinit var appPreferences: AppPreferences

    @Inject
    lateinit var yandexAuthManager: YandexAuthManager

    @Inject
    lateinit var backupScheduler: BackupScheduler

    @Inject
    lateinit var reminderScheduler: ReminderScheduler

    // Ответ не нужен: отказ уважаем, включить уведомления можно из настроек
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    private suspend fun shouldAskNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED &&
            // На самом первом запуске человек ещё выбирает язык — спросим в следующий раз
            !appPreferences.isFirstLaunch.first() &&
            !appPreferences.notificationPermissionAsked.first()

    override fun attachBaseContext(newBase: Context) {
        val sharedPrefs = newBase.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
        val languageCode = sharedPrefs.getString("language", "ru") ?: "ru"

        val locale = Locale(languageCode)
        Locale.setDefault(locale)
        val config = Configuration(newBase.resources.configuration)
        config.setLocale(locale)
        super.attachBaseContext(newBase.createConfigurationContext(config))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lifecycleScope.launch {
            carRepository.syncAllCarsMileage()
        }

        // Догоняющий бэкап: фоновая задача могла не доехать (прошивки с агрессивным
        // энергосбережением морозят фон). Пока приложение открыто, помешать этому нельзя.
        backupScheduler.triggerCatchUpBackupIfNeeded()

        // Напоминания о сроках: ежедневная проверка (по умолчанию включена) и один вопрос
        // о разрешении на уведомления — на Android 13+ без него push не показываются
        lifecycleScope.launch {
            val remindersEnabled = appPreferences.remindersEnabled.first()
            reminderScheduler.apply(remindersEnabled)
            if (remindersEnabled && shouldAskNotificationPermission()) {
                appPreferences.setNotificationPermissionAsked()
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        // Обрабатываем OAuth-редирект при первом запуске через deep link
        handleOAuthIntent(intent)

        setContent {
            val themeMode by appPreferences.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            val currency by appPreferences.currency.collectAsState(initial = com.carlog.data.preferences.Currency.RUB)
            val oilVolumeUnit by appPreferences.oilVolumeUnit.collectAsState(initial = com.carlog.domain.model.OilVolumeUnit.LITERS)
            val isFirstLaunch by appPreferences.isFirstLaunch.collectAsState(initial = null)
            val systemDarkTheme = isSystemInDarkTheme()

            val darkTheme = when (themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDarkTheme
            }

            if (isFirstLaunch == null) {
                CarLogTheme(darkTheme = darkTheme) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
            } else {
                val startDestination = if (isFirstLaunch == true) {
                    com.carlog.presentation.navigation.Screen.LanguageSelection.route
                } else {
                    com.carlog.presentation.navigation.Screen.CarList.route
                }

                CarLogTheme(darkTheme = darkTheme) {
                    CompositionLocalProvider(
                        LocalCurrency provides currency,
                        com.carlog.presentation.util.LocalOilVolumeUnit provides oilVolumeUnit
                    ) {
                        // imePadding на корне вместо повтора в каждом экране.
                        // Приложение работает edge-to-edge (enableEdgeToEdge выше), поэтому
                        // окно под клавиатуру НЕ сжимается: без этой строки поле ввода внизу
                        // формы (например «Заметки» с длинным текстом) уезжало под клавиатуру
                        // и набираемый текст переставал быть виден. С отступом видимая область
                        // укорачивается, и скролл сам подтягивает курсор — как при adjustResize.
                        // Диалоги сюда не попадают, но у них своё окно и insets им считает система.
                        Surface(
                            modifier = Modifier
                                .fillMaxSize()
                                .imePadding(),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            NavGraph(startDestination = startDestination)
                        }

                        // Окно с изменениями версии — один раз на версию (условие и его тесты
                        // в shouldShowWhatsNew)
                        val whatsNewShownFor by appPreferences.whatsNewShownFor
                            .collectAsState(initial = null)
                        if (shouldShowWhatsNew(
                                isFirstLaunch = isFirstLaunch,
                                shownForVersion = whatsNewShownFor,
                                currentVersion = BuildConfig.VERSION_NAME
                            )
                        ) {
                            WhatsNewDialog(
                                onDismiss = {
                                    lifecycleScope.launch {
                                        appPreferences.setWhatsNewShownFor(BuildConfig.VERSION_NAME)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Вызывается когда приложение уже запущено и пришёл новый Intent
     * (например, OAuth-редирект из браузера при launchMode=singleTop).
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleOAuthIntent(intent)
    }

    /**
     * Извлекает OAuth-токен из deep link и сохраняет его.
     * Яндекс редиректит на: carlog://oauth#access_token=TOKEN&...
     */
    private fun handleOAuthIntent(intent: Intent) {
        val data = intent.data ?: return
        if (data.scheme != "carlog" || data.host != "oauth") return

        val token = yandexAuthManager.parseTokenFromUri(data) ?: return
        yandexAuthManager.saveToken(token)
    }
}
