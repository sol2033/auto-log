package com.carlog.integration

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import com.carlog.R

/**
 * Единственная точка выдачи разрешения. Сама база другим приложениям не открыта.
 *
 * Окно прозрачное (`Theme.CarLog.Translucent`): поверх «Ладоги» виден только диалог.
 * Поворот экрана Activity не пересоздаёт (`configChanges` в манифесте) — иначе диалог
 * терялся бы вместе с выбором, а список машин читался бы заново.
 */
class LadogaConnectActivity : Activity() {
    private var dialog: AlertDialog? = null

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        if (!LadogaCaller.isTrusted(this, callingPackage)) {
            // Окно прозрачное: молчаливый finish() выглядел как «ничего не происходит».
            // Данных тут нет — сообщение и код причины ничего не раскрывают.
            setResult(RESULT_CANCELED, Intent().putExtra(LadogaCaller.EXTRA_REFUSAL, LadogaCaller.REFUSAL_UNTRUSTED))
            show(AlertDialog.Builder(this).setMessage(R.string.ladoga_untrusted_caller)
                .setPositiveButton(android.R.string.ok) { _, _ -> finish() })
            return
        }
        val access = LadogaAccess(applicationContext)
        LadogaData.io.execute {
            try {
                val cars = LadogaData.cars(this)
                // Заодно забываем доступы к удалённым машинам — их снимки и так не выдаются
                access.revokeStale(cars.associate { car ->
                    car.asJsonObject.let { it.get("id").asLong to it.get("createdAt").asLong }
                })
                runOnUiThread { if (!isFinishing && !isDestroyed) showCars(cars, access) }
            } catch (_: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) show(AlertDialog.Builder(this)
                        .setMessage(R.string.ladoga_read_error)
                        .setPositiveButton(android.R.string.ok) { _, _ -> finish() })
                }
            }
        }
    }

    private fun showCars(cars: com.google.gson.JsonArray, access: LadogaAccess) {
        if (cars.size() == 0) {
            show(AlertDialog.Builder(this).setMessage(R.string.ladoga_no_cars)
                .setPositiveButton(android.R.string.ok) { _, _ -> finish() })
            return
        }
        val labels = Array(cars.size()) { i -> cars[i].asJsonObject.let {
            fun text(key: String) = it.get(key)?.takeUnless { v -> v.isJsonNull }?.asString.orEmpty()
            val year = text("year").ifEmpty { getString(R.string.ladoga_unknown_year) }
            val plate = text("licensePlate")
            "${text("brand")} ${text("model")} ($year)" +
                (if (plate.isBlank()) "" else " · $plate") + "\n" +
                getString(R.string.ladoga_car_identity, it.get("id").asLong, it.get("currentMileage").asLong)
        } }
        show(AlertDialog.Builder(this).setTitle(R.string.ladoga_select_car)
            .setItems(labels) { _, index ->
                val car = cars[index].asJsonObject
                val grant = LadogaGrant(car.get("id").asLong, car.get("createdAt").asLong)
                show(AlertDialog.Builder(this).setTitle(labels[index])
                    .setMessage(R.string.ladoga_consent)
                    .setPositiveButton(R.string.ladoga_allow) { _, _ ->
                        access.record(grant)
                        setResult(RESULT_OK, Intent().setData(access.snapshotUri(grant)).addFlags(
                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION))
                        finish()
                    }
                    .setNegativeButton(android.R.string.cancel) { _, _ -> finish() })
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> finish() })
    }

    /** Один диалог за раз; закрытие любого — конец выдачи без результата. */
    private fun show(builder: AlertDialog.Builder) {
        dialog = builder.setOnCancelListener { finish() }.show()
    }

    override fun onDestroy() {
        // Иначе при закрытии из-за системы окно диалога «утекает» (WindowLeaked)
        dialog?.dismiss()
        dialog = null
        super.onDestroy()
    }
}
