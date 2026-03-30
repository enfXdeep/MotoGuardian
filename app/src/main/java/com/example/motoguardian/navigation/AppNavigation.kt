package com.example.motoguardian.navigation

import android.app.Application
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.motoguardian.features.dashboard.DashboardScreen
import com.example.motoguardian.features.dashboard.DashboardViewModel
import com.example.motoguardian.features.dashboard.DashboardViewModelFactory
import com.example.motoguardian.features.maintenance.AddTaskScreen
import com.example.motoguardian.features.maintenance.MaintenanceScreen
import com.example.motoguardian.features.maintenance.MaintenanceViewModel
import com.example.motoguardian.features.mileageexpense.FuelMonitorScreen
import com.example.motoguardian.features.mileageexpense.MileageExpenseScreen
import com.example.motoguardian.features.mileageexpense.MileageExpenseViewModel
import com.example.motoguardian.features.profile.MyMotorcycleScreen
import com.example.motoguardian.features.profile.ProfileScreen
import com.example.motoguardian.features.rides.NearbyPlacesViewModel
import com.example.motoguardian.features.rides.NearbyPlacesViewModelFactory
import com.example.motoguardian.features.rides.RidePlannerScreen
import com.example.motoguardian.features.rides.RidePlannerViewModel
import com.example.motoguardian.features.rides.RidesScreen
import com.example.motoguardian.features.rides.SavedRidesScreen
import com.example.motoguardian.features.rides.SavedRidesViewModel
import com.example.motoguardian.features.settings.SettingsScreen
import com.example.motoguardian.features.sos.SosViewModel
import com.example.motoguardian.features.weather.WeatherViewModel

// --- 1. Routes ---
sealed class Screen(val route: String) {
    data object Dashboard : Screen("dashboard_screen")
    data object Settings : Screen("settings_screen")
    data object MileageExpense : Screen("mileage_expense_screen")
    data object Maintenance : Screen("maintenance_screen")
    data object AddTask : Screen("add_task_screen")
    data object Profile : Screen("profile_screen")
    data object Rides : Screen("rides_screen")
    data object RidePlanner : Screen("ride_planner_screen?rideId={rideId}")
    data object SavedRides : Screen("saved_rides?type={type}")

    // NEW ROUTES
    data object FuelMonitor : Screen("fuel_monitor_screen")
    data object MyMotorcycle : Screen("my_motorcycle_screen")
}

// --- 2. Navigation Items ---
sealed class BottomNavItem(
    val route: String,
    val filledIcon: ImageVector,
    val outlinedIcon: ImageVector,
    val label: String
) {
    data object Rides : BottomNavItem(Screen.Rides.route, Icons.Filled.Place, Icons.Outlined.Place, "Rides")
    data object Expenses : BottomNavItem(Screen.MileageExpense.route, Icons.Filled.ShoppingCart, Icons.Outlined.ShoppingCart, "Expenses")
    data object Dashboard : BottomNavItem(Screen.Dashboard.route, Icons.Filled.Home, Icons.Outlined.Home, "Dashboard")
    data object Maintenance : BottomNavItem(Screen.Maintenance.route, Icons.Filled.Build, Icons.Outlined.Build, "Service")
    data object Garage : BottomNavItem(Screen.Profile.route, Icons.Filled.Person, Icons.Outlined.Person, "Garage")
}

// --- 3. Bottom Bar ---
@Composable
fun MotoGuardianBottomBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit
) {
    val items = listOf(
        BottomNavItem.Rides,
        BottomNavItem.Expenses,
        BottomNavItem.Dashboard,
        BottomNavItem.Maintenance,
        BottomNavItem.Garage
    )

    NavigationBar(
        containerColor = Color(0xFF121212),
        tonalElevation = 8.dp
    ) {
        items.forEach { item ->
            val isSelected = currentRoute == item.route
            val scale by animateFloatAsState(targetValue = if (isSelected) 1.25f else 1.0f, animationSpec = tween(300), label = "scale")
            val offset by animateFloatAsState(targetValue = if (isSelected) -6f else 0f, animationSpec = tween(300), label = "offset")

            NavigationBarItem(
                selected = isSelected,
                onClick = { onNavigate(item.route) },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = Color.Transparent,
                    selectedIconColor = Color(0xFFFF9800),
                    unselectedIconColor = Color.Gray,
                    selectedTextColor = Color(0xFFFF9800),
                    unselectedTextColor = Color.Gray
                ),
                icon = {
                    Icon(
                        imageVector = if (isSelected) item.filledIcon else item.outlinedIcon,
                        contentDescription = item.label,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationY = offset
                            }
                    )
                },
                label = { Text(text = item.label, style = MaterialTheme.typography.labelSmall) }
            )
        }
    }
}

// --- 4. Main Host ---
@Composable
fun AppNavHost(sosViewModel: SosViewModel) {
    val navController = rememberNavController()
    val application = (LocalContext.current.applicationContext as Application)

    // ViewModels
    val dashboardViewModel: DashboardViewModel = viewModel(factory = DashboardViewModelFactory(application, sosViewModel))
    val maintenanceViewModel: MaintenanceViewModel = viewModel()
    val mileageExpenseViewModel: MileageExpenseViewModel = viewModel()
    val weatherViewModel: WeatherViewModel = viewModel()
    val nearbyPlacesViewModel: NearbyPlacesViewModel = viewModel(factory = NearbyPlacesViewModelFactory(application))
    val savedRidesViewModel: SavedRidesViewModel = viewModel()

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val showBottomBar = currentRoute in listOf(
        Screen.Dashboard.route,
        Screen.Rides.route,
        Screen.MileageExpense.route,
        Screen.Maintenance.route,
        Screen.Profile.route,
        // Added FuelMonitor so bottom bar stays visible
        Screen.FuelMonitor.route
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                MotoGuardianBottomBar(
                    currentRoute = currentRoute,
                    onNavigate = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            // FIX: Do not restore state for Dashboard to ensure it resets to top
                            restoreState = route != Screen.Dashboard.route
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Dashboard.route,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Screen.Dashboard.route) {
                DashboardScreen(
                    navController = navController,
                    sosViewModel = sosViewModel,
                    dashboardViewModel = dashboardViewModel,
                    mileageExpenseViewModel = mileageExpenseViewModel
                )
            }
            composable(Screen.Settings.route) { SettingsScreen(navController) }
            composable(Screen.MileageExpense.route) { MileageExpenseScreen(navController, mileageExpenseViewModel) }

            // New Screens
            composable(Screen.FuelMonitor.route) {
                FuelMonitorScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onSettingsClick = { navController.navigate(Screen.Settings.route) },
                    viewModel = mileageExpenseViewModel
                )
            }
            composable(Screen.MyMotorcycle.route) {
                MyMotorcycleScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable(Screen.Maintenance.route) { MaintenanceScreen(navController) }
            composable(Screen.AddTask.route) { AddTaskScreen(navController) }
            composable(Screen.Profile.route) { ProfileScreen(navController) }
            composable(Screen.Rides.route) { RidesScreen(navController, weatherViewModel, nearbyPlacesViewModel, savedRidesViewModel) }

            composable(
                route = Screen.RidePlanner.route,
                arguments = listOf(navArgument("rideId") { type = NavType.LongType; defaultValue = -1L })
            ) { backStackEntry ->
                val rideId = backStackEntry.arguments?.getLong("rideId") ?: -1L
                val ridePlannerViewModel: RidePlannerViewModel = viewModel()
                LaunchedEffect(rideId) { if (rideId != -1L) ridePlannerViewModel.loadRideForEdit(rideId) }
                RidePlannerScreen(navController, ridePlannerViewModel)
            }

            composable(
                route = Screen.SavedRides.route,
                arguments = listOf(navArgument("type") { type = NavType.StringType; defaultValue = "all" })
            ) { backStackEntry ->
                val type = backStackEntry.arguments?.getString("type") ?: "all"
                SavedRidesScreen(
                    navController = navController,
                    viewType = type // <--- Explicitly naming it fixes the crash!
                )
            }
        }
    }
}