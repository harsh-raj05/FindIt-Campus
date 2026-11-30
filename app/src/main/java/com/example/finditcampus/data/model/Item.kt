package com.example.finditcampus.data.model

data class Item(
    val id: String,
    val title: String,
    val description: String,
    val category: Category,
    val type: ItemType,
    val locationName: String,
    val date: String,
    val status: ItemStatus = ItemStatus.ACTIVE,
    val contactInfo: String = "",
    val isMyPost: Boolean = false,
    val imageUrl: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val ownerUid: String? = null,
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val location: String get() = locationName
    val datePosted: String get() = date
    val isResolved: Boolean get() = status == ItemStatus.RECOVERED
}
