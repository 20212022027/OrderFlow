package com.example.orderflow.ui.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import com.example.orderflow.ui.navigation.AppDestination
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.*
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.manager.couriers.prepareCourierPhoto
import com.example.orderflow.ui.manager.operations.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileScreen(session: AuthSession, onLogout: () -> Unit, onBusyChanged: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val app = context.applicationContext as OrderFlowApplication
    val repo = app.container.profileRepository
    val scope = rememberCoroutineScope()
    var profile by remember(session.userId) { mutableStateOf<AccountProfile?>(null) }
    var photo by remember(session.userId) { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var signInRequired by remember { mutableStateOf(false) }
    SideEffect { onBusyChanged(busy || signInRequired) }
    DisposableEffect(session.userId) { onDispose { onBusyChanged(false) } }
    BackHandler(enabled = busy || signInRequired) { if (signInRequired) onLogout() }
    suspend fun fetch() {
        profile = null; photo = null
        when (val result = repo.profile(session)) {
            is ApiResult.Success -> {
                profile = result.data
                if (result.data.hasPhoto) when (val img = repo.photo()) {
                    is ApiResult.Success -> {
                        photo = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(img.data, 0, img.data.size) }
                        if (photo == null) error = "Unable to decode profile photo"
                    }
                    is ApiResult.Failure -> error = img.message
                }
            }
            is ApiResult.Failure -> error = result.message
        }
    }
    fun run(block: suspend () -> Unit) {
        if (busy || signInRequired) return
        busy = true; error = null; message = null
        scope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = "Unable to complete the operation. Refresh to verify the result." }
            finally { busy = false }
        }
    }
    fun photoResult(result: ApiResult<Unit>) {
        when (result) {
            is ApiResult.Success -> message = "Profile photo updated"
            is ApiResult.Failure -> error = result.message + ". Refresh to verify the result."
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null && ProfileRules.canChangePhoto(session.role)) run {
            val bytes = prepareCourierPhoto(context, uri)
            photoResult(repo.upload(bytes)); fetch()
        }
    }
    LaunchedEffect(session.userId) { run { fetch() } }
    OperationsColumn {
        OperationFeedback(busy, error, message)
        if (signInRequired) {
            Text("Please sign in again with your current password. If the password change succeeded, use your new password.")
            OrderFlowPrimaryButton("Sign in again", onLogout)
        } else {
            OrderFlowSecondaryButton("Refresh profile", { run { fetch() } }, enabled = !busy)
            profile?.let { p ->
                OrderFlowCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        photo?.let { Image(it.asImageBitmap(), "Profile photo", Modifier.size(76.dp).clip(CircleShape), contentScale = ContentScale.Crop) }
                            ?: IconTile(AppDestination.PROFILE.icon)
                        Column(Modifier.weight(1f)) {
                            Text("${p.firstName} ${p.lastName}", style = MaterialTheme.typography.headlineSmall)
                            Text(p.role.name, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    HorizontalDivider()
                    ValueLine("Account ID", readableId(p.id))
                    ValueLine("Phone", p.phoneNumber)
                    ValueLine("Access code", p.accessCode)
                    Text("Created: ${dateLabel(p.createdAt)}", style = MaterialTheme.typography.bodySmall)
                    Text("Last login: ${dateLabel(p.lastLoginAt)}", style = MaterialTheme.typography.bodySmall)
                    if (ProfileRules.canChangePhoto(p.role)) {
                        OrderFlowSecondaryButton("Upload profile photo", { picker.launch("image/*") }, enabled = !busy)
                        if (p.hasPhoto) OrderFlowSecondaryButton("Remove photo", { dialog = "photo" }, enabled = !busy)
                    } else Text("Contact your manager to update your personal information or photo.")
                }
                OrderFlowCard {
                    Text("Account security", style = MaterialTheme.typography.titleMedium)
                    OrderFlowSecondaryButton("Change password", { dialog = "password" }, enabled = !busy)
                }
            }
        }
    }
    if (dialog == "photo") ConfirmOperation("Remove photo?", "Remove your current profile photo?", { dialog = null }) {
        dialog = null; run { photoResult(repo.remove()); fetch() }
    }
    if (dialog == "password") PasswordDialog({ dialog = null }) { current, next ->
        dialog = null
        run {
            when (val result = repo.changePassword(current, next)) {
                is ApiResult.Success -> { signInRequired = true; onLogout() }
                is ApiResult.Failure -> {
                    error = result.message
                    if (result.statusCode == null || result.statusCode == 409 || (result.statusCode ?: 0) >= 500) {
                        signInRequired = true; error = "Password change result uncertain. Sign in again before retrying."
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordDialog(onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var current by remember { mutableStateOf("") }
    var next by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Change password") },
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn, dismissOnClickOutside = false),
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Use 12–128 characters. Changing your password signs out all existing sessions.")
            OrderFlowPasswordField(current, { current = it }, "Current password")
            OrderFlowPasswordField(next, { next = it }, "New password")
            OrderFlowPasswordField(confirm, { confirm = it }, "Confirm new password", errorMessage = if (confirm.isNotEmpty() && next != confirm) "Passwords do not match" else null)
        } }, confirmButton = { TextButton(enabled = ProfileRules.validPasswordChange(current, next, confirm), onClick = { onSave(current, next) }) { Text("Change password") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
