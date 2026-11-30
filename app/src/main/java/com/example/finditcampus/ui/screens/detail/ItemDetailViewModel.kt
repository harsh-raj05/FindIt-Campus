package com.example.finditcampus.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.finditcampus.FindItCampusApplication
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.repository.AuthRepository
import com.example.finditcampus.data.repository.FirebaseAuthRepository
import com.example.finditcampus.data.repository.ItemRepository
import com.example.finditcampus.data.repository.RoomItemRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ItemDetailViewModel(
    private val repository: ItemRepository = RoomItemRepository.getInstance(FindItCampusApplication.appContext),
    private val authRepository: AuthRepository = FirebaseAuthRepository.getInstance()
) : ViewModel() {

    private val _uiState = MutableStateFlow(ItemDetailUiState())
    val uiState: StateFlow<ItemDetailUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    fun loadItem(itemId: String) {
        loadJob?.cancel()
        val currentUserId = authRepository.currentUser?.uid
        viewModelScope.launch {
            try {
                repository.syncWithCloud()
            } catch (_: Exception) {
            }
        }
        loadJob = viewModelScope.launch {
            val userClaimFlow = if (currentUserId != null) {
                repository.getUserClaimForItem(itemId, currentUserId)
            } else {
                flowOf(null)
            }

            combine(
                repository.getItemById(itemId),
                repository.getClaimsForItem(itemId),
                userClaimFlow
            ) { item, allItemClaims, userClaim ->
                val approved = allItemClaims.firstOrNull { it.status == ClaimStatus.APPROVED }
                val showOwnerCounts = item?.isMyPost == true
                ItemDetailUiState(
                    item = item,
                    currentUserClaim = userClaim,
                    totalClaimsCount = if (showOwnerCounts) allItemClaims.size else 0,
                    pendingClaimsCount = if (showOwnerCounts) allItemClaims.count { it.status == ClaimStatus.PENDING } else 0,
                    approvedClaimantEmail = if (showOwnerCounts) approved?.claimantEmail else null,
                    hasApprovedClaim = approved != null,
                    isLoading = false
                )
            }.collect { newState ->
                _uiState.value = newState
            }
        }
    }

    fun markAsRecovered(itemId: String) {
        viewModelScope.launch {
            repository.updateItemStatus(itemId, ItemStatus.RECOVERED)
        }
    }

    fun deleteItem(itemId: String, onDeleteSuccess: () -> Unit) {
        viewModelScope.launch {
            repository.deleteItem(itemId)
            onDeleteSuccess()
        }
    }
}
