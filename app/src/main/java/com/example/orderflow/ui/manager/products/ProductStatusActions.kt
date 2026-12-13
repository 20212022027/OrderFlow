
package com.example.orderflow.ui.manager.products

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.orderflow.domain.model.Product
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
internal fun ProductStatusActions(
    product: Product,
    enabled: Boolean,
    isChanging: Boolean,
    onArchive: () -> Unit,
    onRestore: () -> Unit
) {

    OrderFlowCard {

        Text(
            text = "Product Status",
            style = MaterialTheme.typography.titleLarge
        )

        if (product.isActive) {

            Text(
                text = "Archive this product to prevent it from being added to new orders.",

                style =
                    MaterialTheme.typography.bodyMedium,

                color = MaterialTheme.colorScheme
                    .onSurfaceVariant
            )

            OutlinedButton(
                modifier = Modifier.fillMaxWidth(),

                enabled = enabled && !isChanging,

                onClick = onArchive,

                colors = ButtonDefaults
                    .outlinedButtonColors(
                        contentColor =
                            MaterialTheme.colorScheme.error
                    )
            ) {

                Text("Archive Product")
            }

        } else {

            Text(
                text = "Restore this product to make it available for new orders again.",

                style =
                    MaterialTheme.typography.bodyMedium,

                color = MaterialTheme.colorScheme
                    .onSurfaceVariant
            )

            OrderFlowPrimaryButton(
                text = "Restore Product",

                onClick = onRestore,

                enabled = enabled && !isChanging
            )
        }

        if (isChanging) {

            Spacer(
                modifier = Modifier.height(
                    OrderFlowSpacing.Small
                )
            )

            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Updating product status...",

                style =
                    MaterialTheme.typography.bodySmall
            )
        }
    }
}


@Composable
internal fun ProductStatusConfirmationDialog(
    product: Product,
    archive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {

    AlertDialog(

        onDismissRequest = onDismiss,

        title = {

            Text(
                if (archive) {
                    "Archive product?"
                } else {
                    "Restore product?"
                }
            )
        },

        text = {

            Text(
                if (archive) {

                    "Are you sure you want to archive ${product.name}? " +
                            "It will no longer be available for new orders. " +
                            "Existing order history will be preserved."

                } else {

                    "Are you sure you want to restore ${product.name}? " +
                            "It will become available for new orders again."
                }
            )
        },

        confirmButton = {

            TextButton(
                onClick = onConfirm
            ) {

                Text(
                    text = if (archive) {
                        "Archive"
                    } else {
                        "Restore"
                    },

                    color = if (archive) {

                        MaterialTheme.colorScheme.error

                    } else {

                        MaterialTheme.colorScheme.primary
                    }
                )
            }
        },

        dismissButton = {

            TextButton(
                onClick = onDismiss
            ) {

                Text("Cancel")
            }
        }
    )
}
