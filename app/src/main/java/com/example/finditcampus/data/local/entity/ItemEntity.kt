package com.example.finditcampus.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.finditcampus.data.model.Category
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.model.ItemType
import com.example.finditcampus.data.model.SyncStatus
import com.google.firebase.auth.FirebaseAuth

@Entity(tableName = "items")
data class ItemEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val description: String,
    val category: String,
    val type: String,
    val locationName: String,
    val date: String,
    val status: String,
    val contactInfo: String,
    val isMyPost: Boolean,
    val imageUrl: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val ownerUid: String? = null,
    val syncStatus: String = "SYNCED",
    val updatedAt: Long = 0L
)

fun ItemEntity.toDomainModel(): Item {
    val parsedCategory = try {
        Category.valueOf(category)
    } catch (e: Exception) {
        Category.entries.find { it.displayName.equals(category, ignoreCase = true) } ?: Category.OTHER
    }

    val parsedType = try {
        ItemType.valueOf(type)
    } catch (e: Exception) {
        if (type.equals("FOUND", ignoreCase = true)) ItemType.FOUND else ItemType.LOST
    }

    val parsedStatus = try {
        ItemStatus.valueOf(status)
    } catch (e: Exception) {
        if (status.equals("RECOVERED", ignoreCase = true)) ItemStatus.RECOVERED else ItemStatus.ACTIVE
    }

    val parsedSyncStatus = try {
        SyncStatus.valueOf(syncStatus)
    } catch (e: Exception) {
        SyncStatus.SYNCED
    }

    val currentUserId = FirebaseAuth.getInstance().currentUser?.uid
    val computedIsMyPost = if (!ownerUid.isNullOrBlank()) {
        ownerUid == currentUserId
    } else {
        isMyPost
    }

    return Item(
        id = id,
        title = title,
        description = description,
        category = parsedCategory,
        type = parsedType,
        locationName = locationName,
        date = date,
        status = parsedStatus,
        contactInfo = contactInfo,
        isMyPost = computedIsMyPost,
        imageUrl = imageUrl,
        latitude = latitude,
        longitude = longitude,
        ownerUid = ownerUid,
        syncStatus = parsedSyncStatus,
        updatedAt = updatedAt
    )
}

fun Item.toEntity(): ItemEntity {
    return ItemEntity(
        id = id,
        title = title,
        description = description,
        category = category.name,
        type = type.name,
        locationName = locationName,
        date = date,
        status = status.name,
        contactInfo = contactInfo,
        isMyPost = isMyPost,
        imageUrl = imageUrl,
        latitude = latitude,
        longitude = longitude,
        ownerUid = ownerUid,
        syncStatus = syncStatus.name,
        updatedAt = updatedAt
    )
}
