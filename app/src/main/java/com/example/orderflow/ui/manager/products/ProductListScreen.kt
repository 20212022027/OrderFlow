
package com.example.orderflow.ui.manager.products

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.Product
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.navigation.AppDestination
import com.example.orderflow.ui.theme.OrderFlowSpacing
import com.example.orderflow.ui.theme.businessStatusColors
import com.example.orderflow.utils.MoneyFormatter
import androidx.compose.foundation.clickable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role

@Composable
fun ProductListScreen() {

    val app = LocalContext.current.applicationContext
            as OrderFlowApplication

    val factory = remember(app) {

        ProductListViewModelFactory(
            productRepository =
                app.container.productRepository
        )
    }

    val viewModel: ProductListViewModel =
        viewModel(factory = factory)


    val state by
    viewModel.uiState.collectAsStateWithLifecycle()

    var selectedProductId by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    var showCreateProduct by rememberSaveable {
        mutableStateOf(false)
    }

    var successMessage by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    LaunchedEffect(viewModel) {

        viewModel.refresh()
    }

    if (showCreateProduct) {

        CreateProductScreen(
            onBack = {
                showCreateProduct = false
            },

            onCreated = { product ->

                showCreateProduct = false

                successMessage =
                    "${product.name} was created successfully."

                viewModel.clearSearch()

                viewModel.updateFilter(
                    ProductFilter.ACTIVE
                )

                viewModel.refresh()
            }
        )

        return
    }

    val selectedId = selectedProductId

    if (selectedId != null) {

        ProductDetailsScreen(
            productId = selectedId,

            onBack = {

                selectedProductId = null

                viewModel.refresh()
            },

            onProductUpdated = {

                viewModel.refresh()
            }
        )

        return
    }

    val filteredProducts = remember(state) {

        state.filteredProducts
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),

        contentPadding = PaddingValues(
            OrderFlowSpacing.ScreenPadding
        ),

        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Medium
        )
    ) {


// Header

        item {
            ProductListHeader(
                isLoading = state.isLoading,
                onRefresh = viewModel::refresh
            )
        }

// Add Product Button

        item {
            OrderFlowPrimaryButton(
                text = "+ Add Product",
                enabled = !state.isLoading,
                onClick = {
                    successMessage = null
                    showCreateProduct = true
                }
            )
        }

// Success Message

        successMessage?.let { message ->
            item {
                OrderFlowMessage(
                    message = message,
                    type = OrderFlowMessageType.SUCCESS
                )

                TextButton(
                    onClick = {
                        successMessage = null
                    }
                ) {
                    Text("Dismiss")
                }
            }
        }

        // Search

        item {

            ProductSearchField(
                query = state.searchQuery,
                onQueryChange =
                    viewModel::updateSearchQuery,
                onClear = viewModel::clearSearch
            )
        }

        // Filters

        item {

            ProductFilterRow(
                selectedFilter = state.filter,
                onFilterSelected =
                    viewModel::updateFilter
            )
        }

        // Product counts

        if (state.hasLoaded) {

            item {

                ProductCountSummary(state)
            }
        }

        // Loading

        if (state.isLoading) {

            item {

                if (!state.hasLoaded) {

                    OrderFlowLoading(
                        message = "Loading products..."
                    )

                } else {

                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Errors

        state.errorMessage?.let { message ->

            item {

                OrderFlowErrorState(
                    message = message,
                    onRetry = viewModel::refresh
                )

                if (state.hasLoaded) {

                    Text(
                        text = "Showing last loaded data.",
                        style =
                            MaterialTheme.typography.bodySmall,
                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Empty state

        if (
            state.hasLoaded &&
            !state.isLoading &&
            filteredProducts.isEmpty()
        ) {

            item {

                ProductListEmptyState(
                    state = state,
                    onClearSearch =
                        viewModel::clearSearch
                )
            }
        }

        // Product cards

        items(
            items = filteredProducts,
            key = { product -> product.id }
        ) { product ->

            ProductListCard(
                product = product,

                onClick = {
                    selectedProductId = product.id
                }
            )
        }
    }
}


@Composable
private fun ProductListHeader(
    isLoading: Boolean,
    onRefresh: () -> Unit
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Column(
            modifier = Modifier.weight(1f)
        ) {

            Text(
                text = "Product Catalog",
                style =
                    MaterialTheme.typography.headlineMedium
            )

            Text(
                text = "Manage your products",
                style =
                    MaterialTheme.typography.bodyMedium,

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(
            onClick = onRefresh,
            enabled = !isLoading
        ) {

            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Refresh products"
            )
        }
    }
}


@Composable
private fun ProductSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit
) {

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,

        modifier = Modifier.fillMaxWidth(),

        label = {
            Text("Search products")
        },

        placeholder = {
            Text("Name, article or category")
        },

        singleLine = true,

        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Search
        ),

        trailingIcon = {

            if (query.isNotEmpty()) {

                TextButton(
                    onClick = onClear
                ) {

                    Text("Clear")
                }
            }
        },

        shape = MaterialTheme.shapes.large
    )
}


@Composable
private fun ProductFilterRow(
    selectedFilter: ProductFilter,
    onFilterSelected: (ProductFilter) -> Unit
) {

    Row(
        modifier = Modifier.fillMaxWidth(),

        horizontalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Small
        )
    ) {

        ProductFilter.entries.forEach { filter ->

            FilterChip(
                selected = selectedFilter == filter,

                onClick = {
                    onFilterSelected(filter)
                },

                label = {
                    Text(filter.label)
                }
            )
        }
    }
}


@Composable
private fun ProductCountSummary(
    state: ProductListUiState
) {

    Column(
        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.ExtraSmall
        )
    ) {

        Text(
            text = "${state.filteredProducts.size} products found",
            style = MaterialTheme.typography.titleSmall
        )

        Text(
            text = "${state.activeCount} active · " +
                    "${state.archivedCount} archived",

            style = MaterialTheme.typography.bodySmall,

            color =
                MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}



@Composable
private fun ProductListCard(
    product: Product,
    onClick: () -> Unit
) {

    OrderFlowCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
    ) {

        Row(
            modifier = Modifier.fillMaxWidth(),

            verticalAlignment = Alignment.CenterVertically,

            horizontalArrangement = Arrangement.spacedBy(
                OrderFlowSpacing.Medium
            )
        ) {

            // Product image placeholder

            Surface(
                modifier = Modifier.size(64.dp),
                shape = RoundedCornerShape(12.dp),

                color =
                    MaterialTheme.colorScheme.surfaceVariant
            ) {

                Box(
                    contentAlignment = Alignment.Center
                ) {

                    Icon(
                        imageVector =
                            AppDestination.PRODUCTS.icon,

                        contentDescription = null,

                        modifier = Modifier.size(32.dp),

                        tint = MaterialTheme.colorScheme
                            .onSurfaceVariant
                    )
                }
            }

            // Product information

            Column(
                modifier = Modifier.weight(1f),

                verticalArrangement = Arrangement.spacedBy(
                    OrderFlowSpacing.ExtraSmall
                )
            ) {

                Text(
                    text = product.name,

                    style =
                        MaterialTheme.typography.titleMedium,

                    maxLines = 2,

                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = "Article: ${product.article}",

                    style =
                        MaterialTheme.typography.bodySmall,

                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant,

                    maxLines = 1,

                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = product.category,

                    style =
                        MaterialTheme.typography.bodySmall,

                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant,

                    maxLines = 1,

                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = MoneyFormatter.format(
                        product.price
                    ),

                    style =
                        MaterialTheme.typography.titleLarge,

                    color =
                        MaterialTheme.colorScheme.primary
                )
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),

            verticalAlignment =
                Alignment.CenterVertically
        ) {

            Text(
                text = "Status",

                modifier = Modifier.weight(1f),

                style =
                    MaterialTheme.typography.bodySmall,

                color = MaterialTheme.colorScheme
                    .onSurfaceVariant
            )

            ProductStatusLabel(
                isActive = product.isActive
            )
        }
    }
}

@Composable
internal fun ProductStatusLabel(
    isActive: Boolean
) {

    val statusColors = businessStatusColors()

    val color = if (isActive) {

        statusColors.success

    } else {

        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(50),

        color = color.copy(alpha = 0.12f),

        contentColor = color
    ) {

        Text(
            text = if (isActive) "Active" else "Archived",

            modifier = Modifier.padding(
                horizontal = 12.dp,
                vertical = 5.dp
            ),

            style = MaterialTheme.typography.labelMedium
        )
    }
}


@Composable
private fun ProductListEmptyState(
    state: ProductListUiState,
    onClearSearch: () -> Unit
) {

    OrderFlowCard {

        when {

            state.searchQuery.isNotBlank() -> {

                OrderFlowEmptyState(
                    title = "No matching products",

                    description =
                        "Try a different name, article or category."
                )

                OrderFlowSecondaryButton(
                    text = "Clear Search",
                    onClick = onClearSearch
                )
            }

            state.filter == ProductFilter.ARCHIVED -> {

                OrderFlowEmptyState(
                    title = "No archived products",

                    description =
                        "Archived products will appear here."
                )
            }

            state.filter == ProductFilter.ACTIVE -> {

                OrderFlowEmptyState(
                    title = "No active products",

                    description =
                        "Active products will appear here."
                )
            }

            else -> {

                OrderFlowEmptyState(
                    title = "No products yet",

                    description =
                        "Your product catalog is empty."
                )
            }
        }
    }
}
