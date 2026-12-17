package com.example.orderflow.ui.manager.staff

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.activity.compose.BackHandler
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.data.remote.api.*
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.manager.operations.*
import com.example.orderflow.utils.DisplayDateTime
import kotlinx.coroutines.launch

@Composable fun StaffScreen(ownerId:String,onBusyChanged:(Boolean)->Unit){
    val context=LocalContext.current
    val repository=(context.applicationContext as OrderFlowApplication).container.staffRepository
    val scope=rememberCoroutineScope()
    var rows by remember(ownerId){mutableStateOf(emptyList<StaffAccount>())}
    var loaded by remember(ownerId){mutableStateOf(false)}
    var allowed by remember(ownerId){mutableStateOf(false)}
    var busy by remember(ownerId){mutableStateOf(false)}
    var error by remember(ownerId){mutableStateOf<String?>(null)}
    var message by remember(ownerId){mutableStateOf<String?>(null)}
    var editor by remember(ownerId){mutableStateOf(false)}
    var editing by remember(ownerId){mutableStateOf<StaffAccount?>(null)}
    var confirm by remember(ownerId){mutableStateOf<Pair<StaffAccount,String>?>(null)}
    var credentials by remember(ownerId){mutableStateOf<StaffResult?>(null)}
    SideEffect{onBusyChanged(busy||credentials!=null)}
    DisposableEffect(ownerId){onDispose{onBusyChanged(false)}}
    BackHandler(busy||credentials!=null){}
    suspend fun refresh(){when(val r=repository.list()){is ApiResult.Success->{loaded=true;allowed=r.data.canManage;rows=r.data.accounts};is ApiResult.Failure->{error=r.message;loaded=false;rows=emptyList()}}}
    fun run(block:suspend ()->Unit){if(busy)return;busy=true;error=null;message=null;scope.launch{try{block()}finally{busy=false}}}
    fun result(r:ApiResult<StaffResult>){when(r){is ApiResult.Success->{credentials=r.data.takeIf{it.temporaryPassword!=null};message="Manager account updated";editor=false};is ApiResult.Failure->error=r.message+if(r.statusCode==null|| (r.statusCode?:0)>=500)". Outcome unknown; refresh before retrying." else ""}}
    LaunchedEffect(ownerId){run{refresh()}}
    OperationsColumn{
        OperationFeedback(busy,error,message)
        if(loaded&&!allowed)Text("Only the owner can manage manager accounts.")
        if(allowed){
            Text("Owner and staff share the same business data. Only the owner can manage these accounts.")
            OrderFlowPrimaryButton("Create manager",{editing=null;editor=true},enabled=!busy)
            OrderFlowSecondaryButton("Refresh managers",{run{refresh()}},enabled=!busy)
            rows.forEach{row->OrderFlowCard{
                Text("${row.firstName} ${row.lastName}",style=MaterialTheme.typography.titleMedium)
                Text(row.displayId + if(row.owner)" · Owner" else " · Staff manager")
                OrderStatusChip(row.status);Text("Phone: ${row.phoneNumber}");Text("Access code: ${row.accessCode}");Text("Last login: ${DisplayDateTime.dateTimeText(row.lastLoginAt, missing = "Not yet signed in")}")
                if(row.mustChangePassword)Text("Temporary password change required")
                if(!row.owner){
                    if(row.status!="ARCHIVED"){
                        OrderFlowSecondaryButton("Edit manager",{editing=row;editor=true},enabled=!busy)
                        OrderFlowSecondaryButton("Reset password",{confirm=row to "RESET_PASSWORD"},enabled=!busy)
                        OrderFlowSecondaryButton(if(row.status=="ACTIVE")"Suspend" else "Unsuspend",{confirm=row to if(row.status=="ACTIVE")"SUSPEND" else "UNSUSPEND"},enabled=!busy)
                        OrderFlowSecondaryButton("Archive",{confirm=row to "ARCHIVE"},enabled=!busy)
                    }else OrderFlowSecondaryButton("Restore",{confirm=row to "RESTORE"},enabled=!busy)
                }
            }}
        }else if(!busy)OrderFlowSecondaryButton("Refresh",{run{refresh()}},enabled=true)
    }
    if(editor){
        val row=editing
        var first by remember(row){mutableStateOf(row?.firstName.orEmpty())};var last by remember(row){mutableStateOf(row?.lastName.orEmpty())};var phone by remember(row){mutableStateOf(row?.phoneNumber.orEmpty())};var code by remember(row){mutableStateOf(row?.accessCode.orEmpty())}
        val valid=first.trim().length in 1..100 && last.trim().length in 1..100 && phone.trim().length in 1..30 && (code.isBlank()||code.trim().matches(Regex("[A-Za-z0-9_-]{8,50}")))
        AlertDialog(onDismissRequest={if(!busy)editor=false},title={Text(if(row==null)"Create manager" else "Edit manager")},text={Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            OperationFeedback(busy,error,null)
            OrderFlowTextField(first,{first=it},"First name",enabled=!busy);OrderFlowTextField(last,{last=it},"Last name",enabled=!busy);OrderFlowTextField(phone,{phone=it},"Phone",enabled=!busy);OrderFlowTextField(code,{code=it},if(row==null)"Access code (optional)" else "Access code",enabled=!busy)
            if(row==null)Text("A secure temporary password is generated on the server.")
        }},dismissButton={TextButton(onClick={editor=false},enabled=!busy){Text("Cancel")}},confirmButton={TextButton(enabled=valid&&!busy,onClick={run{val r=repository.save(row?.id,StaffInput(first,last,phone,code.trim().takeIf{it.isNotEmpty()}));result(r);if(r is ApiResult.Success)refresh()}}){Text("Save")}})
    }
    confirm?.let{(row,action)->ConfirmOperation("${action.replace('_',' ').lowercase().replaceFirstChar{it.uppercase()}}?","${row.displayId}: this changes the account and invalidates existing sessions.",{confirm=null}){confirm=null;run{val r=repository.action(row.id,action);result(r);if(r is ApiResult.Success)refresh()}}}
    credentials?.let{r->AlertDialog(onDismissRequest={},properties=DialogProperties(securePolicy=SecureFlagPolicy.SecureOn),title={Text("Save temporary credentials")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("This password is shown once. The manager must change it at first sign-in.")
        Text("Access code: ${r.account.accessCode}");Text("Temporary password: ${r.temporaryPassword}")
        Text("Copy or record the credentials securely before closing.")
        TextButton(onClick={val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager;val clip=ClipData.newPlainText("Temporary manager credentials","${r.account.accessCode}\n${r.temporaryPassword}");if(android.os.Build.VERSION.SDK_INT>=24)clip.description.extras=android.os.PersistableBundle().apply{putBoolean("android.content.extra.IS_SENSITIVE",true)};clipboard.setPrimaryClip(clip)}){Text("Copy credentials")}
    }},confirmButton={TextButton(onClick={credentials=null},enabled=!busy){Text("I saved the credentials")}})}
}
