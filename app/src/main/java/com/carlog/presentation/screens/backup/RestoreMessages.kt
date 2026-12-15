package com.carlog.presentation.screens.backup

import android.content.Context
import androidx.annotation.StringRes
import com.carlog.R
import com.carlog.data.backup.RestoreRejectedException
import com.carlog.data.backup.RestoreRejection

/**
 * Текст ошибки импорта или восстановления. Отказ проверки ([RestoreRejectedException])
 * объясняется своими словами — с главным: текущие данные не тронуты. Прочие ошибки —
 * через [wrapper] с сообщением исключения.
 */
fun restoreErrorMessage(context: Context, error: Throwable?, @StringRes wrapper: Int): String {
    if (error is RestoreRejectedException) {
        val version = error.backupVersion ?: 0
        return when (error.reason) {
            RestoreRejection.NOT_A_DATABASE -> context.getString(R.string.restore_reject_not_db)
            RestoreRejection.NOT_CAR_LOG -> context.getString(R.string.restore_reject_not_carlog)
            RestoreRejection.CORRUPT -> context.getString(R.string.restore_reject_corrupt)
            RestoreRejection.TOO_OLD -> context.getString(R.string.restore_reject_too_old, version)
            RestoreRejection.TOO_NEW -> context.getString(R.string.restore_reject_too_new, version)
        }
    }
    val detail = error?.message ?: context.getString(R.string.restore_unknown_error)
    return context.getString(wrapper, detail)
}
