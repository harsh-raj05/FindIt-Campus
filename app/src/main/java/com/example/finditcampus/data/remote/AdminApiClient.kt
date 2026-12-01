package com.example.finditcampus.data.remote

import android.util.Log
import com.example.finditcampus.data.model.AdminOverview
import com.example.finditcampus.data.model.AdminUser
import com.example.finditcampus.data.model.Category
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.model.ItemType
import com.example.finditcampus.data.model.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object AdminApiClient {

    private const val TAG = "AdminApiClient"
    private const val BASE_URL = "https://findit-campus-backend-qyf9.onrender.com/api/admin"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val EMPTY_BODY = "{}".toRequestBody(JSON_MEDIA_TYPE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun fetchOverview(idToken: String): Result<AdminOverview> {
        return executeGet("$BASE_URL/overview", idToken, ::parseOverviewJson)
    }

    suspend fun fetchItems(idToken: String, currentUid: String?): Result<List<Item>> {
        return executeGet("$BASE_URL/items", idToken) { json ->
            parseItemsJson(json, currentUid)
        }
    }

    suspend fun deleteItem(itemId: String, idToken: String): Result<Unit> {
        if (itemId.isBlank()) return Result.failure(IllegalArgumentException("Missing itemId"))
        val encodedId = URLEncoder.encode(itemId, "UTF-8")
        return executeAuthorizedRequest(
            Request.Builder()
                .url("$BASE_URL/items/$encodedId")
                .delete()
                .build(),
            idToken
        ).map { Unit }
    }

    suspend fun fetchClaims(idToken: String): Result<List<Claim>> {
        return executeGet("$BASE_URL/claims", idToken, ::parseClaimsJson)
    }

    suspend fun rejectClaim(claimId: String, idToken: String): Result<Unit> {
        if (claimId.isBlank()) return Result.failure(IllegalArgumentException("Missing claimId"))
        val encodedId = URLEncoder.encode(claimId, "UTF-8")
        return executeAuthorizedRequest(
            Request.Builder()
                .url("$BASE_URL/claims/$encodedId/reject")
                .post(EMPTY_BODY)
                .build(),
            idToken
        ).map { Unit }
    }

    suspend fun deleteClaim(claimId: String, idToken: String): Result<Unit> {
        if (claimId.isBlank()) return Result.failure(IllegalArgumentException("Missing claimId"))
        val encodedId = URLEncoder.encode(claimId, "UTF-8")
        return executeAuthorizedRequest(
            Request.Builder()
                .url("$BASE_URL/claims/$encodedId")
                .delete()
                .build(),
            idToken
        ).map { Unit }
    }

    suspend fun fetchUsers(idToken: String): Result<List<AdminUser>> {
        return executeGet("$BASE_URL/users", idToken, ::parseUsersJson)
    }

    suspend fun setUserDisabled(uid: String, disabled: Boolean, idToken: String): Result<Unit> {
        if (uid.isBlank()) return Result.failure(IllegalArgumentException("Missing user UID"))
        val encodedUid = URLEncoder.encode(uid, "UTF-8")
        val payload = buildUserStatusPayload(disabled).toRequestBody(JSON_MEDIA_TYPE)
        return executeAuthorizedRequest(
            Request.Builder()
                .url("$BASE_URL/users/$encodedUid/status")
                .post(payload)
                .build(),
            idToken
        ).map { Unit }
    }

    private suspend fun <T> executeGet(
        url: String,
        idToken: String,
        mapper: (JSONObject) -> T
    ): Result<T> {
        val request = Request.Builder().url(url).get().build()
        return executeAuthorizedRequest(request, idToken).mapCatching(mapper)
    }

    private suspend fun executeAuthorizedRequest(
        baseRequest: Request,
        idToken: String
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        if (idToken.isBlank()) {
            return@withContext Result.failure(Exception("Missing Firebase ID token."))
        }

        val authorizedRequest = baseRequest.newBuilder()
            .header("Authorization", "Bearer $idToken")
            .build()

        return@withContext try {
            client.newCall(authorizedRequest).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val serverErr = extractServerError(rawBody, response.code)
                    Log.w(TAG, "Admin API error (${response.code}): $serverErr")
                    Result.failure(Exception(serverErr))
                } else {
                    val json = if (rawBody.isBlank()) JSONObject() else JSONObject(rawBody)
                    Result.success(json)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Admin API request failed", e)
            Result.failure(Exception(e.localizedMessage ?: "Network request failed."))
        }
    }

    internal fun buildUserStatusPayload(disabled: Boolean): String {
        return """{"disabled":$disabled}"""
    }

    internal fun extractServerError(rawBody: String, statusCode: Int): String {
        if (statusCode == 404 && !rawBody.contains("not found", ignoreCase = true)) {
            return "Admin endpoint unavailable (HTTP 404). Deploy the updated backend to Render."
        }
        val parsed = try {
            if (rawBody.isNotBlank()) JSONObject(rawBody).optString("error") else ""
        } catch (_: Exception) {
            ""
        }
        return when {
            parsed.isNotBlank() -> parsed
            statusCode == 401 -> "Session expired or unauthorized. Please sign in again."
            statusCode == 403 -> "Forbidden: Administrator privileges required."
            else -> "Server returned HTTP $statusCode"
        }
    }

    internal fun parseOverviewJson(json: JSONObject): AdminOverview {
        return AdminOverview(
            totalUsers = json.optInt("totalUsers", 0),
            totalLostItems = json.optInt("totalLostItems", 0),
            totalFoundItems = json.optInt("totalFoundItems", 0),
            recoveredItems = json.optInt("recoveredItems", 0),
            pendingClaims = json.optInt("pendingClaims", 0)
        )
    }

    internal fun parseItemsJson(json: JSONObject, currentUid: String?): List<Item> {
        val array = json.optJSONArray("items") ?: return emptyList()
        val result = ArrayList<Item>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val ownerUid = obj.optString("ownerUid").takeIf { it.isNotBlank() && it != "null" }
            val imageUrl = obj.optString("imageUrl").takeIf { it.isNotBlank() && it != "null" }
            val lat = if (obj.has("latitude") && !obj.isNull("latitude")) obj.optDouble("latitude") else null
            val lng = if (obj.has("longitude") && !obj.isNull("longitude")) obj.optDouble("longitude") else null

            result.add(
                Item(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    description = obj.optString("description"),
                    category = runCatching { Category.valueOf(obj.optString("category")) }.getOrDefault(Category.OTHER),
                    type = runCatching { ItemType.valueOf(obj.optString("type")) }.getOrDefault(ItemType.LOST),
                    locationName = obj.optString("locationName"),
                    date = obj.optString("date"),
                    status = runCatching { ItemStatus.valueOf(obj.optString("status")) }.getOrDefault(ItemStatus.ACTIVE),
                    contactInfo = obj.optString("contactInfo"),
                    isMyPost = ownerUid != null && ownerUid == currentUid,
                    imageUrl = imageUrl,
                    latitude = lat,
                    longitude = lng,
                    ownerUid = ownerUid,
                    syncStatus = SyncStatus.SYNCED,
                    updatedAt = obj.optLong("updatedAt", 0L)
                )
            )
        }
        return result
    }

    internal fun parseClaimsJson(json: JSONObject): List<Claim> {
        val array = json.optJSONArray("claims") ?: return emptyList()
        val result = ArrayList<Claim>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result.add(
                Claim(
                    id = obj.optString("id"),
                    itemId = obj.optString("itemId"),
                    itemTitle = obj.optString("itemTitle"),
                    claimantId = obj.optString("claimantId"),
                    claimantEmail = obj.optString("claimantEmail"),
                    ownerId = obj.optString("ownerId"),
                    colorAnswer = obj.optString("colorAnswer"),
                    brandModelAnswer = obj.optString("brandModelAnswer"),
                    uniqueFeatureAnswer = obj.optString("uniqueFeatureAnswer"),
                    additionalInfoAnswer = obj.optString("additionalInfoAnswer"),
                    status = runCatching { ClaimStatus.valueOf(obj.optString("status")) }.getOrDefault(ClaimStatus.PENDING),
                    submittedAt = obj.optLong("submittedAt", 0L),
                    syncStatus = SyncStatus.SYNCED,
                    updatedAt = obj.optLong("updatedAt", 0L)
                )
            )
        }
        return result
    }

    internal fun parseUsersJson(json: JSONObject): List<AdminUser> {
        val array = json.optJSONArray("users") ?: return emptyList()
        val result = ArrayList<AdminUser>(array.length())
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            result.add(
                AdminUser(
                    uid = obj.optString("uid"),
                    email = obj.optString("email"),
                    isAdmin = obj.optBoolean("isAdmin", false),
                    isDisabled = obj.optBoolean("isDisabled", false),
                    createdAt = obj.optString("createdAt").takeIf { it.isNotBlank() && it != "null" },
                    lastSignInAt = obj.optString("lastSignInAt").takeIf { it.isNotBlank() && it != "null" }
                )
            )
        }
        return result
    }
}
