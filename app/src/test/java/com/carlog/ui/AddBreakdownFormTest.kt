package com.carlog.ui

import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.carlog.R
import com.carlog.data.backup.DataChangeNotifier
import com.carlog.data.preferences.AppPreferences
import com.carlog.data.preferences.ConsumablePreferences
import com.carlog.data.repository.BreakdownRepository
import com.carlog.data.repository.CarRepository
import com.carlog.data.repository.ConsumableRepository
import com.carlog.data.repository.ImmediateTransaction
import com.carlog.data.repository.NameSuggestionRepository
import com.carlog.data.repository.PartRepository
import com.carlog.domain.model.Car
import com.carlog.presentation.screens.breakdowns.AddBreakdownScreen
import com.carlog.presentation.screens.breakdowns.AddBreakdownViewModel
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

/**
 * Форма ТО / ремонта / тюнинга — самая большая в приложении. Проверяем путь пользователя:
 * пустая форма, заполнение и сохранение одним нажатием.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class AddBreakdownFormTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private fun text(id: Int) = context.getString(id)

    private val breakdownRepository = mockk<BreakdownRepository>(relaxed = true)
    private val carRepository = mockk<CarRepository>(relaxed = true)
    private val consumableRepository = mockk<ConsumableRepository>(relaxed = true)

    private val car = Car(
        id = 1, brand = "Lada", model = "Vesta", year = null, color = null, licensePlate = null,
        vin = null, engineModel = null, engineVolume = null, transmissionType = null, driveType = null,
        bodyType = null, fuelType = "Бензин", currentMileage = 60_000, purchaseMileage = null,
        purchaseDate = null, mainPhotoPath = null, photosPaths = null, notes = null, createdAt = 0, updatedAt = 0
    )

    private var closed = false

    private fun open() {
        every { carRepository.getCarById(1) } returns flowOf(car)
        coEvery { carRepository.getCarByIdOnce(1) } returns car
        every { consumableRepository.getConsumablesByCarId(1) } returns flowOf(emptyList())
        coEvery { breakdownRepository.insertBreakdown(any()) } returns 42
        val viewModel = AddBreakdownViewModel(
            breakdownRepository, carRepository, mockk<PartRepository>(relaxed = true), consumableRepository,
            mockk<ConsumablePreferences>(relaxed = true) { every { selectedCategories } returns flowOf(emptySet()) },
            mockk<AppPreferences>(relaxed = true) { every { oilConsumptionEnabled } returns flowOf(true) },
            mockk<DataChangeNotifier>(relaxed = true),
            mockk<NameSuggestionRepository>(relaxed = true) {
                every { serviceNameSuggestions(any()) } returns flowOf(emptyList())
            },
            ImmediateTransaction,
            SavedStateHandle(mapOf("carId" to 1L))
        )
        composeRule.setContent { AddBreakdownScreen(onNavigateBack = { closed = true }, viewModel = viewModel) }
        composeRule.waitForIdle()
    }

    private fun save() {
        composeRule.onNodeWithContentDescription(text(R.string.save)).performClick()
    }

    @Test
    fun `пустая форма — подсказка об ошибках и ничего не записано`() {
        open()

        save()
        composeRule.waitForIdle()

        composeRule.onNodeWithText(text(R.string.form_has_errors)).performScrollTo().assertIsDisplayed()
        coVerify(exactly = 0) { breakdownRepository.insertBreakdown(any()) }
        assertTrue(!closed)
    }

    @Test
    fun `заполненный ремонт сохраняется один раз даже при двойном нажатии`() {
        open()

        composeRule.onNodeWithText(text(R.string.maintenance_type_repair)).performScrollTo().performClick()
        composeRule.onNodeWithText(text(R.string.event_form_title)).performScrollTo().performTextInput("Замена рычага")
        composeRule.onNodeWithText(text(R.string.breakdown_description)).performScrollTo().performTextInput("Стук спереди")
        save()
        save()
        composeRule.waitForIdle()

        coVerify(exactly = 1) {
            breakdownRepository.insertBreakdown(match { it.title == "Замена рычага" && it.breakdownMileage == 60_000 })
        }
        coVerify { carRepository.updateCarMileageAfterEdit(1, null, 60_000) }
        assertTrue("экран закрылся после сохранения", closed)
    }
}
