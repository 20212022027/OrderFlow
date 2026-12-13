
package com.example.orderflow.ui.manager.products

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.Product
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
fun EditProductScreen(
    product: Product,
    onBack: () -> Unit,
    onUpdated: (Product) -> Unit
) {

    val app = LocalContext.current.applicationContext
            as OrderFlowApplication

    val factory = remember(app) {

        EditProductViewModelFactory(
            productRepository =
                app.container.productRepository
        )
    }

    val viewModel: EditProductViewModel =
        viewModel(factory = factory)

    val state by
    viewModel.uiState.collectAsStateWithLifecycle()

    var showCancelDialog by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(viewModel, product.id) {

        viewModel.initialize(product)
    }

    fun requestBack() {

        if (state.isSaving) {
            return
        }

        if (state.hasChanges) {

            showCancelDialog = true

        } else {

            viewModel.reset()
            onBack()
        }
    }

    BackHandler {

        requestBack()
    }

    LaunchedEffect(state.updatedProduct) {

        state.updatedProduct
            ?.takeIf { it.id == product.id }
            ?.let { updatedProduct ->

                viewModel.reset()
                onUpdated(updatedProduct)
            }
    }

    if (state.productId != product.id) {

        OrderFlowLoading(
            message = "Preparing product..."
        )

        return
    }

    if (showCancelDialog) {

        AlertDialog(

            onDismissRequest = {
                showCancelDialog = false
            },

            title = {
                Text("Discard changes?")
            },

            text = {
                Text(
                    "Your unsaved changes will be lost."
                )
            },

            confirmButton = {

                TextButton(
                    onClick = {

                        showCancelDialog = false
                        viewModel.reset()
                        onBack()
                    }
                ) {

                    Text("Discard")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        showCancelDialog = false
                    }
                ) {

                    Text("Continue Editing")
                }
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

        TextButton(
            onClick = { requestBack() },
            enabled = !state.isSaving
        ) {

            Text("Back")
        }

        Text(
            text = "Edit Product",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Update product information",

            style = MaterialTheme.typography.bodyMedium,

            color = MaterialTheme.colorScheme
                .onSurfaceVariant
        )

        OrderFlowCard {

            ProductFormFields(
                form = state.form,
                enabled = !state.isSaving,

                onFormChange = { transform ->

                    viewModel.updateForm(transform)
                }
            )
        }

        state.errorMessage?.let { message ->

            OrderFlowMessage(
                message = message,
                type = OrderFlowMessageType.ERROR
            )
        }

        if (!state.hasChanges) {

            Text(
                text = "No changes made.",

                style =
                    MaterialTheme.typography.bodySmall,

                color = MaterialTheme.colorScheme
                    .onSurfaceVariant
            )
        }

        OrderFlowPrimaryButton(
            text = "Save Changes",

            onClick = viewModel::updateProduct,

            enabled =
                state.hasChanges && !state.isSaving,

            isLoading = state.isSaving
        )

        OrderFlowSecondaryButton(
            text = "Cancel",

            enabled = !state.isSaving,

            onClick = { requestBack() }
        )
    }
}
