package com.example.finditcampus.ui.screens.home

import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemType

data class HomeUiState(
    val searchQuery: String = "",
    val selectedFilter: ItemType? = null,
    val items: List<Item> = emptyList(),
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false
)
