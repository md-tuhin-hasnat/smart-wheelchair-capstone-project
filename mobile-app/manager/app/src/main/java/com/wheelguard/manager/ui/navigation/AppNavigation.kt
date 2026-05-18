package com.wheelguard.manager.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.*
import com.wheelguard.manager.R
import com.wheelguard.manager.ui.screen.DashboardScreen
import com.wheelguard.manager.ui.screen.ProfileScreen
import com.wheelguard.manager.ui.screen.SettingsScreen
import com.wheelguard.manager.ui.screen.DevScreen

data class BottomNavItem<T : Any>(
    val route: T,
    val label: String,
    val iconRes: Int? = null,
    val selectedIcon: ImageVector? = null,
    val unselectedIcon: ImageVector? = null
)

@Composable
fun AppNavigation(modifier: Modifier = Modifier) {
    val navController = rememberNavController()

    val navItems = listOf(
        BottomNavItem(Dashboard, "MONITOR", iconRes = R.drawable.ic_medical_pulse),
        BottomNavItem(Profile, "PATIENT", selectedIcon = Icons.Filled.Person, unselectedIcon = Icons.Outlined.Person),
        BottomNavItem(Settings, "SYSTEM", selectedIcon = Icons.Filled.Settings, unselectedIcon = Icons.Outlined.Settings)
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            ChairAidBottomBar(navController = navController, items = navItems)
        }
    ) { innerPadding ->
        AppNavHost(
            navController = navController,
            modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
        )
    }
}

@Composable
private fun ChairAidBottomBar(
    navController: NavHostController,
    items: List<BottomNavItem<out Any>>
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp // Minimalist/Clinical look
    ) {
        items.forEach { item ->
            val selected = currentDestination?.hasRoute(item.route::class) == true

            NavigationBarItem(
                icon = {
                    if (item.iconRes != null) {
                        Icon(
                            painter = painterResource(id = item.iconRes),
                            contentDescription = item.label,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    } else {
                        Icon(
                            imageVector = if (selected) item.selectedIcon!! else item.unselectedIcon!!,
                            contentDescription = item.label
                        )
                    }
                },
                label = { 
                    Text(
                        item.label, 
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.Black else FontWeight.Medium,
                        letterSpacing = 1.sp
                    ) 
                },
                selected = selected,
                onClick = {
                    navController.navigate(item.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                )
            )
        }
    }
}

@Composable
private fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = Dashboard,
        modifier = modifier
    ) {
        composable<Dashboard> {
            DashboardScreen()
        }
        composable<Profile> {
            ProfileScreen()
        }
        composable<Settings> {
            SettingsScreen(
                onNavigateToDev = { navController.navigate(Dev) }
            )
        }
        composable<Dev> {
            DevScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
