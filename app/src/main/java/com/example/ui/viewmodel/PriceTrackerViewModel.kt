package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.TrackedProductEntity
import com.example.data.remote.FetchedPageContent
import com.example.data.repository.PriceTrackerRepository
import com.example.data.repository.RefreshOutcome
import com.example.util.IndianCurrencyFormatter
import com.example.util.PriceTrendFilter
import com.example.util.ProductFilterState
import com.example.util.ProductListOrganizer
import com.example.util.ProductSortOption
import com.example.util.StockStatusFilter
import com.example.util.UrlExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PortfolioSummary(
    val originalTotalInr: Double = 0.0,
    val currentTotalInr: Double = 0.0,
    val netChangeInr: Double = 0.0,
    val netChangePercent: Double = 0.0,
    val itemCount: Int = 0,
    val attentionCount: Int = 0,
)

data class RefreshAllProgress(
    val isRefreshing: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentProductName: String = "",
)

data class AddProductSheetState(
    val isOpen: Boolean = false,
    val rawInput: String = "",
    val extractedUrl: String? = null,
    val detectedStore: String? = null,
    val isLoading: Boolean = false,
    val stageMessage: String = "",
    val errorMessage: String? = null,
)

sealed interface WebViewVerifyTarget {
    val url: String

    data class ExistingProduct(val product: TrackedProductEntity) : WebViewVerifyTarget {
        override val url: String get() = product.url
    }

    data class PendingAddUrl(override val url: String) : WebViewVerifyTarget
}

data class PriceTrackerUiState(
    val allProducts: List<TrackedProductEntity> = emptyList(),
    val displayedProducts: List<TrackedProductEntity> = emptyList(),
    val sortOption: ProductSortOption = ProductSortOption.CUSTOM,
    val filterState: ProductFilterState = ProductFilterState(),
    val availableStores: List<String> = listOf("All", "Amazon", "Flipkart", "Apple", "Other"),
    val isFilterSheetOpen: Boolean = false,
    val isReorderMode: Boolean = false,
    val summary: PortfolioSummary = PortfolioSummary(),
    val refreshAllProgress: RefreshAllProgress = RefreshAllProgress(),
    val refreshingItemIds: Set<Long> = emptySet(),
    val addSheet: AddProductSheetState = AddProductSheetState(),
    val pendingDeleteProduct: TrackedProductEntity? = null,
    val webViewVerifyTarget: WebViewVerifyTarget? = null,
    val isUpdatingFromBrowser: Boolean = false,
    val browserErrorMessage: String? = null,
    val snackbarMessage: String? = null,
)

private data class TransientUiState(
    val sortOption: ProductSortOption = ProductSortOption.CUSTOM,
    val filterState: ProductFilterState = ProductFilterState(),
    val isFilterSheetOpen: Boolean = false,
    val isReorderMode: Boolean = false,
    val refreshAllProgress: RefreshAllProgress = RefreshAllProgress(),
    val refreshingItemIds: Set<Long> = emptySet(),
    val addSheet: AddProductSheetState = AddProductSheetState(),
    val pendingDeleteProduct: TrackedProductEntity? = null,
    val webViewVerifyTarget: WebViewVerifyTarget? = null,
    val isUpdatingFromBrowser: Boolean = false,
    val browserErrorMessage: String? = null,
    val snackbarMessage: String? = null,
)

class PriceTrackerViewModel(
    private val repository: PriceTrackerRepository,
) : ViewModel() {

    private val transientState = MutableStateFlow(TransientUiState())
    private var refreshAllJob: Job? = null
    private var addProductJob: Job? = null

    val uiState: StateFlow<PriceTrackerUiState> = combine(
        repository.trackedProducts,
        transientState,
    ) { products, transient ->
        val originalTotal = products.sumOf { it.initialPriceInr }
        val currentTotal = products.sumOf { it.currentPriceInr }
        val netDiff = currentTotal - originalTotal
        val percentChange = if (originalTotal > 0.0) (netDiff / originalTotal) * 100.0 else 0.0
        val attentionCount = products.count { !it.inStock || !it.lastError.isNullOrBlank() }

        val effectiveReorderMode = transient.isReorderMode && products.size > 1
        val effectiveFilter = if (effectiveReorderMode) ProductFilterState() else transient.filterState
        val effectiveSort = if (effectiveReorderMode) ProductSortOption.CUSTOM else transient.sortOption

        val displayed = ProductListOrganizer.applyFilterAndSort(
            products = products,
            filter = effectiveFilter,
            sortOption = effectiveSort,
        )

        val presentStores = products.map { it.storeName }.toSet()
        val storeChoices = listOf("All") +
            listOf("Amazon", "Flipkart", "Apple", "Other").filter {
                it in presentStores || it == transient.filterState.store
            }.ifEmpty { listOf("Amazon", "Flipkart", "Apple") }

        PriceTrackerUiState(
            allProducts = products,
            displayedProducts = displayed,
            sortOption = effectiveSort,
            filterState = transient.filterState,
            availableStores = storeChoices,
            isFilterSheetOpen = transient.isFilterSheetOpen,
            isReorderMode = effectiveReorderMode,
            summary = PortfolioSummary(
                originalTotalInr = originalTotal,
                currentTotalInr = currentTotal,
                netChangeInr = netDiff,
                netChangePercent = percentChange,
                itemCount = products.size,
                attentionCount = attentionCount,
            ),
            refreshAllProgress = transient.refreshAllProgress,
            refreshingItemIds = transient.refreshingItemIds,
            addSheet = transient.addSheet,
            pendingDeleteProduct = transient.pendingDeleteProduct,
            webViewVerifyTarget = transient.webViewVerifyTarget,
            isUpdatingFromBrowser = transient.isUpdatingFromBrowser,
            browserErrorMessage = transient.browserErrorMessage,
            snackbarMessage = transient.snackbarMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = PriceTrackerUiState(),
    )

    fun setSortOption(option: ProductSortOption) {
        transientState.update { state ->
            state.copy(
                sortOption = option,
                isReorderMode = if (option == ProductSortOption.CUSTOM) state.isReorderMode else false,
            )
        }
    }

    fun openFilterSheet() {
        transientState.update { it.copy(isFilterSheetOpen = true) }
    }

    fun closeFilterSheet() {
        transientState.update { it.copy(isFilterSheetOpen = false) }
    }

    fun selectStoreFilter(store: String) {
        transientState.update { state ->
            state.copy(filterState = state.filterState.copy(store = store))
        }
    }

    fun selectTrendFilter(trend: PriceTrendFilter) {
        transientState.update { state ->
            state.copy(filterState = state.filterState.copy(trend = trend))
        }
    }

    fun selectStatusFilter(status: StockStatusFilter) {
        transientState.update { state ->
            state.copy(filterState = state.filterState.copy(status = status))
        }
    }

    fun clearFilters() {
        transientState.update { state ->
            state.copy(filterState = ProductFilterState())
        }
    }

    fun toggleReorderMode() {
        val currentProducts = uiState.value.allProducts
        if (currentProducts.size <= 1) {
            transientState.update {
                it.copy(
                    isReorderMode = false,
                    snackbarMessage = "Add at least 2 products to rearrange tiles.",
                )
            }
            return
        }
        transientState.update { state ->
            val entering = !state.isReorderMode
            state.copy(
                isReorderMode = entering,
                sortOption = if (entering) ProductSortOption.CUSTOM else state.sortOption,
            )
        }
    }

    fun exitReorderMode() {
        transientState.update { it.copy(isReorderMode = false) }
    }

    fun moveProductUp(productId: Long) {
        reorderProduct(productId = productId, delta = -1)
    }

    fun moveProductDown(productId: Long) {
        reorderProduct(productId = productId, delta = 1)
    }

    private fun reorderProduct(productId: Long, delta: Int) {
        val orderedCustom = ProductListOrganizer.applyFilterAndSort(
            products = uiState.value.allProducts,
            filter = ProductFilterState(),
            sortOption = ProductSortOption.CUSTOM,
        )
        val newOrderIds = ProductListOrganizer.reorderIds(
            orderedProducts = orderedCustom,
            targetId = productId,
            delta = delta,
        ) ?: return

        viewModelScope.launch {
            repository.saveCustomOrder(newOrderIds)
        }
    }

    fun openAddSheet(prefillText: String = "") {
        val extracted = UrlExtractor.extractFirstUrl(prefillText)
        transientState.update {
            it.copy(
                addSheet = AddProductSheetState(
                    isOpen = true,
                    rawInput = prefillText,
                    extractedUrl = extracted,
                    detectedStore = extracted?.let(UrlExtractor::inferStoreName),
                    isLoading = false,
                    stageMessage = "",
                    errorMessage = null,
                )
            )
        }
    }

    fun closeAddSheet() {
        addProductJob?.cancel()
        transientState.update {
            it.copy(addSheet = AddProductSheetState(isOpen = false))
        }
    }

    fun updateAddInput(text: String) {
        val extracted = UrlExtractor.extractFirstUrl(text)
        transientState.update { state ->
            state.copy(
                addSheet = state.addSheet.copy(
                    rawInput = text,
                    extractedUrl = extracted,
                    detectedStore = extracted?.let(UrlExtractor::inferStoreName),
                    errorMessage = null,
                )
            )
        }
    }

    /**
     * Handles incoming ACTION_SEND text from Amazon, Flipkart, Chrome, or Apple India.
     * Automatically extracts the first URL and kicks off tracking immediately.
     */
    fun handleSharedText(sharedText: String) {
        val extracted = UrlExtractor.extractFirstUrl(sharedText)
        if (extracted != null) {
            transientState.update {
                it.copy(
                    addSheet = AddProductSheetState(
                        isOpen = true,
                        rawInput = sharedText,
                        extractedUrl = extracted,
                        detectedStore = UrlExtractor.inferStoreName(extracted),
                        isLoading = false,
                        stageMessage = "",
                        errorMessage = null,
                    )
                )
            }
            submitAddProduct()
        } else {
            transientState.update {
                it.copy(
                    addSheet = AddProductSheetState(
                        isOpen = true,
                        rawInput = sharedText,
                        extractedUrl = null,
                        detectedStore = null,
                        isLoading = false,
                        stageMessage = "",
                        errorMessage = "No valid http:// or https:// link found in shared text.",
                    )
                )
            }
        }
    }

    fun submitAddProduct() {
        val currentSheet = transientState.value.addSheet
        if (currentSheet.isLoading) return

        val url = UrlExtractor.extractFirstUrl(currentSheet.rawInput)
        if (url == null) {
            transientState.update { state ->
                state.copy(
                    addSheet = state.addSheet.copy(
                        errorMessage = "Paste a valid http:// or https:// product link."
                    )
                )
            }
            return
        }

        addProductJob?.cancel()
        addProductJob = viewModelScope.launch {
            transientState.update { state ->
                state.copy(
                    addSheet = state.addSheet.copy(
                        extractedUrl = url,
                        detectedStore = UrlExtractor.inferStoreName(url),
                        isLoading = true,
                        stageMessage = "Loading store page…",
                        errorMessage = null,
                    )
                )
            }

            try {
                val result = repository.addProductFromUrl(url) { stage ->
                    transientState.update { state ->
                        state.copy(addSheet = state.addSheet.copy(stageMessage = stage))
                    }
                }
                result.fold(
                    onSuccess = { added ->
                        val priceLabel = IndianCurrencyFormatter.formatInr(added.currentPriceInr)
                        transientState.update { state ->
                            state.copy(
                                addSheet = AddProductSheetState(isOpen = false),
                                snackbarMessage = "Tracking ${added.productName} at $priceLabel",
                            )
                        }
                    },
                    onFailure = { error ->
                        transientState.update { state ->
                            state.copy(
                                addSheet = state.addSheet.copy(
                                    isLoading = false,
                                    stageMessage = "",
                                    errorMessage = error.localizedMessage
                                        ?: "Could not fetch product price.",
                                )
                            )
                        }
                    }
                )
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    /**
     * Sequentially refreshes every tracked product one at a time to prevent memory spikes
     * and store rate-limiting.
     */
    fun refreshAllProducts() {
        if (transientState.value.refreshAllProgress.isRefreshing) return

        refreshAllJob = viewModelScope.launch {
            val items = repository.getAllProductsSnapshot()
            if (items.isEmpty()) {
                transientState.update {
                    it.copy(snackbarMessage = "Add at least one product first.")
                }
                return@launch
            }

            var updatedCount = 0
            var warningCount = 0

            try {
                items.forEachIndexed { index, item ->
                    transientState.update { state ->
                        state.copy(
                            refreshAllProgress = RefreshAllProgress(
                                isRefreshing = true,
                                currentIndex = index + 1,
                                totalCount = items.size,
                                currentProductName = item.productName,
                            ),
                            refreshingItemIds = state.refreshingItemIds + item.id,
                        )
                    }

                    val outcome = repository.refreshProduct(item)
                    when (outcome) {
                        is RefreshOutcome.Updated -> updatedCount++
                        is RefreshOutcome.PreservedWithWarning -> warningCount++
                    }

                    transientState.update { state ->
                        state.copy(refreshingItemIds = state.refreshingItemIds - item.id)
                    }
                }

                val summaryMsg = when {
                    warningCount == 0 -> "Updated all $updatedCount prices."
                    updatedCount == 0 -> "$warningCount item(s) could not be refreshed — previous prices kept."
                    else -> "Updated $updatedCount prices ($warningCount need attention)."
                }
                transientState.update { state ->
                    state.copy(
                        refreshAllProgress = RefreshAllProgress(),
                        snackbarMessage = summaryMsg,
                    )
                }
            } catch (e: CancellationException) {
                transientState.update { state ->
                    state.copy(
                        refreshAllProgress = RefreshAllProgress(),
                        refreshingItemIds = emptySet(),
                        snackbarMessage = "Price refresh cancelled.",
                    )
                }
                throw e
            }
        }
    }

    fun cancelRefreshAll() {
        refreshAllJob?.cancel()
    }

    fun refreshSingleProduct(product: TrackedProductEntity) {
        if (product.id in transientState.value.refreshingItemIds) return

        viewModelScope.launch {
            transientState.update { state ->
                state.copy(refreshingItemIds = state.refreshingItemIds + product.id)
            }
            try {
                val outcome = repository.refreshProduct(product)
                val message = when (outcome) {
                    is RefreshOutcome.Updated ->
                        "Updated ${outcome.product.productName}: ${IndianCurrencyFormatter.formatInr(outcome.product.currentPriceInr)}"
                    is RefreshOutcome.PreservedWithWarning ->
                        outcome.warning
                }
                transientState.update { state ->
                    state.copy(snackbarMessage = message)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                transientState.update { state ->
                    state.copy(refreshingItemIds = state.refreshingItemIds - product.id)
                }
            }
        }
    }

    fun requestDeleteProduct(product: TrackedProductEntity) {
        transientState.update { it.copy(pendingDeleteProduct = product) }
    }

    fun cancelDeleteProduct() {
        transientState.update { it.copy(pendingDeleteProduct = null) }
    }

    fun confirmDeleteProduct() {
        val target = transientState.value.pendingDeleteProduct ?: return
        transientState.update { it.copy(pendingDeleteProduct = null) }
        viewModelScope.launch {
            repository.deleteProduct(target.id)
            transientState.update {
                it.copy(snackbarMessage = "Removed ${target.productName}")
            }
        }
    }

    fun openCaptchaWebView(product: TrackedProductEntity) {
        transientState.update {
            it.copy(
                webViewVerifyTarget = WebViewVerifyTarget.ExistingProduct(product),
                isUpdatingFromBrowser = false,
                browserErrorMessage = null,
            )
        }
    }

    fun openAddUrlWebView(url: String) {
        transientState.update {
            it.copy(
                webViewVerifyTarget = WebViewVerifyTarget.PendingAddUrl(url),
                isUpdatingFromBrowser = false,
                browserErrorMessage = null,
            )
        }
    }

    fun closeCaptchaWebView() {
        transientState.update {
            it.copy(
                webViewVerifyTarget = null,
                isUpdatingFromBrowser = false,
                browserErrorMessage = null,
            )
        }
    }

    fun retryAfterWebViewVerify(target: WebViewVerifyTarget) {
        transientState.update {
            it.copy(
                webViewVerifyTarget = null,
                isUpdatingFromBrowser = false,
                browserErrorMessage = null,
            )
        }
        when (target) {
            is WebViewVerifyTarget.ExistingProduct -> refreshSingleProduct(target.product)
            is WebViewVerifyTarget.PendingAddUrl -> submitAddProduct()
        }
    }

    fun updateProductSpecFromBrowser(product: TrackedProductEntity, page: FetchedPageContent) {
        if (transientState.value.isUpdatingFromBrowser) return
        viewModelScope.launch {
            transientState.update {
                it.copy(isUpdatingFromBrowser = true, browserErrorMessage = null)
            }
            try {
                val result = repository.updateProductSpecFromLivePage(product, page)
                result.fold(
                    onSuccess = { updated ->
                        val priceLabel = IndianCurrencyFormatter.formatInr(updated.currentPriceInr)
                        transientState.update {
                            it.copy(
                                webViewVerifyTarget = null,
                                isUpdatingFromBrowser = false,
                                browserErrorMessage = null,
                                snackbarMessage = "Updated to ${updated.productName} at $priceLabel",
                            )
                        }
                    },
                    onFailure = { error ->
                        transientState.update {
                            it.copy(
                                isUpdatingFromBrowser = false,
                                browserErrorMessage = error.localizedMessage
                                    ?: "Could not extract the updated price.",
                            )
                        }
                    }
                )
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun consumeSnackbar() {
        transientState.update { it.copy(snackbarMessage = null) }
    }

    class Factory(
        private val repository: PriceTrackerRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(PriceTrackerViewModel::class.java)) {
                return PriceTrackerViewModel(repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
