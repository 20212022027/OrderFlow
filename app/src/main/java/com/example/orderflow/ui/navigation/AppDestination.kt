package com.example.orderflow.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.ui.graphics.vector.ImageVector

enum class AppDestination(
    val route: String,
    val title: String,
    val label: String,
    val icon: ImageVector
) {

    DASHBOARD(
        "dashboard",
        "Dashboard",
        "Home",
        Icons.Default.Home
    ),

    MANAGER_ORDERS(
        "manager_orders",
        "Orders",
        "Orders",
        Icons.AutoMirrored.Filled.List
    ),

    PRODUCTS(
        "products",
        "Products",
        "Products",
        DestinationIcons.Package
    ),

    COURIERS(
        "couriers",
        "Couriers",
        "Couriers",
        DestinationIcons.Truck
    ),

    MANAGER_WALLETS(
        "manager_wallets",
        "Courier Wallets",
        "Wallets",
        Icons.Default.AccountBox
    ),

    MANAGER_WITHDRAWALS(
        "manager_withdrawals",
        "Withdrawal Requests",
        "Withdrawals",
        Icons.Default.DateRange
    ),

    AVAILABLE_ORDERS(
        "available_orders",
        "Available Orders",
        "Available",
        Icons.Default.Search
    ),

    COURIER_ORDERS(
        "courier_orders",
        "My Orders",
        "My Orders",
        Icons.Default.CheckCircle
    ),

    WALLET(
        "wallet",
        "Wallet",
        "Wallet",
        DestinationIcons.Wallet
    ),

    COURIER_WITHDRAWALS(
        "courier_withdrawals",
        "My Withdrawals",
        "Withdrawals",
        Icons.Default.Send
    ),

    NOTIFICATIONS(
        "notifications",
        "Notifications",
        "Notifications",
        Icons.Default.Notifications
    ),

    PROFILE(
        "profile",
        "Profile",
        "Profile",
        Icons.Default.AccountCircle
    ),

    MANAGERS("managers", "Managers", "Managers", Icons.Default.Person),
    CUSTOMERS("customers", "Customers", "Customers", Icons.Default.Phone),
    FINANCIAL_HISTORY("financial_history", "Financial History", "History", DestinationIcons.Receipt),
    ANALYTICS("analytics", "Advanced Analytics", "Analytics", DestinationIcons.Chart),

    CSV_TRANSFER("csv_transfer", "CSV Import / Export", "CSV", DestinationIcons.File),

    MORE(
        "more",
        "More",
        "More",
        Icons.Default.Menu
    )
}
