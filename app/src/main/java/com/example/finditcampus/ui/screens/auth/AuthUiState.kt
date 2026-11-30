package com.example.finditcampus.ui.screens.auth

import com.google.firebase.auth.FirebaseUser

data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isSignUpMode: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val emailError: String? = null,
    val passwordError: String? = null,
    val confirmPasswordError: String? = null,
    val currentUser: FirebaseUser? = null
)
