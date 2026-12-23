package com.example.data.repository

import android.util.Log
import androidx.room.withTransaction
import com.example.data.local.CategoryDao
import com.example.data.local.CategoryEntity
import com.example.data.local.PriceTrackerDatabase
import com.example.data.local.TrackedProductDao
import com.example.data.local.TrackedProductEntity
import com.example.data.remote.GeminiPriceExtractor
import com.example.data.remote.HiddenWebViewFetcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

private const val TAG = "PriceTrackerRepository"

sealed interface RefreshOutcome {
    data class Updated(val product: TrackedProductEntity) : RefreshOutcome
    data class PreservedWithWarning(val product: TrackedProductEntity, val warning: String) : RefreshOutcome
}

class PriceTrackerRepository(
    private val dao: TrackedProductDao,
    private val categoryDao: CategoryDao,
    private val database: PriceTrackerDatabase,
    private val webViewFetcher: HiddenWebViewFetcher,
    private val priceExtractor: GeminiPriceExtractor,
) {
    val trackedProducts: Flow<List<TrackedProductEntity>> = dao.observeAllProducts()
    val categories: Flow<List<CategoryEntity>> = categoryDao.observeAllCategories()

    suspend fun getAllProductsSnapshot(): List<TrackedProductEntity> = dao.getAllProductsOnce()

    suspend fun addProductFromUrl(
        url: String,
        categoryId: Long? = null,
        onStageChange: (String) -> Unit = {},
    ): Result<TrackedProductEntity> {
        return try {
            onStageChange("Loading store page…")
            val page = webViewFetcher.fetchPageContent(url)

            onStageChange("Extracting INR price with Gemini…")
            val extracted = priceExtractor.extractProductInfo(page)

            if (extracted.priceInr <= 0.0) {
                val reason = extracted.errorReason
                    ?: if (!extracted.inStock) {
                        "Product appears out of stock with no selling price."
                    } else {
                        "Could not find an outright INR selling price on this page."
                    }
                return Result.failure(IllegalStateException(reason))
            }

            val now = System.currentTimeMillis()
            val minOrder = dao.getMinDisplayOrder()
            val nextTopOrder = if (minOrder != null) minOrder - 1 else 0
            val entity = TrackedProductEntity(
                url = url,
                productName = extracted.productName,
                storeName = extracted.storeName,
                initialPriceInr = extracted.priceInr,
                currentPriceInr = extracted.priceInr,
                inStock = extracted.inStock,
                lastUpdated = now,
                lastError = if (!extracted.inStock) "Currently out of stock" else null,
                createdAt = now,
                displayOrder = nextTopOrder,
                categoryId = categoryId,
            )
            val id = dao.insertProduct(entity)
            Result.success(entity.copy(id = id))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add product from URL: $url", e)
            Result.failure(e)
        }
    }

    /**
     * Refreshes a single tracked item without ever overwriting initialPriceInr.
     * On any fetch error, CAPTCHA, or unavailable price, preserves previous currentPriceInr
     * and records a concise warning in lastError.
     */
    suspend fun refreshProduct(product: TrackedProductEntity): RefreshOutcome {
        val now = System.currentTimeMillis()
        return try {
            val page = webViewFetcher.fetchPageContent(product.url)
            val extracted = priceExtractor.extractProductInfo(page)

            if (extracted.priceInr <= 0.0) {
                val warning = extracted.errorReason?.take(120)
                    ?: if (!extracted.inStock) {
                        "Out of stock — keeping last known price"
                    } else {
                        "Price unavailable — keeping last known price"
                    }
                val preserved = product.copy(
                    // initialPriceInr and currentPriceInr stay intact!
                    inStock = extracted.inStock,
                    lastUpdated = now,
                    lastError = warning,
                )
                dao.updateProduct(preserved)
                RefreshOutcome.PreservedWithWarning(preserved, warning)
            } else {
                val updated = product.copy(
                    // initialPriceInr is NEVER overwritten after creation.
                    productName = extracted.productName.ifBlank { product.productName },
                    storeName = extracted.storeName,
                    currentPriceInr = extracted.priceInr,
                    inStock = extracted.inStock,
                    lastUpdated = now,
                    lastError = if (!extracted.inStock) "Currently out of stock" else null,
                )
                dao.updateProduct(updated)
                RefreshOutcome.Updated(updated)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to refresh product ${product.id}", e)
            val warning = (e.localizedMessage ?: "Refresh failed")
                .take(120)
            val preserved = product.copy(
                // Keep initialPriceInr and currentPriceInr completely intact on error.
                lastUpdated = now,
                lastError = warning,
            )
            dao.updateProduct(preserved)
            RefreshOutcome.PreservedWithWarning(preserved, warning)
        }
    }

    /**
     * Updates an existing tracked item when the user selects a new spec/variant or product
     * in the in-app browser (e.g., higher RAM on Apple India, different storage on Amazon/Flipkart).
     * Extracts directly from the live WebView page so no second page load is needed, updates the
     * saved URL and baseline to the newly chosen spec, and preserves the item's custom tile order.
     */
    suspend fun updateProductSpecFromLivePage(
        existing: TrackedProductEntity,
        page: com.example.data.remote.FetchedPageContent,
    ): Result<TrackedProductEntity> {
        return try {
            val extracted = priceExtractor.extractProductInfo(page)
            if (extracted.priceInr <= 0.0) {
                val reason = extracted.errorReason
                    ?: if (!extracted.inStock) {
                        "Selected variant appears out of stock with no selling price."
                    } else {
                        "Could not find an outright INR selling price for this selection."
                    }
                return Result.failure(IllegalStateException(reason))
            }

            val now = System.currentTimeMillis()
            val updated = existing.copy(
                url = page.finalUrl.ifBlank { existing.url },
                productName = extracted.productName.ifBlank { existing.productName },
                storeName = extracted.storeName,
                initialPriceInr = extracted.priceInr,
                currentPriceInr = extracted.priceInr,
                inStock = extracted.inStock,
                lastUpdated = now,
                lastError = if (!extracted.inStock) "Currently out of stock" else null,
            )
            dao.updateProduct(updated)
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update product ${existing.id} from live browser page", e)
            Result.failure(e)
        }
    }

    suspend fun saveCustomOrder(orderedIds: List<Long>) {
        dao.updateAllDisplayOrders(orderedIds)
    }

    suspend fun deleteProduct(id: Long) {
        dao.deleteProductById(id)
    }

    suspend fun createCategory(rawName: String): Result<CategoryEntity> {
        val cleanName = rawName.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a category name."))
        }
        val existing = categoryDao.getCategoryByNameIgnoreCase(cleanName)
        if (existing != null) {
            return Result.failure(IllegalArgumentException("A category named \"$cleanName\" already exists."))
        }
        val entity = CategoryEntity(
            name = cleanName,
            createdAt = System.currentTimeMillis(),
        )
        val id = categoryDao.insertCategory(entity)
        return Result.success(entity.copy(id = id))
    }

    suspend fun renameCategory(id: Long, rawName: String): Result<Unit> {
        val cleanName = rawName.trim()
        if (cleanName.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a category name."))
        }
        val existing = categoryDao.getCategoryByNameIgnoreCase(cleanName)
        if (existing != null && existing.id != id) {
            return Result.failure(IllegalArgumentException("A category named \"$cleanName\" already exists."))
        }
        categoryDao.renameCategory(id = id, name = cleanName)
        return Result.success(Unit)
    }

    suspend fun deleteCategory(id: Long) {
        database.withTransaction {
            dao.clearCategoryFromProducts(id)
            categoryDao.deleteCategoryById(id)
        }
    }

    suspend fun assignCategory(productId: Long, categoryId: Long?) {
        dao.updateProductCategory(productId = productId, categoryId = categoryId)
    }
}
