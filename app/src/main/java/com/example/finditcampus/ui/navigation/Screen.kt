package com.example.finditcampus.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.graphics.vector.ImageVector

sealed class Screen(val route: String, val title: String, val icon: ImageVector? = null) {
    object Home : Screen("home", "Home", Icons.Default.Home)
    object Search : Screen("search", "Search", Icons.Default.Search)
    object PostItem : Screen("post_item", "Post", Icons.Default.AddCircle)
    object Map : Screen("map?itemId={itemId}", "Map", Icons.Default.LocationOn) {
        fun createRoute(itemId: String? = null) = if (itemId != null) "map?itemId=$itemId" else "map?itemId="
    }
    object Profile : Screen("profile", "Profile", Icons.Default.Person)

    object ItemDetail : Screen("item_detail/{itemId}", "Item Detail") {
        fun createRoute(itemId: String) = "item_detail/$itemId"
    }

    object ClaimItem : Screen("claim_item/{itemId}", "Claim Verification") {
        fun createRoute(itemId: String) = "claim_item/$itemId"
    }

    object ClaimManagement : Screen("claim_management?itemId={itemId}", "Claims & Verification") {
        fun createRoute(itemId: String? = null) =
            if (itemId != null) "claim_management?itemId=$itemId" else "claim_management"
    }

    object AdminDashboard : Screen("admin_dashboard", "Admin Dashboard")
}

val bottomNavScreens = listOf(
    Screen.Home,
    Screen.Search,
    Screen.PostItem,
    Screen.Map,
    Screen.Profile
)
