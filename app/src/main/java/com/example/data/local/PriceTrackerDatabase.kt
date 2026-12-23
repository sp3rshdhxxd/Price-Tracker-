package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [TrackedProductEntity::class, CategoryEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class PriceTrackerDatabase : RoomDatabase() {
    abstract fun trackedProductDao(): TrackedProductDao
    abstract fun categoryDao(): CategoryDao

    companion object {
        @Volatile
        private var instance: PriceTrackerDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE tracked_products ADD COLUMN displayOrder INTEGER NOT NULL DEFAULT 0"
                )
                // Seed existing items' displayOrder based on newest-first createdAt order.
                val cursor = db.query("SELECT id FROM tracked_products ORDER BY createdAt DESC")
                var order = 0
                cursor.use {
                    while (it.moveToNext()) {
                        val id = it.getLong(0)
                        db.execSQL(
                            "UPDATE tracked_products SET displayOrder = ? WHERE id = ?",
                            arrayOf<Any>(order, id)
                        )
                        order++
                    }
                }
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS categories (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "ALTER TABLE tracked_products ADD COLUMN categoryId INTEGER DEFAULT NULL"
                )
            }
        }

        fun getInstance(context: Context): PriceTrackerDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PriceTrackerDatabase::class.java,
                    "price_tracker.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
