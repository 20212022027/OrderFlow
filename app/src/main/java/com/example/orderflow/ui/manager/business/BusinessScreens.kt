package com.example.orderflow.ui.manager.business

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.data.remote.api.*
import com.example.orderflow.data.repository.BusinessRepository
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.manager.operations.*
import kotlinx.coroutines.launch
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
        Text(row.fullName,style=MaterialTheme.typography.titleMedium)
        Text(row.phone);Text(row.address);Text(if(row.active)"ACTIVE" else "ARCHIVED")
        OrderFlowSecondaryButton(button,onClick,enabled=enabled)
    }
}
@Composable fun CustomersScreen(userId:String,onBusyChanged:(Boolean)->Unit={}) {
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
    SideEffect{onBusyChanged(busy)};DisposableEffect(userId){onDispose{onBusyChanged(false)}}
    fun run(block:suspend ()->Unit){if(busy)return;busy=true;error=null;message=null;scope.launch{try{block()}finally{busy=false}}}
    suspend fun load(page:Int){offset=page;rows=emptyList();loaded=false;when(val result=repo.customers(query,state,page)){is ApiResult.Success->{rows=result.data;loaded=true};is ApiResult.Failure->error=failure(result)}}
    suspend fun loadHistory(row:CustomerRecord,page:Int){historyOffset=page;history=null;when(val result=repo.history(row.id,page)){is ApiResult.Success->history=result.data;is ApiResult.Failure->error=failure(result)}}
    LaunchedEffect(userId){run{load(0)}}
    androidx.activity.compose.BackHandler(enabled=selected!=null || busy){if(!busy){selected=null;history=null;run{load(0)}}}
    OperationsColumn {
        OperationFeedback(busy,error,message)
        val row=selected
        if(row==null){
            OrderFlowPrimaryButton("+ Create customer",{editing=null;error=null;editor=true},enabled=!busy)
            OrderFlowTextField(query,{query=it},"Search name or phone",enabled=!busy)
            FilterRow(listOf("ACTIVE","ARCHIVED","ALL"),state,!busy,{it}){state=it;run{load(0)}}
            OrderFlowSecondaryButton("Search / Refresh",{run{load(0)}},enabled=!busy)
            if(loaded&&rows.isEmpty())Text("No customers found")
            rows.forEach{item->CustomerCard(item,{selected=item;run{loadHistory(item,0)}},!busy)}
            PageButtons(offset,rows.size==50,busy){run{load(it)}}
        }else{
            OrderFlowSecondaryButton("Back to customers",{selected=null;history=null;run{load(0)}},enabled=!busy)
            OrderFlowCard{Text(row.fullName,style=MaterialTheme.typography.titleLarge);Text(row.phone);Text(row.address);Text("Notes: "+row.notes.ifBlank{"—"});Text(if(row.active)"ACTIVE" else "ARCHIVED");Text("Created: "+row.createdAt);Text("Updated: "+row.updatedAt)
                if(row.active)OrderFlowPrimaryButton("Edit customer",{editing=row;error=null;editor=true},enabled=!busy)
                OrderFlowSecondaryButton(if(row.active)"Archive customer" else "Restore customer",{confirmStatus=true},enabled=!busy)
            }
            OrderFlowSecondaryButton("Refresh history",{run{loadHistory(row,0)}},enabled=!busy)
            history?.let{h->
                OrderFlowCard{Text("Customer totals",style=MaterialTheme.typography.titleLarge);Text("Orders: ${h.count}");Text("Order value: ${money(h.total)}");Text("Payments: ${money(h.paid)}");Text("Outstanding: ${money(h.outstanding)}");Text("Financial totals exclude cancelled orders.")}
                if(h.orders.isEmpty())Text("No linked orders")
                h.orders.forEach{o->OrderFlowCard{Text(o.number);Text(o.status);Text(o.date);Text("Total: ${money(o.total)} | Paid: ${money(o.paid)}");Text("Outstanding: ${money(o.outstanding)}")}}
                PageButtons(historyOffset,h.orders.size==50,busy){run{loadHistory(row,it)}}
            }
        }
    }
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
    fun load(page:Int=0){if(busy)return;error=null;val range=reportRange(from,to,ZoneOffset.UTC);if(range==null){error="Use valid dates YYYY-MM-DD, up to 366 days";return};val courierId=courier.trim().takeIf{it.isNotBlank()};if(!isAnalytics&&courierId!=null&&runCatching{UUID.fromString(courierId)}.isFailure){error="Enter a valid courier ID";return}
        busy=true;loaded=false;offset=page;analytics=null;events=emptyList();selectedRange="$from through $to (UTC)";scope.launch{try{
            if(isAnalytics){when(val r=repo.analytics(range.first,range.second)){is ApiResult.Success->{analytics=r.data;loaded=true};is ApiResult.Failure->error=failure(r)}}
            else{when(val r=repo.audit(range.first,range.second,type,courierId,page)){is ApiResult.Success->{events=r.data;loaded=true};is ApiResult.Failure->error=failure(r)}}
        }finally{busy=false}}
    }
    LaunchedEffect(userId,isAnalytics){load()}
    OperationsColumn{
        OperationFeedback(busy,error,null)
        OrderFlowCard{
            Text("Date range (UTC)");Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                listOf(1 to "Today",7 to "7 days",30 to "30 days").forEach{(days,label)->TextButton(enabled=!busy,onClick={from=today.minusDays(days.toLong()-1).toString();to=today.toString();load()}){Text(label)}}
            }
            OrderFlowTextField(from,{from=it},"From (YYYY-MM-DD)",enabled=!busy);OrderFlowTextField(to,{to=it},"Through (YYYY-MM-DD)",enabled=!busy)
            if(!isAnalytics){FilterRow(listOf("ALL","PAYMENT","EARNING","WITHDRAWAL","PAYMENT_ISSUE"),type,!busy,{it}){type=it;load()};OrderFlowTextField(courier,{courier=it},"Courier ID (optional)",enabled=!busy)}
            OrderFlowPrimaryButton("Apply filters / Refresh",{load()},enabled=!busy)
        }
        if(loaded)Text("Showing: $selectedRange")
        if(isAnalytics)analytics?.let{a->
            val count=a.statuses.values.sum();val delivered=a.statuses["DELIVERED"]?:0L;val cancelled=a.statuses["CANCELLED"]?:0L
            OrderFlowCard{
                Text("Orders",style=MaterialTheme.typography.titleLarge);Text("Total: $count")
                listOf("AVAILABLE","ACCEPTED","ON_THE_WAY","DELIVERED","CANCELLED").forEach{s->val n=a.statuses[s]?:0L;Text("$s: $n");LinearProgressIndicator(progress={if(count==0L)0f else (n.toDouble()/count).toFloat()},modifier=Modifier.fillMaxWidth())}
                Text("Completion rate: ${if(count==0L)0 else delivered*100/count}% | Cancellation rate: ${if(count==0L)0 else cancelled*100/count}%")
            }
            OrderFlowCard{Text("Financial overview (USD)",style=MaterialTheme.typography.titleLarge);Text("Order value: ${money(a.total)}");Text("Actual payments: ${money(a.paid)}");Text("Outstanding: ${money(a.outstanding)}");Text("Cash: ${money(a.cash)} | Card: ${money(a.card)}");Text("Overpayment: ${money(a.overpaid)}");Text("Approved shortfall: ${money(a.shortfall)}");Text("Courier rewards: ${money(a.rewards)} | Earned: ${money(a.earnedRewards)}");Text("Expected manager share: ${money(a.expectedShare)}");Text("Average order value: ${money(if(count==cancelled)0L else a.total/(count-cancelled))}");Text("Based on your orders created in range, current payments and status. Cancelled orders excluded from financial totals. Expected share is not profit.")}
            OrderFlowCard{Text("Order trends",style=MaterialTheme.typography.titleLarge);if(a.trend.isEmpty())Text("No orders in range");val max=a.trend.maxOfOrNull{it.value}?.coerceAtLeast(1)?:1L;a.trend.forEach{p->Text("${p.day}: ${p.count} | ${money(p.value)}");LinearProgressIndicator(progress={(p.value.toDouble()/max).toFloat()},modifier=Modifier.fillMaxWidth())}}
            OrderFlowCard{Text("Top delivered products",style=MaterialTheme.typography.titleLarge);FilterRow(listOf("VALUE","QUANTITY"),rank,true,{it}){rank=it};val items=if(rank=="QUANTITY")a.products.sortedByDescending{it.count}else a.products;items.take(20).forEachIndexed{i,p->Text("${i+1}. ${p.name} — ${p.count} units | ${money(p.value)}")};if(items.isEmpty())Text("No delivered products")}
            OrderFlowCard{Text("Courier performance",style=MaterialTheme.typography.titleLarge);Text("Delivered orders in selected order cohort; wallet figures are current, all-time totals.");a.couriers.forEach{c->Text(c.name,style=MaterialTheme.typography.titleMedium);Text("ID: ${c.id}");Text("Completed: ${c.completed} | Cohort rewards: ${money(c.periodEarnings)}");Text("Total earned: ${money(c.totalEarnings)} | Withdrawn: ${money(c.withdrawn)}");Text("Available: ${money(c.available)} | Reserved: ${money(c.reserved)}");HorizontalDivider()}}
        }else{
            if(loaded&&events.isEmpty())Text("No financial events in range")
            events.forEach{e->OrderFlowCard{Text(e.type,style=MaterialTheme.typography.titleMedium);Text(e.date);Text(e.reference);e.amount?.let{Text(money(it))};Text(e.detail);Text("Actor: ${e.actor?:"Not recorded"} ${e.role.orEmpty()}");e.courierId?.let{Text("Courier ID: $it")};Text("Event: ${e.id}");e.actorId?.let{Text("Actor ID: $it")};e.orderId?.let{Text("Order ID: $it")};e.transactionId?.let{Text("Transaction ID: $it")};e.withdrawalId?.let{Text("Withdrawal ID: $it")}}}
            PageButtons(offset,events.size==50,busy){load(it)}
        }
    }
}
