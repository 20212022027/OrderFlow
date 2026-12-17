package com.example.orderflow.ui.navigation

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import com.example.orderflow.ui.theme.LocalAppearance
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
    val pushContext = LocalContext.current
    val pushAppContext = pushContext.applicationContext
    val pushActivity = remember(pushContext) {
        var context = pushContext
        while (context is android.content.ContextWrapper && context !is com.example.orderflow.MainActivity && context.baseContext !== context) {
            context = context.baseContext
        }
        context as? com.example.orderflow.MainActivity
    }
    var pushPermissionRevision by remember { mutableIntStateOf(0) }
    val pushPermission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { pushPermissionRevision++ }
    LaunchedEffect(session.userId, lifecycle, pushPermissionRevision) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (com.example.orderflow.push.PushClient.configured(pushAppContext)) {
                val prefs = pushAppContext.getSharedPreferences("orderflow_push",android.content.Context.MODE_PRIVATE)
                if (android.os.Build.VERSION.SDK_INT >= 33 && !com.example.orderflow.push.PushClient.allowed(pushAppContext) && !prefs.getBoolean("asked",false)) {
                    prefs.edit().putBoolean("asked",true).apply()
                    pushPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
                while (true) {
                    com.example.orderflow.push.PushClient.register(pushAppContext)
                    delay(60_000)
                }
            }
        }
    }
    val pushBinding = pushActivity?.pendingPushBinding
    LaunchedEffect(pushBinding, session.userId, operationsBusy, isLoading) {
        if (pushBinding != null && !operationsBusy && !isLoading) {
            val stored = com.example.orderflow.data.local.SecureTokenStorage(pushAppContext).getSession()
            pushActivity?.consumePushBinding()
            if (stored != null && com.example.orderflow.push.PushRules.matches(stored.accessToken,stored.expiresAt,pushBinding,System.currentTimeMillis())) {
                navController.navigate(AppDestination.NOTIFICATIONS.route) { launchSingleTop = true }
            }
        }
    }
    val notificationsRepo = (LocalContext.current.applicationContext as OrderFlowApplication).container.notificationsRepository
    LaunchedEffect(session.userId, lifecycle, countRevision) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                unreadCount = when (val result = notificationsRepo.count()) {
                    is ApiResult.Success -> result.data
                    is ApiResult.Failure -> if(result.statusCode in setOf(401,403)) null else unreadCount
                }
                delay(5_000)
            }
        }
    }

    val staffRepo = (LocalContext.current.applicationContext as OrderFlowApplication).container.staffRepository
    val idResolver = remember(session.userId) { IdResolver(staffRepo) }
    var canManageStaff by remember(session.userId) { mutableStateOf(false) }
    LaunchedEffect(session.userId) {
        if(session.role==UserRole.MANAGER) canManageStaff=when(val r=staffRepo.list()){is ApiResult.Success->r.data.canManage;is ApiResult.Failure->false}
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

    val isMorePage = currentDestination in moreDestinations
    val detailStates = remember(session.userId) { AppDestination.entries.associateWith { mutableStateOf(false) } }
    val detail = detailStates.getValue(currentDestination)
    val detailBackStates = remember(session.userId) { AppDestination.entries.associateWith { mutableStateOf<(() -> Unit)?>(null) } }
    val detailBack = detailBackStates.getValue(currentDestination)
    var customerBackRequest by remember(session.userId) { mutableIntStateOf(0) }
    var customerBusy by remember(session.userId) { mutableStateOf(false) }
    val dispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val showBottomBar = currentDestination in bottomDestinations && !detail.value

    Scaffold(

        containerColor =
            MaterialTheme.colorScheme.background,

        topBar = {

            TopAppBar(

                title = {

                    if (currentDestination == AppDestination.DASHBOARD && !detail.value) BrandTitle()
                    else Text(currentDestination.title, style = MaterialTheme.typography.titleLarge, maxLines = 1)
                },

                navigationIcon = {

                    if (isMorePage || detail.value) {

                        IconButton(
                            onClick = {
                                if (currentDestination == AppDestination.CUSTOMERS) customerBackRequest++
                                else if (detail.value && detailBack.value != null) detailBack.value?.invoke()
                                else if (detail.value && dispatcher != null) dispatcher.onBackPressed() else navController.popBackStack()
                            },
                            enabled = !isLoading && (if(currentDestination==AppDestination.CUSTOMERS) !customerBusy else !operationsBusy)
                        ) {

                            Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },

                actions = {
                    if (showBottomBar && currentDestination != AppDestination.NOTIFICATIONS) IconButton(onClick = { navController.navigate(AppDestination.NOTIFICATIONS.route) { launchSingleTop = true } }, enabled = !operationsBusy && !isLoading) {
                        BadgedBox(badge = { ProfileRules.badgeLabel(unreadCount)?.let { Badge { Text(it) } } }) {
                            Icon(AppDestination.NOTIFICATIONS.icon, contentDescription = unreadCount?.let { "Notifications, $it unread" } ?: "Notifications")
                        }
                    }
                    if (currentDestination == AppDestination.DASHBOARD && showBottomBar) {
                        IconButton(onClick = { navController.navigate(AppDestination.PROFILE.route) { launchSingleTop = true } }, enabled = !operationsBusy && !isLoading) {
                            Icon(AppDestination.PROFILE.icon, contentDescription = "Profile")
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

            if (showBottomBar) NavigationBar(
                containerColor =
                    MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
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

                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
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

                        CompositionLocalProvider(LocalDetailState provides detailStates.getValue(destination), LocalDetailBack provides detailBackStates.getValue(destination), LocalIdResolver provides idResolver) {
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

                                    CourierOrdersScreen(session.userId, true, home = true) { operationsBusy = it }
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

                            AppDestination.MANAGERS -> if(session.role==UserRole.MANAGER) com.example.orderflow.ui.manager.staff.StaffScreen(session.userId) { operationsBusy=it } else NavigationPlaceholder(destination,session)
                            AppDestination.CUSTOMERS -> if(session.role == UserRole.MANAGER) com.example.orderflow.ui.manager.business.CustomersScreen(session.userId, customerBackRequest, onExit = { navController.popBackStack() }) { customerBusy = it; operationsBusy = it } else NavigationPlaceholder(destination,session)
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
                                navController.navigate(AppDestination.DASHBOARD.route) { popUpTo(navController.graph.findStartDestination().id); launchSingleTop = true }
                            }) else null)

                            AppDestination.CSV_TRANSFER -> if(session.role == UserRole.MANAGER) com.example.orderflow.ui.manager.business.CsvScreen(session.userId) { operationsBusy = it } else NavigationPlaceholder(destination,session)
                            AppDestination.PROFILE -> ProfileScreen(session, onLogout) { operationsBusy = it }

                            AppDestination.MORE -> {

                                MoreScreen(
                                    session = session,
                                    destinations =
                                        moreDestinations.filter { it != AppDestination.MANAGERS || canManageStaff },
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

        val appearance = LocalAppearance.current
        OrderFlowCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconTile(AppDestination.PROFILE.icon)
                Column(Modifier.weight(1f)) {
                    Text("Account", style = MaterialTheme.typography.titleLarge)
                    Text(session.role.name.lowercase().replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Text("Workspace", style = MaterialTheme.typography.titleLarge)
        OrderFlowCard {
            destinations.forEachIndexed { index, destination ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Surface(onClick = { onNavigate(destination) }, enabled = !isLoading, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconTile(destination.icon)
                        Text(destination.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Icon(Icons.Default.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Text("Appearance", style = MaterialTheme.typography.titleLarge)
        OrderFlowCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Dark theme", style = MaterialTheme.typography.titleMedium)
                    Text(if (appearance.dark) "Dark mode" else "Light mode", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = appearance.dark, onCheckedChange = appearance.onDarkChange, enabled = !isLoading)
            }
        }
        OutlinedButton(onClick = onLogout, enabled = !isLoading, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
            Text("Logout")
        }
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
