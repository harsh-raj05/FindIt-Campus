package com.example.finditcampus.data.repository

import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface AuthRepository {
    val currentUserFlow: Flow<FirebaseUser?>
    val currentUser: FirebaseUser?
    suspend fun signIn(email: String, password: String): Result<FirebaseUser>
    suspend fun signUp(email: String, password: String): Result<FirebaseUser>
    suspend fun syncFcmToken(): Result<Unit>
    suspend fun updateFcmToken(token: String): Result<Unit>
    suspend fun signOutSafely()
    fun signOut()
}

class FirebaseAuthRepository private constructor() : AuthRepository {

    private val firebaseAuth: FirebaseAuth by lazy { FirebaseAuth.getInstance() }
    private val firestore: FirebaseFirestore by lazy { FirebaseFirestore.getInstance() }
    private val firebaseMessaging: FirebaseMessaging by lazy { FirebaseMessaging.getInstance() }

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
            val result = firebaseAuth.signInWithEmailAndPassword(email.trim(), password).awaitTask()
            val user = result?.user ?: throw Exception("User was null after sign in.")
            syncFcmToken()
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(Exception(mapFirebaseException(e)))
        }
    }

    override suspend fun signUp(email: String, password: String): Result<FirebaseUser> {
        return try {
            val result = firebaseAuth.createUserWithEmailAndPassword(email.trim(), password).awaitTask()
            val user = result?.user ?: throw Exception("User was null after sign up.")
            syncFcmToken()
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(Exception(mapFirebaseException(e)))
        }
    }

    override suspend fun syncFcmToken(): Result<Unit> = withContext(Dispatchers.IO) {
        val user = currentUser ?: return@withContext Result.success(Unit)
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
