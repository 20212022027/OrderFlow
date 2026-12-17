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
import com.example.orderflow.utils.DisplayDateTime

internal fun money(cents: Long) = MoneyFormatter.format(cents)
internal fun dateLabel(value: Long?) = DisplayDateTime.dateTime(value)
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

internal fun deliveryDateLabel(value: Long?) = value?.let {
    Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().toString()
} ?: "Not scheduled"

internal fun deliveryDateValue(date: java.time.LocalDate): String =
    date.atTime(23, 59, 59).atZone(ZoneId.systemDefault()).toOffsetDateTime().toString()

@Composable
internal fun DeliveryDatePicker(value: String, enabled: Boolean, onValue: (String) -> Unit) {
    val context = LocalContext.current
    val today = java.time.LocalDate.now()
    val initial = runCatching { OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()).toLocalDate() }.getOrDefault(today.plusDays(1))
    Text("Delivery date: " + if (value.isBlank()) "Not scheduled" else initial.toString())
    OrderFlowSecondaryButton("Choose delivery date", {
        DatePickerDialog(context, { _, y, m, d -> onValue(deliveryDateValue(java.time.LocalDate.of(y,m+1,d))) }, initial.year, initial.monthValue-1, initial.dayOfMonth).apply {
            datePicker.minDate = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.show()
    }, enabled=enabled)
    if (value.isNotBlank()) OrderFlowSecondaryButton("Clear delivery date", { onValue("") }, enabled=enabled)
}

@Composable
internal fun QuantityStepper(raw: String, enabled: Boolean, change: (String) -> Unit) {
    val q = raw.toIntOrNull()
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { change(quantityStep(raw, -1)) }, enabled = enabled && (q ?: 1)>1) { Text("−") }
        Box(Modifier.weight(1f)) { OrderFlowTextField(raw, change, "Quantity", enabled=enabled, keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Number)) }
        OutlinedButton(onClick = { change(quantityStep(raw, 1)) }, enabled = enabled && (q ?: 1)<10000) { Text("+") }
    }
}

@Composable
internal fun OrderAddressCard(order: com.example.orderflow.domain.model.OrderDetails, enabled: Boolean, showCall: Boolean = false) {
    val context = LocalContext.current
    OrderFlowCard {
        Text("Customer & location", style = MaterialTheme.typography.titleMedium)
        Text(order.customerName, style = MaterialTheme.typography.titleLarge)
        Text(order.customerPhone, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider()
        Text(if (order.deliveryMethod == "SELF_PICKUP") "Pickup address" else "Delivery address",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(order.deliveryAddress, style = MaterialTheme.typography.bodyLarge)
        OrderFlowSecondaryButton("Open in Google Maps", {
            val uri = android.net.Uri.parse("https://www.google.com/maps/search/").buildUpon()
                .appendQueryParameter("api", "1")
                .appendQueryParameter("query", order.deliveryAddress.trim()).build()
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
            try {
                context.startActivity(android.content.Intent(intent).setPackage("com.google.android.apps.maps"))
            } catch (_: android.content.ActivityNotFoundException) {
                try { context.startActivity(intent) }
                catch (_: android.content.ActivityNotFoundException) {
                    android.widget.Toast.makeText(context, "No maps or browser app available", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }, enabled = enabled && order.deliveryAddress.isNotBlank())
        if (showCall) OrderFlowSecondaryButton("Call customer", {
            try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", order.customerPhone, null))) }
            catch (_: android.content.ActivityNotFoundException) { android.widget.Toast.makeText(context, "No phone app available", android.widget.Toast.LENGTH_SHORT).show() }
        }, enabled = enabled)
    }
}

@Composable
internal fun OrderItemsCard(order: com.example.orderflow.domain.model.OrderDetails) {
    OrderFlowCard {
        Text("Items (${order.items.size})", style = MaterialTheme.typography.titleMedium)
        order.items.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.productName, style = MaterialTheme.typography.titleSmall)
                    Text("${item.quantity} × ${money(item.unitPrice)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(money(item.totalPrice), style = MaterialTheme.typography.titleMedium)
            }
        }
        HorizontalDivider()
        ValueLine("Order total", money(order.totalAmount))
    }
}

@Composable
internal fun OrderHeaderCard(order: com.example.orderflow.domain.model.OrderDetails, manager: Boolean) {
    OrderFlowCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(order.orderNumber, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            OrderStatusChip(order.status.name)
        }
        MoneyHero("Order total", money(order.totalAmount))
        ValueLine(if (manager) "Courier reward" else "Your reward", money(order.courierReward), MaterialTheme.colorScheme.primary)
        if (manager) ValueLine("Expected manager revenue", money(order.netRevenue))
    }
}

@Composable
internal fun OrderDeliveryCard(order: com.example.orderflow.domain.model.OrderDetails, manager: Boolean) {
    OrderFlowCard {
        Text("Delivery details", style = MaterialTheme.typography.titleMedium)
        ValueLine("Method", if (order.deliveryMethod == "SELF_PICKUP") "Self pickup" else "Courier delivery")
        ValueLine("Delivery date", deliveryDateLabel(order.scheduledDeliveryAt))
        if (manager) {
            ValueLine("Created", dateLabel(order.createdAt))
            val name = listOfNotNull(order.courierFirstName, order.courierLastName).joinToString(" ").trim()
            val courier = if (name.isNotBlank()) name else if (order.courierId != null) readableId(order.courierId) else "Not assigned"
            ValueLine("Courier", courier)
            if (order.courierId != null) ValueLine("Courier ID", readableId(order.courierId))
        }
        if (order.notes.isNotBlank()) {
            HorizontalDivider()
            Text("Notes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(order.notes)
        }
    }
}
