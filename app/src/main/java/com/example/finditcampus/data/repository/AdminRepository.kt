package com.example.finditcampus.data.repository

import android.content.Context
import com.example.finditcampus.data.model.AdminOverview
import com.example.finditcampus.data.model.AdminUser
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.remote.AdminApiClient

interface AdminRepository {
    suspend fun fetchOverview(): Result<AdminOverview>
    suspend fun fetchAllItems(): Result<List<Item>>
    suspend fun deleteItemAsAdmin(itemId: String): Result<Unit>
    suspend fun fetchAllClaims(): Result<List<Claim>>
    suspend fun rejectClaimAsAdmin(claimId: String): Result<Unit>
    suspend fun deleteClaimAsAdmin(claimId: String): Result<Unit>
    suspend fun fetchAllUsers(): Result<List<AdminUser>>
    suspend fun setUserDisabled(uid: String, disabled: Boolean): Result<Unit>
}

class FirebaseAdminRepository private constructor(
    private val authRepository: AuthRepository,
    private val itemRepository: RoomItemRepository
) : AdminRepository {

    private suspend fun requireAdminToken(): Result<Pair<String, String?>> {
        val user = authRepository.currentUser
            ?: return Result.failure(Exception("You must be signed in as an administrator."))
        val isAdmin = authRepository.refreshAdminStatus(forceRefresh = false)
        if (!isAdmin) {
            return Result.failure(Exception("Access denied: Administrator privileges required."))
        }
        val token = authRepository.getIdToken(forceRefresh = false)
            ?: return Result.failure(Exception("Could not obtain Firebase ID token."))
        return Result.success(token to user.uid)
    }

    override suspend fun fetchOverview(): Result<AdminOverview> {
        val (token, _) = requireAdminToken().getOrElse { return Result.failure(it) }
        return AdminApiClient.fetchOverview(token)
    }

    override suspend fun fetchAllItems(): Result<List<Item>> {
        val (token, uid) = requireAdminToken().getOrElse { return Result.failure(it) }
        return AdminApiClient.fetchItems(token, uid)
    }

    override suspend fun deleteItemAsAdmin(itemId: String): Result<Unit> {
        val (token, _) = requireAdminToken().getOrElse { return Result.failure(it) }
        return AdminApiClient.deleteItem(itemId, token).onSuccess {
            itemRepository.deleteLocalItemAndClaims(itemId)
        }
    }

    override suspend fun fetchAllClaims(): Result<List<Claim>> {
        val (token, _) = requireAdminToken().getOrElse { return Result.failure(it) }
        return AdminApiClient.fetchClaims(token)
    }

    override suspend fun rejectClaimAsAdmin(claimId: String): Result<Unit> {
        val (token, _) = requireAdminToken().getOrElse { return Result.failure(it) }
        return AdminApiClient.rejectClaim(claimId, token).onSuccess {
            itemRepository.markLocalClaimRejected(claimId)
        }
    }

    override suspend fun deleteClaimAsAdmin(claimId: String): Result<Unit> {
        val (token, _) = requireAdminToken().getOrElse { return Result.failure(it) }
        return AdminApiClient.deleteClaim(claimId, token).onSuccess {
            itemRepository.deleteLocalClaim(claimId)
        }
    }

    override suspend fun fetchAllUsers(): Result<List<AdminUser>> {
        val (token, _) = requireAdminToken().getOrElse { return Result.failure(it) }
        return AdminApiClient.fetchUsers(token)
    }

    override suspend fun setUserDisabled(uid: String, disabled: Boolean): Result<Unit> {
        val (token, _) = requireAdminToken().getOrElse { return Result.failure(it) }
        return AdminApiClient.setUserDisabled(uid, disabled, token)
    }

    companion object {
        @Volatile
        private var INSTANCE: FirebaseAdminRepository? = null

        fun getInstance(context: Context): FirebaseAdminRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: FirebaseAdminRepository(
                    authRepository = FirebaseAuthRepository.getInstance(),
                    itemRepository = RoomItemRepository.getInstance(context)
                ).also { INSTANCE = it }
            }
        }
    }
}
