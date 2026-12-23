package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracked_products")
data class TrackedProductEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val url: String,
    val productName: String,
    val storeName: String,
    val initialPriceInr: Double,
    val currentPriceInr: Double,
    val inStock: Boolean = true,
    val lastUpdated: Long,
    val lastError: String? = null,
    val createdAt: Long = lastUpdated,
    val displayOrder: Int = 0,
    val categoryId: Long? = null,
)
