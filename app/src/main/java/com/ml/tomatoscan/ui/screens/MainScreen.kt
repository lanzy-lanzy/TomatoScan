package com.ml.tomatoscan.ui.screens

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ml.tomatoscan.ui.components.LiquidGlassBottomBar
import com.ml.tomatoscan.ui.navigation.BottomNavItem
import com.ml.tomatoscan.viewmodels.TomatoScanViewModel
import com.ml.tomatoscan.viewmodels.TomatoScanViewModelFactory
import com.ml.tomatoscan.viewmodels.UserViewModel
import com.ml.tomatoscan.viewmodels.UserViewModelFactory

@Composable
fun MainScreen() {
    val bottomNavController = rememberNavController()
    val application = LocalContext.current.applicationContext as Application
    val viewModel: TomatoScanViewModel = viewModel(factory = TomatoScanViewModelFactory(application))
    val userViewModel: UserViewModel = viewModel(factory = UserViewModelFactory(application))

    val navBackStackEntry by bottomNavController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    var isCameraOpen by rememberSaveable { mutableStateOf(false) }

    val navItems = listOf(
        BottomNavItem.Dashboard,
        BottomNavItem.Analytics,
        BottomNavItem.History,
        BottomNavItem.Settings
    )

    // Edge-to-edge Box so scrollable screens glide smoothly underneath the floating liquid glass dock
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        BottomNavGraph(
            bottomNavController = bottomNavController,
            viewModel = viewModel,
            userViewModel = userViewModel,
            onCameraVisibilityChanged = { visible -> isCameraOpen = visible }
        )

        val showBottomBar = !(currentRoute == BottomNavItem.Analysis.route && isCameraOpen)
        if (showBottomBar) {
            LiquidGlassBottomBar(
                items = navItems,
                currentRoute = currentRoute,
                onItemSelected = { item ->
                    if (currentRoute != item.route) {
                        if (currentRoute == BottomNavItem.Analysis.route) {
                            isCameraOpen = false
                            viewModel.clearAnalysisState()
                        }
                        bottomNavController.navigate(item.route) {
                            popUpTo(bottomNavController.graph.findStartDestination().id)
                            launchSingleTop = true
                        }
                    }
                },
                onScanClick = {
                    viewModel.clearAnalysisState()
                    bottomNavController.navigate(BottomNavItem.Analysis.route) {
                        popUpTo(bottomNavController.graph.findStartDestination().id)
                        launchSingleTop = true
                    }
                    viewModel.setDirectCameraMode(true)
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
fun BottomNavGraph(
    bottomNavController: NavHostController,
    viewModel: TomatoScanViewModel,
    userViewModel: UserViewModel,
    onCameraVisibilityChanged: (Boolean) -> Unit
) {
    NavHost(
        navController = bottomNavController,
        startDestination = BottomNavItem.Dashboard.route
    ) {
        composable(BottomNavItem.Dashboard.route) {
            DashboardScreen(
                navController = bottomNavController,
                viewModel = viewModel,
                userViewModel = userViewModel
            )
        }
        composable(BottomNavItem.Analysis.route) {
            AnalysisScreen(
                viewModel = viewModel,
                onCameraVisibilityChanged = onCameraVisibilityChanged
            )
        }
        composable(BottomNavItem.History.route) {
            HistoryScreen(navController = bottomNavController, viewModel = viewModel)
        }
        composable(BottomNavItem.Settings.route) {
            SettingsScreen(
                navController = bottomNavController,
                userViewModel = userViewModel,
                scanViewModel = viewModel
            )
        }
        composable(BottomNavItem.Analytics.route) {
            AnalyticsScreen(viewModel = viewModel)
        }
    }
}
