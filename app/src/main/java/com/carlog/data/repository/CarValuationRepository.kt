package com.carlog.data.repository

import com.carlog.data.local.dao.CarValuationDao
import com.carlog.domain.model.CarValuation
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Оценки рыночной стоимости машины (1.5.0). Вложений нет — файлы удалять не нужно. */
@Singleton
class CarValuationRepository @Inject constructor(
    private val valuationDao: CarValuationDao
) {
    suspend fun insertValuation(valuation: CarValuation): Long = valuationDao.insertValuation(valuation)

    suspend fun updateValuation(valuation: CarValuation) = valuationDao.updateValuation(valuation)

    suspend fun deleteValuation(valuation: CarValuation) = valuationDao.deleteValuation(valuation)

    fun getValuationsByCarId(carId: Long): Flow<List<CarValuation>> = valuationDao.getValuationsByCarId(carId)
}
