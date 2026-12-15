package com.carlog.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.carlog.data.local.CarLogDatabase
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Подмена рабочей базы при восстановлении — общая для ручного импорта и Яндекс.Диска.
 *
 * Порядок всегда один: файл-кандидат проверяется **до** закрытия рабочей базы
 * ([verify]), затем текущая база откладывается как точка отката ([saveRollbackPoint]),
 * и только потом файл встаёт на место ([replaceDatabase]). После подмены процесс
 * перезапускается (`AppRestart`): Room не умеет продолжать работу после `close()`.
 */
@Singleton
class RestoreSafety @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: CarLogDatabase
) {
    private val dbFile: File get() = context.getDatabasePath(CarLogDatabase.DATABASE_NAME)
    private val rollbackDir: File get() = File(context.filesDir, ROLLBACK_DIR)
    private val rollbackDb: File get() = File(rollbackDir, "$ROLLBACK_NAME.db")
    private val rollbackWal: File get() = File(rollbackDir, "$ROLLBACK_NAME.db-wal")

    /**
     * Перенос `-wal` в основной файл. Вместо прежнего `database.close()` перед экспортом:
     * после `close()` Room 2.6 открывает базу заново, но наблюдение за таблицами не
     * восстанавливает — списки на экранах переставали обновляться до перезапуска.
     */
    fun checkpoint() {
        try {
            database.query("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        } catch (_: Exception) {
            // Не удалось — в копии не будет самых свежих транзакций, как и до 1.5.0
        }
    }

    /** Бросает [RestoreRejectedException], если [candidate] нельзя ставить на место базы */
    fun verify(candidate: File) {
        val head = ByteArray(16)
        val read = try {
            candidate.inputStream().use { it.read(head) }
        } catch (_: Exception) {
            -1
        }
        if (read < head.size || !RestoreCheck.isSqliteHeader(head)) {
            throw RestoreRejectedException(RestoreRejection.NOT_A_DATABASE)
        }

        val currentVersion = database.openHelper.readableDatabase.version
        val currentIdentity = identityHash { sql -> database.query(sql, null) }

        val db = try {
            // Кандидат — временная копия в кэше: открываем на запись, иначе база в режиме WAL
            // не откроется без своего -shm
            SQLiteDatabase.openDatabase(candidate.path, null, SQLiteDatabase.OPEN_READWRITE)
        } catch (_: Exception) {
            throw RestoreRejectedException(RestoreRejection.CORRUPT)
        }
        val rejection = try {
            val userVersion = db.version
            val hasCars = db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'cars'", null
            ).use { it.moveToFirst() }
            val integrityOk = db.rawQuery("PRAGMA quick_check", null).use {
                it.moveToFirst() && it.getString(0).equals("ok", ignoreCase = true)
            }
            val identityMatches = if (userVersion == currentVersion && currentIdentity != null) {
                identityHash { sql -> db.rawQuery(sql, null) }?.let { it == currentIdentity }
            } else null
            RestoreCheck.verdict(userVersion, hasCars, integrityOk, currentVersion, identityMatches)
                ?.let { RestoreRejectedException(it, userVersion) }
        } catch (_: Exception) {
            RestoreRejectedException(RestoreRejection.CORRUPT)
        } finally {
            db.close()
            File(candidate.path + "-wal").delete()
            File(candidate.path + "-shm").delete()
        }
        if (rejection != null) throw rejection
    }

    private fun identityHash(query: (String) -> android.database.Cursor): String? = try {
        query("SELECT identity_hash FROM room_master_table LIMIT 1").use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    /**
     * Текущая база — в сторону, чтобы восстановление можно было отменить.
     * Хранится одна точка: каждое следующее восстановление её перезаписывает.
     */
    fun saveRollbackPoint() {
        if (!dbFile.exists()) return
        checkpoint()
        rollbackDir.mkdirs()
        val tmp = File(rollbackDir, "$ROLLBACK_NAME.tmp")
        dbFile.copyTo(tmp, overwrite = true)
        rollbackDb.delete()
        tmp.renameTo(rollbackDb)
        val wal = File(dbFile.path + "-wal")
        if (wal.exists() && wal.length() > 0) wal.copyTo(rollbackWal, overwrite = true) else rollbackWal.delete()
    }

    /** Когда сделана точка отката; null — откатывать нечего */
    fun rollbackPointTime(): Long? = rollbackDb.takeIf { it.exists() }?.lastModified()

    /** Ставит на место базы [candidate] (уже проверенный). Дальше — только перезапуск. */
    fun replaceDatabase(candidate: File) {
        database.close()
        candidate.copyTo(dbFile, overwrite = true)
        deleteJournals()
    }

    /** Возвращает базу, какой она была до последнего восстановления. Дальше — перезапуск. */
    fun rollback() {
        val point = rollbackDb
        if (!point.exists()) return
        database.close()
        point.copyTo(dbFile, overwrite = true)
        deleteJournals()
        if (rollbackWal.exists()) rollbackWal.copyTo(File(dbFile.path + "-wal"), overwrite = true)
        rollbackDir.deleteRecursively()
    }

    private fun deleteJournals() {
        // Журналы прежней базы не должны «доиграться» поверх новой
        File(dbFile.path + "-wal").delete()
        File(dbFile.path + "-shm").delete()
        File(dbFile.path + "-journal").delete()
    }

    private companion object {
        const val ROLLBACK_DIR = "restore_rollback"
        const val ROLLBACK_NAME = "before_restore"
    }
}
