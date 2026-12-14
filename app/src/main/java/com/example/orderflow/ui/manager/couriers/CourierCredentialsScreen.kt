package com.example.orderflow.ui.manager.couriers

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.orderflow.domain.model.CreatedCourier
import com.example.orderflow.ui.components.OrderFlowCard
import com.example.orderflow.ui.components.OrderFlowMessage
import com.example.orderflow.ui.components.OrderFlowMessageType
import com.example.orderflow.ui.components.OrderFlowPrimaryButton
import com.example.orderflow.ui.components.OrderFlowSecondaryButton
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
internal fun CourierCredentialsScreen(
    courier: CreatedCourier,
    onDone: () -> Unit,
    isReset: Boolean = false
) {

    val context = LocalContext.current

    val fullName =
        "${courier.firstName} ${courier.lastName}".trim()

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            securePolicy = SecureFlagPolicy.SecureOn
        )
    ) {

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(OrderFlowSpacing.ScreenPadding),

                verticalArrangement = Arrangement.spacedBy(
                    OrderFlowSpacing.Large
                )
            ) {

                Text(
                    text = "Courier Credentials",
                    style = MaterialTheme.typography.headlineMedium
                )

                OrderFlowMessage(
                    message = if (isReset) "Password reset successfully." else "Courier created successfully.",
                    type = OrderFlowMessageType.SUCCESS
                )

                OrderFlowCard {

                    Text(
                        text = "Courier Information",
                        style = MaterialTheme.typography.titleMedium
                    )

                    HorizontalDivider()

                    CredentialField(
                        label = "Full Name",
                        value = fullName
                    )

                    CredentialField(
                        label = "Role",
                        value = courier.role.name
                    )
                }

                OrderFlowCard {

                    Text(
                        text = "Login Credentials",
                        style = MaterialTheme.typography.titleMedium
                    )

                    HorizontalDivider()

                    CredentialField(
                        label = "Access Code",
                        value = courier.accessCode
                    )

                    OrderFlowSecondaryButton(
                        text = "Copy Access Code",
                        onClick = {
                            copyCredentials(
                                context = context,
                                value = courier.accessCode,
                                successMessage = "Access code copied"
                            )
                        }
                    )

                    HorizontalDivider()

                    CredentialField(
                        label = "Temporary Password",
                        value = courier.temporaryPassword
                    )

                    OrderFlowSecondaryButton(
                        text = "Copy Temporary Password",
                        onClick = {
                            copyCredentials(
                                context = context,
                                value = courier.temporaryPassword,
                                successMessage = "Temporary password copied"
                            )
                        }
                    )
                }

                OrderFlowSecondaryButton(
                    text = "Copy All Credentials",
                    onClick = {

                        val credentials = buildString {

                            appendLine("OrderFlow — Courier Account")
                            appendLine()
                            appendLine("Full Name: $fullName")
                            appendLine("Access Code: ${courier.accessCode}")
                            appendLine("Temporary Password: ${courier.temporaryPassword}")

                            if (courier.mustChangePassword) {

                                appendLine()
                                append(
                                    "You must change your temporary password at first sign-in."
                                )
                            }
                        }

                        copyCredentials(
                            context = context,
                            value = credentials,
                            successMessage = "All credentials copied"
                        )
                    }
                )

                if (courier.mustChangePassword) {

                    Text(
                        text = "The courier must change the temporary password at first sign-in.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                OrderFlowCard {

                    Text(
                        text = "Important",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        text = "Copy and provide these credentials securely to the courier before closing this screen.",
                        style = MaterialTheme.typography.bodyMedium
                    )

                    Text(
                        text = "The temporary password will not be displayed again after pressing Done.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )

                    Text(
                        text = "Clear the clipboard after sharing the credentials.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OrderFlowPrimaryButton(
                    text = "Done",
                    onClick = onDone
                )
            }
        }
    }
}

@Composable
private fun CredentialField(
    label: String,
    value: String
) {

    Column(
        modifier = Modifier.fillMaxWidth(),

        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Small
        )
    ) {

        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun copyCredentials(
    context: Context,
    value: String,
    successMessage: String
) {

    try {

        val clipboard = context.getSystemService(
            Context.CLIPBOARD_SERVICE
        ) as? ClipboardManager
            ?: throw IllegalStateException("Clipboard unavailable")

        val clip = ClipData.newPlainText(
            "OrderFlow Credentials",
            value
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {

            clip.description.extras = PersistableBundle().apply {
                putBoolean(
                    "android.content.extra.IS_SENSITIVE",
                    true
                )
            }
        }

        clipboard.setPrimaryClip(clip)

        Toast.makeText(
            context,
            successMessage,
            Toast.LENGTH_SHORT
        ).show()

    } catch (_: RuntimeException) {

        Toast.makeText(
            context,
            "Unable to copy credentials",
            Toast.LENGTH_SHORT
        ).show()
    }
}