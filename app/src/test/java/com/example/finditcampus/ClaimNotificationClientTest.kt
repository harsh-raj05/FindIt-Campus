package com.example.finditcampus

import com.example.finditcampus.data.remote.ClaimNotificationClient
import com.example.finditcampus.data.remote.ClaimNotificationType
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaimNotificationClientTest {

    @Test
    fun buildClaimNotificationPayload_containsClaimIdAndType() {
        val payload = ClaimNotificationClient.buildClaimNotificationPayload(
            claimId = "claim-123",
            type = ClaimNotificationType.CLAIM_APPROVED
        )
        assertTrue(payload.contains("\"claimId\":\"claim-123\""))
        assertTrue(payload.contains("\"notificationType\":\"CLAIM_APPROVED\""))
    }
}
