package com.carlog.data.local.dao

import androidx.room.*
import com.carlog.domain.model.CarValuation
import kotlinx.coroutines.flow.Flow

/** DAO оценок рыночной стоимости машины (1.5.0). Пробега у оценки нет. */
@Dao
interface CarValuationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertValuation(valuation: CarValuation): Long

    @Update
    suspend fun updateValuation(valuation: CarValuation)

    @Delete
    suspend fun deleteValuation(valuation: CarValuation)

    /** Свежие первыми; при одной дате — последняя внесённая */
    @Query("SELECT * FROM car_valuations WHERE carId = :carId ORDER BY date DESC, id DESC")
    fun getValuationsByCarId(carId: Long): Flow<List<CarValuation>>
}
