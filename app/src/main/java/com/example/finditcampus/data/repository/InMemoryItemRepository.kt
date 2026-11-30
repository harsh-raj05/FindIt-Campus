package com.example.finditcampus.data.repository

import com.example.finditcampus.data.model.Category
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.model.ItemType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.UUID

class InMemoryItemRepository private constructor() : ItemRepository {

    private val sampleItems = listOf(
        Item(
            id = "1",
            title = "Blue Wireless Earbuds",
            description = "Found a pair of navy blue wireless earbuds in a black charging case near CSE Lab 3.",
            category = Category.ELECTRONICS,
            type = ItemType.FOUND,
            locationName = "Block A - CSE Lab 3",
            date = "2026-03-28",
            contactInfo = "cse_lab_assistant@campus.edu",
            status = ItemStatus.ACTIVE,
            isMyPost = false
        ),
        Item(
            id = "2",
            title = "Campus ID Card - Alex Smith",
            description = "Lost my student ID card somewhere near the Central Library or Cafeteria.",
            category = Category.KEYS,
            type = ItemType.LOST,
            locationName = "Central Library / Cafeteria",
            date = "2026-03-29",
            contactInfo = "alex.smith@student.campus.edu",
            status = ItemStatus.ACTIVE,
            isMyPost = true
        ),
        Item(
            id = "3",
            title = "Black Leather Wallet",
            description = "Found a black leather wallet containing student card and driving license.",
            category = Category.ACCESSORIES,
            type = ItemType.FOUND,
            locationName = "Main Sports Ground",
            date = "2026-03-29",
            contactInfo = "security_office@campus.edu",
            status = ItemStatus.ACTIVE,
            isMyPost = false
        ),
        Item(
            id = "4",
            title = "Calculus Textbook",
            description = "Lost 3rd Edition Stewart Calculus book with yellow sticky notes inside.",
            category = Category.DOCUMENTS,
            type = ItemType.LOST,
            locationName = "Lecture Hall 102",
            date = "2026-03-27",
            contactInfo = "alex.smith@student.campus.edu",
            status = ItemStatus.RECOVERED,
            isMyPost = true
        ),
        Item(
            id = "5",
            title = "HP Laptop Charger",
            description = "Found a 65W HP blue tip laptop charger left in Study Pod B.",
            category = Category.ELECTRONICS,
            type = ItemType.FOUND,
            locationName = "Central Library - 2nd Floor",
            date = "2026-03-26",
            contactInfo = "library_helpdesk@campus.edu",
            status = ItemStatus.RECOVERED,
            isMyPost = false
        ),
        Item(
            id = "6",
            title = "Red Water Bottle",
            description = "Lost stainless steel insulated water bottle with stickers on it.",
            category = Category.OTHER,
            type = ItemType.LOST,
            locationName = "Student Union Complex",
            date = "2026-03-25",
            contactInfo = "alex.smith@student.campus.edu",
            status = ItemStatus.ACTIVE,
            isMyPost = true
        )
    )

    private val _itemsFlow = MutableStateFlow(sampleItems)
    private val _claimsFlow = MutableStateFlow<List<Claim>>(emptyList())

    override fun getItems(): StateFlow<List<Item>> {
        return _itemsFlow.asStateFlow()
    }

    override fun getItemById(id: String): Flow<Item?> {
        return _itemsFlow.map { list -> list.find { it.id == id } }
    }

    override suspend fun addItem(item: Item) {
        val newItem = if (item.id.isBlank()) {
            item.copy(id = UUID.randomUUID().toString(), isMyPost = true)
        } else {
            item
        }
        _itemsFlow.value = listOf(newItem) + _itemsFlow.value
    }

    override suspend fun updateItem(item: Item) {
        _itemsFlow.value = _itemsFlow.value.map { if (it.id == item.id) item else it }
    }

    override suspend fun deleteItem(itemId: String) {
        _itemsFlow.value = _itemsFlow.value.filter { it.id != itemId }
    }

    override suspend fun updateItemStatus(itemId: String, status: ItemStatus) {
        _itemsFlow.value = _itemsFlow.value.map {
            if (it.id == itemId) it.copy(status = status) else it
        }
    }

    override fun searchItems(query: String, filterType: ItemType?): Flow<List<Item>> {
        return _itemsFlow.map { list ->
            list.filter { item ->
                val matchesQuery = query.isBlank() ||
                        item.title.contains(query, ignoreCase = true) ||
                        item.locationName.contains(query, ignoreCase = true) ||
                        item.description.contains(query, ignoreCase = true) ||
                        item.category.displayName.contains(query, ignoreCase = true)
                val matchesType = filterType == null || item.type == filterType
                matchesQuery && matchesType
            }
        }
    }

    override suspend fun syncWithCloud() {
        // No-op for in-memory repo
    }

    override fun getClaimsForItem(itemId: String): Flow<List<Claim>> {
        return _claimsFlow.map { list -> list.filter { it.itemId == itemId } }
    }

    override fun getIncomingClaimsForOwner(ownerId: String): Flow<List<Claim>> {
        return _claimsFlow.map { list -> list.filter { it.ownerId == ownerId } }
    }

    override fun getClaimsByClaimant(claimantId: String): Flow<List<Claim>> {
        return _claimsFlow.map { list -> list.filter { it.claimantId == claimantId } }
    }

    override fun getUserClaimForItem(itemId: String, claimantId: String): Flow<Claim?> {
        return _claimsFlow.map { list -> list.find { it.itemId == itemId && it.claimantId == claimantId } }
    }

    override fun getClaimsSyncError(): Flow<String?> = flowOf(null)

    override suspend fun submitClaim(
        itemId: String,
        colorAnswer: String,
        brandModelAnswer: String,
        uniqueFeatureAnswer: String,
        additionalInfoAnswer: String
    ): Result<Claim> {
        val item = _itemsFlow.value.find { it.id == itemId }
            ?: return Result.failure(Exception("Item not found"))
        if (item.type != ItemType.FOUND || item.status != ItemStatus.ACTIVE || item.isMyPost) {
            return Result.failure(Exception("Item cannot be claimed"))
        }
        val claim = Claim(
            id = UUID.randomUUID().toString(),
            itemId = item.id,
            itemTitle = item.title,
            claimantId = "local_user",
            claimantEmail = "student@campus.edu",
            ownerId = item.ownerUid ?: "campus_admin",
            colorAnswer = colorAnswer.trim(),
            brandModelAnswer = brandModelAnswer.trim(),
            uniqueFeatureAnswer = uniqueFeatureAnswer.trim(),
            additionalInfoAnswer = additionalInfoAnswer.trim()
        )
        _claimsFlow.value = listOf(claim) + _claimsFlow.value
        return Result.success(claim)
    }

    override suspend fun approveClaim(claimId: String): Result<Unit> {
        val claim = _claimsFlow.value.find { it.id == claimId }
            ?: return Result.failure(Exception("Claim not found"))
        _claimsFlow.value = _claimsFlow.value.map {
            when {
                it.id == claimId -> it.copy(status = ClaimStatus.APPROVED)
                it.itemId == claim.itemId && it.status == ClaimStatus.PENDING -> it.copy(status = ClaimStatus.REJECTED)
                else -> it
            }
        }
        updateItemStatus(claim.itemId, ItemStatus.RECOVERED)
        return Result.success(Unit)
    }

    override suspend fun rejectClaim(claimId: String): Result<Unit> {
        _claimsFlow.value = _claimsFlow.value.map {
            if (it.id == claimId) it.copy(status = ClaimStatus.REJECTED) else it
        }
        return Result.success(Unit)
    }

    companion object {
        @Volatile
        private var INSTANCE: InMemoryItemRepository? = null

        fun getInstance(): InMemoryItemRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: InMemoryItemRepository().also { INSTANCE = it }
            }
        }
    }
}
