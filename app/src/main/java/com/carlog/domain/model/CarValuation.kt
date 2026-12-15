package com.carlog.domain.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Оценка рыночной стоимости машины на дату (1.5.0).
 *
 * Владелец сам вносит, сколько сейчас стоят такие машины на рынке (диапазон, необязателен)
 * и за сколько он продал бы свою прямо сейчас (обязательно). Оценка может быть и вне
 * диапазона рынка — например, машина в отличном состоянии. Хранится вся история: по ней
 * статистика рисует, как менялась стоимость, а амортизацию считает по последней оценке.
 *
 * Пробега у оценки нет — в синхронизации пробега машины она не участвует.
 *
 * @property date Дата оценки, epoch millis
 * @property marketMin Нижняя граница рынка, ₽ (вместе с [marketMax] или обе null)
 * @property marketMax Верхняя граница рынка, ₽
 * @property ownEstimate За сколько владелец продал бы машину, ₽
 */
@Entity(
    tableName = "car_valuations",
    foreignKeys = [
        ForeignKey(
            entity = Car::class,
            parentColumns = ["id"],
            childColumns = ["carId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("carId")]
)
data class CarValuation(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val carId: Long,
    val date: Long,
    val marketMin: Double? = null,
    val marketMax: Double? = null,
    val ownEstimate: Double,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val hasMarketRange: Boolean get() = marketMin != null && marketMax != null
}
