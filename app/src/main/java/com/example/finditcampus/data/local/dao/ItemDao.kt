package com.example.finditcampus.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.finditcampus.data.local.entity.ItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {

    @Query("SELECT * FROM items ORDER BY date DESC, updatedAt DESC")
    fun getAllItems(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE id = :id")
    fun getItemById(id: String): Flow<ItemEntity?>

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun getItemEntityByIdSync(id: String): ItemEntity?

    @Query("SELECT * FROM items WHERE syncStatus = 'PENDING'")
    suspend fun getPendingItems(): List<ItemEntity>

    @Query("SELECT id FROM items WHERE ownerUid IS NOT NULL AND syncStatus = 'SYNCED'")
    suspend fun getSyncedOwnedItemIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: ItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<ItemEntity>)

    @Update
    suspend fun updateItem(item: ItemEntity)

    @Delete
    suspend fun deleteItem(item: ItemEntity)

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun deleteItemById(id: String)

    @Query("UPDATE items SET status = :status, updatedAt = :updatedAt, syncStatus = :syncStatus WHERE id = :id")
    suspend fun updateItemStatusWithSync(id: String, status: String, updatedAt: Long, syncStatus: String)

    @Query("UPDATE items SET status = :status WHERE id = :id")
    suspend fun updateItemStatus(id: String, status: String)

    @Query("UPDATE items SET syncStatus = :syncStatus, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateSyncStatus(id: String, syncStatus: String, updatedAt: Long)

    @Query("SELECT * FROM items WHERE title LIKE '%' || :query || '%' OR locationName LIKE '%' || :query || '%' OR description LIKE '%' || :query || '%' ORDER BY date DESC, updatedAt DESC")
    fun searchItems(query: String): Flow<List<ItemEntity>>
}
