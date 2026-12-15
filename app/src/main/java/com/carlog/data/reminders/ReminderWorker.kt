package com.carlog.data.reminders

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.carlog.MainActivity
import com.carlog.R
import com.carlog.data.diagnostics.DiagnosticArea
import com.carlog.data.diagnostics.DiagnosticLog
import com.carlog.data.local.dao.CarDao
import com.carlog.data.local.dao.CarDocumentDao
import com.carlog.data.local.dao.ConsumableDao
import com.carlog.data.local.dao.FineDao
import com.carlog.data.preferences.AppPreferences
import com.carlog.domain.model.ReminderRules
import com.carlog.util.DateUtils
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.Locale

/**
 * Ежедневная проверка сроков (1.5.0). Что напомнить — решает [ReminderRules], здесь только
 * чтение базы, одно сводное уведомление и учёт отправленного.
 *
 * Одно уведомление на запуск, а не по одному на запись: в первый день после обновления
 * могут всплыть сразу несколько сроков, и пачка уведомлений выглядела бы как спам.
 */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val carDao: CarDao,
    private val documentDao: CarDocumentDao,
    private val consumableDao: ConsumableDao,
    private val fineDao: FineDao,
    private val appPreferences: AppPreferences
) : CoroutineWorker(context, params) {

    companion object {
        const val CHANNEL_ID = "reminders_channel"
        const val NOTIFICATION_ID = 2001
        private const val PREFS_NAME = "date_reminders"
        private const val KEY_SENT = "sent_keys"
        private const val MAX_LINES = 6
    }

    /** Язык приложения, а не системы — как у уведомлений бэкапа */
    private val localizedContext: Context by lazy {
        val languageCode = applicationContext
            .getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            .getString("language", "ru") ?: "ru"
        val configuration = Configuration(applicationContext.resources.configuration)
        configuration.setLocale(Locale(languageCode))
        applicationContext.createConfigurationContext(configuration)
    }

    override suspend fun doWork(): Result {
        if (!appPreferences.remindersEnabled.first()) return Result.success()
        return try {
            check()
            Result.success()
        } catch (e: Exception) {
            DiagnosticLog.recordError(DiagnosticArea.APP, "reminders_check_failed", e)
            Result.success()
        }
    }

    private suspend fun check() {
        val today = DateUtils.toLocalDate(System.currentTimeMillis())
        val cars = carDao.getAllCarsOnce()
        val reminders = cars.flatMap { car ->
            ReminderRules.collect(
                documents = documentDao.getActiveDocuments(car.id).first(),
                consumables = consumableDao.getActiveConsumablesByCarId(car.id).first(),
                fines = fineDao.getFinesByCarId(car.id).first(),
                today = today
            )
        }.sortedBy { it.daysLeft }

        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sent = prefs.getStringSet(KEY_SENT, emptySet()).orEmpty()
        val plan = ReminderRules.plan(reminders, sent)

        // Уведомления запрещены — не отмечаем отправленным: покажем, когда разрешат
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) {
            prefs.edit().putStringSet(KEY_SENT, sent.filterTo(mutableSetOf()) { it in plan.keysToKeep }).apply()
            return
        }

        if (plan.toShow.isNotEmpty()) {
            val carNames = cars.associate { it.id to "${it.brand} ${it.model}".trim() }
            show(plan.toShow, carNames.takeIf { it.size > 1 })
        }
        prefs.edit().putStringSet(KEY_SENT, plan.keysToKeep).apply()
    }

    private fun show(reminders: List<ReminderRules.Reminder>, carNames: Map<Long, String>?) {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                localizedContext.getString(R.string.reminders_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = localizedContext.getString(R.string.reminders_channel_description) }
        )

        val lines = reminders.map { reminder ->
            val text = ReminderTexts.line(localizedContext, reminder)
            carNames?.get(reminder.carId)?.let { "$it — $text" } ?: text
        }
        val title = if (lines.size == 1) {
            localizedContext.getString(R.string.reminders_title_single)
        } else {
            localizedContext.resources.getQuantityString(R.plurals.reminders_title_many, lines.size, lines.size)
        }
        val style = NotificationCompat.InboxStyle().also { inbox ->
            lines.take(MAX_LINES).forEach(inbox::addLine)
            if (lines.size > MAX_LINES) {
                inbox.setSummaryText(localizedContext.getString(R.string.reminders_more, lines.size - MAX_LINES))
            }
        }
        val intent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(localizedContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder_notification)
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(if (lines.size == 1) NotificationCompat.BigTextStyle().bigText(lines.first()) else style)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            DiagnosticLog.recordError(DiagnosticArea.APP, "reminder_notify_denied", e)
        }
    }
}
