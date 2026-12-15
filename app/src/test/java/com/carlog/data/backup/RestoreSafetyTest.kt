package com.carlog.data.backup

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlog.data.local.CarLogDatabase
import com.carlog.domain.model.Car
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * Проверка файла и откат восстановления на настоящем SQLite (Robolectric).
 *
 * Регрессия: до 1.5.0 любой выбранный файл копировался поверх базы — фото «успешно
 * импортировалось», а на старте SQLite удалял «повреждённую» базу вместе со всеми данными.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class RestoreSafetyTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var live: CarLogDatabase
    private lateinit var safety: RestoreSafety

    private fun car(brand: String) = Car(
        brand = brand, model = "M", year = null, color = null, licensePlate = null, vin = null,
        engineModel = null, engineVolume = null, transmissionType = null, driveType = null, bodyType = null,
        fuelType = "Бензин", currentMileage = 1, purchaseMileage = null, purchaseDate = null,
        mainPhotoPath = null, photosPaths = null, notes = null, createdAt = 0, updatedAt = 0
    )

    private fun openRoom(name: String) = Room.databaseBuilder(context, CarLogDatabase::class.java, name)
        .allowMainThreadQueries()
        .build()

    private fun brandsIn(file: File): List<String> =
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT brand FROM cars ORDER BY id", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0)) }
            }
        }

    /** Файл-кандидат: настоящая база Car Log с одной машиной */
    private fun backupWith(brand: String): File {
        val name = "candidate_$brand.db"
        openRoom(name).apply {
            runBlocking { carDao().insertCar(car(brand)) }
            query("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            close()
        }
        return context.getDatabasePath(name)
    }

    private fun rawDb(name: String, version: Int, withCars: Boolean): File {
        val file = File(context.cacheDir, name)
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            if (withCars) db.execSQL("CREATE TABLE cars (id INTEGER PRIMARY KEY)")
            db.version = version
        }
        return file
    }

    private fun rejection(file: File): RestoreRejection? = try {
        safety.verify(file)
        null
    } catch (e: RestoreRejectedException) {
        e.reason
    }

    @Before
    fun setUp() {
        live = openRoom(CarLogDatabase.DATABASE_NAME)
        runBlocking { live.carDao().insertCar(car("Live")) }
        safety = RestoreSafety(context, live)
    }

    @After
    fun tearDown() {
        runCatching { live.close() }
    }

    @Test
    fun `фото вместо базы отклоняется, база не тронута`() {
        val jpeg = File(context.cacheDir, "photo.jpg").apply {
            writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + ByteArray(64))
        }
        assertEquals(RestoreRejection.NOT_A_DATABASE, rejection(jpeg))
        assertEquals(1, runBlocking { live.carDao().getAllCarsOnce() }.size)
    }

    @Test
    fun `чужая база, слишком старая и из новой версии приложения отклоняются`() {
        val currentVersion = live.openHelper.readableDatabase.version
        assertEquals(RestoreRejection.NOT_CAR_LOG, rejection(rawDb("other.db", currentVersion, withCars = false)))
        assertEquals(RestoreRejection.TOO_OLD, rejection(rawDb("old.db", 5, withCars = true)))
        assertEquals(RestoreRejection.TOO_NEW, rejection(rawDb("new.db", currentVersion + 1, withCars = true)))
    }

    @Test
    fun `таблица cars без схемы Car Log той же версии отклоняется`() {
        val currentVersion = live.openHelper.readableDatabase.version
        val fake = rawDb("fake.db", currentVersion, withCars = true)
        SQLiteDatabase.openDatabase(fake.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            db.execSQL("INSERT INTO room_master_table VALUES (42, 'чужой')")
        }
        assertEquals(RestoreRejection.NOT_CAR_LOG, rejection(fake))
    }

    @Test
    fun `настоящая копия принимается, а восстановление можно откатить`() {
        val backup = backupWith("Restored")
        assertNull(rejection(backup))

        safety.saveRollbackPoint()
        assertNotNull(safety.rollbackPointTime())
        safety.replaceDatabase(backup)
        val dbFile = context.getDatabasePath(CarLogDatabase.DATABASE_NAME)
        assertEquals(listOf("Restored"), brandsIn(dbFile))

        safety.rollback()
        assertEquals(listOf("Live"), brandsIn(dbFile))
        assertNull("точка отката использована", safety.rollbackPointTime())
    }

    @Test
    fun `проверка не трогает рабочую базу при отказе`() {
        try {
            safety.verify(rawDb("broken.db", 3, withCars = false))
            fail("ожидался отказ")
        } catch (_: RestoreRejectedException) {
        }
        assertEquals(listOf("Live"), runBlocking { live.carDao().getAllCarsOnce() }.map { it.brand })
    }
}
