package com.example.finditcampus.ui.screens.claim

import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.Item

data class ClaimFormUiState(
    val item: Item? = null,
    val existingUserClaim: Claim? = null,
    val colorAnswer: String = "",
    val brandModelAnswer: String = "",
    val uniqueFeatureAnswer: String = "",
    val additionalInfoAnswer: String = "",
    val isLoadingItem: Boolean = true,
    val isSubmitting: Boolean = false,
    val isSubmitted: Boolean = false,
    val errorMessage: String? = null
)

data class ClaimManagementUiState(
    val currentUserId: String? = null,
    val filterItemId: String? = null,
    val incomingClaims: List<Claim> = emptyList(),
    val mySubmittedClaims: List<Claim> = emptyList(),
    val itemsById: Map<String, Item> = emptyMap(),
    val isLoading: Boolean = true,
    val isSyncing: Boolean = false,
    val isProcessingAction: Boolean = false,
    val cloudSyncError: String? = null,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
