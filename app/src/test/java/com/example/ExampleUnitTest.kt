package com.example

import com.example.data.local.TrackedProductEntity
import com.example.util.CategorySelection
import com.example.util.IndianCurrencyFormatter
import com.example.util.PriceTrendFilter
import com.example.util.ProductFilterState
import com.example.util.ProductListOrganizer
import com.example.util.ProductSortOption
import com.example.util.StockStatusFilter
import com.example.util.UrlExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun extractsFirstUrlFromAmazonFlipkartAndAppleShareText() {
        val amazonShare = "Check out this deal! https://amzn.in/d/9xYzAbC."
        assertEquals("https://amzn.in/d/9xYzAbC", UrlExtractor.extractFirstUrl(amazonShare))
        assertEquals("Amazon", UrlExtractor.inferStoreName("https://amzn.in/d/9xYzAbC"))

        val flipkartShare = "Take a look at this on Flipkart https://dl.flipkart.com/s/abc123NNN"
        assertEquals("https://dl.flipkart.com/s/abc123NNN", UrlExtractor.extractFirstUrl(flipkartShare))
        assertEquals("Flipkart", UrlExtractor.inferStoreName("https://dl.flipkart.com/s/abc123NNN"))

        val appleUrl =
            "https://www.apple.com/in/shop/xc/product/ro-mbp-m5pro-m5max-14inch-spaceblack-bt-bs-ut-2026?option.keyboard=065-CL2T&option.memory=065-CKX1&option.processor=065-CKWW"
        assertEquals(appleUrl, UrlExtractor.extractFirstUrl(appleUrl))
        assertEquals("Apple", UrlExtractor.inferStoreName(appleUrl))
        assertNull(UrlExtractor.extractFirstUrl("No link here at all"))
    }

    @Test
    fun formatsInrInIndianNumberingSystem() {
        assertEquals("₹1,24,900", IndianCurrencyFormatter.formatInr(124900.0))
        assertEquals("₹1,249.50", IndianCurrencyFormatter.formatInr(1249.5))
        assertEquals("+₹14,500", IndianCurrencyFormatter.formatSignedDelta(14500.0))
        assertEquals("-₹2,400", IndianCurrencyFormatter.formatSignedDelta(-2400.0))
        assertEquals("+9.2%", IndianCurrencyFormatter.formatSignedPercent(9.24))
    }

    @Test
    fun sortsFiltersAndReordersProductsAccurately() {
        val items = listOf(
            TrackedProductEntity(
                id = 1L, url = "https://www.apple.com/in/shop/buy-mac", productName = "MacBook Pro",
                storeName = "Apple", initialPriceInr = 200000.0, currentPriceInr = 220000.0,
                inStock = true, lastUpdated = 100L, createdAt = 100L, displayOrder = 2,
            ),
            TrackedProductEntity(
                id = 2L, url = "https://www.amazon.in/dp/B0ABCDEF12", productName = "Sony Headphones",
                storeName = "Amazon", initialPriceInr = 30000.0, currentPriceInr = 25000.0,
                inStock = true, lastUpdated = 200L, createdAt = 200L, displayOrder = 0,
            ),
            TrackedProductEntity(
                id = 3L, url = "https://www.flipkart.com/p/itm123?pid=MOB123", productName = "Pixel Phone",
                storeName = "Flipkart", initialPriceInr = 70000.0, currentPriceInr = 70000.0,
                inStock = false, lastUpdated = 300L, lastError = "Out of stock", createdAt = 300L, displayOrder = 1,
            ),
        )

        // Custom order follows displayOrder ASC
        val custom = ProductListOrganizer.applyFilterAndSort(items, ProductFilterState(), ProductSortOption.CUSTOM)
        assertEquals(listOf(2L, 3L, 1L), custom.map { it.id })

        // Price High to Low & Low to High
        val highToLow = ProductListOrganizer.applyFilterAndSort(items, ProductFilterState(), ProductSortOption.PRICE_HIGH_TO_LOW)
        assertEquals(listOf(1L, 3L, 2L), highToLow.map { it.id })

        val lowToHigh = ProductListOrganizer.applyFilterAndSort(items, ProductFilterState(), ProductSortOption.PRICE_LOW_TO_HIGH)
        assertEquals(listOf(2L, 3L, 1L), lowToHigh.map { it.id })

        // Filters by store, price trend, and attention status
        val priceUp = ProductListOrganizer.applyFilterAndSort(
            items, ProductFilterState(trend = PriceTrendFilter.INCREASED), ProductSortOption.CUSTOM
        )
        assertEquals(listOf(1L), priceUp.map { it.id })

        val needsAttention = ProductListOrganizer.applyFilterAndSort(
            items, ProductFilterState(status = StockStatusFilter.NEEDS_ATTENTION), ProductSortOption.CUSTOM
        )
        assertEquals(listOf(3L), needsAttention.map { it.id })

        // Reorder swaps item cleanly
        val movedUp = ProductListOrganizer.reorderIds(custom, targetId = 1L, delta = -1)
        assertEquals(listOf(2L, 1L, 3L), movedUp)
        assertNull(ProductListOrganizer.reorderIds(custom, targetId = 2L, delta = -1))
    }

    @Test
    fun detectsTrueSpecChangesAndAvoidsFalsePositivesOnOtherClicks() {
        // Apple India: changing RAM option triggers update; bag/support/reordered params do NOT
        val appleBase =
            "https://www.apple.com/in/shop/xc/product/ro-mbp-14?option.memory=065-CKX1&option.storage=065-CKX7"
        val appleHigherRam =
            "https://www.apple.com/in/shop/xc/product/ro-mbp-14?option.memory=065-CKX2&option.storage=065-CKX7"
        val appleReorderedSame =
            "https://www.apple.com/in/shop/xc/product/ro-mbp-14?option.storage=065-CKX7&option.memory=065-CKX1&utm_source=test"
        val appleBag = "https://www.apple.com/in/shop/bag"
        val appleTradeIn = "https://www.apple.com/in/shop/trade-in"

        assertTrue(UrlExtractor.hasProductVariantChanged(appleBase, appleHigherRam))
        assertFalse(UrlExtractor.hasProductVariantChanged(appleBase, appleReorderedSame))
        assertFalse(UrlExtractor.hasProductVariantChanged(appleBase, appleBag))
        assertFalse(UrlExtractor.hasProductVariantChanged(appleBase, appleTradeIn))

        // Amazon India: changing ASIN triggers update; tracking params, reviews, cart, signin do NOT
        val amazonBase = "https://www.amazon.in/dp/B0CHX1W1XY?ref_=cm_sw_r"
        val amazonVariant = "https://www.amazon.in/dp/B0CHX2F5QT?th=1&psc=1"
        val amazonSameAsinDiffRef = "https://www.amazon.in/Apple-iPhone-15/dp/B0CHX1W1XY?qid=12345&sr=8-1"
        val amazonReviews = "https://www.amazon.in/product-reviews/B0CHX1W1XY"
        val amazonCart = "https://www.amazon.in/gp/cart/view.html"
        val amazonSignIn = "https://www.amazon.in/ap/signin"

        assertTrue(UrlExtractor.hasProductVariantChanged(amazonBase, amazonVariant))
        assertFalse(UrlExtractor.hasProductVariantChanged(amazonBase, amazonSameAsinDiffRef))
        assertFalse(UrlExtractor.hasProductVariantChanged(amazonBase, amazonReviews))
        assertFalse(UrlExtractor.hasProductVariantChanged(amazonBase, amazonCart))
        assertFalse(UrlExtractor.hasProductVariantChanged(amazonBase, amazonSignIn))

        // Flipkart: changing pid triggers update; tracking params, reviews, cart do NOT
        val flipkartBase = "https://www.flipkart.com/apple-iphone/p/itm12345?pid=MOBGTAGP111&lid=LST1"
        val flipkartVariant = "https://www.flipkart.com/apple-iphone/p/itm12345?pid=MOBGTAGP222&lid=LST2"
        val flipkartSamePidNoise = "https://www.flipkart.com/apple-iphone/p/itm12345?pid=MOBGTAGP111&otracker=browse&srno=1"
        val flipkartReviews = "https://www.flipkart.com/apple-iphone/product-reviews/itm12345?pid=MOBGTAGP111"
        val flipkartCart = "https://www.flipkart.com/viewcart"

        assertTrue(UrlExtractor.hasProductVariantChanged(flipkartBase, flipkartVariant))
        assertFalse(UrlExtractor.hasProductVariantChanged(flipkartBase, flipkartSamePidNoise))
        assertFalse(UrlExtractor.hasProductVariantChanged(flipkartBase, flipkartReviews))
        assertFalse(UrlExtractor.hasProductVariantChanged(flipkartBase, flipkartCart))
    }

    @Test
    fun filtersByCategoryAndReordersSubsetWithoutDisruptingOtherItems() {
        val items = listOf(
            TrackedProductEntity(
                id = 1L, url = "https://www.apple.com/in/shop/buy-mac", productName = "MacBook Pro",
                storeName = "Apple", initialPriceInr = 200000.0, currentPriceInr = 210000.0,
                inStock = true, lastUpdated = 100L, createdAt = 100L, displayOrder = 0, categoryId = 10L,
            ),
            TrackedProductEntity(
                id = 2L, url = "https://www.amazon.in/dp/B0ABCDEF12", productName = "Mixer Grinder",
                storeName = "Amazon", initialPriceInr = 4500.0, currentPriceInr = 5000.0,
                inStock = true, lastUpdated = 200L, createdAt = 200L, displayOrder = 1, categoryId = 20L,
            ),
            TrackedProductEntity(
                id = 3L, url = "https://www.flipkart.com/p/itm123?pid=MOB123", productName = "AirPods",
                storeName = "Flipkart", initialPriceInr = 20000.0, currentPriceInr = 22000.0,
                inStock = true, lastUpdated = 300L, createdAt = 300L, displayOrder = 2, categoryId = 10L,
            ),
            TrackedProductEntity(
                id = 4L, url = "https://www.amazon.in/dp/B0UNCAT001", productName = "USB-C Cable",
                storeName = "Amazon", initialPriceInr = 1000.0, currentPriceInr = 1000.0,
                inStock = true, lastUpdated = 400L, createdAt = 400L, displayOrder = 3, categoryId = null,
            ),
        )

        val all = ProductListOrganizer.filterByCategory(items, CategorySelection.All)
        assertEquals(listOf(1L, 2L, 3L, 4L), all.map { it.id })

        val forMe = ProductListOrganizer.filterByCategory(items, CategorySelection.Category(10L))
        assertEquals(listOf(1L, 3L), forMe.map { it.id })

        val uncategorized = ProductListOrganizer.filterByCategory(items, CategorySelection.Uncategorized)
        assertEquals(listOf(4L), uncategorized.map { it.id })

        // Category + sorting by price low-to-high
        val sortedCategory = ProductListOrganizer.applyFilterAndSort(
            forMe, ProductFilterState(), ProductSortOption.PRICE_LOW_TO_HIGH
        )
        assertEquals(listOf(3L, 1L), sortedCategory.map { it.id })

        // Reordering within category 10 swaps slots 0 and 2 while keeping items 2 and 4 in slots 1 and 3
        val fullOrdered = ProductListOrganizer.applyFilterAndSort(items, ProductFilterState(), ProductSortOption.CUSTOM)
        val subsetOrdered = ProductListOrganizer.filterByCategory(fullOrdered, CategorySelection.Category(10L))
        val reordered = ProductListOrganizer.reorderIdsInSubset(
            fullOrderedProducts = fullOrdered,
            subsetOrderedProducts = subsetOrdered,
            targetId = 3L,
            delta = -1,
        )
        assertEquals(listOf(3L, 2L, 1L, 4L), reordered)
        assertNull(
            ProductListOrganizer.reorderIdsInSubset(
                fullOrderedProducts = fullOrdered,
                subsetOrderedProducts = subsetOrdered,
                targetId = 1L,
                delta = -1,
            )
        )
    }
}
