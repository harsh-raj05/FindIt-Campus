package com.example.finditcampus.data.repository

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface AuthRepository {
    val currentUserFlow: Flow<FirebaseUser?>
    val isAdminFlow: Flow<Boolean>
    val authNoticeFlow: Flow<String?>
    val currentUser: FirebaseUser?
    suspend fun signIn(email: String, password: String): Result<FirebaseUser>
    suspend fun signUp(email: String, password: String): Result<FirebaseUser>
    suspend fun refreshAdminStatus(forceRefresh: Boolean = true): Boolean
    suspend fun getIdToken(forceRefresh: Boolean = false): String?
    suspend fun syncFcmToken(): Result<Unit>
    suspend fun updateFcmToken(token: String): Result<Unit>
    fun clearAuthNotice()
    suspend fun signOutSafely()
    fun signOut()
}

class FirebaseAuthRepository private constructor() : AuthRepository {

    private val firebaseAuth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val firebaseMessaging: FirebaseMessaging by lazy { FirebaseMessaging.getInstance() }
    private val authScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isAdminFlow = MutableStateFlow(false)
    override val isAdminFlow: Flow<Boolean> = _isAdminFlow.asStateFlow()

    private val _authNoticeFlow = MutableStateFlow<String?>(null)
    override val authNoticeFlow: Flow<String?> = _authNoticeFlow.asStateFlow()

    private val userListenerLock = Any()
    private var observedUserUid: String? = null
    private var userDocListener: ListenerRegistration? = null

    init {
        try {
            firebaseAuth.addAuthStateListener { auth ->
                handleUserChanged(auth.currentUser)
            }
            firebaseAuth.addIdTokenListener(
                FirebaseAuth.IdTokenListener { auth ->
                    handleUserChanged(auth.currentUser)
                }
            )
            handleUserChanged(firebaseAuth.currentUser)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to initialize auth role listeners", e)
        }
    }

    private fun handleUserChanged(user: FirebaseUser?) {
        updateUserStatusListener(user?.uid)
        if (user == null) {
            _isAdminFlow.value = false
            return
        }
        authScope.launch {
            refreshAdminStatus(forceRefresh = false)
        }
    }

    private fun updateUserStatusListener(uid: String?) {
        synchronized(userListenerLock) {
            if (uid == observedUserUid) return
            userDocListener?.remove()
            userDocListener = null
            observedUserUid = uid

            if (uid.isNullOrBlank()) return

            try {
                userDocListener = firestore.collection("users")
                    .document(uid)
                    .addSnapshotListener { snapshot, error ->
                        if (error != null) {
                            Log.w(TAG, "User status listener error", error)
                            return@addSnapshotListener
                        }
                        if (snapshot?.getBoolean("isDisabled") == true) {
                            _authNoticeFlow.value = "Your account has been disabled by an administrator."
                            authScope.launch {
                                signOutSafely()
                            }
                        }
                    }
            } catch (e: Exception) {
                Log.w(TAG, "Could not attach user status listener", e)
            }
        }
    }

    override val currentUserFlow: Flow<FirebaseUser?> = callbackFlow {
        val auth = try {
            firebaseAuth
        } catch (_: Exception) {
            null
        }

        if (auth == null) {
            trySend(null)
            close()
            return@callbackFlow
        }

        val listener = FirebaseAuth.AuthStateListener { a ->
            trySend(a.currentUser)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser)
        awaitClose {
            auth.removeAuthStateListener(listener)
        }
    }

    override val currentUser: FirebaseUser?
        get() = try {
            firebaseAuth.currentUser
        } catch (_: Exception) {
            null
        }

    override suspend fun signIn(email: String, password: String): Result<FirebaseUser> {
        return try {
            clearAuthNotice()
            val result = firebaseAuth.signInWithEmailAndPassword(email.trim(), password).awaitTask()
            val user = result?.user ?: throw Exception("User was null after sign in.")
            ensureUserProfileSynced(user)
            refreshAdminStatus(forceRefresh = true)
            syncFcmToken()
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(Exception(mapFirebaseException(e)))
        }
    }

    override suspend fun signUp(email: String, password: String): Result<FirebaseUser> {
        return try {
            clearAuthNotice()
            val result = firebaseAuth.createUserWithEmailAndPassword(email.trim(), password).awaitTask()
            val user = result?.user ?: throw Exception("User was null after sign up.")
            ensureUserProfileSynced(user)
            refreshAdminStatus(forceRefresh = true)
            syncFcmToken()
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(Exception(mapFirebaseException(e)))
        }
    }

    override suspend fun refreshAdminStatus(forceRefresh: Boolean): Boolean = withContext(Dispatchers.IO) {
        val user = currentUser
        if (user == null) {
            _isAdminFlow.value = false
            return@withContext false
        }
        return@withContext try {
            val tokenResult = withTimeoutOrNull(4000L) {
                user.getIdToken(forceRefresh).awaitTask()
            }
            val adminClaim = hasAdminClaim(tokenResult?.claims)
            _isAdminFlow.value = adminClaim
            adminClaim
        } catch (e: Exception) {
            if (isDisabledAuthException(e)) {
                _authNoticeFlow.value = "Your account has been disabled by an administrator."
                signOutSafely()
            } else {
                Log.w(TAG, "Failed to refresh admin claim status", e)
            }
            false
        }
    }

    override suspend fun getIdToken(forceRefresh: Boolean): String? = withContext(Dispatchers.IO) {
        val user = currentUser ?: return@withContext null
        return@withContext try {
            val tokenResult = withTimeoutOrNull(4000L) {
                user.getIdToken(forceRefresh).awaitTask()
            }
            tokenResult?.token?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            if (isDisabledAuthException(e)) {
                _authNoticeFlow.value = "Your account has been disabled by an administrator."
                signOutSafely()
            }
            null
        }
    }

    override fun clearAuthNotice() {
        _authNoticeFlow.value = null
    }

    override suspend fun syncFcmToken(): Result<Unit> = withContext(Dispatchers.IO) {
        val user = currentUser ?: return@withContext Result.success(Unit)
        ensureUserProfileSynced(user)
        return@withContext try {
            val token = withTimeoutOrNull(5000L) {
                firebaseMessaging.token.awaitTask()
            }
            if (token.isNullOrBlank()) {
                Result.failure(Exception("Could not retrieve FCM token."))
            } else {
                saveTokenForUser(user, token)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch/sync FCM token", e)
            Result.failure(e)
        }
    }

    private suspend fun ensureUserProfileSynced(user: FirebaseUser) {
        try {
            val payload = hashMapOf<String, Any?>(
                "uid" to user.uid,
                "email" to (user.email ?: ""),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            withTimeoutOrNull(4000L) {
                firestore.collection("users")
                    .document(user.uid)
                    .set(payload, SetOptions.merge())
                    .awaitTask()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to ensure user profile in Firestore", e)
        }
    }

    private fun isDisabledAuthException(e: Exception): Boolean {
        if (e is FirebaseAuthInvalidUserException) {
            return e.errorCode == "ERROR_USER_DISABLED"
        }
        if (e is FirebaseAuthException) {
            return e.errorCode == "ERROR_USER_DISABLED"
        }
        return false
    }

    override suspend fun updateFcmToken(token: String): Result<Unit> = withContext(Dispatchers.IO) {
        val user = currentUser ?: return@withContext Result.success(Unit)
        if (token.isBlank()) return@withContext Result.success(Unit)
        return@withContext saveTokenForUser(user, token)
    }

    private suspend fun saveTokenForUser(user: FirebaseUser, token: String): Result<Unit> {
        return try {
            val payload = hashMapOf<String, Any?>(
                "uid" to user.uid,
                "email" to (user.email ?: ""),
                "fcmToken" to token,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            withTimeoutOrNull(4000L) {
                firestore.collection("users")
                    .document(user.uid)
                    .set(payload, SetOptions.merge())
                    .awaitTask()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save FCM token to Firestore", e)
            Result.failure(e)
        }
    }

    override suspend fun signOutSafely(): Unit = withContext(Dispatchers.IO) {
        val uid = currentUser?.uid
        try {
            if (!uid.isNullOrBlank()) {
                withTimeoutOrNull(1500L) {
                    firestore.collection("users")
                        .document(uid)
                        .update(
                            mapOf(
                                "fcmToken" to FieldValue.delete(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        .awaitTask()
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not clear FCM token before sign-out", e)
        } finally {
            signOut()
        }
    }

    override fun signOut() {
        try {
            firebaseAuth.signOut()
        } catch (_: Exception) {
        }
    }

    private fun mapFirebaseException(e: Exception): String {
        return if (e is FirebaseAuthException) {
            when (e.errorCode) {
                "ERROR_INVALID_EMAIL" -> "The email address is invalid."
                "ERROR_WRONG_PASSWORD", "ERROR_USER_NOT_FOUND", "ERROR_INVALID_CREDENTIAL" -> "Invalid email or password."
                "ERROR_USER_DISABLED" -> "This account has been disabled."
                "ERROR_EMAIL_ALREADY_IN_USE" -> "An account with this email already exists."
                "ERROR_WEAK_PASSWORD" -> "The password is too weak. Please use at least 6 characters."
                "ERROR_TOO_MANY_REQUESTS" -> "Too many failed attempts. Please try again later."
                "ERROR_OPERATION_NOT_ALLOWED" -> "Email/Password sign-in is not enabled in Firebase Console."
                else -> e.localizedMessage ?: "Authentication failed. Please try again."
            }
        } else {
            e.localizedMessage ?: "An unexpected authentication error occurred."
        }
    }

    companion object {
        private const val TAG = "FirebaseAuthRepository"

        @Volatile
        private var INSTANCE: FirebaseAuthRepository? = null

        internal fun hasAdminClaim(claims: Map<String, Any>?): Boolean {
            return claims?.get("admin") == true
        }

        fun getInstance(): FirebaseAuthRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: FirebaseAuthRepository().also { INSTANCE = it }
            }
        }
    }
}

private suspend fun <T> Task<T>.awaitTask(): T? = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (continuation.isActive) {
            if (task.isSuccessful) {
                continuation.resume(task.result)
            } else {
                continuation.resumeWithException(task.exception ?: Exception("Task failed"))
            }
        }
    }
}
