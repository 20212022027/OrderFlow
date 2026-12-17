package com.example.orderflow.ui.navigation

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

internal object DestinationIcons {
    private fun icon(name: String, draw: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black), pathBuilder = draw)
        }.build()
    val Package = icon("Products") {
        moveTo(12f,2f); lineTo(22f,7f); lineTo(12f,12f); lineTo(2f,7f); close()
        moveTo(2f,9f); lineTo(11f,14f); lineTo(11f,22f); lineTo(2f,17f); close()
        moveTo(13f,14f); lineTo(22f,9f); lineTo(22f,17f); lineTo(13f,22f); close()
    }
    val Truck = icon("Couriers") {
        moveTo(2f,5f); lineTo(15f,5f); lineTo(15f,16f); lineTo(2f,16f); close()
        moveTo(16f,9f); lineTo(20f,9f); lineTo(23f,13f); lineTo(23f,16f); lineTo(16f,16f); close()
        moveTo(4f,18f); lineTo(8f,18f); lineTo(8f,22f); lineTo(4f,22f); close()
        moveTo(17f,18f); lineTo(21f,18f); lineTo(21f,22f); lineTo(17f,22f); close()
    }
    val Wallet = icon("Wallet") {
        moveTo(2f,5f); lineTo(21f,5f); lineTo(21f,9f); lineTo(14f,9f); lineTo(14f,15f); lineTo(21f,15f); lineTo(21f,20f); lineTo(2f,20f); close()
        moveTo(16f,11f); lineTo(23f,11f); lineTo(23f,13f); lineTo(16f,13f); close()
    }
    val Chart = icon("Analytics") {
        moveTo(2f,21f); lineTo(22f,21f); lineTo(22f,23f); lineTo(2f,23f); close()
        moveTo(4f,12f); lineTo(8f,12f); lineTo(8f,19f); lineTo(4f,19f); close()
        moveTo(10f,7f); lineTo(14f,7f); lineTo(14f,19f); lineTo(10f,19f); close()
        moveTo(16f,2f); lineTo(20f,2f); lineTo(20f,19f); lineTo(16f,19f); close()
    }
    val Receipt = icon("Financial history") {
        moveTo(4f,2f); lineTo(20f,2f); lineTo(20f,22f); lineTo(16f,19f); lineTo(12f,22f); lineTo(8f,19f); lineTo(4f,22f); close()
        moveTo(7f,6f); lineTo(7f,8f); lineTo(17f,8f); lineTo(17f,6f); close()
        moveTo(7f,11f); lineTo(7f,13f); lineTo(17f,13f); lineTo(17f,11f); close()
    }
    val File = icon("CSV") {
        moveTo(5f,2f); lineTo(14f,2f); lineTo(20f,8f); lineTo(20f,22f); lineTo(5f,22f); close()
        moveTo(8f,11f); lineTo(8f,13f); lineTo(17f,13f); lineTo(17f,11f); close()
        moveTo(8f,16f); lineTo(8f,18f); lineTo(17f,18f); lineTo(17f,16f); close()
    }
}
