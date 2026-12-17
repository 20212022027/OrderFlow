package com.example.orderflow.ui.navigation

import androidx.compose.runtime.*

internal val LocalDetailState = compositionLocalOf<MutableState<Boolean>?> { null }

@Composable
internal fun ReportDetail(active: Boolean) {
    val state = LocalDetailState.current
    SideEffect { state?.value = active }
}

internal val LocalDetailBack = compositionLocalOf<MutableState<(() -> Unit)?>?> { null }

@Composable
internal fun ReportDetailBack(active: Boolean, onBack: () -> Unit) {
    val holder = LocalDetailBack.current
    val callback by rememberUpdatedState(onBack)
    val stable = remember { { callback() } }
    SideEffect { holder?.value = if (active) stable else null }
    DisposableEffect(holder) { onDispose { holder?.value = null } }
}
