package com.example.finditcampus.ui.screens.auth

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.finditcampus.data.repository.AuthRepository
import com.example.finditcampus.data.repository.FirebaseAuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AuthViewModel(
    private val authRepository: AuthRepository = FirebaseAuthRepository.getInstance()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState(currentUser = authRepository.currentUser)
    )
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.currentUserFlow.collect { user ->
                _uiState.update { it.copy(currentUser = user, isLoading = false) }
            }
        }
        viewModelScope.launch {
            authRepository.authNoticeFlow.collect { notice ->
                if (!notice.isNullOrBlank()) {
                    _uiState.update { it.copy(errorMessage = notice, isLoading = false) }
                }
            }
        }
    }

    fun onEmailChanged(email: String) {
        _uiState.update {
            it.copy(
                email = email,
                emailError = null,
                errorMessage = null
            )
        }
    }

    fun onPasswordChanged(password: String) {
        _uiState.update {
            it.copy(
                password = password,
                passwordError = null,
                errorMessage = null
            )
        }
    }

    fun onConfirmPasswordChanged(confirmPassword: String) {
        _uiState.update {
            it.copy(
                confirmPassword = confirmPassword,
                confirmPasswordError = null,
                errorMessage = null
            )
        }
    }

    fun toggleAuthMode() {
        _uiState.update {
            it.copy(
                isSignUpMode = !it.isSignUpMode,
                errorMessage = null,
                emailError = null,
                passwordError = null,
                confirmPasswordError = null
            )
        }
    }

    fun clearError() {
        authRepository.clearAuthNotice()
        _uiState.update {
            it.copy(
                errorMessage = null,
                emailError = null,
                passwordError = null,
                confirmPasswordError = null
            )
        }
    }

    fun submit() {
        val currentState = _uiState.value
        val email = currentState.email.trim()
        val password = currentState.password.trim()
        val confirmPassword = currentState.confirmPassword.trim()

        var isValid = true
        var emailErr: String? = null
        var passwordErr: String? = null
        var confirmPasswordErr: String? = null

        if (email.isBlank()) {
            emailErr = "Email address is required."
            isValid = false
        } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailErr = "Please enter a valid email address."
            isValid = false
        }

        if (password.isBlank()) {
            passwordErr = "Password is required."
            isValid = false
        } else if (password.length < 6) {
            passwordErr = "Password must be at least 6 characters."
            isValid = false
        }

        if (currentState.isSignUpMode) {
            if (confirmPassword.isBlank()) {
                confirmPasswordErr = "Please confirm your password."
                isValid = false
            } else if (confirmPassword != password) {
                confirmPasswordErr = "Passwords do not match."
                isValid = false
            }
        }

        if (!isValid) {
            _uiState.update {
                it.copy(
                    emailError = emailErr,
                    passwordError = passwordErr,
                    confirmPasswordError = confirmPasswordErr
                )
            }
            return
        }

        _uiState.update { it.copy(isLoading = true, errorMessage = null) }

        viewModelScope.launch {
            val result = if (currentState.isSignUpMode) {
                authRepository.signUp(email, password)
            } else {
                authRepository.signIn(email, password)
            }

            result.fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            password = "",
                            confirmPassword = "",
                            errorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.message ?: "Authentication failed."
                        )
                    }
                }
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOutSafely()
            _uiState.update {
                it.copy(
                    currentUser = null,
                    email = "",
                    password = "",
                    confirmPassword = "",
                    errorMessage = null,
                    emailError = null,
                    passwordError = null,
                    confirmPasswordError = null
                )
            }
        }
    }
}
