package com.example.finditcampus.ui.screens.search

import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemType

data class SearchUiState(
    val searchQuery: String = "",
    val selectedFilter: ItemType? = null,
    val searchResults: List<Item> = emptyList(),
    val isLoading: Boolean = false
)
