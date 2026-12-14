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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

internal class NotificationsModel(private val repo: NotificationsRepository,private val owner: String): ViewModel() {
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var rows by mutableStateOf<List<InAppNotification>>(emptyList()); private set
    var unread by mutableStateOf(false); private set
    var offset by mutableIntStateOf(0); private set
    var loaded by mutableStateOf(false); private set
    private fun run(block: suspend ()->Unit) { if(busy)return; busy=true;error=null;viewModelScope.launch { try { block() } finally { busy=false } } }
    private suspend fun fetch() {
        loaded=false;rows=emptyList()
        when(val r=repo.list(owner,unread,offset)) { is ApiResult.Success -> { rows=r.data;loaded=true };is ApiResult.Failure -> error=r.message }
    }
    fun load(onlyUnread:Boolean=unread,page:Int=offset) { if(busy)return;unread=onlyUnread;offset=page.coerceAtLeast(0);run { fetch() } }
    fun read(id:String?) = run {
        val result=if(id==null) repo.readAll() else repo.read(id)
        when(result) { is ApiResult.Success -> {offset=0;fetch()};is ApiResult.Failure -> error=result.message }
    }
}
@Composable
fun NotificationsScreen(owner:String,onOrder: ((String)->Unit)? = null) {
    val app=LocalContext.current.applicationContext as OrderFlowApplication
    val factory=remember(app,owner) { OperationsFactory(NotificationsModel::class.java) { NotificationsModel(app.container.notificationsRepository,owner) } }
    val vm: NotificationsModel=viewModel(key="notifications-$owner",factory=factory)
    LaunchedEffect(vm) {vm.load()}
    OperationsColumn {
        Text("Notifications",style=MaterialTheme.typography.headlineSmall)
        OperationFeedback(vm.busy,vm.error,null)
        FilterRow(listOf(false,true),vm.unread,!vm.busy,{if(it)"Unread" else "All notifications"}){vm.load(it,0)}
        OrderFlowSecondaryButton("Refresh notifications",{vm.load()},enabled=!vm.busy)
        OrderFlowSecondaryButton("Mark all as read",{vm.read(null)},enabled=!vm.busy)
        if(vm.loaded && vm.rows.isEmpty()) OrderFlowEmptyState("No notifications","No matching notifications on this page.")
        vm.rows.forEach { n -> OrderFlowCard {
            Text(if(n.read)n.title else "● ${n.title}",style=MaterialTheme.typography.titleMedium)
            Text(n.message);Text(dateLabel(n.createdAt))
            if(!n.read) OrderFlowSecondaryButton("Mark as read",{vm.read(n.id)},enabled=!vm.busy)
            if(n.orderId!=null && onOrder!=null) OrderFlowSecondaryButton("Open order",{onOrder(n.orderId)},enabled=!vm.busy)
        } }
        PageButtons(vm.offset,vm.rows.size==50,vm.busy){vm.load(page=it)}
    }
}
