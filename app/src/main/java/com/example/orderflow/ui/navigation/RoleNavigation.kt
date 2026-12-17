
package com.example.orderflow.ui.navigation

import com.example.orderflow.domain.model.UserRole

object RoleNavigation {

    fun bottomDestinations(
        role: UserRole
    ): List<AppDestination> {

        return when (role) {

            UserRole.MANAGER -> listOf(
                AppDestination.DASHBOARD,
                AppDestination.MANAGER_ORDERS,
                AppDestination.PRODUCTS,
                AppDestination.MORE
            )

            UserRole.COURIER -> listOf(
                AppDestination.DASHBOARD,
                AppDestination.COURIER_ORDERS,
                AppDestination.WALLET,
                AppDestination.MORE
            )
        }
    }

    fun moreDestinations(
        role: UserRole
    ): List<AppDestination> {

        return when (role) {

            UserRole.MANAGER -> listOf(
                AppDestination.MANAGERS,
                AppDestination.CUSTOMERS,
                AppDestination.FINANCIAL_HISTORY,
                AppDestination.ANALYTICS,
                AppDestination.CSV_TRANSFER,
                AppDestination.COURIERS,
                AppDestination.MANAGER_WALLETS,
                AppDestination.MANAGER_WITHDRAWALS,
                AppDestination.NOTIFICATIONS,
                AppDestination.PROFILE
            )

            UserRole.COURIER -> listOf(
                AppDestination.COURIER_WITHDRAWALS,
                AppDestination.NOTIFICATIONS,
                AppDestination.PROFILE
            )
        }
    }

    fun allDestinations(
        role: UserRole
    ): List<AppDestination> {

        return (
                bottomDestinations(role) +
                        moreDestinations(role)
                ).distinct()
    }
}
