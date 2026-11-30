package com.example.finditcampus.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.finditcampus.data.local.dao.ClaimDao
import com.example.finditcampus.data.local.dao.ItemDao
import com.example.finditcampus.data.local.entity.ClaimEntity
import com.example.finditcampus.data.local.entity.ItemEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(entities = [ItemEntity::class, ClaimEntity::class], version = 5, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun itemDao(): ItemDao
    abstract fun claimDao(): ClaimDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN latitude REAL DEFAULT NULL")
                db.execSQL("ALTER TABLE items ADD COLUMN longitude REAL DEFAULT NULL")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN ownerUid TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE items ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'SYNCED'")
                db.execSQL("ALTER TABLE items ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE items ADD COLUMN imageUrl TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `claims` (
                        `id` TEXT NOT NULL,
                        `itemId` TEXT NOT NULL,
                        `itemTitle` TEXT NOT NULL,
                        `claimantId` TEXT NOT NULL,
                        `claimantEmail` TEXT NOT NULL,
                        `ownerId` TEXT NOT NULL,
                        `colorAnswer` TEXT NOT NULL,
                        `brandModelAnswer` TEXT NOT NULL,
                        `uniqueFeatureAnswer` TEXT NOT NULL,
                        `additionalInfoAnswer` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `submittedAt` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED',
                        `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "findit_campus_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .addCallback(AppDatabaseCallback(context.applicationContext))
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class AppDatabaseCallback(
            private val context: Context
        ) : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                INSTANCE?.let { database ->
                    CoroutineScope(Dispatchers.IO).launch {
                        populateDatabase(database.itemDao())
                    }
                }
            }

            suspend fun populateDatabase(itemDao: ItemDao) {
                val currentTime = System.currentTimeMillis()
                val initialItems = listOf(
                    ItemEntity(
                        id = "1",
                        title = "Blue Wireless Earbuds",
                        description = "Found a pair of navy blue wireless earbuds in a black charging case near CSE Lab 3.",
                        category = "ELECTRONICS",
                        type = "FOUND",
                        locationName = "Block A - CSE Lab 3",
                        date = "2026-03-28",
                        status = "ACTIVE",
                        contactInfo = "cse_lab_assistant@campus.edu",
                        isMyPost = false,
                        latitude = 31.2536,
                        longitude = 75.7037,
                        ownerUid = null,
                        syncStatus = "SYNCED",
                        updatedAt = currentTime
                    ),
                    ItemEntity(
                        id = "2",
                        title = "Campus ID Card - Alex Smith",
                        description = "Lost my student ID card somewhere near the Central Library or Cafeteria.",
                        category = "KEYS",
                        type = "LOST",
                        locationName = "Central Library / Cafeteria",
                        date = "2026-03-29",
                        status = "ACTIVE",
                        contactInfo = "alex.smith@student.campus.edu",
                        isMyPost = true,
                        latitude = 31.2542,
                        longitude = 75.7045,
                        ownerUid = null,
                        syncStatus = "SYNCED",
                        updatedAt = currentTime
                    ),
                    ItemEntity(
                        id = "3",
                        title = "Black Leather Wallet",
                        description = "Found a black leather wallet containing student card and driving license.",
                        category = "ACCESSORIES",
                        type = "FOUND",
                        locationName = "Main Sports Ground",
                        date = "2026-03-29",
                        status = "ACTIVE",
                        contactInfo = "security_office@campus.edu",
                        isMyPost = false,
                        latitude = 31.2520,
                        longitude = 75.7020,
                        ownerUid = null,
                        syncStatus = "SYNCED",
                        updatedAt = currentTime
                    ),
                    ItemEntity(
                        id = "4",
                        title = "Calculus Textbook",
                        description = "Lost 3rd Edition Stewart Calculus book with yellow sticky notes inside.",
                        category = "DOCUMENTS",
                        type = "LOST",
                        locationName = "Lecture Hall 102",
                        date = "2026-03-27",
                        status = "RECOVERED",
                        contactInfo = "alex.smith@student.campus.edu",
                        isMyPost = true,
                        latitude = 31.2530,
                        longitude = 75.7050,
                        ownerUid = null,
                        syncStatus = "SYNCED",
                        updatedAt = currentTime
                    )
                )
                itemDao.insertItems(initialItems)
            }
        }
    }
}
