package com.example.finditcampus.ui.screens.profile

import com.example.finditcampus.data.model.Item

data class ProfileUiState(
    val studentName: String = "Alex Smith",
    val studentId: String = "2024CSE1042",
    val department: String = "CSE226 - Android App Dev",
    val email: String = "alex.smith@student.campus.edu",
    val myPosts: List<Item> = emptyList(),
    val recoveredItems: List<Item> = emptyList(),
    val isAdmin: Boolean = false,
    val isLoading: Boolean = false
)
