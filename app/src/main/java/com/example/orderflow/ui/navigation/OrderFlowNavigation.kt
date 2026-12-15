package com.example.orderflow.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.ProfileRules
import com.example.orderflow.ui.profile.ProfileScreen
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.orderflow.domain.model.AuthSession
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing
import com.example.orderflow.domain.model.UserRole
import com.example.orderflow.ui.manager.dashboard.ManagerDashboardScreen
import com.example.orderflow.ui.manager.products.ProductListScreen
import com.example.orderflow.ui.manager.couriers.CourierListScreen
import com.example.orderflow.ui.courier.operations.*
import com.example.orderflow.ui.manager.operations.ManagerOrdersScreen
import com.example.orderflow.ui.notifications.NotificationsScreen
import com.example.orderflow.ui.manager.operations.ManagerWalletsScreen
import com.example.orderflow.ui.manager.operations.ManagerWithdrawalsScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderFlowNavigation(
    session: AuthSession,
    onLogout: () -> Unit,
    isLoading: Boolean = false,
    errorMessage: String? = null
) {

    val navController = rememberNavController()
    var operationsBusy by remember { mutableStateOf(false) }
    var requestedManagerOrder by remember(session.userId) { mutableStateOf<String?>(null) }
    var requestedCourierOrder by remember(session.userId) { mutableStateOf<String?>(null) }
    var unreadCount by remember(session.userId) { mutableStateOf<Long?>(null) }
    var countRevision by remember(session.userId) { mutableIntStateOf(0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val notificationsRepo = (LocalContext.current.applicationContext as OrderFlowApplication).container.notificationsRepository
    LaunchedEffect(session.userId, lifecycle, countRevision) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                unreadCount = when (val result = notificationsRepo.count()) {
                    is ApiResult.Success -> result.data
                    is ApiResult.Failure -> null
                }
                delay(15_000)
            }
        }
    }

    val bottomDestinations =
        RoleNavigation.bottomDestinations(session.role)

    val moreDestinations =
        RoleNavigation.moreDestinations(session.role)

    val allDestinations =
        RoleNavigation.allDestinations(session.role)

    val backStackEntry by
    navController.currentBackStackEntryAsState()

    val currentRoute =
        backStackEntry?.destination?.route

    val currentDestination =
        allDestinations.firstOrNull {
            it.route == currentRoute
        } ?: AppDestination.DASHBOARD

    val isMorePage =
        currentDestination in moreDestinations

    Scaffold(

        containerColor =
            MaterialTheme.colorScheme.background,

        topBar = {

            TopAppBar(

                title = {

                    Text(
                        text = currentDestination.title
                    )
                },

                navigationIcon = {

                    if (isMorePage) {

                        TextButton(
                            onClick = {
                                navController.popBackStack()
                            },
                            enabled = !isLoading && !operationsBusy
                        ) {

                            Text("Back")
                        }
                    }
                },

                actions = {
                    if (currentDestination != AppDestination.NOTIFICATIONS) IconButton(onClick = { navController.navigate(AppDestination.NOTIFICATIONS.route) { launchSingleTop = true } }, enabled = !operationsBusy && !isLoading) {
                        BadgedBox(badge = { ProfileRules.badgeLabel(unreadCount)?.let { Badge { Text(it) } } }) {
                            Icon(AppDestination.NOTIFICATIONS.icon, contentDescription = unreadCount?.let { "Notifications, $it unread" } ?: "Notifications")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor =
                        MaterialTheme.colorScheme.surface
                )
            )
        },

        bottomBar = {

            NavigationBar(
                containerColor =
                    MaterialTheme.colorScheme.surface
            ) {

                bottomDestinations.forEach { destination ->

                    val selected =
                        destination.route == currentRoute ||
                                (
                                        destination ==
                                                AppDestination.MORE &&
                                                isMorePage
                                        )

                    NavigationBarItem(

                        selected = selected,

                        enabled = !isLoading && !operationsBusy,

                        onClick = {

                            if (
                                destination ==
                                AppDestination.MORE &&
                                isMorePage
                            ) {

                                navController.popBackStack(
                                    AppDestination.MORE.route,
                                    false
                                )

                            } else if (!selected) {

                                navController.navigate(
                                    destination.route
                                ) {

                                    popUpTo(
                                        navController.graph
                                            .findStartDestination().id
                                    )

                                    launchSingleTop = true
                                }
                            }
                        },

                        icon = {

                            Icon(
                                imageVector = destination.icon,
                                contentDescription = null
                            )
                        },

                        label = {

                            Text(
                                text = destination.label,
                                style =
                                    MaterialTheme.typography.labelMedium
                            )
                        },

                        alwaysShowLabel = true
                    )
                }
            }
        }

    ) { innerPadding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {

            if (isLoading) {

                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }

            errorMessage?.let { message ->

                OrderFlowMessage(
                    message = message,
                    type = OrderFlowMessageType.ERROR,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(OrderFlowSpacing.Medium)
                )
            }

            NavHost(
                navController = navController,
                startDestination =
                    AppDestination.DASHBOARD.route,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {

                allDestinations.forEach { destination ->

                    composable(destination.route) {

                        when (destination) {

                            AppDestination.DASHBOARD -> {

                                if (session.role == UserRole.MANAGER) {

                                    ManagerDashboardScreen(
                                        onNavigate = { page ->

                                            if (page in moreDestinations) {

                                                navController.navigate(
                                                    AppDestination.MORE.route
                                                ) {

                                                    popUpTo(
                                                        navController.graph
                                                            .findStartDestination().id
                                                    )

                                                    launchSingleTop = true
                                                }

                                                navController.navigate(
                                                    page.route
                                                ) {

                                                    launchSingleTop = true
                                                }

                                            } else if (page in bottomDestinations) {

                                                navController.navigate(
                                                    page.route
                                                ) {

                                                    popUpTo(
                                                        navController.graph
                                                            .findStartDestination().id
                                                    )

                                                    launchSingleTop = true
                                                }
                                            }
                                        }
                                    )

                                } else {

                                    CourierDashboardScreen(session.userId,
                                        onAvailable = { navController.navigate(AppDestination.AVAILABLE_ORDERS.route) { launchSingleTop = true } },
                                        onOrders = { navController.navigate(AppDestination.COURIER_ORDERS.route) { launchSingleTop = true } },
                                        onWallet = { navController.navigate(AppDestination.WALLET.route) { launchSingleTop = true } },
                                        onWithdrawals = {
                                            navController.navigate(AppDestination.MORE.route) { launchSingleTop = true }
                                            navController.navigate(AppDestination.COURIER_WITHDRAWALS.route) { launchSingleTop = true }
                                        })
                                }
                            }

                            AppDestination.PRODUCTS -> {

                                if (session.role == UserRole.MANAGER) {

                                    ProductListScreen()

                                } else {

                                    NavigationPlaceholder(
                                        destination = destination,
                                        session = session
                                    )
                                }
                            }

                            AppDestination.COURIERS -> {

                                if (session.role == UserRole.MANAGER) {

                                    CourierListScreen()

                                } else {

                                    NavigationPlaceholder(
                                        destination = destination,
                                        session = session
                                    )
                                }
                            }

                            AppDestination.CUSTOMERS -> if(session.role == UserRole.MANAGER) com.example.orderflow.ui.manager.business.CustomersScreen(session.userId) { operationsBusy = it } else NavigationPlaceholder(destination,session)
                            AppDestination.FINANCIAL_HISTORY -> if(session.role == UserRole.MANAGER) com.example.orderflow.ui.manager.business.ReportsScreen(session.userId,false) else NavigationPlaceholder(destination,session)
                            AppDestination.ANALYTICS -> if(session.role == UserRole.MANAGER) com.example.orderflow.ui.manager.business.ReportsScreen(session.userId,true) else NavigationPlaceholder(destination,session)

                            AppDestination.MANAGER_ORDERS -> {
                                if (session.role == UserRole.MANAGER) ManagerOrdersScreen(initialOrderId = requestedManagerOrder, onInitialOrderConsumed = { requestedManagerOrder = null }) { operationsBusy = it }
                                else NavigationPlaceholder(destination, session)
                            }

                            AppDestination.MANAGER_WALLETS -> {
                                if (session.role == UserRole.MANAGER) ManagerWalletsScreen(session.userId) { operationsBusy = it }
                                else NavigationPlaceholder(destination, session)
                            }

                            AppDestination.MANAGER_WITHDRAWALS -> {
                                if (session.role == UserRole.MANAGER) ManagerWithdrawalsScreen(session.userId, onBusyChanged = { operationsBusy = it })
                                else NavigationPlaceholder(destination, session)
                            }

                            AppDestination.AVAILABLE_ORDERS -> CourierOrdersScreen(session.userId, true) { operationsBusy = it }
                            AppDestination.COURIER_ORDERS -> CourierOrdersScreen(session.userId, false, initialOrderId = requestedCourierOrder, onInitialOrderConsumed = { requestedCourierOrder = null }) { operationsBusy = it }
                            AppDestination.WALLET -> CourierWalletScreen(session.userId) {
                                navController.navigate(AppDestination.MORE.route) { popUpTo(navController.graph.findStartDestination().id); launchSingleTop = true }
                                navController.navigate(AppDestination.COURIER_WITHDRAWALS.route) { launchSingleTop = true }
                            }
                            AppDestination.COURIER_WITHDRAWALS -> CourierWithdrawalsScreen(session.userId) { operationsBusy = it }

                            AppDestination.NOTIFICATIONS -> NotificationsScreen(session.userId, onOrder = { id ->
                                val target = if (session.role == UserRole.MANAGER) {
                                    requestedManagerOrder = id; AppDestination.MANAGER_ORDERS
                                } else {
                                    requestedCourierOrder = id; AppDestination.COURIER_ORDERS
                                }
                                navController.navigate(target.route) { popUpTo(navController.graph.findStartDestination().id); launchSingleTop = true }
                            }, unreadCount = unreadCount, onReadChanged = { countRevision++ }, onAvailable = if (session.role == UserRole.COURIER) ({
                                navController.navigate(AppDestination.AVAILABLE_ORDERS.route) { popUpTo(navController.graph.findStartDestination().id); launchSingleTop = true }
                            }) else null)

                            AppDestination.PROFILE -> ProfileScreen(session, onLogout) { operationsBusy = it }

                            AppDestination.MORE -> {

                                MoreScreen(
                                    session = session,
                                    destinations =
                                        moreDestinations,
                                    isLoading = isLoading,
                                    onNavigate = { page ->

                                        navController.navigate(
                                            page.route
                                        ) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onLogout = onLogout
                                )
                            }

                            else -> {

                                NavigationPlaceholder(
                                    destination = destination,
                                    session = session
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreScreen(
    session: AuthSession,
    destinations: List<AppDestination>,
    isLoading: Boolean,
    onNavigate: (AppDestination) -> Unit,
    onLogout: () -> Unit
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

        OrderFlowCard {

            Text(
                text = "Account",
                style = MaterialTheme.typography.titleLarge
            )

            Text(
                text = "Role: ${session.role.name}",
                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        destinations.forEach { destination ->

            OrderFlowSecondaryButton(
                text = destination.title,
                onClick = {
                    onNavigate(destination)
                },
                enabled = !isLoading
            )
        }

        HorizontalDivider()

        OrderFlowPrimaryButton(
            text = "Logout",
            onClick = onLogout,
            isLoading = isLoading
        )
    }
}

@Composable
private fun NavigationPlaceholder(
    destination: AppDestination,
    session: AuthSession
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

        OrderFlowCard {

            Icon(
                imageVector = destination.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )

            Text(
                text = destination.title,
                style =
                    MaterialTheme.typography.headlineMedium
            )

            Text(
                text = "Role: ${session.role.name}",
                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        OrderFlowEmptyState(
            title = "Coming soon",
            description =
                "This screen will be implemented in the next stages."
        )
    }
}
