package com.example.finditcampus

import com.example.finditcampus.data.local.entity.toDomainModel
import com.example.finditcampus.data.local.entity.toEntity
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.repository.InMemoryItemRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaimSystemTests {

    @Test
    fun claimEntityRoundTrip_preservesAllFieldsAndStatus() {
        val claim = Claim(
            id = "claim-1",
            itemId = "item-1",
            itemTitle = "Blue Earbuds",
            claimantId = "user-a",
            claimantEmail = "usera@campus.edu",
            ownerId = "user-b",
            colorAnswer = "Navy Blue",
            brandModelAnswer = "JBL",
            uniqueFeatureAnswer = "Small scratch near hinge",
            additionalInfoAnswer = "Contains right bud only",
            status = ClaimStatus.APPROVED,
            submittedAt = 1700000000000L
        )

        val roundTripped = claim.toEntity().toDomainModel()
        assertEquals(claim.id, roundTripped.id)
        assertEquals(claim.itemId, roundTripped.itemId)
        assertEquals(claim.claimantId, roundTripped.claimantId)
        assertEquals(claim.ownerId, roundTripped.ownerId)
        assertEquals(claim.colorAnswer, roundTripped.colorAnswer)
        assertEquals(claim.brandModelAnswer, roundTripped.brandModelAnswer)
        assertEquals(claim.uniqueFeatureAnswer, roundTripped.uniqueFeatureAnswer)
        assertEquals(claim.additionalInfoAnswer, roundTripped.additionalInfoAnswer)
        assertEquals(ClaimStatus.APPROVED, roundTripped.status)
    }

    @Test
    fun inMemoryClaimFlow_rejectsLostItemAndMarksItemRecoveredOnApprove() = runBlocking {
        val repo = InMemoryItemRepository.getInstance()

        // Item "2" is LOST, so claim submission must fail
        val lostResult = repo.submitClaim("2", "Blue", "ID", "Name", "Photo")
        assertTrue(lostResult.isFailure)

        // Item "1" is FOUND & ACTIVE & not my post, so claim submission succeeds
        val foundResult = repo.submitClaim("1", "Navy Blue", "Sony", "Scratch", "Black case")
        assertTrue(foundResult.isSuccess)
        val createdClaim = foundResult.getOrThrow()

        val approveResult = repo.approveClaim(createdClaim.id)
        assertTrue(approveResult.isSuccess)

        val updatedItem = repo.getItemById("1").first()
        assertEquals(ItemStatus.RECOVERED, updatedItem?.status)
    }
}
