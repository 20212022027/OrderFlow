package com.example.orderflow.ui.notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.orderflow.ui.navigation.AppDestination
import androidx.compose.ui.platform.LocalContext
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.data.repository.InAppNotification
import com.example.orderflow.data.repository.NotificationsRepository
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.manager.operations.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import com.example.orderflow.domain.model.ProfileRules

// A successful read updates only the current page, without changing its offset or order.
internal fun markReadOnPage(rows: List<InAppNotification>, id: String?, onlyUnread: Boolean): List<InAppNotification> =
    rows.map { row ->
        if ((id == null || row.id == id) && !row.read) row.copy(read = true) else row
    }.let { page -> if (onlyUnread) page.filterNot { it.read } else page }

internal class NotificationsModel(private val repo: NotificationsRepository,private val owner: String): ViewModel() {
    var busy by mutableStateOf(false); private set
    var reading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var rows by mutableStateOf<List<InAppNotification>>(emptyList()); private set
    var unread by mutableStateOf(false); private set
    var offset by mutableIntStateOf(0); private set
    var loaded by mutableStateOf(false); private set
    var readRevision by mutableIntStateOf(0); private set
    private var pollJob:Job?=null
    private fun run(block: suspend ()->Unit) { if(busy)return; pollJob?.cancel(); busy=true;error=null;viewModelScope.launch { try { block() } finally { busy=false } } }
    private suspend fun fetch(preserve: Boolean = false) {
        if (!preserve) { loaded=false; rows=emptyList() }
        when(val r=repo.list(owner,unread,offset)) {
            is ApiResult.Success -> { rows=r.data;loaded=true }
            is ApiResult.Failure -> { if(!preserve||r.statusCode in setOf(401,403)) error=r.message; if (r.statusCode in setOf(401,403)) { rows=emptyList(); loaded=false } }
        }
    }
    fun poll() { if (!reading && ProfileRules.shouldPollPage(offset,busy)&&pollJob?.isActive!=true) pollJob=viewModelScope.launch { fetch(preserve=true) } }
    fun load(onlyUnread:Boolean=unread,page:Int=offset) { if(busy || reading)return;unread=onlyUnread;offset=page.coerceAtLeast(0);run { fetch() } }
    fun read(id: String?, afterRead: () -> Unit = {}) {
        if (busy || reading) return
        val previousPoll = pollJob
        previousPoll?.cancel()
        reading = true
        viewModelScope.launch {
            try {
                // Wait for the cancelled poll before changing local read state.
                previousPoll?.join()
                val result = if (id == null) repo.readAll() else repo.read(id)
                when (result) {
                    is ApiResult.Success -> {
                        rows = markReadOnPage(rows, id, unread)
                        readRevision++
                        afterRead()
                    }
                    is ApiResult.Failure -> error = result.message
                }
            } finally { reading = false }
        }
    }
}
@Composable
fun NotificationsScreen(owner:String,onOrder: ((String)->Unit)? = null, unreadCount: Long? = null, onReadChanged: () -> Unit = {}, onAvailable: (() -> Unit)? = null) {
    val app=LocalContext.current.applicationContext as OrderFlowApplication
    val factory=remember(app,owner) { OperationsFactory(NotificationsModel::class.java) { NotificationsModel(app.container.notificationsRepository,owner) } }
    val vm: NotificationsModel=viewModel(key="notifications-$owner",factory=factory)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnReadChanged by rememberUpdatedState(onReadChanged)
    LaunchedEffect(vm) { if (!vm.loaded) vm.load() }
    LaunchedEffect(vm, vm.readRevision) { currentOnReadChanged() }
    LaunchedEffect(vm, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { delay(5_000); vm.poll() }
        }
    }
    val actionBusy = vm.busy || vm.reading
    OperationsColumn {
        Text("Notifications",style=MaterialTheme.typography.headlineSmall)
        Text("Unread: ${unreadCount?.toString() ?: "—"}")
        Text(if (vm.offset == 0) "Automatically refreshed while this page is open." else "Older pages refresh manually.", style=MaterialTheme.typography.bodySmall)
        OperationFeedback(vm.busy,vm.error,null)
        FilterRow(listOf(false,true),vm.unread,!actionBusy,{if(it)"Unread" else "All notifications"}){vm.load(it,0)}
        OrderFlowSecondaryButton("Refresh notifications",{vm.load()},enabled=!actionBusy)
        // Keep the control in place even after the final unread item is read.
        OrderFlowSecondaryButton("Mark all as read", { vm.read(null) }, enabled = !actionBusy && (unreadCount != 0L || vm.rows.any { !it.read }))
        if(vm.loaded && vm.rows.isEmpty()) OrderFlowEmptyState("No notifications","No matching notifications on this page.")
        vm.rows.forEach { n -> key(n.id) { OrderFlowCard(modifier = Modifier.fillMaxWidth().clickable(enabled = !actionBusy && !n.read) { vm.read(n.id) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconTile(AppDestination.NOTIFICATIONS.icon, tint = if(n.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text(n.title, style = MaterialTheme.typography.titleMedium)
                    Text(dateLabel(n.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.width(56.dp), contentAlignment = Alignment.CenterEnd) {
                    Surface(shape = MaterialTheme.shapes.extraLarge,
                        color = if (n.read) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (n.read) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer) {
                        Text(if (n.read) "Read" else "New", Modifier.padding(horizontal = 8.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            Text(n.message)
            Text(readableId(n.id), style=MaterialTheme.typography.labelSmall)
            // Do not remove a button from the card when the read state changes.
            OrderFlowSecondaryButton(if (n.read) "Read" else "Mark as read", { vm.read(n.id) }, enabled = !actionBusy && !n.read)
            if(n.type in setOf("NEW_ORDER","ORDER_UPDATED") && onAvailable != null) OrderFlowSecondaryButton("Available orders", { if (n.read) onAvailable() else vm.read(n.id) { onAvailable() } }, enabled=!actionBusy)
            else if(n.orderId!=null && onOrder!=null) OrderFlowSecondaryButton("Open order", { if (n.read) onOrder(n.orderId) else vm.read(n.id) { onOrder(n.orderId) } }, enabled=!actionBusy)
        } } }
        PageButtons(vm.offset,vm.rows.size==50,actionBusy){vm.load(page=it)}
    }
}
