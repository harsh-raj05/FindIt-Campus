package com.example.finditcampus.ui.screens.admin

import com.example.finditcampus.data.model.AdminOverview
import com.example.finditcampus.data.model.AdminUser
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.Item

enum class AdminSection(val title: String) {
    OVERVIEW("Overview"),
    ITEMS("Items"),
    CLAIMS("Claims"),
    USERS("Users")
}

enum class AdminItemFilter(val label: String) {
    ALL("All"),
    LOST("Lost"),
    FOUND("Found"),
    RECOVERED("Recovered")
}

enum class AdminClaimFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    APPROVED("Approved"),
    REJECTED("Rejected")
}

data class AdminUiState(
    val isAuthorizedAdmin: Boolean = false,
    val currentAdminUid: String? = null,
    val selectedSection: AdminSection = AdminSection.OVERVIEW,
    val overview: AdminOverview = AdminOverview(),
    val allItems: List<Item> = emptyList(),
    val filteredItems: List<Item> = emptyList(),
    val itemSearchQuery: String = "",
    val itemFilter: AdminItemFilter = AdminItemFilter.ALL,
    val allClaims: List<Claim> = emptyList(),
    val filteredClaims: List<Claim> = emptyList(),
    val claimFilter: AdminClaimFilter = AdminClaimFilter.ALL,
    val users: List<AdminUser> = emptyList(),
    val userSearchQuery: String = "",
    val filteredUsers: List<AdminUser> = emptyList(),
    val isLoading: Boolean = false,
    val isActionInProgress: Boolean = false,
    val errorMessage: String? = null,
    val actionMessage: String? = null
)
