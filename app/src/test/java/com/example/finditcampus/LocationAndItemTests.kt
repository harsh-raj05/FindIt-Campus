package com.example.finditcampus

import com.example.finditcampus.data.local.entity.toEntity
import com.example.finditcampus.data.model.Category
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.model.ItemType
import com.example.finditcampus.util.LocationUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationAndItemTests {

    @Test
    fun validCoordinates_acceptsRealCampusCoordinates() {
        assertTrue(LocationUtils.isValidCoordinates(31.2536, 75.7037))
    }

    @Test
    fun validCoordinates_rejectsNullZeroAndOutOfRange() {
        assertFalse(LocationUtils.isValidCoordinates(null, 75.7037))
        assertFalse(LocationUtils.isValidCoordinates(31.2536, null))
        assertFalse(LocationUtils.isValidCoordinates(0.0, 0.0))
        assertFalse(LocationUtils.isValidCoordinates(95.0, 75.7037))
        assertFalse(LocationUtils.isValidCoordinates(31.2536, 200.0))
        assertFalse(LocationUtils.isValidCoordinates(Double.NaN, 75.7037))
    }

    @Test
    fun itemToEntity_preservesImageUrlAndNullableCoordinates() {
        val itemWithImageAndCoords = Item(
            id = "item-1",
            title = "Keys",
            description = "Silver keychain",
            category = Category.KEYS,
            type = ItemType.LOST,
            locationName = "Block 34",
            date = "2026-11-27",
            status = ItemStatus.ACTIVE,
            contactInfo = "student@campus.edu",
            isMyPost = true,
            imageUrl = "https://ik.imagekit.io/demo/findit-campus/keys.jpg",
            latitude = 31.2550,
            longitude = 75.7040
        )

        val entity = itemWithImageAndCoords.toEntity()
        assertEquals("https://ik.imagekit.io/demo/findit-campus/keys.jpg", entity.imageUrl)
        assertEquals(31.2550, entity.latitude!!, 0.0001)
        assertEquals(75.7040, entity.longitude!!, 0.0001)

        val itemWithoutCoords = itemWithImageAndCoords.copy(
            imageUrl = null,
            latitude = null,
            longitude = null
        )
        val noCoordsEntity = itemWithoutCoords.toEntity()
        assertNull(noCoordsEntity.imageUrl)
        assertNull(noCoordsEntity.latitude)
        assertNull(noCoordsEntity.longitude)
    }
}
