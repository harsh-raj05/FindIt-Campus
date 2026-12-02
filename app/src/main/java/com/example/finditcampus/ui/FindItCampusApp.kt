package com.example.finditcampus.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.finditcampus.data.repository.FirebaseAuthRepository
import com.example.finditcampus.ui.components.FindItBottomBar
import com.example.finditcampus.ui.components.FindItTopBar
import com.example.finditcampus.ui.navigation.Screen
import com.example.finditcampus.ui.screens.admin.AdminDashboardScreen
import com.example.finditcampus.ui.screens.claim.ClaimManagementScreen
import com.example.finditcampus.ui.screens.claim.ClaimVerificationScreen
import com.example.finditcampus.ui.screens.detail.ItemDetailScreen
import com.example.finditcampus.ui.screens.home.HomeScreen
import com.example.finditcampus.ui.screens.map.MapScreen
import com.example.finditcampus.ui.screens.post.PostItemScreen
import com.example.finditcampus.ui.screens.profile.ProfileScreen
import com.example.finditcampus.ui.screens.search.SearchScreen

@Composable
fun FindItCampusApp(
    navController: NavHostController = rememberNavController(),
    initialNotificationItemId: String? = null,
    initialNotificationClaimId: String? = null,
    onNotificationHandled: () -> Unit = {}
) {
    val context = LocalContext.current
    val isAdmin by FirebaseAuthRepository.getInstance().isAdminFlow.collectAsStateWithLifecycle(initialValue = false)
    var hasRequestedNotificationPermission by rememberSaveable { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (!isGranted) {
            Toast.makeText(
                context,
                "Notifications are disabled. You can enable them anytime in App Settings.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasRequestedNotificationPermission) {
            val isGranted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!isGranted) {
                hasRequestedNotificationPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(initialNotificationItemId, initialNotificationClaimId) {
        if (!initialNotificationClaimId.isNullOrBlank()) {
            navController.navigate(Screen.ClaimManagement.createRoute(initialNotificationItemId))
            onNotificationHandled()
        } else if (!initialNotificationItemId.isNullOrBlank()) {
            navController.navigate(Screen.ItemDetail.createRoute(initialNotificationItemId))
            onNotificationHandled()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val topBarTitle = when {
        currentRoute == Screen.Home.route -> "FindIt Campus"
        currentRoute == Screen.Search.route -> "Search Items"
        currentRoute == Screen.PostItem.route -> "Report Lost / Found"
        currentRoute?.startsWith("map") == true -> "Campus Map"
        currentRoute == Screen.Profile.route -> "Student Profile"
        currentRoute?.startsWith("item_detail") == true -> "Item Details"
        currentRoute?.startsWith("claim_item") == true -> "Claim Verification"
        currentRoute?.startsWith("claim_management") == true -> "Claims & Verification"
        currentRoute == Screen.AdminDashboard.route -> "Admin Dashboard"
        else -> "FindIt Campus"
    }

    LaunchedEffect(currentRoute, isAdmin) {
        if (currentRoute == Screen.AdminDashboard.route && !isAdmin) {
            Toast.makeText(
                context,
                "Access denied: Administrator privileges required.",
                Toast.LENGTH_SHORT
            ).show()
            navController.navigate(Screen.Home.route) {
                popUpTo(Screen.Home.route) { inclusive = false }
                launchSingleTop = true
            }
        }
    }

    val mainBottomNavRoutes = listOf(
        Screen.Home.route,
        Screen.Search.route,
        Screen.PostItem.route,
        Screen.Map.route,
        Screen.Profile.route
    )

    Scaffold(
        topBar = {
            FindItTopBar(title = topBarTitle)
        },
        bottomBar = {
            val isBottomBarVisible = currentRoute in mainBottomNavRoutes || currentRoute?.startsWith("map") == true
            if (isBottomBarVisible) {
                FindItBottomBar(
                    currentRoute = if (currentRoute?.startsWith("map") == true) Screen.Map.route else currentRoute,
                    onNavigate = { screen ->
                        navController.navigate(screen.route) {
                            popUpTo(Screen.Home.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            composable(Screen.Home.route) {
                HomeScreen(
                    onItemClick = { itemId ->
                        navController.navigate(Screen.ItemDetail.createRoute(itemId))
                    },
                    onSearchClick = {
                        navController.navigate(Screen.Search.route) {
                            popUpTo(Screen.Home.route) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable(Screen.Search.route) {
                SearchScreen(
                    onItemClick = { itemId ->
                        navController.navigate(Screen.ItemDetail.createRoute(itemId))
                    }
                )
            }
            composable(Screen.PostItem.route) {
                PostItemScreen(
                    onPostSuccess = {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(Screen.Home.route) { inclusive = true }
                        }
                    }
                )
            }
            composable(
                route = Screen.Map.route,
                arguments = listOf(navArgument("itemId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                })
            ) { backStackEntry ->
                val itemId = backStackEntry.arguments?.getString("itemId")
                MapScreen(
                    initialItemId = itemId,
                    onItemClick = { selectedItemId ->
                        navController.navigate(Screen.ItemDetail.createRoute(selectedItemId))
                    }
                )
            }
            composable(Screen.Profile.route) {
                ProfileScreen(
                    onItemClick = { itemId ->
                        navController.navigate(Screen.ItemDetail.createRoute(itemId))
                    },
                    onManageClaimsClick = {
                        navController.navigate(Screen.ClaimManagement.createRoute())
                    },
                    onAdminDashboardClick = if (isAdmin) {
                        { navController.navigate(Screen.AdminDashboard.route) }
                    } else {
                        null
                    }
                )
            }
            composable(Screen.AdminDashboard.route) {
                if (isAdmin) {
                    AdminDashboardScreen(
                        onItemClick = { selectedItemId ->
                            navController.navigate(Screen.ItemDetail.createRoute(selectedItemId))
                        },
                        onUnauthorizedAccess = {
                            navController.navigate(Screen.Home.route) {
                                popUpTo(Screen.Home.route) { inclusive = false }
                                launchSingleTop = true
                            }
                        }
                    )
                }
            }
            composable(Screen.ItemDetail.route) { backStackEntry ->
                val itemId = backStackEntry.arguments?.getString("itemId") ?: ""
                ItemDetailScreen(
                    itemId = itemId,
                    onBackClick = { navController.popBackStack() },
                    onViewOnMapClick = { targetItemId ->
                        navController.navigate(Screen.Map.createRoute(targetItemId))
                    },
                    onClaimClick = { targetItemId ->
                        navController.navigate(Screen.ClaimItem.createRoute(targetItemId))
                    },
                    onManageClaimsClick = { targetItemId ->
                        navController.navigate(Screen.ClaimManagement.createRoute(targetItemId))
                    }
                )
            }
            composable(Screen.ClaimItem.route) { backStackEntry ->
                val itemId = backStackEntry.arguments?.getString("itemId") ?: ""
                ClaimVerificationScreen(
                    itemId = itemId,
                    onClaimSuccess = { navController.popBackStack() },
                    onBackClick = { navController.popBackStack() }
                )
            }
            composable(
                route = Screen.ClaimManagement.route,
                arguments = listOf(navArgument("itemId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                })
            ) { backStackEntry ->
                val itemId = backStackEntry.arguments?.getString("itemId")
                ClaimManagementScreen(
                    filterItemId = itemId,
                    onItemClick = { selectedItemId ->
                        navController.navigate(Screen.ItemDetail.createRoute(selectedItemId))
                    },
                    onBackClick = { navController.popBackStack() }
                )
            }
        }
    }
}
