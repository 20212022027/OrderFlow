
package com.example.orderflow.ui.manager.products

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.runtime.saveable.rememberSaveable



@Composable
fun ProductDetailsScreen(
    productId: String,
    onBack: () -> Unit,
    onProductUpdated: () -> Unit = {}
) {

    val app = LocalContext.current.applicationContext
            as OrderFlowApplication

    val factory = remember(app) {

        ProductDetailsViewModelFactory(
            productRepository =
                app.container.productRepository
        )
    }

    val viewModel: ProductDetailsViewModel =
        viewModel(factory = factory)

    val statusFactory = remember(app) {

        ProductStatusViewModelFactory(
            productRepository =
                app.container.productRepository
        )
    }

    val statusViewModel: ProductStatusViewModel =
        viewModel(factory = statusFactory)

    val statusState by
    statusViewModel.uiState.collectAsStateWithLifecycle()

    val loadedState by
    viewModel.uiState.collectAsStateWithLifecycle()

    val state = if (
        loadedState.productId == productId
    ) {

        loadedState

    } else {

        ProductDetailsUiState(productId = productId)
    }

    var showEditProduct by rememberSaveable(productId) {

        mutableStateOf(false)
    }

    var successMessage by rememberSaveable(productId) {

        mutableStateOf<String?>(null)
    }

    var pendingArchive by rememberSaveable(productId) {

        mutableStateOf<Boolean?>(null)
    }

    val isChangingStatus = statusState.isChanging

    LaunchedEffect(viewModel, productId) {

        viewModel.loadProduct(productId)
    }

    DisposableEffect(viewModel, productId) {

        onDispose {
            viewModel.cancelLoading()
        }
    }

    LaunchedEffect(
        statusState.updatedProduct,
        productId
    ) {

        statusState.updatedProduct?.let { updated ->

            if (updated.id == productId) {

                successMessage = if (updated.isActive) {

                    "${updated.name} was restored successfully."

                } else {

                    "${updated.name} was archived successfully."
                }

                viewModel.loadProduct(productId)
            }

            onProductUpdated()

            statusViewModel.clearFeedback()
        }
    }

    BackHandler(
        enabled = !showEditProduct
    ) {

        if (!isChangingStatus) {

            onBack()
        }
    }

    val product = state.product

    if (showEditProduct && product != null) {

        EditProductScreen(
            product = product,

            onBack = {

                showEditProduct = false

                viewModel.loadProduct(productId)
            },

            onUpdated = { updatedProduct ->

                showEditProduct = false

                successMessage =
                    "${updatedProduct.name} was updated successfully."

                viewModel.loadProduct(productId)

                onProductUpdated()
            }
        )

        return
    }

    val archiveAction = pendingArchive

    if (
        archiveAction != null &&
        product != null
    ) {

        ProductStatusConfirmationDialog(
            product = product,
            archive = archiveAction,

            onConfirm = {

                pendingArchive = null

                successMessage = null

                statusViewModel.changeStatus(
                    productId = productId,
                    archive = archiveAction
                )
            },

            onDismiss = {

                pendingArchive = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(OrderFlowSpacing.ScreenPadding),

        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Large
        )
    ) {

        Row(
            modifier = Modifier.fillMaxWidth(),

            verticalAlignment =
                Alignment.CenterVertically
        ) {

            TextButton(
                onClick = onBack,
                enabled = !isChangingStatus
            ) {

                Text("Back")
            }

            Spacer(
                modifier = Modifier.weight(1f)
            )

            IconButton(
                enabled =
                    !state.isLoading &&
                            !isChangingStatus,

                onClick = {

                    statusViewModel.clearFeedback()

                    viewModel.loadProduct(productId)
                }
            ) {

                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh product"
                )
            }
        }

        Text(
            text = "Product Details",
            style = MaterialTheme.typography.headlineMedium
        )

        if (state.isLoading) {

            if (product == null) {

                OrderFlowLoading(
                    message = "Loading product..."
                )

            } else {

                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        state.errorMessage?.let { message ->

            OrderFlowErrorState(
                message = message,

                onRetry = {

                    viewModel.loadProduct(productId)
                }
            )

            if (product != null) {

                Text(
                    text = "Showing last loaded data.",

                    style =
                        MaterialTheme.typography.bodySmall,

                    color = MaterialTheme.colorScheme
                        .onSurfaceVariant
                )
            }
        }

        if (statusState.productId == productId) {

            statusState.errorMessage?.let { message ->

                OrderFlowMessage(
                    message = message,
                    type = OrderFlowMessageType.ERROR
                )

                TextButton(
                    enabled = !isChangingStatus,

                    onClick = {

                        statusViewModel.clearFeedback()

                        viewModel.loadProduct(productId)
                    }
                ) {

                    Text("Refresh Product")
                }
            }
        }

        successMessage?.let { message ->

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

        if (product != null) {

            val actionsEnabled =
                !state.isLoading &&
                        !isChangingStatus &&
                        state.errorMessage == null &&
                        statusState.updatedProduct == null &&
                        (
                                statusState.productId != productId ||
                                        statusState.errorMessage == null
                                )

            ProductOverviewCard(product)

            OrderFlowPrimaryButton(
                text = "Edit Product",

                enabled = actionsEnabled,

                onClick = {

                    successMessage = null

                    showEditProduct = true
                }
            )

            ProductInformationCard(product)

            ProductDescriptionCard(product)

            ProductImageInformationCard(product)

            ProductStatusActions(
                product = product,

                enabled = actionsEnabled,

                isChanging = isChangingStatus,

                onArchive = {

                    pendingArchive = true
                },

                onRestore = {

                    pendingArchive = false
                }
            )
        }
    }
}

@Composable
private fun ProductOverviewCard(
    product: Product
) {

    OrderFlowCard {

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp),

            shape = MaterialTheme.shapes.large,

            color = MaterialTheme.colorScheme.surfaceVariant
        ) {

            Box(
                contentAlignment = Alignment.Center
            ) {

                Icon(
                    imageVector =
                        AppDestination.PRODUCTS.icon,

                    contentDescription = null,

                    modifier = Modifier.size(72.dp),

                    tint = MaterialTheme.colorScheme
                        .onSurfaceVariant
                )
            }
        }

        Text(
            text = product.name,
            style = MaterialTheme.typography.headlineSmall
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Text(
                text = MoneyFormatter.format(
                    product.price
                ),

                modifier = Modifier.weight(1f),

                style = MaterialTheme.typography.headlineMedium,

                color = MaterialTheme.colorScheme.primary
            )

            ProductStatusLabel(
                isActive = product.isActive
            )
        }
    }
}


@Composable
private fun ProductInformationCard(
    product: Product
) {

    val statusColors = businessStatusColors()

    OrderFlowCard {

        Text(
            text = "Product Information",
            style = MaterialTheme.typography.titleLarge
        )

        HorizontalDivider()

        ProductInformationField(
            label = "Product Name",
            value = product.name
        )

        ProductInformationField(
            label = "Article",
            value = product.article
        )

        ProductInformationField(
            label = "Category",
            value = product.category
        )

        ProductInformationField(
            label = "Price",
            value = MoneyFormatter.format(
                product.price
            )
        )

        HorizontalDivider()

        Text(
            text = "Status",

            style = MaterialTheme.typography.bodySmall,

            color = MaterialTheme.colorScheme
                .onSurfaceVariant
        )

        Text(
            text = if (product.isActive) {
                "Active"
            } else {
                "Archived"
            },

            style = MaterialTheme.typography.titleMedium,

            color = if (product.isActive) {

                statusColors.success

            } else {

                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )

        if (!product.isActive) {

            OrderFlowMessage(
                message =
                    "This product is archived and cannot be added to new orders.",

                type = OrderFlowMessageType.WARNING
            )
        }
    }
}


@Composable
private fun ProductDescriptionCard(
    product: Product
) {

    OrderFlowCard {

        Text(
            text = "Description",
            style = MaterialTheme.typography.titleLarge
        )

        Text(
            text = product.description.ifBlank {
                "No description provided."
            },

            style = MaterialTheme.typography.bodyMedium,

            color = MaterialTheme.colorScheme
                .onSurfaceVariant
        )
    }
}


@Composable
private fun ProductImageInformationCard(
    product: Product
) {

    OrderFlowCard {

        Text(
            text = "Product Image",
            style = MaterialTheme.typography.titleMedium
        )

        val imageUrl = product.imageUrl

        if (imageUrl.isNullOrBlank()) {

            Text(
                text = "No image provided.",

                style = MaterialTheme.typography.bodyMedium,

                color = MaterialTheme.colorScheme
                    .onSurfaceVariant
            )

        } else {

            ProductInformationField(
                label = "Image URL",
                value = imageUrl
            )

            Text(
                text = "Image preview is not available yet.",

                style = MaterialTheme.typography.bodySmall,

                color = MaterialTheme.colorScheme
                    .onSurfaceVariant
            )
        }
    }
}


@Composable
private fun ProductInformationField(
    label: String,
    value: String
) {

    Column(
        modifier = Modifier.fillMaxWidth(),

        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.ExtraSmall
        )
    ) {

        Text(
            text = label,

            style = MaterialTheme.typography.bodySmall,

            color = MaterialTheme.colorScheme
                .onSurfaceVariant
        )

        Text(
            text = value,

            style = MaterialTheme.typography.bodyLarge
        )
    }
}
