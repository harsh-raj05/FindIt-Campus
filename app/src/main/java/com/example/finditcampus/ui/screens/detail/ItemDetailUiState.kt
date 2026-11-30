package com.example.finditcampus.ui.screens.detail

import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.Item

data class ItemDetailUiState(
    val item: Item? = null,
    val currentUserClaim: Claim? = null,
    val totalClaimsCount: Int = 0,
    val pendingClaimsCount: Int = 0,
    val approvedClaimantEmail: String? = null,
    val hasApprovedClaim: Boolean = false,
    val isLoading: Boolean = true
)
