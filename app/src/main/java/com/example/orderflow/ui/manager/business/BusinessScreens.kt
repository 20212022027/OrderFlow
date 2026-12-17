package com.example.orderflow.ui.manager.business

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import com.example.orderflow.ui.navigation.AppDestination
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.data.remote.api.*
import com.example.orderflow.data.repository.BusinessRepository
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.manager.operations.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import com.example.orderflow.utils.DisplayDateTime
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

@Composable private fun repository():BusinessRepository = (LocalContext.current.applicationContext as OrderFlowApplication).container.businessRepository
private fun failure(result:ApiResult.Failure,write:Boolean=false):String = if(result.statusCode==409) "Duplicate customer or conflicting change. Refresh and review." else result.message + if(write && (result.statusCode==null || (result.statusCode ?: 0)>=500)) ". Outcome may be unknown; refresh before retrying." else ""

@Composable private fun CustomerEditor(initial:CustomerRecord?,busy:Boolean,error:String?,onClose:()->Unit,onSave:(CustomerInput)->Unit) {
    var name by remember(initial){mutableStateOf(initial?.fullName.orEmpty())}
    var phone by remember(initial){mutableStateOf(initial?.phone.orEmpty())}
    var address by remember(initial){mutableStateOf(initial?.address.orEmpty())}
    var notes by remember(initial){mutableStateOf(initial?.notes.orEmpty())}
    val input=customerInput(name,phone,address,notes)
    AlertDialog(onDismissRequest={if(!busy)onClose()},title={Text(if(initial==null)"New customer" else "Edit customer")},text={
        Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            OperationFeedback(busy,error,null)
            OrderFlowTextField(name,{name=it},"Full name",enabled=!busy)
            OrderFlowTextField(phone,{phone=it},"Phone",enabled=!busy)
            OrderFlowTextField(address,{address=it},"Delivery address",enabled=!busy,singleLine=false)
            OrderFlowTextField(notes,{notes=it},"Notes (optional)",enabled=!busy,singleLine=false)
        }
    },dismissButton={TextButton(onClick=onClose,enabled=!busy){Text("Cancel")}},confirmButton={TextButton(onClick={input?.let(onSave)},enabled=!busy&&input!=null){Text("Save")}})
}
@Composable private fun CustomerCard(row:CustomerRecord,onClick:()->Unit,enabled:Boolean,button:String="Details") {
    OrderFlowCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconTile(AppDestination.CUSTOMERS.icon)
            Column(Modifier.weight(1f)) { Text(row.fullName,style=MaterialTheme.typography.titleMedium);Text(row.phone,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Text(readableId(row.id),style=MaterialTheme.typography.labelSmall);Text(row.address, color=MaterialTheme.colorScheme.onSurfaceVariant);OrderStatusChip(if(row.active)"ACTIVE" else "ARCHIVED")
        OrderFlowSecondaryButton(button,onClick,enabled=enabled)
    }
}
@Composable fun CustomersScreen(userId:String,backRequest:Int=0,onExit:()->Unit={},onBusyChanged:(Boolean)->Unit={}) {
    val repo=repository();val scope=rememberCoroutineScope()
    var rows by remember(userId){mutableStateOf(emptyList<CustomerRecord>())}
    var selected by remember(userId){mutableStateOf<CustomerRecord?>(null)}
    var history by remember(userId){mutableStateOf<CustomerHistory?>(null)}
    var query by remember(userId){mutableStateOf("")};var state by remember(userId){mutableStateOf("ACTIVE")}
    var offset by remember(userId){mutableIntStateOf(0)};var historyOffset by remember(userId){mutableIntStateOf(0)}
    var busy by remember(userId){mutableStateOf(false)};var loaded by remember(userId){mutableStateOf(false)}
    var error by remember(userId){mutableStateOf<String?>(null)};var message by remember(userId){mutableStateOf<String?>(null)}
    var editor by remember(userId){mutableStateOf(false)};var editing by remember(userId){mutableStateOf<CustomerRecord?>(null)}
    var confirmStatus by remember(userId){mutableStateOf(false)}
    com.example.orderflow.ui.navigation.ReportDetail(selected!=null)
    SideEffect{onBusyChanged(busy)};DisposableEffect(userId){onDispose{onBusyChanged(false)}}
    var pollJob by remember(userId){mutableStateOf<Job?>(null)}
    var historyJob by remember(userId){mutableStateOf<Job?>(null)}
    fun run(block:suspend ()->Unit){if(busy)return;pollJob?.cancel();historyJob?.cancel();busy=true;error=null;message=null;scope.launch{try{block()}finally{busy=false}}}
    suspend fun load(page:Int,preserve:Boolean=false){offset=page;if(!preserve){rows=emptyList();loaded=false};when(val result=repo.customers(query,state,page)){is ApiResult.Success->{rows=result.data;loaded=true};is ApiResult.Failure->error=failure(result)}}
    suspend fun loadHistory(row:CustomerRecord,page:Int){historyOffset=page;history=null;when(val result=repo.history(row.id,page)){is ApiResult.Success->history=result.data;is ApiResult.Failure->error=failure(result)}}
    LaunchedEffect(userId){run{load(0)}}
    fun pollCustomers(){
        if(busy||pollJob?.isActive==true||selected!=null)return
        val page=offset;val q=query;val filter=state
        pollJob=scope.launch{
            when(val r=repo.customers(q,filter,page)){
                is ApiResult.Success->if(selected==null&&q==query&&filter==state&&page==offset){rows=r.data;loaded=true}
                is ApiResult.Failure->if(r.statusCode in setOf(401,403)){rows=emptyList();loaded=false;error=failure(r)}
            }
        }
    }
    fun openCustomer(row:CustomerRecord){
        pollJob?.cancel();historyJob?.cancel();selected=row;history=null;error=null
        historyJob=scope.launch{loadHistory(row,0)}
    }
    fun backToCustomers(){if(!busy){historyJob?.cancel();selected=null;history=null;error=null;message=null;pollCustomers()}}
    var handledBack by remember(userId){mutableIntStateOf(backRequest)}
    LaunchedEffect(backRequest){if(handledBack!=backRequest){handledBack=backRequest;if(!busy){if(selected!=null)backToCustomers() else onExit()}}}
    androidx.activity.compose.BackHandler(enabled=selected!=null || busy){backToCustomers()}
    ForegroundRefresh(15_000, selected==null && !editor && !confirmStatus && offset==0, ::pollCustomers)
    key(selected?.id) { OperationsColumn {
        OperationFeedback(busy,error,message)
        val row=selected
        if(row==null){
            OrderFlowPrimaryButton("+ Create customer",{editing=null;error=null;editor=true},enabled=!busy)
            OrderFlowTextField(query,{query=it},"Search name or phone",enabled=!busy)
            FilterRow(listOf("ACTIVE","ARCHIVED","ALL"),state,!busy,{it}){state=it;run{load(0)}}
            OrderFlowSecondaryButton("Search / Refresh",{run{load(0)}},enabled=!busy)
            if(loaded&&rows.isEmpty())Text("No customers found")
            rows.forEach{item->CustomerCard(item,{openCustomer(item)},!busy)}
            PageButtons(offset,rows.size==50,busy){run{load(it)}}
        }else{

            OrderFlowCard{Text(row.fullName,style=MaterialTheme.typography.titleLarge);Text(row.phone);Text(row.address);Text("Notes: "+row.notes.ifBlank{"—"});OrderStatusChip(if(row.active)"ACTIVE" else "ARCHIVED");Text("Created: "+DisplayDateTime.dateTimeText(row.createdAt));Text("Updated: "+DisplayDateTime.dateTimeText(row.updatedAt))
                if(row.active)OrderFlowPrimaryButton("Edit customer",{editing=row;error=null;editor=true},enabled=!busy)
                OrderFlowSecondaryButton(if(row.active)"Archive customer" else "Restore customer",{confirmStatus=true},enabled=!busy)
            }
            OrderFlowSecondaryButton("Refresh history",{run{loadHistory(row,0)}},enabled=!busy)
            history?.let{h->
                OrderFlowCard{Text("Customer totals",style=MaterialTheme.typography.titleLarge);Text("Orders: ${h.count}");Text("Order value: ${money(h.total)}");Text("Payments: ${money(h.paid)}");Text("Outstanding: ${money(h.outstanding)}");Text("Financial totals exclude cancelled orders.")}
                if(h.orders.isEmpty())Text("No linked orders")
                h.orders.forEach{o->OrderFlowCard{Text(o.number);OrderStatusChip(o.status);Text(DisplayDateTime.dateTimeText(o.date));Text("Total: ${money(o.total)} | Paid: ${money(o.paid)}");Text("Outstanding: ${money(o.outstanding)}")}}
                PageButtons(historyOffset,h.orders.size==50,busy){run{loadHistory(row,it)}}
            }
        }
    } }
    if(editor)CustomerEditor(editing,busy,error,{editor=false;error=null}){input->run{when(val result=repo.save(editing?.id,input)){
        is ApiResult.Success->{editor=false;selected=result.data;loadHistory(result.data,0);message="Customer saved"}
        is ApiResult.Failure->error=failure(result,true)
    }}}
    if(confirmStatus)selected?.let{row->ConfirmOperation(if(row.active)"Archive customer?" else "Restore customer?","Existing order snapshots are preserved.",{confirmStatus=false}){confirmStatus=false;run{when(val result=repo.status(row.id,!row.active)){is ApiResult.Success->{selected=result.data;loadHistory(result.data,0);message="Customer status updated"};is ApiResult.Failure->error=failure(result,true)}}}}
}

@Composable fun CustomerPicker(selectedId:String?,enabled:Boolean,onClear:()->Unit,onSelect:(CustomerRecord)->Unit) {
    val repo=repository();val scope=rememberCoroutineScope()
    var open by remember{mutableStateOf(false)};var editor by remember{mutableStateOf(false)};var busy by remember{mutableStateOf(false)}
    var query by remember{mutableStateOf("")};var rows by remember{mutableStateOf(emptyList<CustomerRecord>())};var offset by remember{mutableIntStateOf(0)}
    var error by remember{mutableStateOf<String?>(null)}
    fun load(page:Int){if(busy)return;busy=true;error=null;rows=emptyList();offset=page;scope.launch{try{when(val r=repo.customers(query,"ACTIVE",page)){is ApiResult.Success->rows=r.data;is ApiResult.Failure->error=failure(r)}}finally{busy=false}}}
    Text(if(selectedId==null)"Customer: manual entry" else "Customer linked. Order-specific address may be changed.")
    OrderFlowSecondaryButton("Select existing customer",{open=true;load(0)},enabled=enabled&&!busy)
    if(selectedId!=null)OrderFlowSecondaryButton("Clear customer link",onClear,enabled=enabled&&!busy)
    if(open&&!editor)AlertDialog(onDismissRequest={if(!busy)open=false},title={Text("Select customer")},text={Column(Modifier.heightIn(max=480.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
        OperationFeedback(busy,error,null);OrderFlowTextField(query,{query=it},"Name or phone",enabled=!busy);OrderFlowSecondaryButton("Search",{load(0)},enabled=!busy)
        OrderFlowPrimaryButton("+ New customer",{editor=true;error=null},enabled=!busy)
        if(!busy&&rows.isEmpty())Text("No matching customers")
        rows.forEach{row->CustomerCard(row,{onSelect(row);open=false},!busy,"Select")};PageButtons(offset,rows.size==50,busy){load(it)}
    }},confirmButton={TextButton(onClick={open=false},enabled=!busy){Text("Close")}})
    if(editor)CustomerEditor(null,busy,error,{editor=false;error=null}){input->if(!busy){busy=true;error=null;scope.launch{try{when(val r=repo.save(null,input)){is ApiResult.Success->{onSelect(r.data);editor=false;open=false};is ApiResult.Failure->error=failure(r,true)}}finally{busy=false}}}}
}

@Composable fun ReportsScreen(userId:String,isAnalytics:Boolean){
    val repo=repository();val scope=rememberCoroutineScope();val today=LocalDate.now(ZoneOffset.UTC)
    var from by remember(userId,isAnalytics){mutableStateOf(today.minusDays(29).toString())};var to by remember(userId,isAnalytics){mutableStateOf(today.toString())}
    var type by remember(userId){mutableStateOf("ALL")};var courier by remember(userId){mutableStateOf("")};var offset by remember(userId){mutableIntStateOf(0)}
    var busy by remember(userId){mutableStateOf(false)};var error by remember(userId){mutableStateOf<String?>(null)}
    var analytics by remember(userId){mutableStateOf<Analytics?>(null)};var events by remember(userId){mutableStateOf(emptyList<AuditEvent>())};var loaded by remember(userId){mutableStateOf(false)}
    var rank by remember(userId){mutableStateOf("VALUE")};var selectedRange by remember(userId){mutableStateOf("")}
    var selectedType by remember(userId,isAnalytics){mutableStateOf("ALL")};var selectedCourier by remember(userId,isAnalytics){mutableStateOf("")}
    var advancedFilters by remember(userId,isAnalytics){mutableStateOf(false)}
    var pollJob by remember(userId,isAnalytics){mutableStateOf<Job?>(null)}
    fun load(page:Int=0,preserve:Boolean=false){if(busy|| (preserve&&pollJob?.isActive==true))return;if(!preserve){pollJob?.cancel();error=null};val range=reportRange(from,to,ZoneOffset.UTC);if(range==null){error="Use valid dates YYYY-MM-DD, up to 366 days";return};val courierId=courier.trim().takeIf{it.isNotBlank()};if(!isAnalytics&&courierId!=null&&!courierId.matches(Regex("CUR-[0-9]{4,}",RegexOption.IGNORE_CASE)) && runCatching{UUID.fromString(courierId)}.isFailure){error="Enter a valid courier ID";return}
        if(!preserve){busy=true;loaded=false;analytics=null;events=emptyList()};offset=page;selectedRange="$from through $to (UTC)";selectedType=type;selectedCourier=courierId.orEmpty();val job=scope.launch{try{
            if(isAnalytics){when(val r=repo.analytics(range.first,range.second)){is ApiResult.Success->{analytics=r.data;loaded=true};is ApiResult.Failure->if(!preserve||r.statusCode in setOf(401,403)){error=failure(r);if(r.statusCode in setOf(401,403))analytics=null}}}
            else{when(val r=repo.audit(range.first,range.second,type,courierId,page)){is ApiResult.Success->{events=r.data;loaded=true};is ApiResult.Failure->if(!preserve||r.statusCode in setOf(401,403)){error=failure(r);if(r.statusCode in setOf(401,403))events=emptyList()}}}
        }finally{if(!preserve)busy=false}}
        if(preserve)pollJob=job
    }
    LaunchedEffect(userId,isAnalytics){load()}
    ForegroundRefresh(if(isAnalytics)15_000 else 10_000, offset==0 && courier.isBlank() && selectedRange=="$from through $to (UTC)" && selectedType==type && selectedCourier==courier.trim()) { if(!busy)load(0,true) }
    OperationsColumn {
        OperationFeedback(busy,error,null)
        OrderFlowCard {
            FinanceHeading("Reporting period", subtitle = if (loaded) selectedRange else "$from through $to (UTC)")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(1 to "Today", 7 to "7 days", 30 to "30 days").forEach { (days, label) ->
                    val start = today.minusDays(days.toLong() - 1).toString()
                    FilterChip(selected = from == start && to == today.toString(), enabled = !busy,
                        onClick = { from = start; to = today.toString(); load() }, label = { Text(label) })
                }
            }
            if (!isAnalytics) {
                FilterRow(listOf("ALL", "PAYMENT", "EARNING", "WITHDRAWAL", "PAYMENT_ISSUE"), type, !busy, { auditCategory(it) }) { type = it; load() }
                if (loaded && selectedCourier.isNotBlank()) FinanceCaption("Courier: $selectedCourier")
                if (loaded && selectedType != type) FinanceCaption("Showing: ${auditCategory(selectedType)}")
            }
            TextButton(onClick = { advancedFilters = !advancedFilters }, enabled = !busy) {
                Text(if (advancedFilters) "Hide custom filters" else "Custom filters")
            }
            if (advancedFilters) {
                OrderFlowTextField(from, { from = it }, "From (YYYY-MM-DD)", enabled = !busy)
                OrderFlowTextField(to, { to = it }, "Through (YYYY-MM-DD)", enabled = !busy)
                if (!isAnalytics) OrderFlowTextField(courier, { courier = it }, "Courier ID (e.g. CUR-0001)", enabled = !busy)
                OrderFlowPrimaryButton("Apply filters", { load() }, enabled = !busy)
            }
            OrderFlowSecondaryButton("Refresh report", {
                val sameFilters = selectedRange == "$from through $to (UTC)" && selectedType == type && selectedCourier == courier.trim()
                load(if (sameFilters) offset else 0)
            }, enabled = !busy)
        }
        if (isAnalytics) {
            analytics?.let { AnalyticsCards(it, rank) { rank = it } }
        } else {
            if (loaded && events.isEmpty()) OrderFlowEmptyState("No financial events", "No matching operations in this period.")
            FinancialHistoryCards(events)
            PageButtons(offset, events.size == 50, busy) { load(it) }
        }
    }
}
