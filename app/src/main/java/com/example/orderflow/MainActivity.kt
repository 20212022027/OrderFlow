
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
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.example.orderflow.ui.navigation.OrderFlowRoot
import com.example.orderflow.ui.auth.AuthViewModel
import com.example.orderflow.ui.auth.AuthViewModelFactory
import com.example.orderflow.ui.theme.OrderFlowTheme
import com.example.orderflow.ui.theme.ThemePreference
import com.example.orderflow.ui.theme.Appearance
import com.example.orderflow.ui.theme.LocalAppearance
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.view.WindowCompat

class   MainActivity : ComponentActivity() {

    var pendingPushBinding by mutableStateOf<String?>(null)
        private set
    fun consumePushBinding() { pendingPushBinding = null }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == "com.example.orderflow.OPEN_NOTIFICATIONS") pendingPushBinding = intent.getStringExtra("pushBinding")
    }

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
        if (intent.action == "com.example.orderflow.OPEN_NOTIFICATIONS") pendingPushBinding = intent.getStringExtra("pushBinding")

        enableEdgeToEdge()

        localNetworkGranted = hasNetworkPermission()

        val preferences = getSharedPreferences("orderflow_appearance", MODE_PRIVATE)
        setContent {
            var theme by remember { mutableStateOf(ThemePreference.fromStored(preferences.getString("theme", null))) }
            val dark = theme.dark(isSystemInDarkTheme())
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !dark
                bars.isAppearanceLightNavigationBars = !dark
            }
            CompositionLocalProvider(LocalAppearance provides Appearance(dark) { requested ->
                theme = if (requested) ThemePreference.DARK else ThemePreference.LIGHT
                preferences.edit().putString("theme", theme.name).apply()
            }) {
                OrderFlowTheme(darkTheme = dark) {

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
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if(localNetworkGranted && BuildConfig.BASE_URL.isNotBlank()) lifecycleScope.launch {
            (application as OrderFlowApplication).container.sessionRenewal.activity()
        }
    }

    override fun onPause() {
        // Give a foreground user a new idle window when leaving. No recurring background renewal.
        if(localNetworkGranted && BuildConfig.BASE_URL.isNotBlank()) lifecycleScope.launch {
            (application as OrderFlowApplication).container.sessionRenewal.activity(force=true)
        }
        super.onPause()
    }

    override fun onResume() {

        super.onResume()

        localNetworkGranted = hasNetworkPermission()
        if(localNetworkGranted && BuildConfig.BASE_URL.isNotBlank()) lifecycleScope.launch {
            (application as OrderFlowApplication).container.sessionRenewal.activity(force=true)
        }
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
