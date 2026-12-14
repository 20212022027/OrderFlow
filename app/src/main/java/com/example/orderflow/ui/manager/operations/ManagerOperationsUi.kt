package com.example.orderflow.ui.manager.operations

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { onPage(offset - 50) }, enabled = !busy && offset > 0) { Text("Previous") }
        Text("Page ${offset / 50 + 1}", modifier = Modifier.padding(top = OrderFlowSpacing.Medium))
        TextButton(onClick = { onPage(offset + 50) }, enabled = !busy && hasNext) { Text("Next") }
    }
}

@Composable
internal fun <T> FilterRow(options: List<T>, selected: T, enabled: Boolean, label: (T) -> String, choose: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(OrderFlowSpacing.Small)) {
        options.forEach { option -> FilterChip(selected = selected == option, onClick = { choose(option) }, enabled = enabled, label = { Text(label(option)) }) }
    }
}

@Composable
internal fun ConfirmOperation(title: String, description: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(description) },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Confirm") } })
}
