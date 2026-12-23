package com.example.util

import com.example.data.local.TrackedProductEntity

enum class ProductSortOption(val label: String, val shortLabel: String) {
    CUSTOM("Custom order", "Custom"),
    PRICE_HIGH_TO_LOW("Price: High to Low", "Price ↓"),
    PRICE_LOW_TO_HIGH("Price: Low to High", "Price ↑"),
    CHANGE_HIGH_TO_LOW("Biggest % Increase", "% Change"),
    NEWEST_FIRST("Recently Added", "Newest"),
}

enum class PriceTrendFilter(val label: String) {
    ALL("All"),
    INCREASED("Price Up"),
    DROPPED("Price Drop"),
    UNCHANGED("Unchanged"),
}

enum class StockStatusFilter(val label: String) {
    ALL("All"),
    IN_STOCK("In Stock"),
    NEEDS_ATTENTION("Needs Attention"),
}

data class ProductFilterState(
    val store: String = "All",
    val trend: PriceTrendFilter = PriceTrendFilter.ALL,
    val status: StockStatusFilter = StockStatusFilter.ALL,
) {
    val activeFilterCount: Int
        get() = (if (store != "All") 1 else 0) +
            (if (trend != PriceTrendFilter.ALL) 1 else 0) +
            (if (status != StockStatusFilter.ALL) 1 else 0)

    val hasActiveFilters: Boolean
        get() = activeFilterCount > 0
}

sealed interface CategorySelection {
    data object All : CategorySelection
    data object Uncategorized : CategorySelection
    data class Category(val id: Long) : CategorySelection
}

object ProductListOrganizer {

    fun filterByCategory(
        products: List<TrackedProductEntity>,
        selection: CategorySelection,
    ): List<TrackedProductEntity> {
        return when (selection) {
            CategorySelection.All -> products
            CategorySelection.Uncategorized -> products.filter { it.categoryId == null }
            is CategorySelection.Category -> products.filter { it.categoryId == selection.id }
        }
    }

    fun applyFilterAndSort(
        products: List<TrackedProductEntity>,
        filter: ProductFilterState,
        sortOption: ProductSortOption,
    ): List<TrackedProductEntity> {
        val filtered = products.filter { item ->
            val matchesStore = filter.store == "All" || item.storeName == filter.store

            val delta = item.currentPriceInr - item.initialPriceInr
            val matchesTrend = when (filter.trend) {
                PriceTrendFilter.ALL -> true
                PriceTrendFilter.INCREASED -> delta > 0.005
                PriceTrendFilter.DROPPED -> delta < -0.005
                PriceTrendFilter.UNCHANGED -> delta in -0.005..0.005
            }

            val needsAttention = !item.inStock || !item.lastError.isNullOrBlank()
            val matchesStatus = when (filter.status) {
                StockStatusFilter.ALL -> true
                StockStatusFilter.IN_STOCK -> item.inStock && item.lastError.isNullOrBlank()
                StockStatusFilter.NEEDS_ATTENTION -> needsAttention
            }

            matchesStore && matchesTrend && matchesStatus
        }

        return when (sortOption) {
            ProductSortOption.CUSTOM ->
                filtered.sortedWith(
                    compareBy<TrackedProductEntity> { it.displayOrder }
                        .thenByDescending { it.createdAt }
                )
            ProductSortOption.PRICE_HIGH_TO_LOW ->
                filtered.sortedWith(
                    compareByDescending<TrackedProductEntity> { it.currentPriceInr }
                        .thenBy { it.displayOrder }
                )
            ProductSortOption.PRICE_LOW_TO_HIGH ->
                filtered.sortedWith(
                    compareBy<TrackedProductEntity> { it.currentPriceInr }
                        .thenBy { it.displayOrder }
                )
            ProductSortOption.CHANGE_HIGH_TO_LOW ->
                filtered.sortedWith(
                    compareByDescending<TrackedProductEntity> { percentChange(it) }
                        .thenByDescending { it.currentPriceInr }
                )
            ProductSortOption.NEWEST_FIRST ->
                filtered.sortedByDescending { it.createdAt }
        }
    }

    /**
     * Returns the updated ordered list of IDs after shifting targetId by delta (-1 up, +1 down),
     * or null if the move is out of bounds.
     */
    fun reorderIds(
        orderedProducts: List<TrackedProductEntity>,
        targetId: Long,
        delta: Int,
    ): List<Long>? {
        val currentIndex = orderedProducts.indexOfFirst { it.id == targetId }
        if (currentIndex == -1) return null
        val targetIndex = currentIndex + delta
        if (targetIndex !in orderedProducts.indices) return null

        val mutableIds = orderedProducts.map { it.id }.toMutableList()
        val moved = mutableIds.removeAt(currentIndex)
        mutableIds.add(targetIndex, moved)
        return mutableIds
    }

    /**
     * Reorders targetId within a visible subset (such as a single category) while preserving
     * the relative slots and positions of items outside that subset.
     */
    fun reorderIdsInSubset(
        fullOrderedProducts: List<TrackedProductEntity>,
        subsetOrderedProducts: List<TrackedProductEntity>,
        targetId: Long,
        delta: Int,
    ): List<Long>? {
        val reorderedSubset = reorderIds(subsetOrderedProducts, targetId, delta) ?: return null
        val subsetIdSet = reorderedSubset.toSet()
        var subsetCursor = 0
        return fullOrderedProducts.map { item ->
            if (item.id in subsetIdSet) {
                reorderedSubset[subsetCursor++]
            } else {
                item.id
            }
        }
    }

    private fun percentChange(item: TrackedProductEntity): Double {
        if (item.initialPriceInr <= 0.0) return 0.0
        return ((item.currentPriceInr - item.initialPriceInr) / item.initialPriceInr) * 100.0
    }
}
