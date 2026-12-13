
package com.example.orderflow.ui.manager.products

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.Product
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
fun CreateProductScreen(
    onBack: () -> Unit,
    onCreated: (Product) -> Unit
) {

    val app = LocalContext.current.applicationContext
            as OrderFlowApplication

    val factory = remember(app) {

        CreateProductViewModelFactory(
            productRepository =
                app.container.productRepository
        )
    }

    val viewModel: CreateProductViewModel =
        viewModel(factory = factory)

    val state by
    viewModel.uiState.collectAsStateWithLifecycle()

    var showCancelDialog by remember {
        mutableStateOf(false)
    }

    val form = state.form

    fun requestBack() {

        if (state.isSaving) {
            return
        }

        if (form != ProductFormData()) {

            showCancelDialog = true

        } else {

            viewModel.reset()
            onBack()
        }
    }

    BackHandler {

        requestBack()
    }

    LaunchedEffect(state.createdProduct) {

        state.createdProduct?.let { product ->

            viewModel.reset()
            onCreated(product)
        }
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
                    "The entered product information will be lost."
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

        Row(
            modifier = Modifier.fillMaxWidth(),

            verticalAlignment =
                Alignment.CenterVertically
        ) {

            TextButton(
                onClick = { requestBack() },
                enabled = !state.isSaving
            ) {

                Text("Back")
            }
        }

        Text(
            text = "Add Product",
            style = MaterialTheme.typography.headlineMedium
        )

        Text(
            text = "Enter product information",

            style = MaterialTheme.typography.bodyMedium,

            color = MaterialTheme.colorScheme
                .onSurfaceVariant
        )

        OrderFlowCard {

            ProductFormFields(
                form = form,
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

        OrderFlowPrimaryButton(
            text = "Save Product",

            onClick = viewModel::createProduct,

            enabled = !state.isSaving,

            isLoading = state.isSaving
        )

        OrderFlowSecondaryButton(
            text = "Cancel",

            enabled = !state.isSaving,

            onClick = { requestBack() }
        )
    }
}


@Composable
internal fun ProductFormFields(
    form: ProductFormData,
    enabled: Boolean,
    onFormChange: (
            (ProductFormData) -> ProductFormData
    ) -> Unit
) {

    Text(
        text = "Product Information",
        style = MaterialTheme.typography.titleLarge
    )

    OrderFlowTextField(
        value = form.name,

        onValueChange = { value ->

            onFormChange {
                it.copy(name = value)
            }
        },

        label = "Product Name *",
        enabled = enabled
    )

    OrderFlowTextField(
        value = form.article,

        onValueChange = { value ->

            onFormChange {
                it.copy(article = value)
            }
        },

        label = "Article *",
        enabled = enabled
    )

    OrderFlowTextField(
        value = form.category,

        onValueChange = { value ->

            onFormChange {
                it.copy(category = value)
            }
        },

        label = "Category *",
        enabled = enabled
    )

    OrderFlowTextField(
        value = form.price,

        onValueChange = { value ->

            onFormChange {
                it.copy(price = value)
            }
        },

        label = "Price (USD) *",

        enabled = enabled,

        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal
        )
    )

    HorizontalDivider()

    Text(
        text = "Additional Information",
        style = MaterialTheme.typography.titleMedium
    )

    OrderFlowTextField(
        value = form.description,

        onValueChange = { value ->

            onFormChange {
                it.copy(description = value)
            }
        },

        label = "Description",

        enabled = enabled,

        singleLine = false
    )

    OrderFlowTextField(
        value = form.imageUrl,

        onValueChange = { value ->

            onFormChange {
                it.copy(imageUrl = value)
            }
        },

        label = "Image URL",

        enabled = enabled,

        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri
        )
    )

    Text(
        text = "* Required fields",

        style = MaterialTheme.typography.bodySmall,

        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
