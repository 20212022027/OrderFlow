
package com.example.orderflow.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.example.orderflow.ui.theme.OrderFlowTheme
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
fun ComponentGallery() {

    var accessCode by remember {
        mutableStateOf("")
    }

    var password by remember {
        mutableStateOf("")
    }

    var clickCount by remember {
        mutableIntStateOf(0)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(OrderFlowSpacing.ScreenPadding),

            verticalArrangement = Arrangement.spacedBy(
                OrderFlowSpacing.Large
            )
        ) {

            Text(
                text = "OrderFlow",
                style = MaterialTheme.typography.headlineLarge
            )

            Text(
                text = "Component Gallery",
                style = MaterialTheme.typography.titleLarge
            )

            // Buttons
            OrderFlowCard {

                GalleryTitle("Buttons")

                OrderFlowPrimaryButton(
                    text = "Primary Button",
                    onClick = { clickCount++ }
                )

                OrderFlowSecondaryButton(
                    text = "Reset Counter",
                    onClick = { clickCount = 0 }
                )

                Text("Clicks: $clickCount")

                OrderFlowPrimaryButton(
                    text = "Disabled Button",
                    onClick = {},
                    enabled = false
                )

                OrderFlowPrimaryButton(
                    text = "Submit",
                    onClick = {},
                    isLoading = true
                )
            }

            // Text Fields
            OrderFlowCard {

                GalleryTitle("Text Fields")

                OrderFlowTextField(
                    value = accessCode,
                    onValueChange = {
                        accessCode = it
                    },
                    label = "Access Code"
                )

                OrderFlowPasswordField(
                    value = password,
                    onValueChange = {
                        password = it
                    }
                )

                OrderFlowTextField(
                    value = "",
                    onValueChange = {},
                    label = "Delivery Address",
                    errorMessage = "Address is required"
                )
            }

            // Typography
            OrderFlowCard {

                GalleryTitle("Typography")

                Text(
                    text = "Dashboard",
                    style = MaterialTheme.typography.headlineMedium
                )

                Text(
                    text = "Recent Orders",
                    style = MaterialTheme.typography.titleLarge
                )

                Text(
                    text = "Order #1042",
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = "Delivery address",
                    style = MaterialTheme.typography.bodyMedium
                )

                Text(
                    text = "Payment completed",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            // Status Chips
            OrderFlowCard {

                GalleryTitle("Order Statuses")

                listOf(
                    "AVAILABLE",
                    "ACCEPTED",
                    "ON_THE_WAY",
                    "DELIVERED",
                    "CANCELLED"
                ).forEach { status ->

                    OrderStatusChip(status = status)
                }
            }

            // Messages
            OrderFlowCard {

                GalleryTitle("Feedback Messages")

                OrderFlowMessage(
                    message = "Order created successfully.",
                    type = OrderFlowMessageType.SUCCESS
                )

                OrderFlowMessage(
                    message = "Unable to connect to the server.",
                    type = OrderFlowMessageType.ERROR
                )

                OrderFlowMessage(
                    message = "Payment is pending.",
                    type = OrderFlowMessageType.WARNING
                )

                OrderFlowMessage(
                    message = "A new order is available.",
                    type = OrderFlowMessageType.INFO
                )
            }

            // Loading
            OrderFlowCard {

                GalleryTitle("Loading State")

                OrderFlowLoading(
                    message = "Loading orders..."
                )
            }

            // Empty State
            OrderFlowCard {

                GalleryTitle("Empty State")

                OrderFlowEmptyState(
                    title = "No orders found",
                    description = "New orders will appear here."
                )
            }

            // Error State
            OrderFlowCard {

                GalleryTitle("Error State")

                OrderFlowErrorState(
                    message = "Something went wrong.",
                    onRetry = { clickCount++ }
                )

                Text("Clicks: $clickCount")
            }
        }
    }
}

@Composable
private fun GalleryTitle(text: String) {

    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge
    )

    HorizontalDivider()
}

@Preview(
    name = "Light Theme",
    showBackground = true,
    widthDp = 390,
    heightDp = 850,
    uiMode = Configuration.UI_MODE_NIGHT_NO
)
@Composable
fun ComponentGalleryLightPreview() {

    OrderFlowTheme {
        ComponentGallery()
    }
}

@Preview(
    name = "Dark Theme",
    showBackground = true,
    widthDp = 390,
    heightDp = 850,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
fun ComponentGalleryDarkPreview() {

    OrderFlowTheme {
        ComponentGallery()
    }
}
