package com.example.finditcampus.ui.screens.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.finditcampus.FindItCampusApplication
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.repository.AuthRepository
import com.example.finditcampus.data.repository.FirebaseAuthRepository
import com.example.finditcampus.data.repository.ItemRepository
import com.example.finditcampus.data.repository.RoomItemRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfileViewModel(
    private val repository: ItemRepository = RoomItemRepository.getInstance(FindItCampusApplication.appContext),
    private val authRepository: AuthRepository = FirebaseAuthRepository.getInstance()
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = combine(
        repository.getItems(),
        authRepository.currentUserFlow,
        authRepository.isAdminFlow
    ) { allItems, currentUser, isAdmin ->
        val myPosts = allItems.filter { it.isMyPost && it.status != ItemStatus.RECOVERED }
        val recoveredItems = allItems.filter { it.status == ItemStatus.RECOVERED }

        val email = currentUser?.email ?: "Not Signed In"
        val studentName = if (email.contains("@")) {
            email.substringBefore("@")
                .split(".", "_", "-")
                .joinToString(" ") { name -> name.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() } }
        } else {
            "Campus Student"
        }

        ProfileUiState(
            studentName = studentName,
            email = email,
            myPosts = myPosts,
            recoveredItems = recoveredItems,
            isAdmin = isAdmin,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ProfileUiState(isLoading = true)
    )

    fun markItemAsRecovered(itemId: String) {
        viewModelScope.launch {
            repository.updateItemStatus(itemId, ItemStatus.RECOVERED)
        }
    }

    fun deleteItem(itemId: String) {
        viewModelScope.launch {
            repository.deleteItem(itemId)
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOutSafely()
        }
    }
}
