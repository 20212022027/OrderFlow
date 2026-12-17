
package com.example.orderflow.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

data class BusinessStatusColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color
)

@Composable
fun businessStatusColors(
    darkTheme: Boolean = LocalOrderFlowDark.current ?: isSystemInDarkTheme()
): BusinessStatusColors {

    return if (darkTheme) {

        BusinessStatusColors(
            success = DarkSuccess,
            successContainer = DarkSuccessContainer,
            warning = DarkWarning,
            warningContainer = DarkWarningContainer
        )

    } else {

        BusinessStatusColors(
            success = LightSuccess,
            successContainer = LightSuccessContainer,
            warning = LightWarning,
            warningContainer = LightWarningContainer
        )
    }
}
