package com.example.orderflow.ui.navigation
import com.example.orderflow.domain.model.UserRole
import org.junit.Assert.*
import org.junit.Test
class RoleNavigationTest {
    @Test fun courierRootTabs() { assertEquals(listOf(AppDestination.DASHBOARD,AppDestination.COURIER_ORDERS,AppDestination.WALLET,AppDestination.MORE),RoleNavigation.bottomDestinations(UserRole.COURIER)) }
    @Test fun csvManagerOnly() { assertTrue(AppDestination.CSV_TRANSFER in RoleNavigation.moreDestinations(UserRole.MANAGER));assertFalse(AppDestination.CSV_TRANSFER in RoleNavigation.allDestinations(UserRole.COURIER));assertFalse(AppDestination.AVAILABLE_ORDERS in RoleNavigation.allDestinations(UserRole.COURIER));assertTrue(AppDestination.MANAGERS in RoleNavigation.moreDestinations(UserRole.MANAGER));assertFalse(AppDestination.MANAGERS in RoleNavigation.allDestinations(UserRole.COURIER)) }
}
