package com.carlog.presentation.screens.statistics

import com.carlog.domain.model.*
import com.carlog.util.DateUtils
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Вкладка «Владение» (1.5.0, §6.9 бизнес-логики). Всё — за всё время владения: фильтры
 * периода и пробега на вкладке скрыты, действует только «Исключить ДТП».
 */
data class OwnershipStatistics(
    val ownershipStart: LocalDate,
    /** Нет даты покупки — владение отсчитано от первой записи, и цифры в днях приблизительны */
    val purchaseDateKnown: Boolean,
    val purchasePrice: Double?,
    /** Расходы в % от цены машины; null — блок скрыт или цена не указана */
    val priceShare: PurchasePriceShare?,
    val upkeep: UpkeepCost?,
    /** Рыночная стоимость и амортизация по последней оценке; null — блок скрыт или оценок нет */
    val market: MarketValue?,
    /** Оценки от старых к новым; пусто — блок скрыт или оценок нет */
    val valueHistory: List<CarValuation>,
    val costPer1000Km: List<OwnershipYearCost>,
    /** Суммы, из которых строится график ремонтов нарастающим итогом (см. [RepairsCumulative]) */
    val repairsEntries: List<CostEntry>
)

/**
 * Содержание машины — расходы выбранных в «Настроить» категорий (по умолчанию все), без цены
 * самой машины: она в содержание не входит никогда.
 */
data class UpkeepCost(
    val total: Double,
    /** Категории, убранные из содержания в настройках, в порядке [CostCategory] */
    val excludedCategories: List<CostCategory> = emptyList(),
    val days: Long,
    val perDay: Double,
    val perMonth: Double
)

data class MarketValue(
    val latest: CarValuation,
    /** Цена покупки − последняя оценка владельца: > 0 — подешевела, < 0 — подорожала */
    val loss: Double?,
    val lossPercent: Float?,
    /** Потеря стоимости на месяц владения до даты оценки; null — меньше месяца или нет цены/даты покупки */
    val lossPerMonth: Double?,
    /** Содержание в месяц + потеря стоимости в месяц */
    val upkeepPlusLossPerMonth: Double?,
    /**
     * Темп за последний период: потеря между двумя последними оценками в месяц. Показывает,
     * как машина дешевеет сейчас, — в первые годы она теряет в цене быстрее, и среднее с
     * покупки это скрывает. null — оценка одна или между последними двумя меньше месяца.
     */
    val recentLossPerMonth: Double? = null,
    /** Дата предыдущей оценки — начало периода для [recentLossPerMonth] */
    val recentSince: LocalDate? = null
)

/** Год владения: с даты покупки до той же даты следующего года (последний — по сегодня) */
data class OwnershipYearCost(
    val number: Int,
    val start: LocalDate,
    /** Последний день года владения включительно */
    val end: LocalDate,
    val isPartial: Boolean,
    /** Расходы на эксплуатацию: без ДТП, штрафов и платных дорог — как «стоимость за км» */
    val runningCost: Double,
    val km: Int,
    /** null — пробега за год меньше [OwnershipCalculator.MIN_KM_FOR_RATE]: цифра была бы бессмысленной */
    val costPer1000Km: Double?
)

data class OwnershipQuery(
    val today: LocalDate,
    val excludeAccidents: Boolean,
    val settings: StatisticsSettings,
    val locale: Locale = Locale("ru")
)

object OwnershipCalculator {

    /** Средняя длина месяца: 365,25 / 12 */
    const val AVG_DAYS_IN_MONTH = 30.4375

    /** Меньше этого пробега за год стоимость 1000 км не показывается */
    const val MIN_KM_FOR_RATE = 500

    fun calculate(
        source: StatisticsSource,
        valuations: List<CarValuation>,
        ledger: List<CostEntry>,
        query: OwnershipQuery
    ): OwnershipStatistics? {
        val car = source.car ?: return null
        val settings = query.settings
        val today = query.today
        val labels = StatisticsLabels(query.locale)
        val entries = ledger.filter { !it.date.isAfter(today) }

        val purchaseDate = car.purchaseDate?.let(DateUtils::toLocalDate)
        val ownershipStart = purchaseDate
            ?: listOfNotNull(DateUtils.toLocalDate(car.createdAt), entries.minOfOrNull { it.date }).min()
        val price = car.purchasePrice?.takeIf { it > 0.0 && it.isFinite() }

        val total = entries.sumOf { it.amount }

        val priceShare = if (settings.isVisible(StatisticsBlock.PRICE_SHARE) && price != null) {
            val byCategory = entries.groupBy { it.category }
                .map { (category, list) -> category to list.sumOf { it.amount } }
                .filter { it.second > 0.0 }
            purchasePriceShare(
                price,
                total,
                byCategory.map { (category, amount) ->
                    CostDistributionItem(category.label(labels), amount, (amount / total * 100).toFloat())
                }
            )
        } else null

        val needUpkeep = settings.isVisible(StatisticsBlock.UPKEEP) || settings.isVisible(StatisticsBlock.MARKET_VALUE)
        val upkeep = if (needUpkeep) {
            upkeep(
                total = entries.filter { settings.includesInUpkeep(it.category) }.sumOf { it.amount },
                start = ownershipStart,
                today = today
            ).copy(excludedCategories = CostCategory.entries.filterNot(settings::includesInUpkeep))
        } else null

        val ordered = valuations.sortedWith(compareBy<CarValuation>({ it.date }, { it.id }))
        val latest = ordered.lastOrNull()
        val market = if (settings.isVisible(StatisticsBlock.MARKET_VALUE) && latest != null) {
            marketValue(latest, price, purchaseDate, upkeep?.perMonth, previous = ordered.getOrNull(ordered.size - 2))
        } else null

        val history = if (settings.isVisible(StatisticsBlock.VALUE_HISTORY)) ordered else emptyList()

        val perThousand = if (settings.isVisible(StatisticsBlock.COST_PER_1000_KM)) {
            ownershipYears(ownershipStart, today, entries, CostLedger.mileagePoints(source, today))
        } else emptyList()

        val repairsEntries = if (settings.isVisible(StatisticsBlock.REPAIRS_CUMULATIVE)) {
            entries.filter { it.category in RepairsCumulative.RELEVANT_CATEGORIES }
        } else emptyList()

        return OwnershipStatistics(
            ownershipStart = ownershipStart,
            purchaseDateKnown = purchaseDate != null,
            purchasePrice = price,
            priceShare = priceShare,
            upkeep = upkeep,
            market = market,
            valueHistory = history,
            costPer1000Km = perThousand,
            repairsEntries = repairsEntries
        )
    }

    /**
     * Расходы в долях от цены покупки: суммы категорий делятся на цену машины, а не на общие
     * расходы, поэтому доли в сумме могут превышать 100% — машина, обошедшаяся дороже своей
     * цены, нормальный результат. Неположительная цена (форма её не пропустит, но старый
     * бэкап — может) даёт null: делить на неё бессмысленно.
     */
    fun purchasePriceShare(
        purchasePrice: Double,
        totalCost: Double,
        distribution: List<CostDistributionItem>
    ): PurchasePriceShare? {
        if (purchasePrice <= 0.0 || !purchasePrice.isFinite()) return null
        fun percent(amount: Double): Float = (amount / purchasePrice * 100).toFloat()
        return PurchasePriceShare(
            purchasePrice = purchasePrice,
            totalSharePercent = percent(totalCost),
            ownershipCost = purchasePrice + totalCost,
            categories = distribution
                .sortedByDescending { it.amount }
                .map { PriceShareItem(it.category, it.amount, percent(it.amount)) }
        )
    }

    /**
     * Содержание в день и в месяц: все расходы / дни владения. Машина, купленная сегодня,
     * считается владением в один день — не делим на ноль.
     */
    fun upkeep(total: Double, start: LocalDate, today: LocalDate): UpkeepCost {
        val days = ChronoUnit.DAYS.between(start, today).coerceAtLeast(1)
        val perDay = total / days
        return UpkeepCost(total = total, days = days, perDay = perDay, perMonth = perDay * AVG_DAYS_IN_MONTH)
    }

    fun marketValue(
        latest: CarValuation,
        purchasePrice: Double?,
        purchaseDate: LocalDate?,
        upkeepPerMonth: Double?,
        previous: CarValuation? = null
    ): MarketValue {
        val loss = purchasePrice?.let { it - latest.ownEstimate }
        val lossPercent = if (loss != null && purchasePrice != null) (loss / purchasePrice * 100).toFloat() else null
        val months = purchaseDate?.let {
            ChronoUnit.DAYS.between(it, DateUtils.toLocalDate(latest.date)) / AVG_DAYS_IN_MONTH
        }
        // Меньше месяца между покупкой и оценкой — «в месяц» вышло бы раздутым
        val lossPerMonth = if (loss != null && months != null && months >= 1.0) loss / months else null
        return MarketValue(
            latest = latest,
            loss = loss,
            lossPercent = lossPercent,
            lossPerMonth = lossPerMonth,
            upkeepPlusLossPerMonth = if (lossPerMonth != null && upkeepPerMonth != null) upkeepPerMonth + lossPerMonth else null,
            recentLossPerMonth = previous?.let { recentLossPerMonth(it, latest) },
            recentSince = previous?.takeIf { recentLossPerMonth(it, latest) != null }?.let { DateUtils.toLocalDate(it.date) }
        )
    }

    /**
     * Потеря стоимости в месяц между двумя оценками: (предыдущая − последняя) / месяцы между
     * ними. Меньше месяца между оценками — null: «в месяц» вышло бы раздутым, как и у среднего.
     */
    fun recentLossPerMonth(previous: CarValuation, latest: CarValuation): Double? {
        val months = ChronoUnit.DAYS.between(
            DateUtils.toLocalDate(previous.date), DateUtils.toLocalDate(latest.date)
        ) / AVG_DAYS_IN_MONTH
        return if (months >= 1.0) (previous.ownEstimate - latest.ownEstimate) / months else null
    }

    /**
     * Стоимость 1000 км по годам владения. Пробег года — разница пробега на его границах,
     * а пробег на границе — линейно между ближайшими записями до и после (иначе год, где
     * записей мало, получал бы заниженный пробег).
     */
    fun ownershipYears(
        start: LocalDate,
        today: LocalDate,
        entries: List<CostEntry>,
        mileagePoints: List<Pair<LocalDate, Int>>
    ): List<OwnershipYearCost> {
        if (start.isAfter(today)) return emptyList()
        val result = mutableListOf<OwnershipYearCost>()
        var number = 0
        while (true) {
            val yearStart = start.plusYears(number.toLong())
            if (yearStart.isAfter(today)) break
            val nextStart = start.plusYears(number + 1L)
            val isPartial = nextStart.isAfter(today)
            val endBoundary = if (isPartial) today else nextStart
            val cost = entries
                .filter { it.category.isRunningCost && !it.date.isBefore(yearStart) && it.date.isBefore(nextStart) }
                .sumOf { it.amount }
            val km = ((CostLedger.mileageAt(mileagePoints, endBoundary) ?: 0) -
                (CostLedger.mileageAt(mileagePoints, yearStart) ?: 0)).coerceAtLeast(0)
            result += OwnershipYearCost(
                number = number + 1,
                start = yearStart,
                end = if (isPartial) today else nextStart.minusDays(1),
                isPartial = isPartial,
                runningCost = cost,
                km = km,
                costPer1000Km = if (km >= MIN_KM_FOR_RATE) cost / km * 1000 else null
            )
            number++
        }
        return result
    }
}
