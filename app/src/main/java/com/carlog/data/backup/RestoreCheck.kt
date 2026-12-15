package com.carlog.data.backup

/**
 * Почему файл нельзя ставить на место рабочей базы.
 *
 * До 1.5.0 восстановление копировало выбранный файл поверх базы без проверки. Фото или PDF,
 * выбранные по ошибке, «успешно импортировались», а при запуске SQLite признавал файл
 * повреждённым и удалял его — все данные пропадали молча. Копия из более новой версии
 * приложения роняла запуск («Can't downgrade database») при каждом старте.
 */
enum class RestoreRejection {
    /** Файл — не база SQLite (фото, PDF, чужой архив) */
    NOT_A_DATABASE,

    /** База SQLite, но не Car Log */
    NOT_CAR_LOG,

    /** Файл повреждён */
    CORRUPT,

    /** Копия старше версии 7: Room пересоздал бы базу пустой */
    TOO_OLD,

    /** Копия сделана более новой версией приложения — сначала обновите приложение */
    TOO_NEW
}

class RestoreRejectedException(
    val reason: RestoreRejection,
    val backupVersion: Int? = null
) : Exception("Restore rejected: $reason" + (backupVersion?.let { " (schema $it)" } ?: ""))

/**
 * Правила проверки файла перед восстановлением — чистые функции без IO (правило 9).
 * Чтение самого файла — в [RestoreSafety].
 */
object RestoreCheck {

    /**
     * Самая старая схема, которую можно восстановить. Версии 1–6 Room не мигрирует,
     * а пересоздаёт (`fallbackToDestructiveMigrationFrom` в `DatabaseModule`).
     */
    const val MIN_SUPPORTED_VERSION = 7

    /** Первые 16 байт любой базы SQLite */
    private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    fun isSqliteHeader(head: ByteArray): Boolean =
        head.size >= SQLITE_HEADER.size && SQLITE_HEADER.indices.all { head[it] == SQLITE_HEADER[it] }

    /**
     * @param identityMatches совпадает ли `room_master_table.identity_hash` с рабочей базой;
     * сравнивается только при равных версиях (у старой схемы хеш другой по определению),
     * null — сравнить не удалось или не требовалось
     * @return причина отказа или null, если файл можно ставить
     */
    fun verdict(
        userVersion: Int,
        hasCarsTable: Boolean,
        integrityOk: Boolean,
        currentVersion: Int,
        identityMatches: Boolean? = null
    ): RestoreRejection? = when {
        !integrityOk -> RestoreRejection.CORRUPT
        !hasCarsTable -> RestoreRejection.NOT_CAR_LOG
        userVersion > currentVersion -> RestoreRejection.TOO_NEW
        userVersion < MIN_SUPPORTED_VERSION -> RestoreRejection.TOO_OLD
        userVersion == currentVersion && identityMatches == false -> RestoreRejection.NOT_CAR_LOG
        else -> null
    }
}
