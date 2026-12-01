package com.example.finditcampus.ui.screens.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.finditcampus.FindItCampusApplication
import com.example.finditcampus.data.model.AdminOverview
import com.example.finditcampus.data.model.AdminUser
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.model.ItemType
import com.example.finditcampus.data.repository.AdminRepository
import com.example.finditcampus.data.repository.AuthRepository
import com.example.finditcampus.data.repository.FirebaseAdminRepository
import com.example.finditcampus.data.repository.FirebaseAuthRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AdminDashboardViewModel(
    private val adminRepository: AdminRepository = FirebaseAdminRepository.getInstance(FindItCampusApplication.appContext),
    private val authRepository: AuthRepository = FirebaseAuthRepository.getInstance()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AdminUiState(currentAdminUid = authRepository.currentUser?.uid)
    )
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                authRepository.currentUserFlow,
                authRepository.isAdminFlow
            ) { user, isAdmin ->
                user?.uid to (user != null && isAdmin)
            }.collect { (uid, authorized) ->
                val wasAuthorized = _uiState.value.isAuthorizedAdmin
                _uiState.update {
                    it.copy(
                        currentAdminUid = uid,
                        isAuthorizedAdmin = authorized
                    )
                }
                if (authorized && !wasAuthorized) {
                    refreshAll()
                } else if (!authorized) {
                    _uiState.update {
                        it.copy(
                            allItems = emptyList(),
                            filteredItems = emptyList(),
                            allClaims = emptyList(),
                            filteredClaims = emptyList(),
                            users = emptyList(),
                            filteredUsers = emptyList(),
                            overview = AdminOverview()
                        )
                    }
                }
            }
        }
    }

    fun selectSection(section: AdminSection) {
        _uiState.update { it.copy(selectedSection = section) }
    }

    fun onItemSearchQueryChange(query: String) {
        _uiState.update { state ->
            state.copy(
                itemSearchQuery = query,
                filteredItems = filterItems(state.allItems, query, state.itemFilter)
            )
        }
    }

    fun onItemFilterChange(filter: AdminItemFilter) {
        _uiState.update { state ->
            state.copy(
                itemFilter = filter,
                filteredItems = filterItems(state.allItems, state.itemSearchQuery, filter)
            )
        }
    }

    fun onClaimFilterChange(filter: AdminClaimFilter) {
        _uiState.update { state ->
            state.copy(
                claimFilter = filter,
                filteredClaims = filterClaims(state.allClaims, filter)
            )
        }
    }

    fun onUserSearchQueryChange(query: String) {
        _uiState.update { state ->
            state.copy(
                userSearchQuery = query,
                filteredUsers = filterUsers(state.users, query)
            )
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            val isAdmin = authRepository.refreshAdminStatus(forceRefresh = true)
            if (!isAdmin) {
                _uiState.update {
                    it.copy(
                        isAuthorizedAdmin = false,
                        isLoading = false,
                        errorMessage = "Access denied: Administrator privileges required."
                    )
                }
                return@launch
            }

            _uiState.update { it.copy(isLoading = true, errorMessage = null) }

            try {
                coroutineScope {
                    val overviewDeferred = async { adminRepository.fetchOverview() }
                    val itemsDeferred = async { adminRepository.fetchAllItems() }
                    val claimsDeferred = async { adminRepository.fetchAllClaims() }
                    val usersDeferred = async { adminRepository.fetchAllUsers() }

                    val overviewRes = overviewDeferred.await()
                    val itemsRes = itemsDeferred.await()
                    val claimsRes = claimsDeferred.await()
                    val usersRes = usersDeferred.await()

                    val firstError = overviewRes.exceptionOrNull()
                        ?: itemsRes.exceptionOrNull()
                        ?: claimsRes.exceptionOrNull()
                        ?: usersRes.exceptionOrNull()

                    _uiState.update { state ->
                        val nextItems = itemsRes.getOrElse { state.allItems }
                        val nextClaims = claimsRes.getOrElse { state.allClaims }
                        val nextUsers = usersRes.getOrElse { state.users }
                        val nextOverview = overviewRes.getOrElse {
                            computeOverview(nextUsers, nextItems, nextClaims)
                        }

                        state.copy(
                            isAuthorizedAdmin = true,
                            overview = nextOverview,
                            allItems = nextItems,
                            filteredItems = filterItems(nextItems, state.itemSearchQuery, state.itemFilter),
                            allClaims = nextClaims,
                            filteredClaims = filterClaims(nextClaims, state.claimFilter),
                            users = nextUsers,
                            filteredUsers = filterUsers(nextUsers, state.userSearchQuery),
                            isLoading = false,
                            errorMessage = firstError?.localizedMessage
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.localizedMessage ?: "Failed to load admin dashboard."
                    )
                }
            }
        }
    }

    fun deleteItem(itemId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true, errorMessage = null) }
            val result = adminRepository.deleteItemAsAdmin(itemId)
            result.fold(
                onSuccess = {
                    _uiState.update { state ->
                        val updatedItems = state.allItems.filterNot { it.id == itemId }
                        val updatedClaims = state.allClaims.filterNot { it.itemId == itemId }
                        state.copy(
                            isActionInProgress = false,
                            allItems = updatedItems,
                            filteredItems = filterItems(updatedItems, state.itemSearchQuery, state.itemFilter),
                            allClaims = updatedClaims,
                            filteredClaims = filterClaims(updatedClaims, state.claimFilter),
                            overview = computeOverview(state.users, updatedItems, updatedClaims),
                            actionMessage = "Post removed successfully."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isActionInProgress = false,
                            errorMessage = err.localizedMessage ?: "Failed to delete item."
                        )
                    }
                }
            )
        }
    }

    fun rejectClaim(claimId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true, errorMessage = null) }
            val result = adminRepository.rejectClaimAsAdmin(claimId)
            result.fold(
                onSuccess = {
                    _uiState.update { state ->
                        val updatedClaims = state.allClaims.map { claim ->
                            if (claim.id == claimId) claim.copy(status = ClaimStatus.REJECTED) else claim
                        }
                        state.copy(
                            isActionInProgress = false,
                            allClaims = updatedClaims,
                            filteredClaims = filterClaims(updatedClaims, state.claimFilter),
                            overview = computeOverview(state.users, state.allItems, updatedClaims),
                            actionMessage = "Claim marked as rejected."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isActionInProgress = false,
                            errorMessage = err.localizedMessage ?: "Failed to reject claim."
                        )
                    }
                }
            )
        }
    }

    fun deleteClaim(claimId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true, errorMessage = null) }
            val result = adminRepository.deleteClaimAsAdmin(claimId)
            result.fold(
                onSuccess = {
                    _uiState.update { state ->
                        val updatedClaims = state.allClaims.filterNot { it.id == claimId }
                        state.copy(
                            isActionInProgress = false,
                            allClaims = updatedClaims,
                            filteredClaims = filterClaims(updatedClaims, state.claimFilter),
                            overview = computeOverview(state.users, state.allItems, updatedClaims),
                            actionMessage = "Claim removed."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isActionInProgress = false,
                            errorMessage = err.localizedMessage ?: "Failed to remove claim."
                        )
                    }
                }
            )
        }
    }

    fun setUserDisabled(uid: String, disabled: Boolean) {
        val currentState = _uiState.value
        val targetUser = currentState.users.firstOrNull { it.uid == uid }
        if (!canModifyUserAccountStatus(currentState.currentAdminUid, targetUser)) {
            _uiState.update {
                it.copy(errorMessage = "You cannot disable your own account or another administrator's account.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isActionInProgress = true, errorMessage = null) }
            val result = adminRepository.setUserDisabled(uid, disabled)
            result.fold(
                onSuccess = {
                    _uiState.update { state ->
                        val updatedUsers = state.users.map { user ->
                            if (user.uid == uid) user.copy(isDisabled = disabled) else user
                        }
                        state.copy(
                            isActionInProgress = false,
                            users = updatedUsers,
                            filteredUsers = filterUsers(updatedUsers, state.userSearchQuery),
                            actionMessage = if (disabled) "User account disabled." else "User account re-enabled."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isActionInProgress = false,
                            errorMessage = err.localizedMessage ?: "Failed to update user status."
                        )
                    }
                }
            )
        }
    }

    fun clearActionMessage() {
        _uiState.update { it.copy(actionMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    companion object {
        internal fun canAccessAdminDashboard(isSignedIn: Boolean, isAdmin: Boolean): Boolean {
            return isSignedIn && isAdmin
        }

        internal fun canModifyUserAccountStatus(currentAdminUid: String?, targetUser: AdminUser?): Boolean {
            if (targetUser == null || currentAdminUid.isNullOrBlank()) return false
            if (targetUser.uid == currentAdminUid) return false
            if (targetUser.isAdmin) return false
            return true
        }

        internal fun computeOverview(
            users: List<AdminUser>,
            items: List<Item>,
            claims: List<Claim>
        ): AdminOverview {
            return AdminOverview(
                totalUsers = users.size,
                totalLostItems = items.count { it.type == ItemType.LOST },
                totalFoundItems = items.count { it.type == ItemType.FOUND },
                recoveredItems = items.count { it.status == ItemStatus.RECOVERED },
                pendingClaims = claims.count { it.status == ClaimStatus.PENDING }
            )
        }

        internal fun filterItems(
            items: List<Item>,
            query: String,
            filter: AdminItemFilter
        ): List<Item> {
            val trimmed = query.trim().lowercase()
            return items.filter { item ->
                val matchesFilter = when (filter) {
                    AdminItemFilter.ALL -> true
                    AdminItemFilter.LOST -> item.type == ItemType.LOST
                    AdminItemFilter.FOUND -> item.type == ItemType.FOUND
                    AdminItemFilter.RECOVERED -> item.status == ItemStatus.RECOVERED
                }
                val matchesQuery = trimmed.isEmpty() ||
                    item.title.lowercase().contains(trimmed) ||
                    item.locationName.lowercase().contains(trimmed) ||
                    item.description.lowercase().contains(trimmed) ||
                    item.contactInfo.lowercase().contains(trimmed)
                matchesFilter && matchesQuery
            }
        }

        internal fun filterClaims(claims: List<Claim>, filter: AdminClaimFilter): List<Claim> {
            return when (filter) {
                AdminClaimFilter.ALL -> claims
                AdminClaimFilter.PENDING -> claims.filter { it.status == ClaimStatus.PENDING }
                AdminClaimFilter.APPROVED -> claims.filter { it.status == ClaimStatus.APPROVED }
                AdminClaimFilter.REJECTED -> claims.filter { it.status == ClaimStatus.REJECTED }
            }
        }

        internal fun filterUsers(users: List<AdminUser>, query: String): List<AdminUser> {
            val trimmed = query.trim().lowercase()
            if (trimmed.isEmpty()) return users
            return users.filter { user ->
                user.email.lowercase().contains(trimmed) || user.uid.lowercase().contains(trimmed)
            }
        }
    }
}
