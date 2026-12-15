package com.carlog.data.reminders

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Ежедневная проверка сроков для push-напоминаний (1.5.0).
 *
 * Раз в сутки, первый запуск — ближайшие [CHECK_TIME]: напоминание утром, а не в случайный
 * момент ночи. Точное время не гарантировано — WorkManager сдвигает задачи под режим
 * экономии батареи, для «за 7 дней» это неважно.
 */
@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        const val WORK_NAME = "date_reminders"
        val CHECK_TIME: LocalTime = LocalTime.of(10, 0)

        /** Сколько ждать до ближайших [CHECK_TIME] — чистая функция для теста */
        fun initialDelay(now: LocalDateTime): Duration {
            var next = now.toLocalDate().atTime(CHECK_TIME)
            if (!next.isAfter(now)) next = next.plusDays(1)
            return Duration.between(now, next)
        }
    }

    /**
     * Включить или выключить ежедневную проверку. Уже стоящую задачу не пересоздаём (KEEP),
     * иначе каждый запуск приложения сдвигал бы её время.
     */
    fun apply(enabled: Boolean) {
        val workManager = WorkManager.getInstance(context)
        if (!enabled) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(initialDelay(LocalDateTime.now()).toMillis(), TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
