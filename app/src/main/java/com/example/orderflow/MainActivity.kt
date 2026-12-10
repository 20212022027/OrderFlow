
package com.example.orderflow

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.orderflow.ui.navigation.OrderFlowRoot
import com.example.orderflow.ui.auth.AuthViewModel
import com.example.orderflow.ui.auth.AuthViewModelFactory
import com.example.orderflow.ui.theme.OrderFlowTheme

class   MainActivity : ComponentActivity() {

    private val localNetworkPermission =
        "android.permission.ACCESS_LOCAL_NETWORK"

    private var localNetworkGranted by mutableStateOf(false)

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            localNetworkGranted = granted
        }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        localNetworkGranted = hasNetworkPermission()

        setContent {

            OrderFlowTheme {

                when {

                    BuildConfig.BASE_URL.isBlank() -> {

                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {

                            Text("Backend URL is not configured")
                        }
                    }

                    !localNetworkGranted -> {

                        Scaffold { innerPadding ->

                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                                    .padding(24.dp),
                                horizontalAlignment =
                                    Alignment.CenterHorizontally,
                                verticalArrangement =
                                    Arrangement.Center
                            ) {

                                Text(
                                    "Local network access is required"
                                )

                                Spacer(
                                    modifier = Modifier.height(16.dp)
                                )

                                Button(
                                    onClick = {

                                        permissionLauncher.launch(
                                            localNetworkPermission
                                        )
                                    }
                                ) {
                                    Text("Grant Permission")
                                }
                            }
                        }
                    }

                    else -> {

                        val app =
                            application as OrderFlowApplication

                        val factory = remember {

                            AuthViewModelFactory(
                                authRepository =
                                    app.container.authRepository,

                                sessionInvalidated =
                                    app.container.sessionInvalidated
                            )
                        }

                        val authViewModel: AuthViewModel =
                            viewModel(factory = factory)

                        OrderFlowRoot(
                            viewModel = authViewModel
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {

        super.onResume()

        localNetworkGranted = hasNetworkPermission()
    }

    private fun hasNetworkPermission(): Boolean {

        if (!BuildConfig.DEBUG ||
            Build.VERSION.SDK_INT < 37
        ) {
            return true
        }

        return checkSelfPermission(
            localNetworkPermission
        ) == PackageManager.PERMISSION_GRANTED
    }
}
