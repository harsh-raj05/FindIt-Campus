package com.example.finditcampus.data.repository

import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.model.ItemType
import kotlinx.coroutines.flow.Flow

interface ItemRepository {
    fun getItems(): Flow<List<Item>>
    fun getItemById(id: String): Flow<Item?>
    suspend fun addItem(item: Item)
    suspend fun updateItem(item: Item)
    suspend fun deleteItem(itemId: String)
    suspend fun updateItemStatus(itemId: String, status: ItemStatus)
    fun searchItems(query: String, filterType: ItemType?): Flow<List<Item>>
    suspend fun syncWithCloud()

    fun getClaimsForItem(itemId: String): Flow<List<Claim>>
    fun getIncomingClaimsForOwner(ownerId: String): Flow<List<Claim>>
    fun getClaimsByClaimant(claimantId: String): Flow<List<Claim>>
    fun getUserClaimForItem(itemId: String, claimantId: String): Flow<Claim?>
    fun getClaimsSyncError(): Flow<String?>
    suspend fun submitClaim(
        itemId: String,
        colorAnswer: String,
        brandModelAnswer: String,
        uniqueFeatureAnswer: String,
        additionalInfoAnswer: String
    ): Result<Claim>
    suspend fun approveClaim(claimId: String): Result<Unit>
    suspend fun rejectClaim(claimId: String): Result<Unit>
}
