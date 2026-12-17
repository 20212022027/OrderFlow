package com.example.orderflow.ui.manager.operations

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.orderflow.domain.model.WithdrawalMethod
import com.example.orderflow.domain.model.WithdrawalRequest
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.businessStatusColors

@Composable
internal fun FinanceHeading(title: String, icon: ImageVector? = null, subtitle: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        icon?.let { IconTile(it) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
internal fun FinanceCaption(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun FinanceSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    OrderFlowCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
internal fun FinanceDisclosure(label: String, expandedLabel: String = "Hide details", content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
        Text(if (expanded) expandedLabel else label)
    }
    if (expanded) {
        HorizontalDivider()
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

internal fun withdrawalMethodLabel(method: WithdrawalMethod) =
    if (method == WithdrawalMethod.CASH) "Cash" else "Bank transfer"

@Composable
internal fun WithdrawalOverview(w: WithdrawalRequest, title: String, subtitle: String) {
    OrderFlowCard {
        FinanceHeading(title, subtitle = subtitle)
        MoneyHero("Withdrawal amount · USD", money(w.amount))
        OrderStatusChip(w.status.name)
        ValueLine("Method", withdrawalMethodLabel(w.method))
        ValueLine("Requested", dateLabel(w.createdAt))
    }
}

@Composable
internal fun WithdrawalMeetingCard(w: WithdrawalRequest) {
    if (w.method == WithdrawalMethod.CASH && (w.scheduledAt != null || !w.meetingLocation.isNullOrBlank() || w.managerNote.isNotBlank())) {
        FinanceSection("Cash meeting") {
            w.scheduledAt?.let { ValueLine("Scheduled", dateLabel(it)) }
            w.meetingLocation?.takeIf { it.isNotBlank() }?.let { Text("Location", style = MaterialTheme.typography.labelMedium); Text(it) }
            if (w.managerNote.isNotBlank()) { FinanceCaption("Manager note"); Text(w.managerNote) }
        }
    } else if (w.managerNote.isNotBlank()) {
        FinanceSection("Manager note") { Text(w.managerNote) }
    }
    if (!w.rescheduleReason.isNullOrBlank() || !w.rejectionReason.isNullOrBlank()) {
        FinanceSection("Request updates") {
            w.rescheduleReason?.takeIf { it.isNotBlank() }?.let { FinanceCaption("Reschedule reason"); Text(it) }
            w.rejectionReason?.takeIf { it.isNotBlank() }?.let { FinanceCaption("Closing reason"); Text(it) }
        }
    }
}

@Composable
internal fun WithdrawalConfirmationCard(w: WithdrawalRequest) {
    if (w.managerConfirmedAt != null || w.courierConfirmedAt != null || w.completedAt != null) {
        FinanceSection("Confirmation history") {
            w.managerConfirmedAt?.let { ValueLine("Manager confirmed", dateLabel(it)) }
            w.courierConfirmedAt?.let { ValueLine("Courier confirmed", dateLabel(it)) }
            w.completedAt?.let { ValueLine("Completed", dateLabel(it), businessStatusColors().success) }
        }
    }
}
