package com.example.finditcampus

import com.example.finditcampus.data.model.AdminUser
import com.example.finditcampus.data.model.Category
import com.example.finditcampus.data.model.Claim
import com.example.finditcampus.data.model.ClaimStatus
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.model.ItemType
import com.example.finditcampus.data.remote.AdminApiClient
import com.example.finditcampus.data.repository.FirebaseAuthRepository
import com.example.finditcampus.ui.screens.admin.AdminClaimFilter
import com.example.finditcampus.ui.screens.admin.AdminDashboardViewModel
import com.example.finditcampus.ui.screens.admin.AdminItemFilter
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminDashboardTests {

    @Test
    fun hasAdminClaim_returnsTrueOnlyWhenAdminClaimIsBooleanTrue() {
        assertTrue(FirebaseAuthRepository.hasAdminClaim(mapOf("admin" to true)))
        assertFalse(FirebaseAuthRepository.hasAdminClaim(mapOf("admin" to false)))
        assertFalse(FirebaseAuthRepository.hasAdminClaim(mapOf("role" to "admin")))
        assertFalse(FirebaseAuthRepository.hasAdminClaim(emptyMap()))
        assertFalse(FirebaseAuthRepository.hasAdminClaim(null))
    }

    @Test
    fun accessAndUserStatusGuards_enforceAdminSafetyRules() {
        assertTrue(AdminDashboardViewModel.canAccessAdminDashboard(isSignedIn = true, isAdmin = true))
        assertFalse(AdminDashboardViewModel.canAccessAdminDashboard(isSignedIn = true, isAdmin = false))
        assertFalse(AdminDashboardViewModel.canAccessAdminDashboard(isSignedIn = false, isAdmin = true))

        val currentAdmin = AdminUser(uid = "admin-1", email = "admin@campus.edu", isAdmin = true)
        val otherAdmin = AdminUser(uid = "admin-2", email = "admin2@campus.edu", isAdmin = true)
        val student = AdminUser(uid = "student-1", email = "student@campus.edu", isAdmin = false)

        assertFalse(AdminDashboardViewModel.canModifyUserAccountStatus("admin-1", currentAdmin))
        assertFalse(AdminDashboardViewModel.canModifyUserAccountStatus("admin-1", otherAdmin))
        assertTrue(AdminDashboardViewModel.canModifyUserAccountStatus("admin-1", student))
    }

    @Test
    fun computeOverviewAndFilters_produceAccurateResults() {
        val users = listOf(
            AdminUser(uid = "admin-1", email = "admin@campus.edu", isAdmin = true),
            AdminUser(uid = "student-1", email = "alice@campus.edu", isAdmin = false),
            AdminUser(uid = "student-2", email = "bob@campus.edu", isAdmin = false, isDisabled = true)
        )
        val items = listOf(
            Item("i1", "Lost Laptop", "Dell XPS", Category.ELECTRONICS, ItemType.LOST, "Library", "2026-12-01", ItemStatus.ACTIVE),
            Item("i2", "Found Keys", "Hostel key", Category.KEYS, ItemType.FOUND, "Cafeteria", "2026-12-01", ItemStatus.ACTIVE),
            Item("i3", "Found Wallet", "Black wallet", Category.ACCESSORIES, ItemType.FOUND, "Block A", "2026-11-30", ItemStatus.RECOVERED)
        )
        val claims = listOf(
            Claim("c1", "i2", "Found Keys", "student-1", "alice@campus.edu", "u2", "Silver", "Godrej", "Red tag", "Hostel", ClaimStatus.PENDING),
            Claim("c2", "i3", "Found Wallet", "student-2", "bob@campus.edu", "u3", "Black", "Wildcraft", "Zip", "ID inside", ClaimStatus.APPROVED),
            Claim("c3", "i2", "Found Keys", "student-2", "bob@campus.edu", "u2", "Blue", "Unknown", "None", "Guess", ClaimStatus.REJECTED)
        )

        val overview = AdminDashboardViewModel.computeOverview(users, items, claims)
        assertEquals(3, overview.totalUsers)
        assertEquals(1, overview.totalLostItems)
        assertEquals(2, overview.totalFoundItems)
        assertEquals(1, overview.recoveredItems)
        assertEquals(1, overview.pendingClaims)

        assertEquals(1, AdminDashboardViewModel.filterItems(items, "laptop", AdminItemFilter.LOST).size)
        assertEquals(1, AdminDashboardViewModel.filterItems(items, "", AdminItemFilter.RECOVERED).size)
        assertEquals(1, AdminDashboardViewModel.filterClaims(claims, AdminClaimFilter.PENDING).size)
        assertEquals(1, AdminDashboardViewModel.filterClaims(claims, AdminClaimFilter.REJECTED).size)
        assertEquals(1, AdminDashboardViewModel.filterUsers(users, "alice").size)
    }

    @Test
    fun adminApiClient_parsesResponsesAndPayloadsCorrectly() {
        val overviewJson = JSONObject(
            """{"totalUsers":12,"totalLostItems":4,"totalFoundItems":5,"recoveredItems":3,"pendingClaims":2}"""
        )
        val overview = AdminApiClient.parseOverviewJson(overviewJson)
        assertEquals(12, overview.totalUsers)
        assertEquals(2, overview.pendingClaims)

        val itemsJson = JSONObject(
            """{"items":[{"id":"i1","title":"AirPods","description":"White case","category":"ELECTRONICS","type":"FOUND","locationName":"Lib","date":"2026-12-01","status":"ACTIVE","contactInfo":"a@b.edu","ownerUid":"u1","updatedAt":12345}]}"""
        )
        val items = AdminApiClient.parseItemsJson(itemsJson, currentUid = "u1")
        assertEquals(1, items.size)
        assertEquals(ItemType.FOUND, items[0].type)
        assertTrue(items[0].isMyPost)

        val claimsJson = JSONObject(
            """{"claims":[{"id":"c1","itemId":"i1","itemTitle":"AirPods","claimantId":"u2","claimantEmail":"c@b.edu","ownerId":"u1","colorAnswer":"White","brandModelAnswer":"Apple","uniqueFeatureAnswer":"Sticker","additionalInfoAnswer":"Box","status":"PENDING","submittedAt":1000}]}"""
        )
        val claims = AdminApiClient.parseClaimsJson(claimsJson)
        assertEquals(1, claims.size)
        assertEquals(ClaimStatus.PENDING, claims[0].status)

        val usersJson = JSONObject(
            """{"users":[{"uid":"u1","email":"admin@campus.edu","isAdmin":true,"isDisabled":false}]}"""
        )
        val users = AdminApiClient.parseUsersJson(usersJson)
        assertEquals(1, users.size)
        assertTrue(users[0].isAdmin)

        assertEquals("""{"disabled":true}""", AdminApiClient.buildUserStatusPayload(true))
        assertEquals(
            "Forbidden: Administrator privileges required.",
            AdminApiClient.extractServerError("", 403)
        )
    }
}
