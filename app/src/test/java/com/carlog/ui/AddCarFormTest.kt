package com.carlog.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlog.R
import com.carlog.data.backup.DataChangeNotifier
import com.carlog.data.preferences.AppPreferences
import com.carlog.data.repository.CarRepository
import com.carlog.domain.model.Car
import com.carlog.presentation.screens.car.AddCarScreen
import com.carlog.presentation.screens.car.AddCarViewModel
import com.carlog.util.DateUtils
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Форма автомобиля целиком — экран, ViewModel и проверки вместе, как их видит пользователь.
 * Robolectric: без устройства, в обычном `testDebugUnitTest`.
 *
 * `Application`, а не `CarLogApplication`: тесту не нужен граф Hilt, ViewModel собирается руками.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class AddCarFormTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private val carRepository = mockk<CarRepository>(relaxed = true)
    private val appPreferences = mockk<AppPreferences>(relaxed = true) {
        every { oilConsumptionEnabled } returns flowOf(false)
    }

    private val car = Car(
        id = 1, brand = "Lada", model = "Vesta", year = 2020, color = null, licensePlate = null,
        vin = null, engineModel = null, engineVolume = null, transmissionType = null, driveType = null,
        bodyType = null, fuelType = "Бензин", currentMileage = 100_000, purchaseMileage = 50_000,
        purchaseDate = DateUtils.startOfDayMillis(LocalDate.of(2024, 1, 1)), mainPhotoPath = null,
        photosPaths = null, notes = null, createdAt = 0, updatedAt = 0
    )

    private var closed = false

    private fun open(carId: Long? = null) {
        every { carRepository.getCarById(1) } returns flowOf(car)
        val viewModel = AddCarViewModel(
            carRepository, mockk<DataChangeNotifier>(relaxed = true), appPreferences,
            SavedStateHandle(buildMap { carId?.let { put("carId", it) } })
        )
        composeRule.setContent { AddCarScreen(onNavigateBack = { closed = true }, viewModel = viewModel) }
        composeRule.waitForIdle()
    }

    private fun save() {
        composeRule.onNodeWithContentDescription(text(R.string.save)).performClick()
        composeRule.waitForIdle()
    }

    private fun field(labelId: Int) = composeRule.onNodeWithText(text(labelId))

    @Test
    fun `пустая форма не сохраняется и подсвечивает обязательные поля`() {
        open()

        save()

        field(R.string.car_brand_required).performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTextCount("Обязательное поле").let { assertTrue("ошибок нет на экране", it > 0) }
        coVerify(exactly = 0) { carRepository.insertCar(any()) }
        assertTrue(!closed)
    }

    @Test
    fun `уменьшение пробега в карточке спрашивает подтверждение и прижимает записи`() {
        coEvery { carRepository.getMaxRecordedMileage(1) } returns 100_000
        coEvery { carRepository.getRecordsCountAboveMileage(1, 90_000) } returns 3
        open(carId = 1)

        field(R.string.current_mileage_required).performScrollTo().performTextReplacement("90000")
        save()

        // До 1.5.0 сохранялось молча, а синхронизация при запуске возвращала 100 000
        composeRule.onNodeWithText(text(R.string.lower_mileage_dialog_title)).assertIsDisplayed()
        coVerify(exactly = 0) { carRepository.updateCar(any()) }

        composeRule.onNodeWithText(text(R.string.lower_mileage_confirm)).performClick()
        composeRule.waitForIdle()

        coVerify { carRepository.updateCar(match { it.currentMileage == 90_000 }) }
        coVerify { carRepository.lowerMileageWithRecords(1, 90_000) }
        assertTrue("экран закрылся после сохранения", closed)
    }

    @Test
    fun `отказ от уменьшения пробега ничего не сохраняет`() {
        open(carId = 1)

        field(R.string.current_mileage_required).performScrollTo().performTextReplacement("90000")
        save()
        composeRule.onNodeWithText(text(R.string.cancel)).performClick()
        composeRule.waitForIdle()

        coVerify(exactly = 0) { carRepository.updateCar(any()) }
        coVerify(exactly = 0) { carRepository.lowerMileageWithRecords(any(), any()) }
    }

    @Test
    fun `пробег при покупке больше текущего — ошибка у поля`() {
        open(carId = 1)

        field(R.string.car_purchase_mileage_required).performScrollTo().performTextReplacement("120000")
        save()

        composeRule.onNodeWithText("Больше текущего пробега").performScrollTo().assertIsDisplayed()
        coVerify(exactly = 0) { carRepository.updateCar(any()) }
    }

    @Test
    fun `цена покупки с пробелами и запятой сохраняется числом, остальное не трогается`() {
        open(carId = 1)

        field(R.string.car_purchase_price).performScrollTo().performTextReplacement("1 250 000,50")
        save()

        coVerify {
            carRepository.updateCar(match {
                it.purchasePrice == 1_250_000.5 && it.purchaseMileage == 50_000 && it.currentMileage == 100_000
            })
        }
        assertTrue("экран закрылся после сохранения", closed)
    }

    @Test
    fun `цена покупки загружается в форму и стирается в null`() {
        every { carRepository.getCarById(1) } returns flowOf(car.copy(purchasePrice = 900_000.0))
        val viewModel = AddCarViewModel(
            carRepository, mockk<DataChangeNotifier>(relaxed = true), appPreferences,
            SavedStateHandle(mapOf("carId" to 1L))
        )
        composeRule.setContent { AddCarScreen(onNavigateBack = { closed = true }, viewModel = viewModel) }
        composeRule.waitForIdle()

        // В поле — с разделением разрядов (MoneyVisualTransformation), неразрывный пробел
        composeRule.onNodeWithText("900 000").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("900 000").performTextReplacement("")
        save()

        coVerify { carRepository.updateCar(match { it.purchasePrice == null }) }
    }

    @Test
    fun `нулевая цена покупки — ошибка у поля, ничего не сохраняется`() {
        open(carId = 1)

        field(R.string.car_purchase_price).performScrollTo().performTextReplacement("0")
        save()

        composeRule.onNodeWithText("Введите сумму числом больше нуля").performScrollTo().assertIsDisplayed()
        coVerify(exactly = 0) { carRepository.updateCar(any()) }
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(value: String): Int =
        onAllNodes(androidx.compose.ui.test.hasText(value, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().size
}
