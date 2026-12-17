package com.example.orderflow.ui.manager.business

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.manager.operations.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun CsvScreen(owner: String, onBusyChanged: (Boolean)->Unit) {
    val context = LocalContext.current
    val transfer = remember(owner) { CsvTransfer((context.applicationContext as OrderFlowApplication).container) }
    val scope = rememberCoroutineScope()
    var kind by remember(owner) { mutableStateOf(CsvKind.PRODUCTS) }
    var busy by remember(owner) { mutableStateOf(false) }
    var error by remember(owner) { mutableStateOf<String?>(null) }
    var message by remember(owner) { mutableStateOf<String?>(null) }
    var preview by remember(owner) { mutableStateOf<List<ImportRow>>(emptyList()) }
    var results by remember(owner) { mutableStateOf<List<String>>(emptyList()) }
    var pendingFile by remember(owner) { mutableStateOf<String?>(null) }
    var from by remember(owner) { mutableStateOf(LocalDate.now(ZoneOffset.UTC).minusDays(29).toString()) }
    var to by remember(owner) { mutableStateOf(LocalDate.now(ZoneOffset.UTC).toString()) }
    var confirm by remember(owner) { mutableStateOf(false) }
    SideEffect { onBusyChanged(busy || pendingFile != null) }
    DisposableEffect(owner) { onDispose { onBusyChanged(false) } }
    BackHandler(busy || pendingFile != null) { }
    fun run(block: suspend ()->Unit) {
        if (busy) return
        busy = true; error = null; message = null
        scope.launch { try { block() } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "CSV operation failed" } finally { busy = false } }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val content = pendingFile; pendingFile = null
        if (uri != null && content != null) run {
            withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri,"wt")?.use { it.write(content.toByteArray(Charsets.UTF_8)) } ?: kotlin.error("Cannot write file") }
            message = "CSV saved"
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run {
            preview = emptyList(); results = emptyList()
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = java.io.ByteArrayOutputStream(); val chunk = ByteArray(8192)
                    while (true) { val n = stream.read(chunk); if (n == -1) break; require(buffer.size()+n <= CsvCodec.MAX_BYTES) { "Maximum file size is 2 MB" }; buffer.write(chunk,0,n) }
                    Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(buffer.toByteArray())).toString()
                } ?: kotlin.error("Cannot read file")
            }
            preview = transfer.preview(kind,text)
            message = "${preview.count { it.error == null }} valid; ${preview.count { it.error != null }} invalid rows"
        }
    }
    OperationsColumn {
        Text("CSV Import / Export",style=MaterialTheme.typography.headlineSmall)
        Text("Excel-compatible UTF-8 CSV. Online only. Exports may contain private business data.")
        OperationFeedback(busy,error,message)
        FilterRow(CsvKind.entries,kind,!busy && pendingFile == null,{it.title}) { kind=it;preview=emptyList();results=emptyList();error=null;message=null }
        if(kind in listOf(CsvKind.ORDERS,CsvKind.PAYMENTS,CsvKind.AUDIT,CsvKind.WITHDRAWALS)) {
            OrderFlowTextField(from,{from=it},"From (YYYY-MM-DD, UTC)",enabled=!busy)
            OrderFlowTextField(to,{to=it},"To (YYYY-MM-DD, UTC)",enabled=!busy)
        } else Text("All records / lifetime totals")
        OrderFlowPrimaryButton("Export CSV", { run { pendingFile=transfer.export(kind,from,to); save.launch("orderflow-${kind.name.lowercase()}.csv") } },enabled=!busy && pendingFile==null)
        if(kind==CsvKind.PRODUCTS || kind==CsvKind.CUSTOMERS) {
            Text("Import only creates new records. Maximum 500 rows, 2 MB. Use the exact template header. Duplicate records are skipped.")
            OrderFlowSecondaryButton("Save import template", { pendingFile=CsvCodec.encode(listOf(importHeader(kind)));save.launch("orderflow-${kind.name.lowercase()}-template.csv") },enabled=!busy && pendingFile==null)
            OrderFlowSecondaryButton("Choose CSV to import", { pick.launch(arrayOf("text/csv","text/comma-separated-values","text/plain","application/vnd.ms-excel")) },enabled=!busy && pendingFile==null)
            if(preview.isNotEmpty()) {
                Text("Preview: ${preview.size} rows")
                preview.forEach { Text("Row ${it.number}: ${it.label} — ${it.error ?: "Ready"}") }
                OrderFlowPrimaryButton("Import valid rows",{confirm=true},enabled=!busy && preview.any{it.error==null})
            }
            results.forEach { Text(it) }
        }
    }
    if(confirm) ConfirmOperation("Import records?","Only valid rows will be created. Existing records will not be overwritten.",{confirm=false}) {
        confirm=false
        run {
            val valid=preview.filter{it.error==null}; val invalid=preview.size-valid.size
            preview=emptyList(); results=emptyList(); var ok=0; var failed=0; var attempted=0
            for(row in valid) {
                attempted++
                when(val result=transfer.save(row)) {
                    is ApiResult.Success -> {ok++;results=results+"Row ${row.number}: created"}
                    is ApiResult.Failure -> {failed++;results=results+"Row ${row.number}: ${result.message}"; if(result.statusCode==null || result.statusCode==401 || result.statusCode==403 || (result.statusCode ?: 0)>=500) {error="Import stopped. Last outcome may be unknown. Refresh records before retrying.";break}}
                }
            }
            message="Created: $ok; failed: $failed; invalid: $invalid; not attempted: ${valid.size-attempted}"
        }
    }
}
