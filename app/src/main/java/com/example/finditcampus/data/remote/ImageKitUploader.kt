package com.example.finditcampus.data.remote

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

object ImageKitUploader {

    private const val TAG = "ImageKitUploader"
    private const val AUTH_ENDPOINT = "https://findit-campus-backend-qyf9.onrender.com/api/imagekit/auth"
    private const val UPLOAD_ENDPOINT = "https://upload.imagekit.io/api/v1/files/upload"

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun uploadImage(context: Context, imageUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            // Step 1: Request temporary authentication parameters from backend
            val authJson = fetchAuthParams()
            val token = authJson.optString("token")
            val expire = if (authJson.has("expire")) authJson.get("expire").toString() else ""
            val signature = authJson.optString("signature")
            val publicKey = authJson.optString("publicKey")

            if (token.isBlank() || expire.isBlank() || signature.isBlank() || publicKey.isBlank()) {
                return@withContext Result.failure(
                    Exception("Backend auth response is missing required ImageKit fields")
                )
            }

            // Step 2: Read image bytes from ContentResolver
            val inputStream = context.contentResolver.openInputStream(imageUri)
                ?: return@withContext Result.failure(Exception("Could not open selected image"))

            val imageBytes = inputStream.use { it.readBytes() }
            if (imageBytes.isEmpty()) {
                return@withContext Result.failure(Exception("Selected image file is empty"))
            }

            val mimeType = context.contentResolver.getType(imageUri) ?: "image/jpeg"
            val extension = when (mimeType.lowercase()) {
                "image/png" -> "png"
                "image/webp" -> "webp"
                else -> "jpg"
            }
            val mediaType = mimeType.toMediaTypeOrNull() ?: "image/jpeg".toMediaTypeOrNull()
            val fileName = "findit_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.$extension"

            // Step 3: Build multipart request for ImageKit Upload API
            val multipartBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", fileName, imageBytes.toRequestBody(mediaType))
                .addFormDataPart("fileName", fileName)
                .addFormDataPart("publicKey", publicKey)
                .addFormDataPart("token", token)
                .addFormDataPart("expire", expire)
                .addFormDataPart("signature", signature)
                .addFormDataPart("useUniqueFileName", "true")
                .addFormDataPart("folder", "/findit-campus")
                .build()

            val uploadRequest = Request.Builder()
                .url(UPLOAD_ENDPOINT)
                .post(multipartBody)
                .build()

            // Step 4: Upload to ImageKit and verify response
            client.newCall(uploadRequest).execute().use { uploadResponse ->
                val uploadResponseBodyStr = uploadResponse.body?.string()
                if (!uploadResponse.isSuccessful || uploadResponseBodyStr.isNullOrBlank()) {
                    val errMessage = parseImageKitError(uploadResponseBodyStr, uploadResponse.code)
                    Log.e(TAG, "ImageKit upload failed: $errMessage")
                    return@withContext Result.failure(Exception(errMessage))
                }

                // Step 5: Parse and validate returned ImageKit URL
                val uploadJson = JSONObject(uploadResponseBodyStr)
                val uploadedUrl = uploadJson.optString("url")
                if (uploadedUrl.isBlank() || !uploadedUrl.startsWith("http")) {
                    return@withContext Result.failure(
                        Exception("ImageKit response did not contain a valid image URL")
                    )
                }

                Log.d(TAG, "Successfully uploaded image to ImageKit: $uploadedUrl")
                Result.success(uploadedUrl)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during ImageKit image upload", e)
            Result.failure(e)
        }
    }

    /**
     * Fetches temporary ImageKit auth JSON from the deployed Render backend over HTTPS.
     */
    private fun fetchAuthParams(): JSONObject {
        val request = Request.Builder()
            .url(AUTH_ENDPOINT)
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string()
            if (!response.isSuccessful || bodyStr.isNullOrBlank()) {
                throw Exception("Backend auth failed (HTTP ${response.code})")
            }
            return JSONObject(bodyStr)
        }
    }

    private fun parseImageKitError(bodyStr: String?, httpCode: Int): String {
        if (bodyStr.isNullOrBlank()) {
            return "ImageKit upload failed with HTTP $httpCode"
        }
        return try {
            val json = JSONObject(bodyStr)
            val msg = json.optString("message").ifBlank { json.optString("help") }
            if (msg.isNotBlank()) "ImageKit error ($httpCode): $msg" else "ImageKit upload failed with HTTP $httpCode"
        } catch (_: Exception) {
            "ImageKit upload failed with HTTP $httpCode"
        }
    }
}
