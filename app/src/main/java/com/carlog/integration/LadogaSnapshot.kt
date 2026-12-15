package com.carlog.integration

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive

/**
 * Контракт обмена с «Ладогой» (формат v1) — чистые функции без Android и IO (правило 9),
 * чтобы проверять их JVM-тестами. Курсоры и транзакция — в [LadogaData].
 */
internal object LadogaSnapshot {
    const val FORMAT_VERSION = 1

    /**
     * Последняя версия схемы Room, бэкапы которой умеет импортировать «Ладога»
     * (`car_log_service.dart`, проверка `PRAGMA user_version`). Поднял версию БД —
     * обнови проверку в «Ладоге» и эту константу: иначе импорт бэкапа там молча сломается.
     * Следит `LadogaContractTest`.
     */
    const val LADOGA_MAX_SCHEMA_VERSION = 31

    /** Только поля для диагностики: файлы, финансы, адреса, VIN сюда не входят. */
    val columns = linkedMapOf(
        "cars" to "id,brand,model,year,currentMileage,hasGasEquipment,createdAt,updatedAt,oilDipstickVolume,oilDipstickVolumeIsGuess",
        "breakdowns" to "id,title,description,breakdownDate,breakdownMileage,maintenanceType,brokenPartId,brokenPartName,installedPartIds,linkedConsumableIds,workItems,notes",
        "parts" to "id,name,installDate,installMileage,maintenanceType,isBroken,breakdownDate,breakdownMileage,notes",
        "consumables" to "id,category,customName,manufacturer,installationDate,installationMileage,linkedMaintenanceId,isActive,oilLevelDropMl,oilLevelDropFraction,replacementMileage,replacementDate,notes",
        "refuelings" to "id,date,mileage,liters,fuelType,isConsumptionResetPoint,fuelDistanceKm",
        "oil_top_ups" to "id,date,mileage,volume"
    )

    /** Список машин для выбора — госномер виден только внутри Car Log, в снимок не идёт. */
    const val selectionColumns = "id,brand,model,year,currentMileage,licensePlate,createdAt"

    /**
     * Значение ячейки SQLite → JSON. Нечисловые Double (NaN, ∞) — null: Gson пишет их
     * без ошибки, и «Ладога» получила бы невалидный JSON. Из работ вырезается цена.
     */
    fun cell(column: String, value: Any?): JsonElement = when (value) {
        null -> JsonNull.INSTANCE
        is Double -> if (value.isFinite()) JsonPrimitive(value) else JsonNull.INSTANCE
        is Number -> JsonPrimitive(value)
        is String -> if (column == "workItems") workItemsWithoutCost(value) else JsonPrimitive(value)
        else -> JsonPrimitive(value.toString())
    }

    /**
     * Работы без стоимости — строкой JSON, как их хранит Room. Повреждённая запись даёт null,
     * а не роняет весь снимок: «Ладога» получит историю без работ одного события.
     */
    fun workItemsWithoutCost(raw: String): JsonElement {
        val work = try {
            JsonParser.parseString(raw)
        } catch (_: RuntimeException) {
            return JsonNull.INSTANCE
        }
        if (!work.isJsonArray) return JsonNull.INSTANCE
        val cleaned = JsonArray()
        for (item in work.asJsonArray) {
            if (item.isJsonObject) {
                cleaned.add(item.asJsonObject.deepCopy().apply { remove("cost") })
            }
        }
        return JsonPrimitive(cleaned.toString())
    }

    /**
     * Снимок выбранной машины. [cars] — результат выборки по id: ровно одна строка с тем же
     * createdAt, что в выданном URI, иначе машину удалили или создали заново под тем же id.
     */
    fun build(cars: JsonArray, createdAt: Long, readAt: String, tables: Map<String, JsonArray>): String {
        val car = cars.singleOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
        require(car != null && car.get("createdAt")?.takeIf { it.isJsonPrimitive }?.asLong == createdAt) {
            "Выбранная машина удалена или заменена"
        }
        return JsonObject().apply {
            addProperty("version", FORMAT_VERSION)
            add("car", car)
            addProperty("read_at", readAt)
            for (table in columns.keys) if (table != "cars") add(table, tables[table] ?: JsonArray())
        }.toString()
    }
}
