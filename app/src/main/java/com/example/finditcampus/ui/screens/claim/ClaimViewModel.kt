package com.example.finditcampus.ui.screens.claim

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.finditcampus.FindItCampusApplication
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

class ClaimViewModel(
    private val repository: ItemRepository = RoomItemRepository.getInstance(FindItCampusApplication.appContext),
    private val authRepository: AuthRepository = FirebaseAuthRepository.getInstance()
) : ViewModel() {

    private val _formState = MutableStateFlow(ClaimFormUiState())
    val formState: StateFlow<ClaimFormUiState> = _formState.asStateFlow()

    private val _managementState = MutableStateFlow(ClaimManagementUiState())
    val managementState: StateFlow<ClaimManagementUiState> = _managementState.asStateFlow()

    private var formLoadJob: Job? = null
    private var managementLoadJob: Job? = null

    fun loadItemForClaim(itemId: String) {
        formLoadJob?.cancel()
        val currentUserId = authRepository.currentUser?.uid
        _formState.value = ClaimFormUiState(isLoadingItem = true)

        formLoadJob = viewModelScope.launch {
            val userClaimFlow = if (currentUserId != null) {
                repository.getUserClaimForItem(itemId, currentUserId)
            } else {
                flowOf(null)
            }

            combine(
                repository.getItemById(itemId),
                userClaimFlow
            ) { item, existingClaim ->
                item to existingClaim
            }.collect { (item, existingClaim) ->
                _formState.update {
                    it.copy(
                        item = item,
                        existingUserClaim = existingClaim,
                        isLoadingItem = false
                    )
                }
            }
        }
    }

    fun onColorChange(value: String) {
        _formState.update { it.copy(colorAnswer = value, errorMessage = null) }
    }

    fun onBrandModelChange(value: String) {
        _formState.update { it.copy(brandModelAnswer = value, errorMessage = null) }
    }

    fun onUniqueFeatureChange(value: String) {
        _formState.update { it.copy(uniqueFeatureAnswer = value, errorMessage = null) }
    }

    fun onAdditionalInfoChange(value: String) {
        _formState.update { it.copy(additionalInfoAnswer = value, errorMessage = null) }
    }

    fun submitClaim() {
        val state = _formState.value
        if (state.isSubmitting) return

        val itemId = state.item?.id
        if (itemId.isNullOrBlank()) {
            _formState.update { it.copy(errorMessage = "Item details could not be loaded.") }
            return
        }

        if (state.colorAnswer.isBlank() ||
            state.brandModelAnswer.isBlank() ||
            state.uniqueFeatureAnswer.isBlank() ||
            state.additionalInfoAnswer.isBlank()
        ) {
            _formState.update { it.copy(errorMessage = "Please answer all 4 verification questions before submitting.") }
            return
        }

        _formState.update { it.copy(isSubmitting = true, errorMessage = null) }

        viewModelScope.launch {
            val result = repository.submitClaim(
                itemId = itemId,
                colorAnswer = state.colorAnswer,
                brandModelAnswer = state.brandModelAnswer,
                uniqueFeatureAnswer = state.uniqueFeatureAnswer,
                additionalInfoAnswer = state.additionalInfoAnswer
            )
            result.fold(
                onSuccess = {
                    _formState.update {
                        it.copy(
                            isSubmitting = false,
                            isSubmitted = true,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    _formState.update {
                        it.copy(
                            isSubmitting = false,
                            errorMessage = error.localizedMessage ?: "Failed to submit claim request."
                        )
                    }
                }
            )
        }
    }

    fun resetClaimSubmission() {
        _formState.update { it.copy(isSubmitted = false) }
    }

    fun loadClaims(filterItemId: String? = null) {
        managementLoadJob?.cancel()
        val currentUserId = authRepository.currentUser?.uid
        _managementState.update {
            it.copy(
                currentUserId = currentUserId,
                filterItemId = filterItemId,
                isLoading = true,
                errorMessage = null
            )
        }

        if (currentUserId == null) {
            _managementState.update {
                it.copy(
                    isLoading = false,
                    errorMessage = "Please sign in to view or manage claims."
                )
            }
            return
        }

        managementLoadJob = viewModelScope.launch {
            combine(
                repository.getIncomingClaimsForOwner(currentUserId),
                repository.getClaimsByClaimant(currentUserId),
                repository.getItems(),
                repository.getClaimsSyncError()
            ) { incoming, myClaims, allItems, syncErr ->
                listOf(incoming, myClaims, allItems.associateBy { it.id }, syncErr)
            }.collect { values ->
                @Suppress("UNCHECKED_CAST")
                val incoming = values[0] as List<com.example.finditcampus.data.model.Claim>
                @Suppress("UNCHECKED_CAST")
                val myClaims = values[1] as List<com.example.finditcampus.data.model.Claim>
                @Suppress("UNCHECKED_CAST")
                val itemsMap = values[2] as Map<String, com.example.finditcampus.data.model.Item>
                val syncErr = values[3] as? String
                _managementState.update {
                    it.copy(
                        currentUserId = currentUserId,
                        incomingClaims = incoming,
                        mySubmittedClaims = myClaims,
                        itemsById = itemsMap,
                        cloudSyncError = syncErr,
                        isLoading = false
                    )
                }
            }
        }

        refreshClaims()
    }

    fun refreshClaims() {
        if (_managementState.value.isSyncing) return
        viewModelScope.launch {
            _managementState.update { it.copy(isSyncing = true) }
            try {
                repository.syncWithCloud()
            } catch (_: Exception) {
            } finally {
                _managementState.update { it.copy(isSyncing = false) }
            }
        }
    }

    fun clearItemFilter() {
        _managementState.update { it.copy(filterItemId = null) }
    }

    fun approveClaim(claimId: String) {
        if (_managementState.value.isProcessingAction) return
        _managementState.update {
            it.copy(isProcessingAction = true, errorMessage = null, actionSuccessMessage = null)
        }

        viewModelScope.launch {
            val result = repository.approveClaim(claimId)
            result.fold(
                onSuccess = {
                    _managementState.update {
                        it.copy(
                            isProcessingAction = false,
                            actionSuccessMessage = "Claim approved and item marked as Recovered for handover."
                        )
                    }
                },
                onFailure = { error ->
                    _managementState.update {
                        it.copy(
                            isProcessingAction = false,
                            errorMessage = error.localizedMessage ?: "Failed to approve claim."
                        )
                    }
                }
            )
        }
    }

    fun rejectClaim(claimId: String) {
        if (_managementState.value.isProcessingAction) return
        _managementState.update {
            it.copy(isProcessingAction = true, errorMessage = null, actionSuccessMessage = null)
        }

        viewModelScope.launch {
            val result = repository.rejectClaim(claimId)
            result.fold(
                onSuccess = {
                    _managementState.update {
                        it.copy(
                            isProcessingAction = false,
                            actionSuccessMessage = "Claim request rejected."
                        )
                    }
                },
                onFailure = { error ->
                    _managementState.update {
                        it.copy(
                            isProcessingAction = false,
                            errorMessage = error.localizedMessage ?: "Failed to reject claim."
                        )
                    }
                }
            )
        }
    }

    fun clearActionMessages() {
        _managementState.update { it.copy(actionSuccessMessage = null, errorMessage = null) }
    }
}
