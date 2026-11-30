package com.example.finditcampus.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.SyncStatus

@Entity(tableName = "claims")
data class ClaimEntity(
    @PrimaryKey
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
    val status: String = ClaimStatus.PENDING.name,
    val submittedAt: Long,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val updatedAt: Long = 0L
)

fun ClaimEntity.toDomainModel(): Claim {
    val parsedStatus = try {
        ClaimStatus.valueOf(status)
    } catch (_: Exception) {
        ClaimStatus.PENDING
    }

    val parsedSyncStatus = try {
        SyncStatus.valueOf(syncStatus)
    } catch (_: Exception) {
        SyncStatus.SYNCED
    }

    return Claim(
        id = id,
        itemId = itemId,
        itemTitle = itemTitle,
        claimantId = claimantId,
        claimantEmail = claimantEmail,
        ownerId = ownerId,
        colorAnswer = colorAnswer,
        brandModelAnswer = brandModelAnswer,
        uniqueFeatureAnswer = uniqueFeatureAnswer,
        additionalInfoAnswer = additionalInfoAnswer,
        status = parsedStatus,
        submittedAt = submittedAt,
        syncStatus = parsedSyncStatus,
        updatedAt = updatedAt
    )
}

fun Claim.toEntity(): ClaimEntity {
    return ClaimEntity(
        id = id,
        itemId = itemId,
        itemTitle = itemTitle,
        claimantId = claimantId,
        claimantEmail = claimantEmail,
        ownerId = ownerId,
        colorAnswer = colorAnswer,
        brandModelAnswer = brandModelAnswer,
        uniqueFeatureAnswer = uniqueFeatureAnswer,
        additionalInfoAnswer = additionalInfoAnswer,
        status = status.name,
        submittedAt = submittedAt,
        syncStatus = syncStatus.name,
        updatedAt = updatedAt
    )
}
