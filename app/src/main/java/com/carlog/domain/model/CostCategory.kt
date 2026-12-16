package com.carlog.domain.model

/**
 * Категория расхода — те же десять, что на круговой диаграмме вкладки «Общая» (§5 бизнес-логики).
 */
enum class CostCategory {
    MAINTENANCE, REPAIRS, MODIFICATIONS, SERVICES, FUEL, OTHER, DOCUMENTS, FINES, TOLLS, ACCIDENTS;

    /**
     * Входит ли в стоимость эксплуатации — как в «стоимости за км»: без ДТП, штрафов
     * и платных дорог (ни один из них не отражает износ машины пробегом).
     */
    val isRunningCost: Boolean get() = this != ACCIDENTS && this != FINES && this != TOLLS
}
