package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.CategoryEntity
import com.example.ui.components.AddProductSheet
import com.example.ui.components.AssignCategorySheet
import com.example.ui.components.CategoryFilterStrip
import com.example.ui.components.CreateOrRenameCategoryDialog
import com.example.ui.components.FilterProductsSheet
import com.example.ui.components.ManageCategoriesSheet
import com.example.ui.components.PortfolioSummaryCard
import com.example.ui.components.ProductCard
import com.example.ui.components.ProductListToolbar
import com.example.ui.components.WebViewSolveDialog
import com.example.ui.viewmodel.PriceTrackerViewModel
import com.example.ui.viewmodel.WebViewVerifyTarget
import com.example.util.PriceTrendFilter
import com.example.util.StockStatusFilter

private sealed interface CategoryDialogMode {
    data object None : CategoryDialogMode
    data object CreateFromStrip : CategoryDialogMode
    data object CreateFromAddSheet : CategoryDialogMode
    data class CreateForProduct(val productId: Long) : CategoryDialogMode
    data object CreateFromManage : CategoryDialogMode
    data class Rename(val category: CategoryEntity) : CategoryDialogMode
}

@Composable
fun PriceTrackerScreen(
    viewModel: PriceTrackerViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var categoryDialogMode by remember { mutableStateOf<CategoryDialogMode>(CategoryDialogMode.None) }

    LaunchedEffect(uiState.snackbarMessage) {
        val message = uiState.snackbarMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeSnackbar()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (!uiState.isReorderMode) {
                FloatingActionButton(
                    onClick = { viewModel.openAddSheet() },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.testTag("add_product_fab"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.action_add_product),
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .testTag("tracked_products_list"),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 12.dp,
                    bottom = 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Clean Editorial Header
                item(key = "header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Top Portfolio Summary Hero Card
                item(key = "summary") {
                    PortfolioSummaryCard(
                        summary = uiState.summary,
                        refreshProgress = uiState.refreshAllProgress,
                        onRefreshAll = { viewModel.refreshAllProducts() },
                        onCancelRefresh = { viewModel.cancelRefreshAll() },
                        scopeLabel = uiState.summaryScopeLabel,
                    )
                }

                // Custom Category Filter Strip
                item(key = "category_strip") {
                    CategoryFilterStrip(
                        categories = uiState.categories,
                        selectedCategory = uiState.selectedCategory,
                        totalCount = uiState.allProducts.size,
                        categoryCounts = uiState.categoryCounts,
                        uncategorizedCount = uiState.uncategorizedCount,
                        onSelectCategory = viewModel::selectCategory,
                        onCreateCategoryClick = {
                            viewModel.clearCategoryError()
                            categoryDialogMode = CategoryDialogMode.CreateFromStrip
                        },
                        onManageCategoriesClick = viewModel::openManageCategories,
                    )
                }

                // Sort, Filter, and Reorder Controls Bar
                if (uiState.productsInCategory.isNotEmpty()) {
                    item(key = "controls_toolbar") {
                        ProductListToolbar(
                            sortOption = uiState.sortOption,
                            filterState = uiState.filterState,
                            isReorderMode = uiState.isReorderMode,
                            canReorder = uiState.productsInCategory.size > 1,
                            onSelectSort = viewModel::setSortOption,
                            onOpenFilters = viewModel::openFilterSheet,
                            onToggleReorder = viewModel::toggleReorderMode,
                            onClearStoreFilter = { viewModel.selectStoreFilter("All") },
                            onClearTrendFilter = { viewModel.selectTrendFilter(PriceTrendFilter.ALL) },
                            onClearStatusFilter = { viewModel.selectStatusFilter(StockStatusFilter.ALL) },
                            onClearAllFilters = viewModel::clearFilters,
                        )
                    }
                }

                if (uiState.allProducts.isEmpty()) {
                    item(key = "empty_state") {
                        EmptyWatchlistCard(
                            onAddClick = { viewModel.openAddSheet() },
                        )
                    }
                } else if (uiState.productsInCategory.isEmpty() && !uiState.summaryScopeLabel.isNullOrBlank()) {
                    item(key = "category_empty_state") {
                        EmptyCategoryCard(
                            categoryName = uiState.summaryScopeLabel.orEmpty(),
                            onAddClick = { viewModel.openAddSheet() },
                        )
                    }
                } else if (uiState.displayedProducts.isEmpty()) {
                    item(key = "filtered_empty_state") {
                        FilteredEmptyCard(
                            onClearFilters = viewModel::clearFilters,
                        )
                    }
                } else {
                    itemsIndexed(
                        items = uiState.displayedProducts,
                        key = { _, item -> item.id },
                    ) { index, product ->
                        ProductCard(
                            product = product,
                            isRefreshing = product.id in uiState.refreshingItemIds,
                            isReorderMode = uiState.isReorderMode,
                            canMoveUp = index > 0,
                            canMoveDown = index < uiState.displayedProducts.lastIndex,
                            onMoveUp = { viewModel.moveProductUp(product.id) },
                            onMoveDown = { viewModel.moveProductDown(product.id) },
                            onRefresh = { viewModel.refreshSingleProduct(product) },
                            onOpenExternal = { viewModel.openCaptchaWebView(product) },
                            onDelete = { viewModel.requestDeleteProduct(product) },
                            onOpenWebViewVerify = { viewModel.openCaptchaWebView(product) },
                            categoryName = product.categoryId?.let { uiState.categoryNamesById[it] },
                            onChangeCategory = { viewModel.openCategoryPicker(product) },
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }
        }
    }

    // Filter Products Bottom Sheet
    if (uiState.isFilterSheetOpen) {
        FilterProductsSheet(
            filterState = uiState.filterState,
            availableStores = uiState.availableStores,
            matchingCount = uiState.displayedProducts.size,
            onSelectStore = viewModel::selectStoreFilter,
            onSelectTrend = viewModel::selectTrendFilter,
            onSelectStatus = viewModel::selectStatusFilter,
            onClearAll = viewModel::clearFilters,
            onDismiss = viewModel::closeFilterSheet,
        )
    }

    // Add Product Bottom Sheet
    if (uiState.addSheet.isOpen) {
        AddProductSheet(
            state = uiState.addSheet,
            categories = uiState.categories,
            onSelectCategory = viewModel::setAddSheetCategory,
            onCreateCategoryClick = {
                viewModel.clearCategoryError()
                categoryDialogMode = CategoryDialogMode.CreateFromAddSheet
            },
            onInputChange = viewModel::updateAddInput,
            onSubmit = viewModel::submitAddProduct,
            onInspectPage = viewModel::openAddUrlWebView,
            onDismiss = viewModel::closeAddSheet,
        )
    }

    // Assign / Move Product to Category Sheet
    val pickerProduct = uiState.categoryPickerProduct
    if (pickerProduct != null) {
        AssignCategorySheet(
            product = pickerProduct,
            categories = uiState.categories,
            categoryCounts = uiState.categoryCounts,
            onAssignCategory = { catId -> viewModel.assignCategoryToProduct(pickerProduct, catId) },
            onCreateNewClick = {
                viewModel.clearCategoryError()
                categoryDialogMode = CategoryDialogMode.CreateForProduct(pickerProduct.id)
            },
            onDismiss = viewModel::closeCategoryPicker,
        )
    }

    // Manage Categories Sheet
    if (uiState.isManageCategoriesOpen) {
        ManageCategoriesSheet(
            categories = uiState.categories,
            categoryCounts = uiState.categoryCounts,
            onCreateNewClick = {
                viewModel.clearCategoryError()
                categoryDialogMode = CategoryDialogMode.CreateFromManage
            },
            onRenameClick = { cat ->
                viewModel.clearCategoryError()
                categoryDialogMode = CategoryDialogMode.Rename(cat)
            },
            onDeleteCategory = viewModel::deleteCategory,
            onDismiss = viewModel::closeManageCategories,
        )
    }

    // Create or Rename Category Dialog
    when (val mode = categoryDialogMode) {
        CategoryDialogMode.None -> Unit
        CategoryDialogMode.CreateFromStrip -> {
            CreateOrRenameCategoryDialog(
                initialName = "",
                isRename = false,
                errorMessage = uiState.categoryErrorMessage,
                onClearError = viewModel::clearCategoryError,
                onConfirm = { name ->
                    viewModel.createCategory(
                        name = name,
                        selectAfterCreate = true,
                        onSuccess = { categoryDialogMode = CategoryDialogMode.None },
                    )
                },
                onDismiss = {
                    viewModel.clearCategoryError()
                    categoryDialogMode = CategoryDialogMode.None
                },
            )
        }
        CategoryDialogMode.CreateFromAddSheet -> {
            CreateOrRenameCategoryDialog(
                initialName = "",
                isRename = false,
                errorMessage = uiState.categoryErrorMessage,
                onClearError = viewModel::clearCategoryError,
                onConfirm = { name ->
                    viewModel.createCategory(
                        name = name,
                        assignToAddSheet = true,
                        onSuccess = { categoryDialogMode = CategoryDialogMode.None },
                    )
                },
                onDismiss = {
                    viewModel.clearCategoryError()
                    categoryDialogMode = CategoryDialogMode.None
                },
            )
        }
        is CategoryDialogMode.CreateForProduct -> {
            CreateOrRenameCategoryDialog(
                initialName = "",
                isRename = false,
                errorMessage = uiState.categoryErrorMessage,
                onClearError = viewModel::clearCategoryError,
                onConfirm = { name ->
                    viewModel.createCategory(
                        name = name,
                        assignToProductId = mode.productId,
                        onSuccess = { categoryDialogMode = CategoryDialogMode.None },
                    )
                },
                onDismiss = {
                    viewModel.clearCategoryError()
                    categoryDialogMode = CategoryDialogMode.None
                },
            )
        }
        CategoryDialogMode.CreateFromManage -> {
            CreateOrRenameCategoryDialog(
                initialName = "",
                isRename = false,
                errorMessage = uiState.categoryErrorMessage,
                onClearError = viewModel::clearCategoryError,
                onConfirm = { name ->
                    viewModel.createCategory(
                        name = name,
                        onSuccess = { categoryDialogMode = CategoryDialogMode.None },
                    )
                },
                onDismiss = {
                    viewModel.clearCategoryError()
                    categoryDialogMode = CategoryDialogMode.None
                },
            )
        }
        is CategoryDialogMode.Rename -> {
            CreateOrRenameCategoryDialog(
                initialName = mode.category.name,
                isRename = true,
                errorMessage = uiState.categoryErrorMessage,
                onClearError = viewModel::clearCategoryError,
                onConfirm = { newName ->
                    viewModel.renameCategory(
                        id = mode.category.id,
                        newName = newName,
                        onSuccess = { categoryDialogMode = CategoryDialogMode.None },
                    )
                },
                onDismiss = {
                    viewModel.clearCategoryError()
                    categoryDialogMode = CategoryDialogMode.None
                },
            )
        }
    }

    // Delete Confirmation Dialog
    val deleteTarget = uiState.pendingDeleteProduct
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = viewModel::cancelDeleteProduct,
            title = {
                Text(
                    text = stringResource(R.string.delete_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.delete_dialog_message, deleteTarget.productName),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmDeleteProduct,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.testTag("confirm_delete_button"),
                ) {
                    Text(stringResource(R.string.delete_dialog_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::cancelDeleteProduct,
                    modifier = Modifier.testTag("cancel_delete_button"),
                ) {
                    Text(stringResource(R.string.delete_dialog_cancel))
                }
            },
        )
    }

    // In-app Product Browser (detects Apple/Amazon/Flipkart spec & URL changes + CAPTCHA checks)
    val verifyTarget = uiState.webViewVerifyTarget
    if (verifyTarget != null) {
        val existingProduct = (verifyTarget as? WebViewVerifyTarget.ExistingProduct)?.product
        val showRetryFooter = when (verifyTarget) {
            is WebViewVerifyTarget.PendingAddUrl -> true
            is WebViewVerifyTarget.ExistingProduct -> !verifyTarget.product.lastError.isNullOrBlank()
        }
        WebViewSolveDialog(
            url = verifyTarget.url,
            title = existingProduct?.productName,
            supportsSpecUpdate = existingProduct != null,
            showRetryFooter = showRetryFooter,
            isUpdatingSpec = uiState.isUpdatingFromBrowser,
            browserErrorMessage = uiState.browserErrorMessage,
            onOpenInExternalBrowser = { liveUrl ->
                runCatching {
                    val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(liveUrl))
                    context.startActivity(openIntent)
                }.onFailure {
                    Toast.makeText(
                        context,
                        "No browser app available to open this link.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onUpdateSpecFromLivePage = { page ->
                if (existingProduct != null) {
                    viewModel.updateProductSpecFromBrowser(existingProduct, page)
                }
            },
            onRetryExtraction = { viewModel.retryAfterWebViewVerify(verifyTarget) },
            onDismiss = viewModel::closeCaptchaWebView,
        )
    }
}

@Composable
private fun EmptyWatchlistCard(
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 20.dp)
            .testTag("empty_watchlist_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_empty_tracker_1797137462646),
            contentDescription = stringResource(R.string.cd_empty_illustration),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .height(176.dp)
                .clip(RoundedCornerShape(20.dp)),
        )

        Text(
            text = stringResource(R.string.empty_state_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )

        Text(
            text = stringResource(R.string.empty_state_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        Spacer(modifier = Modifier.height(2.dp))

        Button(
            onClick = onAddClick,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("empty_add_product_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.empty_state_cta),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun EmptyCategoryCard(
    categoryName: String,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("empty_category_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp),
        )
        Text(
            text = stringResource(R.string.category_empty_title, categoryName),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.category_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = onAddClick,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("empty_category_add_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.category_empty_cta, categoryName))
        }
    }
}

@Composable
private fun FilteredEmptyCard(
    onClearFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("filtered_empty_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.FilterListOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(40.dp),
        )
        Text(
            text = stringResource(R.string.filter_empty_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.filter_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(
            onClick = onClearFilters,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .height(48.dp)
                .testTag("filtered_empty_clear_button"),
        ) {
            Text(stringResource(R.string.action_clear_filters))
        }
    }
}
