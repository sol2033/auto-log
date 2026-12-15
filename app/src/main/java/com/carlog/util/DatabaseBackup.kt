package com.carlog.util

import android.content.Context
import com.carlog.data.backup.RestoreRejectedException
import com.carlog.data.backup.RestoreRejection
import com.carlog.data.backup.RestoreSafety
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Ручной экспорт и импорт (архив ZIP в выбранный пользователем файл).
 *
 * Импорт с 1.5.0 сначала проверяет базу из файла ([RestoreSafety.verify]) и откладывает
 * текущую как точку отката — и только потом подменяет рабочую. Раньше любой выбранный файл
 * копировался поверх базы без проверки.
 */
class DatabaseBackup(
    private val context: Context,
    private val restoreSafety: RestoreSafety
) {

    companion object {
        private const val DATABASE_NAME = "car_log_database"
        private const val DATABASE_FILE_IN_ZIP = "car_log_database.db"
        private const val PHOTOS_FOLDER = "photos"
        private const val DOCUMENTS_FOLDER = "documents"
    }

    /**
     * Экспорт всех данных в ZIP архив с базой данных и фотографиями.
     *
     * База не закрывается: свежие транзакции переносятся в основной файл checkpoint'ом.
     * Прежний `database.close()` оставлял приложение с «оглохшими» экранами до перезапуска.
     */
    suspend fun exportToJson(outputStream: OutputStream): Result<Unit> = withContext(Dispatchers.IO) {
        restoreSafety.checkpoint()

        try {
            ZipOutputStream(outputStream).use { zos ->
                // 1. Добавляем базу данных
                val dbFile = context.getDatabasePath(DATABASE_NAME)
                if (dbFile.exists()) {
                    addFileToZip(zos, dbFile, DATABASE_FILE_IN_ZIP)
                } else {
                    return@withContext Result.failure(Exception("Database file not found"))
                }

                // 2. Добавляем все фотографии
                val photosDir = File(context.filesDir, PHOTOS_FOLDER)
                if (photosDir.exists() && photosDir.isDirectory) {
                    photosDir.listFiles()?.forEach { photoFile ->
                        if (photoFile.isFile) {
                            addFileToZip(zos, photoFile, "$PHOTOS_FOLDER/${photoFile.name}")
                        }
                    }
                }

                // 3. Добавляем PDF-документы ДТП
                val documentsDir = File(context.filesDir, DOCUMENTS_FOLDER)
                if (documentsDir.exists() && documentsDir.isDirectory) {
                    documentsDir.listFiles()?.forEach { documentFile ->
                        if (documentFile.isFile) {
                            addFileToZip(zos, documentFile, "$DOCUMENTS_FOLDER/${documentFile.name}")
                        }
                    }
                }
            }

            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Добавить файл в ZIP архив
     */
    private fun addFileToZip(zos: ZipOutputStream, file: File, entryName: String) {
        FileInputStream(file).use { fis ->
            val entry = ZipEntry(entryName)
            zos.putNextEntry(entry)
            fis.copyTo(zos)
            zos.closeEntry()
        }
    }

    /**
     * Импорт данных из ZIP архива или старого .db файла (обратная совместимость).
     *
     * @return число восстановленных фотографий; при отказе — [RestoreRejectedException]
     * с причиной, и рабочая база остаётся нетронутой
     */
    suspend fun importFromJson(inputStream: InputStream): Result<Int> = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "import_temp_file")
        val candidate = File(context.cacheDir, "import_candidate.db")
        try {
            tempFile.outputStream().use { output -> inputStream.copyTo(output) }

            val isZipFile = try {
                ZipInputStream(FileInputStream(tempFile)).use { zis -> zis.nextEntry != null }
            } catch (e: Exception) {
                false
            }

            // Сначала база — во временный файл и на проверку. Рабочая база пока не тронута
            if (isZipFile) {
                if (!extractDatabaseEntry(tempFile, candidate)) {
                    throw RestoreRejectedException(RestoreRejection.NOT_A_DATABASE)
                }
            } else {
                // Старый формат: просто файл базы данных
                tempFile.copyTo(candidate, overwrite = true)
            }
            restoreSafety.verify(candidate)

            restoreSafety.saveRollbackPoint()
            restoreSafety.replaceDatabase(candidate)

            // База уже подменена и закрыта: сбой на медиа не должен выглядеть как отказ
            // импорта — экран тогда не перезапустил бы приложение
            val photosRestored = if (isZipFile) runCatching { extractMedia(tempFile) }.getOrDefault(0) else 0
            Result.success(photosRestored)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            tempFile.delete()
            candidate.delete()
        }
    }

    /**
     * Запись базы в архиве: точное имя, а для архивов чужой сборки — любой `.db` в корне.
     * Файл с расширением .db среди фото базой не считается.
     */
    private fun isDatabaseEntry(name: String): Boolean =
        name == DATABASE_FILE_IN_ZIP ||
            (name.endsWith(".db") && !name.contains('/'))

    private fun extractDatabaseEntry(zipFile: File, target: File): Boolean {
        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && isDatabaseEntry(entry.name)) {
                    FileOutputStream(target).use { fos -> zis.copyTo(fos) }
                    return true
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return false
    }

    /** Фото и PDF из архива — уже после того, как база встала на место */
    private fun extractMedia(zipFile: File): Int {
        var photosRestored = 0
        val photosDir = File(context.filesDir, PHOTOS_FOLDER)
        val documentsDir = File(context.filesDir, DOCUMENTS_FOLDER)

        ZipInputStream(FileInputStream(zipFile)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                when {
                    entry.isDirectory -> Unit
                    name.startsWith("$PHOTOS_FOLDER/") -> {
                        val photoFile = File(photosDir, name.removePrefix("$PHOTOS_FOLDER/"))
                        // Защита от zip-slip: имя из архива не должно выводить за пределы папки фото
                        if (photoFile.canonicalPath.startsWith(photosDir.canonicalPath + File.separator)) {
                            photoFile.parentFile?.mkdirs()
                            FileOutputStream(photoFile).use { fos -> zis.copyTo(fos) }
                            photosRestored++
                        }
                    }
                    name.startsWith("$DOCUMENTS_FOLDER/") -> {
                        val documentFile = File(documentsDir, name.removePrefix("$DOCUMENTS_FOLDER/"))
                        if (documentFile.canonicalPath.startsWith(documentsDir.canonicalPath + File.separator)) {
                            documentFile.parentFile?.mkdirs()
                            FileOutputStream(documentFile).use { fos -> zis.copyTo(fos) }
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return photosRestored
    }

    /**
     * Генерирует имя файла для бэкапа
     */
    fun generateBackupFileName(): String {
        val dateFormat = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault())
        val timestamp = dateFormat.format(Date())
        return "CarLog_backup_$timestamp.zip"
    }
}
