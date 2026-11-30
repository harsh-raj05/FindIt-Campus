package com.example.finditcampus.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.finditcampus.FindItCampusApplication
import com.example.finditcampus.data.model.ItemType
import com.example.finditcampus.data.repository.ItemRepository
import com.example.finditcampus.data.repository.RoomItemRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HomeViewModel(
    private val repository: ItemRepository = RoomItemRepository.getInstance(FindItCampusApplication.appContext)
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow<ItemType?>(null)
    private val _isSyncing = MutableStateFlow(false)
    private var syncJob: Job? = null

    val uiState: StateFlow<HomeUiState> = combine(
        repository.getItems(),
        _selectedFilter,
        _isSyncing
    ) { allItems, filter, isSyncing ->
        val filtered = if (filter == null) {
            allItems
        } else {
            allItems.filter { it.type == filter }
        }
        HomeUiState(
            items = filtered,
            selectedFilter = filter,
            isLoading = false,
            isSyncing = isSyncing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState(isLoading = true)
    )

    init {
        syncCloudData(showIndicator = false)
    }

    fun syncCloudData(showIndicator: Boolean = true) {
        if (syncJob?.isActive == true) {
            if (showIndicator) {
                _isSyncing.value = true
            }
            return
        }
        syncJob = viewModelScope.launch {
            if (showIndicator) {
                _isSyncing.value = true
            }
            try {
                repository.syncWithCloud()
            } catch (_: Exception) {
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun onFilterSelect(filter: ItemType?) {
        _selectedFilter.update { filter }
    }
}
