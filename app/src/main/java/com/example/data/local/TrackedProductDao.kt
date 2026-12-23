package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackedProductDao {
    @Query("SELECT * FROM tracked_products ORDER BY displayOrder ASC, createdAt DESC")
    fun observeAllProducts(): Flow<List<TrackedProductEntity>>

    @Query("SELECT * FROM tracked_products ORDER BY displayOrder ASC, createdAt DESC")
    suspend fun getAllProductsOnce(): List<TrackedProductEntity>

    @Query("SELECT * FROM tracked_products WHERE id = :id")
    suspend fun getProductById(id: Long): TrackedProductEntity?

    @Query("SELECT MIN(displayOrder) FROM tracked_products")
    suspend fun getMinDisplayOrder(): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(product: TrackedProductEntity): Long

    @Update
    suspend fun updateProduct(product: TrackedProductEntity)

    @Query("UPDATE tracked_products SET displayOrder = :displayOrder WHERE id = :id")
    suspend fun updateDisplayOrder(id: Long, displayOrder: Int)

    @Transaction
    suspend fun updateAllDisplayOrders(orderedIds: List<Long>) {
        orderedIds.forEachIndexed { index, id ->
            updateDisplayOrder(id = id, displayOrder = index)
        }
    }

    @Query("UPDATE tracked_products SET categoryId = :categoryId WHERE id = :productId")
    suspend fun updateProductCategory(productId: Long, categoryId: Long?)

    @Query("UPDATE tracked_products SET categoryId = NULL WHERE categoryId = :categoryId")
    suspend fun clearCategoryFromProducts(categoryId: Long)

    @Query("DELETE FROM tracked_products WHERE id = :id")
    suspend fun deleteProductById(id: Long)
}
