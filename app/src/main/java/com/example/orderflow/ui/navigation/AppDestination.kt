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
        Icons.Default.ShoppingCart
    ),

    COURIERS(
        "couriers",
        "Couriers",
        "Couriers",
        Icons.Default.Person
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
        Icons.Default.AccountBox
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
        Icons.AutoMirrored.Filled.List
    ),

    WALLET(
        "wallet",
        "Wallet",
        "Wallet",
        Icons.Default.AccountBox
    ),

    COURIER_WITHDRAWALS(
        "courier_withdrawals",
        "My Withdrawals",
        "Withdrawals",
        Icons.Default.AccountBox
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
        Icons.Default.Person
    ),

    CUSTOMERS("customers", "Customers", "Customers", Icons.Default.Person),
    FINANCIAL_HISTORY("financial_history", "Financial History", "History", Icons.Default.AccountBox),
    ANALYTICS("analytics", "Advanced Analytics", "Analytics", Icons.AutoMirrored.Filled.List),

    MORE(
        "more",
        "More",
        "More",
        Icons.Default.Menu
    )
}
