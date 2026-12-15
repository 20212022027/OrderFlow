package com.example.orderflow.ui.notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import kotlinx.coroutines.delay
import com.example.orderflow.domain.model.ProfileRules

internal class NotificationsModel(private val repo: NotificationsRepository,private val owner: String): ViewModel() {
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var rows by mutableStateOf<List<InAppNotification>>(emptyList()); private set
    var unread by mutableStateOf(false); private set
    var offset by mutableIntStateOf(0); private set
    var loaded by mutableStateOf(false); private set
    var readRevision by mutableIntStateOf(0); private set
    private fun run(block: suspend ()->Unit) { if(busy)return; busy=true;error=null;viewModelScope.launch { try { block() } finally { busy=false } } }
    private suspend fun fetch(preserve: Boolean = false) {
        if (!preserve) { loaded=false; rows=emptyList() }
        when(val r=repo.list(owner,unread,offset)) {
            is ApiResult.Success -> { rows=r.data;loaded=true }
            is ApiResult.Failure -> { error=r.message; if (r.statusCode in setOf(401,403)) { rows=emptyList(); loaded=false } }
        }
    }
    fun poll() { if (ProfileRules.shouldPollPage(offset,busy)) run { fetch(preserve=true) } }
    fun load(onlyUnread:Boolean=unread,page:Int=offset) { if(busy)return;unread=onlyUnread;offset=page.coerceAtLeast(0);run { fetch() } }
    fun read(id:String?) = run {
        val result=if(id==null) repo.readAll() else repo.read(id)
        when(result) { is ApiResult.Success -> {readRevision++;offset=0;fetch()};is ApiResult.Failure -> error=result.message }
    }
}
@Composable
fun NotificationsScreen(owner:String,onOrder: ((String)->Unit)? = null, unreadCount: Long? = null, onReadChanged: () -> Unit = {}, onAvailable: (() -> Unit)? = null) {
    val app=LocalContext.current.applicationContext as OrderFlowApplication
    val factory=remember(app,owner) { OperationsFactory(NotificationsModel::class.java) { NotificationsModel(app.container.notificationsRepository,owner) } }
    val vm: NotificationsModel=viewModel(key="notifications-$owner",factory=factory)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnReadChanged by rememberUpdatedState(onReadChanged)
    LaunchedEffect(vm) { vm.load() }
    LaunchedEffect(vm, vm.readRevision) { currentOnReadChanged() }
    LaunchedEffect(vm, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) { delay(15_000); vm.poll() }
        }
    }
    OperationsColumn {
        Text("Notifications",style=MaterialTheme.typography.headlineSmall)
        unreadCount?.let { Text("Unread: $it") }
        Text(if (vm.offset == 0) "Automatically refreshed while this page is open." else "Older pages refresh manually.", style=MaterialTheme.typography.bodySmall)
        OperationFeedback(vm.busy,vm.error,null)
        FilterRow(listOf(false,true),vm.unread,!vm.busy,{if(it)"Unread" else "All notifications"}){vm.load(it,0)}
        OrderFlowSecondaryButton("Refresh notifications",{vm.load()},enabled=!vm.busy)
        if (unreadCount != 0L || vm.rows.any { !it.read }) OrderFlowSecondaryButton("Mark all as read",{vm.read(null)},enabled=!vm.busy)
        if(vm.loaded && vm.rows.isEmpty()) OrderFlowEmptyState("No notifications","No matching notifications on this page.")
        vm.rows.forEach { n -> OrderFlowCard {
            Text(if(n.read)n.title else "● ${n.title}",style=MaterialTheme.typography.titleMedium)
            Text(n.message);Text(dateLabel(n.createdAt))
            if(!n.read) OrderFlowSecondaryButton("Mark as read",{vm.read(n.id)},enabled=!vm.busy)
            if(n.type == "NEW_ORDER" && onAvailable != null) OrderFlowSecondaryButton("Available orders", onAvailable, enabled=!vm.busy)
            else if(n.orderId!=null && onOrder!=null) OrderFlowSecondaryButton("Open order",{onOrder(n.orderId)},enabled=!vm.busy)
        } }
        PageButtons(vm.offset,vm.rows.size==50,vm.busy){vm.load(page=it)}
    }
}
