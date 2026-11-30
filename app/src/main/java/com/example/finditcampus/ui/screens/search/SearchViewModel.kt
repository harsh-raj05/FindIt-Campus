package com.example.finditcampus.ui.screens.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.finditcampus.FindItCampusApplication
import com.example.finditcampus.data.model.ItemType
import com.example.finditcampus.data.repository.ItemRepository
import com.example.finditcampus.data.repository.RoomItemRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class SearchViewModel(
    private val repository: ItemRepository = RoomItemRepository.getInstance(FindItCampusApplication.appContext)
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow<ItemType?>(null)
    val selectedFilter: StateFlow<ItemType?> = _selectedFilter.asStateFlow()

    val uiState: StateFlow<SearchUiState> = combine(
        repository.getItems(),
        _searchQuery,
        _selectedFilter
    ) { allItems, query, filter ->
        val matchingResults = allItems.filter { item ->
            val matchesQuery = query.isBlank() ||
                    item.title.contains(query, ignoreCase = true) ||
                    item.locationName.contains(query, ignoreCase = true) ||
                    item.description.contains(query, ignoreCase = true) ||
                    item.category.displayName.contains(query, ignoreCase = true)
            val matchesType = filter == null || item.type == filter
            matchesQuery && matchesType
        }
        SearchUiState(
            searchQuery = query,
            selectedFilter = filter,
            searchResults = matchingResults,
            isLoading = false
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SearchUiState(isLoading = true)
    )

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onFilterSelect(filter: ItemType?) {
        _selectedFilter.value = filter
    }

    fun clearSearch() {
        _searchQuery.value = ""
    }
}
