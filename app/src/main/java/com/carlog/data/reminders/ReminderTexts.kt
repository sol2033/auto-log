package com.carlog.data.reminders

import android.content.Context
import com.carlog.R
import com.carlog.domain.model.ReminderRules
import com.carlog.domain.model.ReminderRules.Kind
import com.carlog.domain.model.ReminderRules.Stage

/** Строка напоминания для уведомления — обе локали в ресурсах */
internal object ReminderTexts {

    fun line(context: Context, reminder: ReminderRules.Reminder): String {
        val days = context.resources.getQuantityString(R.plurals.reminder_days, reminder.daysLeft, reminder.daysLeft)
        return when (reminder.kind) {
            Kind.DOCUMENT -> when {
                reminder.daysLeft < 0 -> context.getString(R.string.reminder_document_expired, reminder.title)
                reminder.daysLeft == 0 -> context.getString(R.string.reminder_document_today, reminder.title)
                else -> context.getString(R.string.reminder_document_soon, reminder.title, days)
            }
            Kind.CONSUMABLE -> if (reminder.stage == Stage.DUE) {
                context.getString(R.string.reminder_consumable_due, reminder.title)
            } else {
                context.getString(R.string.reminder_consumable_soon, reminder.title, days)
            }
            Kind.FINE_DISCOUNT -> if (reminder.stage == Stage.DUE) {
                context.getString(R.string.reminder_fine_last_day, reminder.title)
            } else {
                context.getString(R.string.reminder_fine_soon, reminder.title, days)
            }
        }
    }
}
