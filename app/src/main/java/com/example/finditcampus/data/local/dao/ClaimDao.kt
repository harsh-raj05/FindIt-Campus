package com.example.finditcampus.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.finditcampus.data.local.entity.ClaimEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ClaimDao {

    @Query("SELECT * FROM claims WHERE itemId = :itemId ORDER BY submittedAt DESC")
    fun getClaimsForItem(itemId: String): Flow<List<ClaimEntity>>

    @Query("SELECT * FROM claims WHERE ownerId = :ownerId ORDER BY submittedAt DESC")
    fun getClaimsForOwner(ownerId: String): Flow<List<ClaimEntity>>

    @Query("SELECT * FROM claims WHERE claimantId = :claimantId ORDER BY submittedAt DESC")
    fun getClaimsByClaimant(claimantId: String): Flow<List<ClaimEntity>>

    @Query("SELECT * FROM claims WHERE itemId = :itemId AND claimantId = :claimantId LIMIT 1")
    fun getClaimByItemAndClaimant(itemId: String, claimantId: String): Flow<ClaimEntity?>

    @Query("SELECT * FROM claims WHERE id = :claimId LIMIT 1")
    suspend fun getClaimByIdSync(claimId: String): ClaimEntity?

    @Query("SELECT * FROM claims WHERE itemId = :itemId AND claimantId = :claimantId LIMIT 1")
    suspend fun getClaimByItemAndClaimantSync(itemId: String, claimantId: String): ClaimEntity?

    @Query("SELECT * FROM claims WHERE itemId = :itemId AND status = 'APPROVED' LIMIT 1")
    suspend fun getApprovedClaimForItemSync(itemId: String): ClaimEntity?

    @Query("SELECT * FROM claims WHERE itemId = :itemId AND status = 'PENDING'")
    suspend fun getPendingClaimsForItemSync(itemId: String): List<ClaimEntity>

    @Query("SELECT * FROM claims WHERE syncStatus = 'PENDING'")
    suspend fun getPendingSyncClaims(): List<ClaimEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClaim(claim: ClaimEntity)

    @Query("UPDATE claims SET status = :status, updatedAt = :updatedAt, syncStatus = :syncStatus WHERE id = :claimId")
    suspend fun updateClaimStatus(claimId: String, status: String, updatedAt: Long, syncStatus: String)

    @Query("UPDATE claims SET status = 'REJECTED', updatedAt = :updatedAt, syncStatus = :syncStatus WHERE itemId = :itemId AND id != :approvedClaimId AND status = 'PENDING'")
    suspend fun rejectOtherPendingClaims(itemId: String, approvedClaimId: String, updatedAt: Long, syncStatus: String)

    @Query("UPDATE claims SET syncStatus = :syncStatus, updatedAt = :updatedAt WHERE id = :claimId")
    suspend fun updateSyncStatus(claimId: String, syncStatus: String, updatedAt: Long)

    @Query("SELECT id FROM claims WHERE ownerId = :ownerId AND syncStatus = 'SYNCED'")
    suspend fun getSyncedClaimIdsForOwner(ownerId: String): List<String>

    @Query("SELECT id FROM claims WHERE claimantId = :claimantId AND syncStatus = 'SYNCED'")
    suspend fun getSyncedClaimIdsForClaimant(claimantId: String): List<String>

    @Query("DELETE FROM claims WHERE itemId = :itemId")
    suspend fun deleteClaimsForItem(itemId: String)

    @Query("DELETE FROM claims WHERE id = :claimId")
    suspend fun deleteClaimById(claimId: String)
}
