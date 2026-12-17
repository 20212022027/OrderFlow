package com.example.orderflow.ui.manager.couriers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.orderflow.domain.model.*
import com.example.orderflow.ui.components.*
import com.example.orderflow.utils.DisplayDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
internal fun CourierProfileImage(courier: CourierInfo, viewModel: CourierDetailsViewModel, revision: Int) {
    var bitmap by remember(courier.id, revision, courier.profileImageUrl) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(courier.id, courier.profileImageUrl, revision) {
        if (courier.profileImageUrl != null) {
            val result = viewModel.getPhoto(courier.id)
            if (result is ApiResult.Success) bitmap = withContext(Dispatchers.Default) {
                BitmapFactory.decodeByteArray(result.data, 0, result.data.size)
            }
        }
    }
    val image = bitmap
    if (image != null) Image(image.asImageBitmap(), "Courier photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else Icon(Icons.Default.Person, "No photo", Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
}

@Composable
internal fun CourierAccountActions(courier: CourierInfo, viewModel: CourierDetailsViewModel,
                                   account: CourierAccountUiState, enabled: Boolean) {
    var dialog by remember(courier.id) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var readingPhoto by remember(courier.id) { mutableStateOf(false) }
    val canAct = enabled && !account.busy && !readingPhoto && account.credentials == null
    val archived = courier.accountStatus == CourierAccountStatus.ARCHIVED
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && canAct && !archived) {
            readingPhoto = true
            scope.launch {
                try {
                    val bytes = prepareCourierPhoto(context, uri)
                    viewModel.uploadPhoto(courier.id, bytes, "image/jpeg")
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { viewModel.showPhotoError("Unable to prepare photo. Select a JPEG or PNG image.") }
                finally { readingPhoto = false }
            }
        }
    }
    OrderFlowCard {
        Text("Account Actions", style = MaterialTheme.typography.titleMedium)
        if (account.busy || readingPhoto) LinearProgressIndicator(Modifier.fillMaxWidth())
        account.message?.let { Text(it, color = if (account.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) }
        if (!archived) {
            OrderFlowSecondaryButton(text = "Edit Courier", enabled = canAct, onClick = { dialog = "edit" })
            OrderFlowSecondaryButton(text = "Reset Password", enabled = canAct, onClick = { dialog = "reset" })
            OrderFlowSecondaryButton(text = "Upload Profile Photo", enabled = canAct, onClick = { picker.launch("image/*") })
            if (courier.profileImageUrl != null) OrderFlowSecondaryButton(text = "Remove Photo", enabled = canAct, onClick = { dialog = "removePhoto" })
        }
        CourierAccountPolicy.actions(courier.accountStatus).forEach { action ->
            OrderFlowSecondaryButton(text = action.title + " Courier", enabled = canAct, onClick = { dialog = action.path })
        }
        if (archived) Text("Restore this courier before editing, resetting the password or changing the photo.")
    }
    OrderFlowCard {
        Text("Account Activity", style = MaterialTheme.typography.titleMedium)
        OrderFlowSecondaryButton(text = if (account.activityLoaded) "Refresh Activity" else "Load Activity", enabled = canAct, onClick = { viewModel.loadActivity() })
        if (account.activityLoaded && account.activity.isEmpty()) Text("No recorded activity.")
        account.activity.forEach { event ->
            HorizontalDivider()
            Text(event.action.replace('_', ' '), style = MaterialTheme.typography.titleSmall)
            Text(DisplayDateTime.dateTimeText(event.createdAt), style = MaterialTheme.typography.bodySmall)
            Text("Manager: ${readableId(event.managerId)}", style = MaterialTheme.typography.bodySmall)
            if (event.details.isNotBlank()) Text(event.details)
            event.reason?.let { Text("Reason: $it") }
        }
        if (account.hasMore) OrderFlowSecondaryButton(text = "Load More", enabled = canAct, onClick = { viewModel.loadActivity(true) })
    }
    dialog?.let { action ->
        if (!canAct) return@let
        when (action) {
            "edit" -> EditAccountDialog(courier, onDismiss = { dialog = null }, onSave = { input -> dialog = null; viewModel.editAccount(input) })
            "reset" -> ResetAccountDialog(onDismiss = { dialog = null }, onReset = { password, reason -> dialog = null; viewModel.resetAccount(password, reason) })
            "removePhoto" -> AlertDialog(onDismissRequest = { dialog = null }, title = { Text("Remove photo?") },
                text = { Text("The current profile photo will be removed.") }, confirmButton = { TextButton(onClick = { dialog = null; viewModel.removePhoto() }) { Text("Remove") } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } })
            else -> CourierAccountAction.entries.firstOrNull { it.path == action }?.let { selected ->
                LifecycleDialog(selected, onDismiss = { dialog = null }, onConfirm = { reason -> dialog = null; viewModel.changeAccount(selected, reason) })
            }
        }
    }
}

@Composable
private fun EditAccountDialog(courier: CourierInfo, onDismiss: () -> Unit, onSave: (CourierEditInput) -> Unit) {
    var first by remember { mutableStateOf(courier.firstName) }
    var last by remember { mutableStateOf(courier.lastName) }
    var phone by remember { mutableStateOf(courier.phoneNumber) }
    var code by remember { mutableStateOf(courier.accessCode) }
    var reason by remember { mutableStateOf("") }
    val valid = first.trim().length in 1..100 && last.trim().length in 1..100 && phone.trim().length in 1..30 &&
        CourierAccountPolicy.validCode(code.trim()) && reason.trim().length <= 500
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Edit Courier") },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OrderFlowTextField(first, { first = it }, "First Name")
            OrderFlowTextField(last, { last = it }, "Last Name")
            OrderFlowTextField(phone, { phone = it }, "Phone Number")
            OrderFlowTextField(code, { code = it }, "Access Code")
            OrderFlowTextField(reason, { reason = it }, "Reason (optional; no secrets)", singleLine = false)
            Text("Access code: 8–50 letters, digits, - or _. Changing it signs the courier out.")
        } }, confirmButton = { TextButton(enabled = valid, onClick = { onSave(CourierEditInput(first.trim(), last.trim(), phone.trim(), code.trim(), reason.trim().ifEmpty { null })) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun ResetAccountDialog(onDismiss: () -> Unit, onReset: (String?, String?) -> Unit) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    val valid = (password.isEmpty() || CourierAccountPolicy.validPassword(password)) && password == confirm && reason.trim().length <= 500
    AlertDialog(onDismissRequest = onDismiss, properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn, dismissOnClickOutside = false),
        title = { Text("Reset Password") }, text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("This signs the courier out and requires a password change at the next login. Leave both fields empty for automatic generation.")
            OrderFlowPasswordField(password, { password = it }, "New Password")
            OrderFlowPasswordField(confirm, { confirm = it }, "Confirm Password", errorMessage = if (password != confirm) "Passwords do not match" else null)
            TextButton(onClick = { password = CourierAccountPolicy.generate(18); confirm = password }) { Text("Generate Password") }
            OrderFlowTextField(reason, { reason = it }, "Reason (optional; no secrets)", singleLine = false)
        } }, confirmButton = { TextButton(enabled = valid, onClick = { onReset(password.ifEmpty { null }, reason.trim().ifEmpty { null }) }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun LifecycleDialog(action: CourierAccountAction, onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    var reason by remember { mutableStateOf("") }
    val valid = reason.trim().length <= 500 && (!action.reasonRequired || reason.isNotBlank())
    val explanation = when (action) {
        CourierAccountAction.SUSPEND -> "The courier will be signed out. Existing orders and withdrawals will not be cancelled. Unsuspend to allow courier actions again."
        CourierAccountAction.UNSUSPEND -> "The courier can sign in again. Previous sessions remain invalid."
        CourierAccountAction.ARCHIVE -> "The account and history will be retained. Unfinished orders, pending withdrawals or a nonzero balance prevent archiving."
        CourierAccountAction.RESTORE -> "The same account, wallet and history will be restored as active. The password will not be reset."
    }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(action.title + " Courier?") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(explanation)
            OrderFlowTextField(reason, { reason = it }, if (action.reasonRequired) "Reason (required; no secrets)" else "Reason (optional; no secrets)", singleLine = false)
            Text("Maximum 500 characters")
        }
    }, confirmButton = { TextButton(enabled = valid, onClick = { onConfirm(reason.trim().ifEmpty { null }) }) { Text(action.title) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

// Decode a bounded input, downsample and re-encode locally before sending. No file paths or metadata are uploaded.
internal suspend fun prepareCourierPhoto(context: Context, uri: Uri): ByteArray = withContext(Dispatchers.IO) {
    val input = context.contentResolver.openInputStream(uri) ?: error("Unable to open image")
    val bytes = input.use { stream ->
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            require(output.size() + count <= 16 * 1024 * 1024)
            output.write(buffer, 0, count)
        }
        output.toByteArray()
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    require(bounds.outMimeType in setOf("image/jpeg", "image/png"))
    require(bounds.outWidth in 1..20000 && bounds.outHeight in 1..20000)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) sample *= 2
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("Invalid image")
    try {
        ByteArrayOutputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output))
            output.toByteArray().also { require(it.size <= 2 * 1024 * 1024) }
        }
    } finally { bitmap.recycle() }
}
