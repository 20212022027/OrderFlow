package com.example.orderflow.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf

// One device-wide appearance preference, independent of account credentials.
enum class ThemePreference {
    SYSTEM, LIGHT, DARK;
    fun dark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
    companion object {
        fun fromStored(value: String?): ThemePreference = entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

internal data class Appearance(val dark: Boolean, val onDarkChange: (Boolean) -> Unit)
internal val LocalAppearance = staticCompositionLocalOf { Appearance(false) {} }
internal val LocalOrderFlowDark = staticCompositionLocalOf<Boolean?> { null }
