package com.example.finditcampus.data.model

data class AdminOverview(
    val totalUsers: Int = 0,
    val totalLostItems: Int = 0,
    val totalFoundItems: Int = 0,
    val recoveredItems: Int = 0,
    val pendingClaims: Int = 0
)

data class AdminUser(
    val uid: String,
    val email: String,
    val isAdmin: Boolean = false,
    val isDisabled: Boolean = false,
    val createdAt: String? = null,
    val lastSignInAt: String? = null
)
