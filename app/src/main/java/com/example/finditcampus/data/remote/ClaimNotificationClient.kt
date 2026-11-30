package com.example.finditcampus.data.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

enum class ClaimNotificationType {
    NEW_CLAIM,
    CLAIM_APPROVED,
    CLAIM_REJECTED
}

object ClaimNotificationClient {

    private const val TAG = "ClaimNotificationClient"
    private const val CLAIM_NOTIFICATION_ENDPOINT =
        "https://findit-campus-backend-qyf9.onrender.com/api/notifications/claim"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    internal fun buildClaimNotificationPayload(
        claimId: String,
        type: ClaimNotificationType
    ): String {
        val escapedClaimId = claimId
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        return """{"claimId":"$escapedClaimId","notificationType":"${type.name}"}"""
    }

    suspend fun notifyClaimEvent(
        claimId: String,
        type: ClaimNotificationType,
        firebaseIdToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (claimId.isBlank() || firebaseIdToken.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Missing claimId or auth token"))
        }

        return@withContext try {
            val payload = buildClaimNotificationPayload(claimId, type)
            val request = Request.Builder()
                .url(CLAIM_NOTIFICATION_ENDPOINT)
                .addHeader("Authorization", "Bearer $firebaseIdToken")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string()
                if (!response.isSuccessful) {
                    val errMsg = "Notification API HTTP ${response.code}: ${body ?: "Unknown error"}"
                    Log.w(TAG, errMsg)
                    Result.failure(Exception(errMsg))
                } else {
                    Log.d(TAG, "Claim notification processed (${type.name}): $body")
                    Result.success(Unit)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to call claim notification endpoint", e)
            Result.failure(e)
        }
    }
}
