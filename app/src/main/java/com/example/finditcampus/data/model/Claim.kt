package com.example.finditcampus.data.model

data class Claim(
    val id: String,
    val itemId: String,
    val itemTitle: String,
    val claimantId: String,
    val claimantEmail: String,
    val ownerId: String,
    val colorAnswer: String,
    val brandModelAnswer: String,
    val uniqueFeatureAnswer: String,
    val additionalInfoAnswer: String,
    val status: ClaimStatus = ClaimStatus.PENDING,
    val submittedAt: Long = System.currentTimeMillis(),
    val syncStatus: SyncStatus = SyncStatus.SYNCED,
    val updatedAt: Long = System.currentTimeMillis()
)
