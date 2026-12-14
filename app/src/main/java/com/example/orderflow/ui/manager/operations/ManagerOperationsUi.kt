package com.example.orderflow.ui.manager.operations

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import java.time.ZonedDateTime
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing
import com.example.orderflow.utils.MoneyFormatter
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun money(cents: Long) = MoneyFormatter.format(cents)
internal fun dateLabel(value: Long?) = value?.let {
    Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm XXX"))
} ?: "Not recorded"
internal fun futureExample() = OffsetDateTime.now().plusDays(1).withSecond(0).withNano(0).toString()

internal class OperationsFactory<T : ViewModel>(private val type: Class<T>, private val createModel: () -> T) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <V : ViewModel> create(modelClass: Class<V>): V {
        require(modelClass == type)
        return createModel() as V
    }
}

@Composable
internal fun OperationsColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(OrderFlowSpacing.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(OrderFlowSpacing.Medium), content = content)
}

@Composable
internal fun OperationFeedback(busy: Boolean, error: String?, message: String?) {
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    error?.let { OrderFlowMessage(it, OrderFlowMessageType.ERROR) }
    message?.let { OrderFlowMessage(it, OrderFlowMessageType.SUCCESS) }
}

@Composable
internal fun PageButtons(offset: Int, hasNext: Boolean, busy: Boolean, onPage: (Int) -> Unit) {
    if (offset == 0 && !hasNext) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        if (offset > 0) TextButton(onClick = { onPage(offset - 50) }, enabled = !busy) { Text("Previous") }
        else Spacer(Modifier.width(1.dp))
        Text("Page ${offset / 50 + 1}", modifier = Modifier.padding(top = OrderFlowSpacing.Medium))
        if (hasNext) TextButton(onClick = { onPage(offset + 50) }, enabled = !busy) { Text("Next") }
        else Spacer(Modifier.width(1.dp))
    }
}

@Composable
internal fun <T> FilterRow(options: List<T>, selected: T, enabled: Boolean, label: (T) -> String, choose: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(label(selected).replace('_', ' ') + "  ▼") }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            options.forEach { option -> DropdownMenuItem(text = { Text(label(option).replace('_', ' ')) }, onClick = { expanded = false; choose(option) }) }
        }
    }
}

@Composable
internal fun ConfirmOperation(title: String, description: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(description) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Confirm") } })
}

internal fun blocksCompletion(s: com.example.orderflow.domain.model.PaymentSummary) =
    s.remainingAmount > 0 && s.paymentIssueStatus in setOf("OPEN", "REQUIRE_FULL", "REJECTED")

@Composable
internal fun PaymentResolutionDetails(s: com.example.orderflow.domain.model.PaymentSummary) {
    if (s.overpaidAmount > 0) Text("Overpayment: ${money(s.overpaidAmount)} — held separately; not courier earnings or sales revenue.")
    if (s.approvedShortfall > 0) Text("Manager-approved short payment: ${money(s.approvedShortfall)}")
    s.paymentIssueStatus?.let { Text("Payment issue: ${it.replace('_',' ')}") }
    s.paymentIssueReason?.let { Text("Reported reason: $it") }
    s.paymentDecisionReason?.let { Text("Manager decision: $it") }
}

@Composable
internal fun FutureDatePicker(value: String, enabled: Boolean = true, onValue: (String) -> Unit) {
    val context = LocalContext.current
    OrderFlowSecondaryButton("Choose date and time", {
        val now = ZonedDateTime.now()
        val initial = runCatching { OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()) }.getOrNull()?.takeIf { it.isAfter(now) } ?: now.plusDays(1)
        DatePickerDialog(context, { _, year, month, day ->
            TimePickerDialog(context, { _, hour, minute ->
                val date = java.time.LocalDateTime.of(year, month + 1, day, hour, minute).atZone(ZoneId.systemDefault()).toOffsetDateTime()
                onValue(date.toString())
            }, initial.hour, initial.minute, true).show()
        }, initial.year, initial.monthValue - 1, initial.dayOfMonth).apply { datePicker.minDate = System.currentTimeMillis() }.show()
    }, enabled = enabled)
}
