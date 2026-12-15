package com.carlog.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.carlog.presentation.screens.accidents.AccidentDetailScreen
import com.carlog.presentation.screens.accidents.AccidentsScreen
import com.carlog.presentation.screens.accidents.AddAccidentScreen
import com.carlog.presentation.screens.breakdowns.AddBreakdownScreen
import com.carlog.presentation.screens.breakdowns.BreakdownDetailScreen
import com.carlog.presentation.screens.breakdowns.BreakdownsScreen
import com.carlog.presentation.screens.car.AddCarScreen
import com.carlog.presentation.screens.cardetail.CarDetailScreen
import com.carlog.presentation.screens.consumables.AddConsumableScreen
import com.carlog.presentation.screens.consumables.CategoryHistoryScreen
import com.carlog.presentation.screens.consumables.ConsumableDetailScreen
import com.carlog.presentation.screens.consumables.ConsumablesHistoryScreen
import com.carlog.presentation.screens.consumables.ConsumablesScreen
import com.carlog.presentation.screens.consumables.ConsumablesSettingsScreen
import com.carlog.presentation.screens.home.CarListScreen
import com.carlog.presentation.screens.parts.AddPartScreen
import com.carlog.presentation.screens.parts.PartDetailScreen
import com.carlog.presentation.screens.parts.PartsScreen

// Легковесные анимации для навигации
private const val ANIMATION_DURATION = 250

private fun enterTransition() = fadeIn(animationSpec = tween(ANIMATION_DURATION))

private fun exitTransition() = fadeOut(animationSpec = tween(ANIMATION_DURATION))

@Composable
fun NavGraph(
    navController: NavHostController = rememberNavController(),
    startDestination: String = Screen.CarList.route
) {
    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = { enterTransition() },
        exitTransition = { exitTransition() },
        popEnterTransition = { enterTransition() },
        popExitTransition = { exitTransition() }
    ) {
        // Language Selection Screen (First Launch)
        composable(route = Screen.LanguageSelection.route) {
            com.carlog.presentation.screens.language.LanguageSelectionScreen(
                onLanguageSelected = {
                    navController.navigate(Screen.Welcome.route) {
                        popUpTo(Screen.LanguageSelection.route) { inclusive = true }
                    }
                }
            )
        }
        
        // Welcome Screen (First Launch)
        composable(route = Screen.Welcome.route) {
            com.carlog.presentation.screens.welcome.WelcomeScreen(
                onSkip = {
                    navController.navigate(Screen.CarList.route) {
                        popUpTo(Screen.Welcome.route) { inclusive = true }
                    }
                },
                onReadInfo = {
                    navController.navigate("${Screen.AppInfo.route}?firstTime=true") {
                        popUpTo(Screen.Welcome.route) { inclusive = true }
                    }
                }
            )
        }
        
        // App Info Screen
        composable(
            route = Screen.AppInfo.route + "?firstTime={firstTime}",
            arguments = listOf(
                navArgument("firstTime") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val isFirstTime = backStackEntry.arguments?.getBoolean("firstTime") ?: false
            com.carlog.presentation.screens.info.AppInfoScreen(
                isFirstTime = isFirstTime,
                onNavigateBack = {
                    navController.navigate(Screen.CarList.route) {
                        popUpTo(Screen.AppInfo.route) { inclusive = true }
                    }
                }
            )
        }
        
        // Car List Screen
        composable(route = Screen.CarList.route) {
            CarListScreen(
                onCarClick = { carId ->
                    navController.navigate(Screen.CarDetail.createRoute(carId))
                },
                onAddCarClick = {
                    navController.navigate(Screen.AddCar.route)
                },
                onBackupClick = {
                    navController.navigate(Screen.Backup.route)
                },
                onSettingsClick = {
                    navController.navigate(Screen.Settings.route)
                },
                onInfoClick = {
                    navController.navigate(Screen.AppInfo.route)
                }
            )
        }
        
        // Add Car Screen
        composable(route = Screen.AddCar.route) {
            AddCarScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
        
        // Car Detail Screen
        composable(
            route = Screen.CarDetail.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            CarDetailScreen(
                carId = carId,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToEdit = { id ->
                    navController.navigate(Screen.EditCar.createRoute(id))
                },
                onNavigateToParts = { id ->
                    navController.navigate(Screen.Parts.createRoute(id))
                },
                onNavigateToBreakdowns = { id ->
                    navController.navigate(Screen.Breakdowns.createRoute(id))
                },
                onNavigateToAccidents = { id ->
                    navController.navigate(Screen.Accidents.createRoute(id))
                },
                onNavigateToConsumables = { id ->
                    navController.navigate(Screen.Consumables.createRoute(id))
                },
                onNavigateToStatistics = { id ->
                    navController.navigate(Screen.Statistics.createRoute(id))
                },
                onNavigateToRefuelings = { id ->
                    navController.navigate(Screen.Refuelings.createRoute(id))
                },
                onNavigateToExpenses = { id ->
                    navController.navigate(Screen.Expenses.createRoute(id))
                },
                onNavigateToFines = { id ->
                    navController.navigate(Screen.Fines.createRoute(id))
                },
                onNavigateToDocuments = { id ->
                    navController.navigate(Screen.Documents.createRoute(id))
                }
            )
        }
        
        // Edit Car Screen
        composable(
            route = Screen.EditCar.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { _ ->
            AddCarScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
        
        // Settings Screen
        composable(route = Screen.Settings.route) {
            com.carlog.presentation.screens.settings.SettingsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToDataCheck = { navController.navigate(Screen.DataCheck.route) },
                onNavigateToDiagnostics = { navController.navigate(Screen.Diagnostics.route) }
            )
        }

        // Проверка данных: находки и точечные исправления
        composable(route = Screen.Diagnostics.route) {
            com.carlog.presentation.screens.diagnostics.DiagnosticsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(route = Screen.DataCheck.route) {
            com.carlog.presentation.screens.integrity.DataCheckScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToBackup = { navController.navigate(Screen.Backup.route) }
            )
        }
        
        // Backup Screen
        composable(route = Screen.Backup.route) {
            com.carlog.presentation.screens.backup.BackupScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToRestoreBackup = { navController.navigate(Screen.RestoreBackup.route) }
            )
        }
        
        // Restore Backup Screen
        composable(route = Screen.RestoreBackup.route) {
            com.carlog.presentation.screens.settings.RestoreBackupScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Parts List Screen
        composable(
            route = Screen.Parts.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            PartsScreen(
                carId = carId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAddPart = { id ->
                    navController.navigate(Screen.AddPart.createRoute(id))
                },
                onNavigateToPartDetail = { cId, partId ->
                    navController.navigate(Screen.PartDetail.createRoute(cId, partId))
                }
            )
        }
        
        // Part Detail Screen
        composable(
            route = Screen.PartDetail.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("partId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            val partId = backStackEntry.arguments?.getLong("partId") ?: return@composable
            PartDetailScreen(
                carId = carId,
                partId = partId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEdit = { cId, pId ->
                    navController.navigate(Screen.EditPart.createRoute(cId, pId))
                },
                onNavigateToAddPart = { cId ->
                    navController.navigate(Screen.AddPart.createRoute(cId))
                }
            )
        }
        
        // Add Part Screen
        composable(
            route = Screen.AddPart.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { _ ->
            AddPartScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Edit Part Screen
        composable(
            route = Screen.EditPart.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("partId") { type = NavType.LongType }
            )
        ) { _ ->
            AddPartScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Breakdowns List Screen
        composable(
            route = Screen.Breakdowns.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            BreakdownsScreen(
                carId = carId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAddBreakdown = { id ->
                    navController.navigate(Screen.AddBreakdown.createRoute(id))
                },
                onNavigateToBreakdownDetail = { cId, breakdownId ->
                    navController.navigate(Screen.BreakdownDetail.createRoute(cId, breakdownId))
                }
            )
        }
        
        // Breakdown Detail Screen
        composable(
            route = Screen.BreakdownDetail.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("breakdownId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            val breakdownId = backStackEntry.arguments?.getLong("breakdownId") ?: return@composable
            BreakdownDetailScreen(
                carId = carId,
                breakdownId = breakdownId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEdit = { cId, bId ->
                    navController.navigate(Screen.EditBreakdown.createRoute(cId, bId))
                }
            )
        }
        
        // Add Breakdown Screen
        composable(
            route = Screen.AddBreakdown.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { _ ->
            AddBreakdownScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // Edit Breakdown Screen
        composable(
            route = Screen.EditBreakdown.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("breakdownId") { type = NavType.LongType }
            )
        ) { _ ->
            AddBreakdownScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Accidents List Screen
        composable(
            route = Screen.Accidents.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            AccidentsScreen(
                carId = carId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAddAccident = { id ->
                    navController.navigate(Screen.AddAccident.createRoute(id))
                },
                onNavigateToAccidentDetail = { cId, accidentId ->
                    navController.navigate(Screen.AccidentDetail.createRoute(cId, accidentId))
                }
            )
        }
        
        // Accident Detail Screen
        composable(
            route = Screen.AccidentDetail.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("accidentId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            val accidentId = backStackEntry.arguments?.getLong("accidentId") ?: return@composable
            AccidentDetailScreen(
                accidentId = accidentId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEdit = { aId ->
                    navController.navigate(Screen.EditAccident.createRoute(carId, aId))
                }
            )
        }
        
        // Add Accident Screen
        composable(
            route = Screen.AddAccident.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { _ ->
            AddAccidentScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Edit Accident Screen
        composable(
            route = Screen.EditAccident.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("accidentId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val accidentId = backStackEntry.arguments?.getLong("accidentId") ?: return@composable
            AddAccidentScreen(
                accidentId = accidentId,
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Consumables Screen
        composable(
            route = Screen.Consumables.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            ConsumablesScreen(
                carId = carId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToConsumableDetail = { consumableId ->
                    navController.navigate(Screen.ConsumableDetail.createRoute(carId, consumableId))
                },
                onNavigateToAddConsumable = { id, category ->
                    navController.navigate(Screen.AddConsumable.createRoute(id, category))
                },
                onNavigateToHistory = { id ->
                    navController.navigate(Screen.ConsumablesHistory.createRoute(id))
                },
                onNavigateToSettings = { id ->
                    navController.navigate(Screen.ConsumablesSettings.createRoute(id))
                }
            )
        }
        
        // Consumable Detail Screen
        composable(
            route = Screen.ConsumableDetail.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("consumableId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            val consumableId = backStackEntry.arguments?.getLong("consumableId") ?: return@composable
            ConsumableDetailScreen(
                carId = carId,
                consumableId = consumableId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEdit = { cId, conId ->
                    navController.navigate(Screen.EditConsumable.createRoute(cId, conId))
                },
                onNavigateToAddConsumable = { cId, category ->
                    navController.navigate(Screen.AddConsumable.createRoute(cId, category))
                },
                onNavigateToReplacement = { cId, category, date, mileage ->
                    navController.navigate(Screen.AddConsumable.createReplacementRoute(cId, category, date, mileage))
                }
            )
        }
        
        // Add Consumable Screen
        composable(
            route = Screen.AddConsumable.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("category") { 
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                // -1 — не задано: дата «сегодня», пробег — текущий у машины
                navArgument("date") {
                    type = NavType.LongType
                    defaultValue = -1L
                },
                navArgument("mileage") {
                    type = NavType.IntType
                    defaultValue = -1
                }
            )
        ) { _ ->
            AddConsumableScreen(
                consumableId = null,
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Edit Consumable Screen
        composable(
            route = Screen.EditConsumable.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("consumableId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val consumableId = backStackEntry.arguments?.getLong("consumableId") ?: return@composable
            AddConsumableScreen(
                consumableId = consumableId,
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Consumables History Screen
        composable(
            route = Screen.ConsumablesHistory.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            ConsumablesHistoryScreen(
                carId = carId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToCategoryHistory = { id, category ->
                    navController.navigate(Screen.CategoryHistory.createRoute(id, category))
                }
            )
        }
        
        // Category History Screen
        composable(
            route = Screen.CategoryHistory.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("category") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            val encodedCategory = backStackEntry.arguments?.getString("category") ?: return@composable
            val category = java.net.URLDecoder.decode(encodedCategory, "UTF-8")
            CategoryHistoryScreen(
                category = category,
                onNavigateBack = { navController.popBackStack() },
                onConsumableClick = { consumableId ->
                    navController.navigate(Screen.ConsumableDetail.createRoute(carId, consumableId))
                }
            )
        }
        
        // Consumables Settings Screen
        composable(
            route = Screen.ConsumablesSettings.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { _ ->
            ConsumablesSettingsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Statistics Screen
        composable(
            route = Screen.Statistics.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            com.carlog.presentation.screens.statistics.StatisticsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToBreakdowns = { 
                    navController.navigate(Screen.Breakdowns.createRoute(carId))
                },
                onNavigateToConsumables = {
                    navController.navigate(Screen.Consumables.createRoute(carId))
                },
                onNavigateToReport = {
                    navController.navigate(Screen.ReportExport.createRoute(carId))
                }
            )
        }

        // Отчёт в PDF — вход с экрана статистики
        composable(
            route = Screen.ReportExport.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) {
            com.carlog.presentation.screens.report.ReportExportScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Refuelings Screen
        composable(
            route = Screen.Refuelings.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            com.carlog.presentation.screens.refuelings.RefuelingsScreen(
                carId = carId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAddRefueling = { cId, refuelingId ->
                    navController.navigate(Screen.AddRefueling.createRoute(cId, refuelingId))
                }
            )
        }
        
        // Add/Edit Refueling Screen
        composable(
            route = Screen.AddRefueling.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("refuelingId") { 
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            val refuelingIdString = backStackEntry.arguments?.getString("refuelingId")
            val refuelingId = refuelingIdString?.toLongOrNull()
            com.carlog.presentation.screens.refuelings.AddRefuelingScreen(
                carId = carId,
                refuelingId = refuelingId,
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Expenses Screen
        composable(
            route = Screen.Expenses.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            com.carlog.presentation.screens.expenses.ExpensesScreen(
                carId = carId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAddExpense = { cId, expenseId ->
                    navController.navigate(Screen.AddExpense.createRoute(cId, expenseId))
                },
                onNavigateToExpenseDetail = { expenseId ->
                    navController.navigate(Screen.ExpenseDetail.createRoute(expenseId))
                }
            )
        }
        
        // Add/Edit Expense Screen
        composable(
            route = Screen.AddExpense.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("expenseId") { 
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { _ ->
            com.carlog.presentation.screens.expenses.AddExpenseScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
        
        // Expense Detail Screen
        composable(
            route = Screen.ExpenseDetail.route,
            arguments = listOf(
                navArgument("expenseId") { type = NavType.LongType }
            )
        ) { _ ->
            com.carlog.presentation.screens.expenses.ExpenseDetailScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEdit = { cId, eId ->
                    navController.navigate(Screen.AddExpense.createRoute(cId, eId))
                }
            )
        }

        // Fines Screen
        composable(
            route = Screen.Fines.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            com.carlog.presentation.screens.fines.FinesScreen(
                carId = carId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAddFine = { cId, fineId ->
                    navController.navigate(Screen.AddFine.createRoute(cId, fineId))
                },
                onNavigateToAddTollPayment = { cId, paymentId ->
                    navController.navigate(Screen.AddTollPayment.createRoute(cId, paymentId))
                }
            )
        }

        // Add/Edit Fine Screen
        composable(
            route = Screen.AddFine.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("fineId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { _ ->
            com.carlog.presentation.screens.fines.AddFineScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // Add/Edit Toll Payment Screen
        composable(
            route = Screen.AddTollPayment.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("tollPaymentId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { _ ->
            com.carlog.presentation.screens.fines.AddTollPaymentScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // Documents Screen
        composable(
            route = Screen.Documents.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            com.carlog.presentation.screens.documents.DocumentsScreen(
                carId = carId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToDocumentDetail = { documentId ->
                    navController.navigate(Screen.DocumentDetail.createRoute(carId, documentId))
                },
                onNavigateToAddDocument = { cId, type ->
                    navController.navigate(Screen.AddDocument.createRoute(cId, type = type))
                }
            )
        }

        // Document Detail Screen
        composable(
            route = Screen.DocumentDetail.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("documentId") { type = NavType.LongType }
            )
        ) { backStackEntry ->
            val carId = backStackEntry.arguments?.getLong("carId") ?: return@composable
            com.carlog.presentation.screens.documents.DocumentDetailScreen(
                carId = carId,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEdit = { cId, dId ->
                    navController.navigate(Screen.AddDocument.createRoute(cId, documentId = dId))
                },
                onNavigateToRenew = { cId, dId ->
                    navController.navigate(Screen.AddDocument.createRoute(cId, renewFromId = dId))
                }
            )
        }

        // Add/Edit/Renew Document Screen
        composable(
            route = Screen.AddDocument.route,
            arguments = listOf(
                navArgument("carId") { type = NavType.LongType },
                navArgument("documentId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("renewFromId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("type") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { _ ->
            com.carlog.presentation.screens.documents.AddDocumentScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
