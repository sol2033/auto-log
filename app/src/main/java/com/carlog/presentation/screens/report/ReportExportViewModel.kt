package com.carlog.presentation.screens.report

import android.content.Context
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carlog.R
import com.carlog.data.diagnostics.DiagnosticArea
import com.carlog.data.diagnostics.DiagnosticLog
import com.carlog.data.local.dao.AccidentDao
import com.carlog.data.local.dao.BreakdownDao
import com.carlog.data.local.dao.CarDao
import com.carlog.data.local.dao.CarDocumentDao
import com.carlog.data.local.dao.ConsumableDao
import com.carlog.data.local.dao.ExpenseDao
import com.carlog.data.local.dao.FineDao
import com.carlog.data.local.dao.OilTopUpDao
import com.carlog.data.local.dao.PartDao
import com.carlog.data.local.dao.RefuelingDao
import com.carlog.data.local.dao.TollPaymentDao
import com.carlog.data.preferences.AppPreferences
import com.carlog.data.preferences.Currency
import com.carlog.di.DefaultDispatcher
import com.carlog.domain.model.Car
import com.carlog.domain.model.OilVolumeUnit
import com.carlog.presentation.screens.statistics.StatisticsCalculator
import com.carlog.presentation.screens.statistics.StatisticsSource
import com.carlog.util.toMileageOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import javax.inject.Inject

/**
 * Формат файла отчёта. Содержимое у обоих одно ([ReportComposer]), разные только «рисовальщики»:
 * PDF — чтобы смотреть и пересылать как есть, DOCX — чтобы править в Word (убрать строку,
 * дописать комментарий покупателю).
 */
enum class ReportFormat(val extension: String, val mimeType: String, val label: String) {
    PDF("pdf", "application/pdf", "PDF"),
    DOCX("docx", DocxReportWriter.MIME_TYPE, "DOCX")
}

/**
 * Готовый файл отчёта во временной папке — его можно открыть, отправить или сохранить.
 * @property pages число страниц; у DOCX null — страницы раскладывает Word при открытии.
 */
data class GeneratedReport(val file: File, val format: ReportFormat, val pages: Int?)

data class ReportExportState(
    val car: Car? = null,
    val sections: Set<ReportSection> = ReportSection.DEFAULT,
    val rangeMode: ReportRangeMode = ReportRangeMode.ALL_TIME,
    val dateFrom: LocalDate = LocalDate.now().minusYears(1),
    val dateTo: LocalDate = LocalDate.now(),
    val mileageFrom: String = "",
    val mileageTo: String = "",
    val includeAccidents: Boolean = false,
    val format: ReportFormat = ReportFormat.PDF,
    // Даты меняли руками — загрузка машины не должна подставлять поверх них дату покупки
    val datesEdited: Boolean = false,
    val isGenerating: Boolean = false,
    val report: GeneratedReport? = null,
    /** Сообщение об ошибке — id строки, чтобы показать его на языке приложения */
    val errorRes: Int? = null
) {
    /** Диапазон по введённому; null — ввод неполный или начало позже конца */
    val range: ReportRange?
        get() = ReportFormRules.range(rangeMode, dateFrom, dateTo, mileageFrom, mileageTo)

    val canGenerate: Boolean
        get() = !isGenerating && sections.isNotEmpty() && range != null
}

@HiltViewModel
class ReportExportViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val carDao: CarDao,
    private val accidentDao: AccidentDao,
    private val breakdownDao: BreakdownDao,
    private val consumableDao: ConsumableDao,
    private val partDao: PartDao,
    private val refuelingDao: RefuelingDao,
    private val expenseDao: ExpenseDao,
    private val carDocumentDao: CarDocumentDao,
    private val fineDao: FineDao,
    private val tollPaymentDao: TollPaymentDao,
    private val oilTopUpDao: OilTopUpDao,
    private val appPreferences: AppPreferences,
    @DefaultDispatcher private val computationDispatcher: CoroutineDispatcher,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val carId: Long = savedStateHandle.get<Long>("carId") ?: 0L

    private val _state = MutableStateFlow(ReportExportState())
    val state: StateFlow<ReportExportState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val car = carDao.getCarById(carId).firstOrNull()
            // Значения по умолчанию — только в поля, которых пользователь ещё не касался:
            // чтение может закончиться, когда он уже начал вводить, и затёрло бы введённое
            _state.update {
                it.copy(
                    car = car,
                    // Диапазон пробега по умолчанию — всё владение: от покупки до сегодня
                    mileageFrom = it.mileageFrom.ifBlank { (car?.purchaseMileage ?: 0).toString() },
                    mileageTo = it.mileageTo.ifBlank { (car?.currentMileage ?: 0).toString() },
                    dateFrom = car?.purchaseDate
                        ?.takeIf { _ -> !it.datesEdited }
                        ?.let { date -> com.carlog.util.DateUtils.toLocalDate(date) }
                        ?: it.dateFrom
                )
            }
        }
    }

    fun toggleSection(section: ReportSection) = edit {
        copy(sections = if (section in sections) sections - section else sections + section)
    }

    fun setGroup(group: ReportSectionGroup, selected: Boolean) = edit {
        val inGroup = ReportSection.entries.filter { it.group == group }
        copy(sections = if (selected) sections + inGroup else sections - inGroup.toSet())
    }

    fun setRangeMode(mode: ReportRangeMode) = edit { copy(rangeMode = mode) }
    fun setDateFrom(date: LocalDate) = edit { copy(dateFrom = date, datesEdited = true) }
    fun setDateTo(date: LocalDate) = edit { copy(dateTo = date, datesEdited = true) }
    fun setMileageFrom(value: String) = edit { copy(mileageFrom = value.filter { it.isDigit() || it == ' ' }) }
    fun setMileageTo(value: String) = edit { copy(mileageTo = value.filter { it.isDigit() || it == ' ' }) }
    fun setIncludeAccidents(value: Boolean) = edit { copy(includeAccidents = value) }
    fun setFormat(value: ReportFormat) = edit { copy(format = value) }

    fun dismissReport() = _state.update { it.copy(report = null) }
    fun dismissError() = _state.update { it.copy(errorRes = null) }

    private var generation: Job? = null

    /**
     * Любая правка параметров делает отчёт неактуальным — и готовый, и строящийся: иначе
     * генерация досчиталась бы со старыми параметрами и показала отчёт не по экрану.
     */
    private inline fun edit(change: ReportExportState.() -> ReportExportState) {
        generation?.cancel()
        generation = null
        _state.update { it.change().copy(report = null, errorRes = null, isGenerating = false) }
    }

    /**
     * @param strings строки на языке приложения — их даёт экран из контекста Activity:
     * у контекста приложения язык системный, и отчёт вышел бы не на том языке.
     * @param language тег языка приложения («ru-RU») — для проверки орфографии в Word.
     */
    fun generate(strings: ReportStrings, language: String) {
        val current = _state.value
        val range = current.range ?: return
        if (!current.canGenerate) return
        _state.update { it.copy(isGenerating = true, report = null, errorRes = null) }

        generation = viewModelScope.launch {
            try {
                val today = LocalDate.now()
                val options = ReportOptions(
                    sections = current.sections,
                    range = range,
                    includeAccidentsInStatistics = current.includeAccidents
                )
                val source = loadSource()
                val currency = appPreferences.currency.firstOrNull() ?: Currency.RUB
                val oilUnit = appPreferences.oilVolumeUnit.firstOrNull() ?: OilVolumeUnit.LITERS

                val document = withContext(computationDispatcher) {
                    val statistics = StatisticsCalculator.calculate(
                        source,
                        // Подписи категорий и месяцев — на языке приложения (его ставит MainActivity)
                        range.toStatisticsQuery(today, current.includeAccidents, java.util.Locale.getDefault())
                    )
                    ReportComposer(strings, currency, today, oilUnit).compose(source, statistics, options)
                }

                val report = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, REPORTS_DIR).apply { mkdirs() }
                    // Прежние отчёты не копим: файл живёт до следующего экспорта
                    dir.listFiles()?.forEach { it.delete() }
                    val format = current.format
                    val file = File(dir, ReportFormRules.fileName(source.car, today, format))
                    val pages = file.outputStream().buffered().use { out ->
                        when (format) {
                            ReportFormat.PDF ->
                                PdfReportRenderer { page, total -> strings.get(R.string.report_page, page, total) }
                                    .render(document, out)
                            ReportFormat.DOCX -> {
                                val charts = ReportChartPainter()
                                DocxReportWriter(
                                    pageLabelTemplate = strings.get(
                                        R.string.report_page_fields,
                                        DocxReportWriter.PAGE_MARK,
                                        DocxReportWriter.PAGES_MARK
                                    ),
                                    language = language,
                                    chartImage = { block, width -> charts.toPng(block, width) }
                                ).write(document, out)
                                null
                            }
                        }
                    }
                    GeneratedReport(file, format, pages)
                }
                ensureActive()
                _state.update { it.copy(isGenerating = false, report = report) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DiagnosticLog.recordError(DiagnosticArea.EXPORT, "report_pdf_failed", e)
                _state.update { it.copy(isGenerating = false, errorRes = R.string.report_error) }
            }
        }
    }

    /** Копирует готовый отчёт туда, куда пользователь выбрал в системном диалоге */
    fun saveTo(uri: Uri, onResult: (Boolean) -> Unit) {
        val file = _state.value.report?.file ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        file.inputStream().use { it.copyTo(out) }
                    } ?: error("no stream")
                }.onFailure { DiagnosticLog.recordError(DiagnosticArea.EXPORT, "report_save_failed", it) }.isSuccess
            }
            onResult(ok)
        }
    }

    private suspend fun loadSource(): StatisticsSource = StatisticsSource(
        car = carDao.getCarById(carId).firstOrNull(),
        // Все аварии машины: отбор по диапазону делают калькулятор и журнал
        accidents = accidentDao.getAccidentsByCarId(carId).firstOrNull() ?: emptyList(),
        breakdowns = breakdownDao.getBreakdownsByCarId(carId).firstOrNull() ?: emptyList(),
        consumables = consumableDao.getConsumablesByCarId(carId).firstOrNull() ?: emptyList(),
        parts = partDao.getPartsByCarId(carId).firstOrNull() ?: emptyList(),
        refuelings = refuelingDao.getRefuelingsByCarId(carId).firstOrNull() ?: emptyList(),
        expenses = expenseDao.getExpensesByCarId(carId).firstOrNull() ?: emptyList(),
        documents = carDocumentDao.getDocumentsByCarId(carId).firstOrNull() ?: emptyList(),
        fines = fineDao.getFinesByCarId(carId).firstOrNull() ?: emptyList(),
        tollPayments = tollPaymentDao.getTollPaymentsByCarId(carId).firstOrNull() ?: emptyList(),
        oilTopUps = oilTopUpDao.getTopUpsByCarId(carId).firstOrNull() ?: emptyList(),
        oilEnabled = appPreferences.oilConsumptionEnabled.firstOrNull() ?: true
    )

    companion object {
        /** Папка в cacheDir; та же прописана в `file_paths.xml` для FileProvider */
        const val REPORTS_DIR = "reports"
    }
}

enum class ReportRangeMode { ALL_TIME, DATES, MILEAGE }

/** Правила формы экспорта — чистые функции, проверяются тестами */
object ReportFormRules {

    fun range(
        mode: ReportRangeMode,
        dateFrom: LocalDate,
        dateTo: LocalDate,
        mileageFrom: String,
        mileageTo: String
    ): ReportRange? {
        val range = when (mode) {
            ReportRangeMode.ALL_TIME -> ReportRange.AllTime
            ReportRangeMode.DATES -> ReportRange.Dates(dateFrom, dateTo)
            ReportRangeMode.MILEAGE -> {
                val from = mileageFrom.toMileageOrNull() ?: return null
                val to = mileageTo.toMileageOrNull() ?: return null
                ReportRange.Mileage(from, to)
            }
        }
        return range.takeIf { it.isValid }
    }

    /**
     * Имя файла: «CarLog_Lada_Vesta_2026-10-17.pdf» (или `.docx`). Из названия машины убирается всё,
     * что не буква и не цифра: слэш или двоеточие в модели сломали бы сохранение.
     */
    fun fileName(car: Car?, today: LocalDate, format: ReportFormat = ReportFormat.PDF): String {
        val carPart = car?.let { "${it.brand} ${it.model}" }
            ?.replace(Regex("[^\\p{L}\\p{N}]+"), "_")
            ?.trim('_')
            ?.takeIf { it.isNotEmpty() }
        return listOfNotNull("CarLog", carPart, today.toString()).joinToString("_") + "." + format.extension
    }
}
